package parzival.cataclysm.morph;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.Box;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.morph.block.BlockMorphHandler;
import parzival.cataclysm.morph.illusion.MorphIllusions;
import parzival.cataclysm.morph.illusion.MorphWool;

/**
 * Server-side source of truth for who is morphed into what.
 *
 * <p>State lives in two places by design: this map is the authority and what gets persisted, while
 * {@link MorphHolder} on the player object is the fast read used by the common dimension hooks.
 * Every mutation writes both and then syncs.</p>
 */
public final class MorphManager {

    private static final String DATA_FILE = "cataclysm/morphs.dat";

    /**
     * Debounce for the save. Matches {@code DragonEggTracker}: relying on {@code SERVER_STOPPED}
     * alone is not safe here, because a mod throwing out of {@code MinecraftServer#shutdown()} can
     * stop those hooks ever running — which is exactly what discord-mc-chat does on this server.
     */
    private static final int SAVE_DEBOUNCE_TICKS = 20 * 10;

    private static final Map<UUID, MorphState> MORPHS = new HashMap<>();

    private static boolean dirty = false;
    private static long nextSaveTick = 0L;

    private MorphManager() {}

    // -------------------------------------------------------------------------
    // Lifecycle
    // -------------------------------------------------------------------------

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(MorphManager::loadState);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            saveState(server);
            MORPHS.clear();
            dirty = false;
        });

        ServerTickEvents.END_SERVER_TICK.register(MorphManager::tickSave);
        ServerTickEvents.END_SERVER_TICK.register(MorphManager::tickTransitions);
        ServerTickEvents.END_SERVER_TICK.register(MorphManager::tickBorrowedKit);

        // Push the player's own morph back to them once they're actually in the world.
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayerEntity player = handler.getPlayer();
            MorphState state = get(player.getUuid());
            applyToHolder(player, state);
            BlockMorphHandler.onJoin(player);
            MorphTraits.onJoin(player);

            // Borrowed modifiers are temporary ones, so they are not written to the player's file and
            // are gone after a relog — which is the safe direction to fail in, and means they simply
            // have to be put back. The snapshot is re-read here because nothing survived either.
            if (state.kind() == MorphState.Kind.PLAYER && state.profile() != null) {
                snapshot(player, state.profile().getId(), true);
            }
            applyBorrowedKit(player, state);

            if (state.isActive()) {
                MorphNetworking.broadcast(player, state);
                // The loadout has to go out again too. Nothing about it survives a reconnect on the
                // client, so without this a relogged disguise keeps its armour — which the server
                // resolves — and silently loses its trinkets, artifacts and back slot, which the
                // clients draw from the loadout alone.
                shareAppearance(player, state);
            }
        });

        // Nothing to undo on the way out — temporary modifiers die with the entity — but the record of
        // what was applied would otherwise outlive everyone who ever wore a face.
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                MorphBorrowedTrinkets.forget(handler.getPlayer().getUuid()));

        // A morph does not survive death — coming back wearing someone else's face would make
        // respawn state (and the death message) incoherent.
        ServerPlayerEvents.COPY_FROM.register((oldPlayer, newPlayer, alive) -> {
            if (alive) {
                applyToHolder(newPlayer, get(newPlayer.getUuid()));
            } else {
                clear(newPlayer);
            }
        });

        // Changing world tears down and rebuilds the player entity on the client, which drops the
        // morph it was told about. Other viewers recover via START_TRACKING, but nobody tracks
        // themselves — so without this the morphed player's own client reverts to player-sized
        // collision while the server still holds the morph's box, and the two fight. Fires after
        // the respawn packet, so the client already has the new entity when this arrives.
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) -> {
            MorphState state = get(player.getUuid());
            applyToHolder(player, state);
            if (state.isActive()) {
                MorphNetworking.broadcast(player, state);
            }
        });
    }

    /**
     * Sends {@code subject}'s form to a viewer who just started tracking them. Wired from
     * {@code Cataclysm.onInitialize} via {@code EntityTrackingEvents.START_TRACKING}.
     */
    public static void onStartTracking(ServerPlayerEntity subject, ServerPlayerEntity viewer) {
        MorphState state = get(subject.getUuid());
        if (state.isActive()) {
            MorphNetworking.sendTo(viewer, subject, state);
            // A shorn sheep would otherwise grow its wool back for anyone arriving late.
            MorphWool.sendTo(viewer, subject);
        }

        // Sent whether or not there is a form, because a transformation *back* to a player runs
        // with no active morph behind it and still has to be watchable.
        MorphTransition transition = ((MorphHolder) subject).cataclysm$getTransition();
        if (transition.isRunning()) {
            MorphNetworking.sendTransitionTo(viewer, subject, transition);
            sendAppearanceTo(viewer, subject, transition.from());
            sendAppearanceTo(viewer, subject, transition.to());
        }

        sendAppearanceTo(viewer, subject, state);
    }

    /** One borrowed appearance to one viewer, so somebody arriving late sees the right kit. */
    private static void sendAppearanceTo(ServerPlayerEntity viewer, ServerPlayerEntity subject,
                                         MorphState state) {
        if (state.kind() != MorphState.Kind.PLAYER || state.profile() == null) return;

        UUID target = state.profile().getId();

        // The snapshot, not a fresh read: somebody arriving late must see the disguise as it was put
        // on, or the wearer's borrowed kit changes under them the moment anybody walks into range.
        MorphLoadout loadout = snapshot(subject, target, false);
        if (loadout == null) return;

        MorphNetworking.sendLoadoutTo(viewer, target, loadout);
    }

    // -------------------------------------------------------------------------
    // Public API — what the command, and later the spell, call
    // -------------------------------------------------------------------------

    public static MorphState get(UUID uuid) {
        return MORPHS.getOrDefault(uuid, MorphState.NONE);
    }

    /**
     * Re-sends every active morph to everybody who can see it.
     *
     * <p>Exists to split one bug in half. If a viewer is seeing a plain player where everyone else
     * sees a mob, running this either fixes it — in which case the form never reached that client
     * and the fault is in delivery — or doesn't, in which case the client has the form and the
     * fault is in applying or drawing it. Without that split there is nothing to go on but
     * screenshots.</p>
     *
     * @return how many morphs were re-sent
     */
    public static int resyncAll(MinecraftServer server) {
        int sent = 0;

        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            MorphState state = get(player.getUuid());
            if (!state.isActive()) continue;

            applyToHolder(player, state);
            MorphNetworking.broadcast(player, state);
            BlockMorphHandler.onJoin(player);
            sent++;
        }

        return sent;
    }

    public static MorphState get(PlayerEntity player) {
        return player instanceof MorphHolder holder ? holder.cataclysm$getMorph() : MorphState.NONE;
    }

    /**
     * @return false if the form was refused because it doesn't physically fit where the player is
     *         standing. Callers should report that rather than silently doing nothing.
     */
    public static boolean apply(ServerPlayerEntity player, MorphState state) {
        if (!state.isActive()) {
            clear(player);
            return true;
        }

        if (!fits(player, state)) {
            return false;
        }

        MORPHS.put(player.getUuid(), state);
        applyToHolder(player, state);

        // The one place a fresh reading is taken. Everywhere else reuses it, so a worn face keeps the
        // kit it had when it was put on.
        if (state.kind() == MorphState.Kind.PLAYER && state.profile() != null) {
            snapshot(player, state.profile().getId(), true);
        }
        shareAppearance(player, state);
        applyBorrowedKit(player, state);
        MorphNetworking.broadcast(player, state);
        markDirty();
        return true;
    }

    // -------------------------------------------------------------------------
    // Transitions
    // -------------------------------------------------------------------------

    /**
     * Begins a transformation into {@code target}, performing the actual swap at the midpoint.
     *
     * <p>This is what a <em>player</em> should go through; {@link #apply} stays the immediate route
     * and is what the operator command and every internal caller keeps using. A transformation is
     * theatre with a schedule, and there are places — a respawn, a world change, a resync — where
     * the right behaviour is to already be the thing rather than to start becoming it.</p>
     *
     * <p><b>The fit check happens here, before anything starts.</b> A transition that cannot finish
     * would need a failure path to sync and unwind, which is a state to get wrong for no gain — so
     * a form that doesn't fit is refused up front exactly as {@code apply} refuses it, and nothing
     * has begun.</p>
     *
     * <p>Reverting ({@code target} being {@link MorphState#NONE}) always fits, because the player's
     * own box is the one they are already standing in.</p>
     *
     * @return false if the form was refused for lack of room; the caller must report that
     */
    public static boolean beginTransition(ServerPlayerEntity player, MorphState target) {
        if (target.isActive() && !fits(player, target)) {
            return false;
        }

        MorphState current = get(player.getUuid());
        if (current.equals(target)) {
            return true;
        }

        MorphTransition transition = MorphTransition.of(current, target);
        ((MorphHolder) player).cataclysm$setTransition(transition);

        // Both ends of the change, because a transformation draws both bodies at once and each may
        // be wearing somebody else's kit.
        //
        // The destination takes a NEW photograph and the departing form keeps its old one, and the
        // asymmetry is the whole point. Freezing both was the first fix and it overshot: putting a face
        // on again reused the snapshot from last time, so the transformation showed what that player
        // used to be wearing and only corrected when it ended. Deliberately becoming somebody is
        // exactly when their kit should be read again; deliberately leaving them is exactly when it
        // should not.
        if (target.kind() == MorphState.Kind.PLAYER && target.profile() != null) {
            snapshot(player, target.profile().getId(), true);
        }

        shareAppearance(player, current);
        shareAppearance(player, target);

        MorphNetworking.broadcastTransition(player, transition);
        return true;
    }

    /**
     * Advances every running transformation, swapping the form as each passes its midpoint.
     *
     * <p>Walks the player list rather than keeping a side map of who is mid-change. A
     * transformation lasts a second and the list is small; a map would be a second place for the
     * same fact to live, and this pack has already been bitten by two copies of one fact drifting
     * apart.</p>
     */
    /**
     * Runs the effects of whatever each disguised player has borrowed.
     *
     * <p>Separate from {@link #tickTransitions} because it applies to a settled disguise rather than a
     * change in progress, and because it must keep running for as long as a face is worn — a
     * transformation is a second, a disguise can be an evening.</p>
     */
    private static void tickBorrowedKit(MinecraftServer server) {
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            MorphState state = get(player.getUuid());
            if (state.kind() != MorphState.Kind.PLAYER || state.profile() == null) continue;

            MorphBorrowedTrinkets.tick(player,
                    ((MorphHolder) player).cataclysm$getLoadoutFor(state.profile().getId()));
        }
    }

    private static void tickTransitions(MinecraftServer server) {
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            MorphHolder holder = (MorphHolder) player;
            MorphTransition transition = holder.cataclysm$getTransition();
            if (!transition.isRunning()) continue;

            boolean wasPastMidpoint = transition.isPastMidpoint();
            transition.advance();

            // The one tick where hitbox, eye height, traits and pace all change together, so the
            // mechanics never disagree with themselves part-way through.
            if (!wasPastMidpoint && transition.isPastMidpoint()) {
                apply(player, transition.to());
            }

            if (!transition.isRunning()) {
                holder.cataclysm$setTransition(MorphTransition.NONE);
            }
        }
    }

    /**
     * Sends out what a player form appears to be wearing, if the form is one.
     *
     * <p>Read at the moment it is needed rather than kept: somebody's kit changes, and an
     * appearance built from a snapshot taken an hour ago shows armour they have since lost. The
     * read is a file parse for an offline player, which is why it happens once per transformation
     * and not once per tick.</p>
     *
     * <p><b>The borrowed kit is real.</b> It used to be illusion only — sent out for clients to draw
     * and never read back — and it is now resolved onto the wearer, so armour points, enchantments and
     * attribute modifiers all come from it. Morphing into somebody in netherite makes you as hard to
     * kill as they are, which is the point: the disguise is worth wearing rather than worth seeing.</p>
     *
     * <p>Held on the player rather than recomputed, because {@code getEquippedStack} is asked constantly
     * and resolving a loadout reads a save file. Cleared for any form that is not a player, so nothing
     * can be left wearing borrowed armour after turning into a bat.</p>
     */
    private static void shareAppearance(ServerPlayerEntity player, MorphState state) {
        // Nothing to clear on the way out: entries are kept per face, so the form being left is still
        // dressed while it dissolves. Turning back into yourself used to blank it here, and the
        // departing body's borrowed armour snapped to your own for the whole transformation.
        if (state.kind() != MorphState.Kind.PLAYER || state.profile() == null) return;

        UUID target = state.profile().getId();
        MorphLoadout loadout = snapshot(player, target, false);
        if (loadout == null) return;

        MorphNetworking.broadcastLoadout(player, target, loadout);
    }

    /**
     * The kit this wearer borrowed from {@code target}, captured once and never revisited.
     *
     * <h2>A disguise is a photograph, not a window</h2>
     * <p>It used to be re-read every time anybody needed it — for a viewer arriving late, and for both
     * ends of a transformation. That made a worn face <b>live</b>: if the person being imitated swapped
     * their armour while somebody was wearing them, the change arrived mid-disguise, and turning back
     * flashed their new kit for the length of the dissolve before it disappeared.</p>
     *
     * <p>So it is taken once, when the face is put on, and kept. What somebody wears afterwards is their
     * own business; the disguise is of who they were when it was taken. {@code refresh} is true for a
     * deliberate morph and nothing else, which is the one moment a new photograph is wanted.</p>
     */
    /**
     * Puts the borrowed trinkets' attribute modifiers on, or takes them off for a form that has none.
     *
     * <p>Called wherever the form settles, and it always <b>removes first</b> — a form that borrows
     * nothing still goes through here, so leaving one face for another can never strand the first one's
     * modifiers on the wearer. Nothing here moves an item; see {@link MorphBorrowedTrinkets} for why
     * that rule is absolute.</p>
     */
    private static void applyBorrowedKit(ServerPlayerEntity player, MorphState state) {
        if (state.kind() != MorphState.Kind.PLAYER || state.profile() == null) {
            MorphBorrowedTrinkets.removeModifiers(player);
            return;
        }

        MorphBorrowedTrinkets.applyModifiers(player,
                ((MorphHolder) player).cataclysm$getLoadoutFor(state.profile().getId()));
    }

    private static MorphLoadout snapshot(ServerPlayerEntity player, UUID target, boolean refresh) {
        if (!(player instanceof MorphHolder holder)) return null;

        MorphLoadout held = holder.cataclysm$getLoadoutFor(target);
        if (!refresh && !held.isEmpty()) return held;

        MinecraftServer server = player.getServer();
        if (server == null) return held.isEmpty() ? null : held;

        MorphLoadout fresh = MorphLoadouts.of(server, target);
        holder.cataclysm$putLoadout(target, fresh);
        return fresh;
    }

    /**
     * Whether {@code state}'s bounding box is free where the player currently stands.
     *
     * <p>Growing into a block is the dangerous direction: vanilla answers an entity whose box
     * overlaps terrain with suffocation damage and a shove, so morphing into a ravager under a
     * two-block ceiling would hurt and then teleport you. Refusing up front is honest — the
     * alternative is granting suffocation immunity, which then has to be revoked correctly on every
     * exit path. Shrinking is checked by the same call and always passes, since the player's current
     * box is already free.</p>
     */
    private static boolean fits(ServerPlayerEntity player, MorphState state) {
        EntityDimensions dimensions = state.dimensions();
        if (dimensions == null || player.isSpectator() || player.getAbilities().flying) {
            return true;
        }

        Box target = dimensions.getBoxAt(player.getX(), player.getY(), player.getZ());
        return player.getWorld().isSpaceEmpty(player, target);
    }

    public static void clear(ServerPlayerEntity player) {
        boolean had = MORPHS.remove(player.getUuid()) != null;
        // A fuse belongs to the creeper that lit it, and a sunburn to the costume that caught fire.
        MorphIllusions.cancelCharge(player);
        MorphWool.clear(player);
        MorphTraits.onMorphEnded(player);
        // Unmorphing does not go through apply(), so this has its own removal or a borrowed trinket's
        // modifiers outlive the face that granted them — two extra hearts that never go away.
        MorphBorrowedTrinkets.removeModifiers(player);
        applyToHolder(player, MorphState.NONE);
        MorphNetworking.broadcast(player, MorphState.NONE);
        if (had) {
            markDirty();
        }
    }

    /**
     * Writes the form onto the player and forces a bounding-box recalculation.
     *
     * <p>{@code calculateDimensions} is not optional: without it the new box only takes effect at
     * the next pose change, so a player who morphs while standing still keeps the old hitbox and
     * desyncs against a client that already switched.</p>
     */
    private static void applyToHolder(PlayerEntity player, MorphState state) {
        if (player instanceof MorphHolder holder) {
            holder.cataclysm$setMorph(state);
            player.calculateDimensions();
        }
    }

    // -------------------------------------------------------------------------
    // Persistence
    // -------------------------------------------------------------------------

    private static void markDirty() {
        dirty = true;
    }

    private static void tickSave(MinecraftServer server) {
        if (!dirty || server.getTicks() < nextSaveTick) return;

        saveState(server);
        dirty = false;
        nextSaveTick = server.getTicks() + SAVE_DEBOUNCE_TICKS;
    }

    private static Path getDataPath(MinecraftServer server) {
        return server.getSavePath(WorldSavePath.ROOT).resolve(DATA_FILE);
    }

    public static void loadState(MinecraftServer server) {
        MORPHS.clear();
        // Static state outlives a server in single-player: without this reset a long-running world
        // leaves nextSaveTick far in the future, and the next world's saves are blocked until its
        // tick counter catches up.
        nextSaveTick = 0L;

        Path path = getDataPath(server);
        if (!Files.exists(path)) return;

        try {
            NbtCompound root = NbtIo.read(path.toFile());
            if (root == null) return;

            for (String key : root.getKeys()) {
                try {
                    MorphState state = MorphState.fromNbt(root.getCompound(key));
                    if (state.isActive()) {
                        MORPHS.put(UUID.fromString(key), state);
                    }
                } catch (IllegalArgumentException malformed) {
                    Cataclysm.LOGGER.warn("[Morph] Skipping malformed morph entry '{}'", key);
                }
            }

            Cataclysm.LOGGER.info("[Morph] Restored {} morph(s)", MORPHS.size());
        } catch (IOException e) {
            Cataclysm.LOGGER.error("[Morph] Failed to load morph state from {}", path, e);
        }
    }

    public static void saveState(MinecraftServer server) {
        NbtCompound root = new NbtCompound();
        MORPHS.forEach((uuid, state) -> root.put(uuid.toString(), state.toNbt()));

        Path path = getDataPath(server);
        try {
            Files.createDirectories(path.getParent());
            NbtIo.write(root, path.toFile());
        } catch (IOException e) {
            Cataclysm.LOGGER.error("[Morph] Failed to save morph state to {}", path, e);
        }
    }
}
