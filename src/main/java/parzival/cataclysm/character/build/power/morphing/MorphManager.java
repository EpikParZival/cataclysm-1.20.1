package parzival.cataclysm.character.build.power.morphing;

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
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.Box;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.CharacterSelectionManager;
import parzival.cataclysm.character.build.style.PowerStyles;
import parzival.cataclysm.character.build.power.morphing.block.BlockFormShape;
import parzival.cataclysm.character.build.power.morphing.block.BlockMorphHandler;
import parzival.cataclysm.character.build.power.morphing.config.MorphSwayConfig;
import net.minecraft.block.BlockState;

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

    /**
     * The photograph the worn face was taken with, for the face each player currently wears.
     *
     * <p>The loadout otherwise lives on the holder, which is the player entity — and a relog builds a
     * new entity, so it was gone and the join handler took a <b>fresh</b> reading. That is the one
     * thing a disguise must never do: the imitated player had changed their trinkets in the meantime,
     * so relogging silently redressed the wearer in somebody's newer kit. Kept here and saved beside
     * the morph state, a relog restores the same photograph rather than taking another.</p>
     */
    private static final Map<UUID, Worn> WORN = new HashMap<>();

    /**
     * A photograph and the face it was taken of.
     *
     * <p>The face is kept alongside because a reading can be taken for a form that is never reached —
     * a transformation that is interrupted — and restoring one face's kit under another's name would
     * dress a disguise in a stranger's trinkets.</p>
     */
    private record Worn(UUID face, MorphLoadout loadout) {
    }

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
            WORN.clear();
            MorphDisguise.forgetAll();
            MorphFaceProfiles.forget();
            dirty = false;
        });

        ServerTickEvents.END_SERVER_TICK.register(MorphManager::tickSave);
        ServerTickEvents.END_SERVER_TICK.register(MorphManager::tickTransitions);
        ServerTickEvents.END_SERVER_TICK.register(MorphManager::tickBorrowedKit);

        // Push the player's own morph back to them once they're actually in the world.
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayerEntity player = handler.getPlayer();
            MorphState state = get(player.getUuid());
            // A block worn before it was ruled out would otherwise log them back in invisible.
            if (state.kind() == MorphState.Kind.BLOCK && !MorphTargets.isAllowed(state.blockState())) {
                MORPHS.remove(player.getUuid());
                markDirty();
                state = MorphState.NONE;
            }
            applyToHolder(player, state);
            BlockMorphHandler.onJoin(player);
            MorphTraits.onJoin(player);

            // Borrowed modifiers are temporary ones, so they are not written to the player's file and
            // are gone after a relog — which is the safe direction to fail in, and means they simply
            // have to be put back.
            //
            // The loadout is restored rather than re-read. Taking a fresh reading here was what
            // redressed a relogged disguise in the imitated player's newer trinkets; a face is a
            // photograph, and a photograph does not update because you looked away.
            restoreWorn(player, state);
            applyBorrowedKit(player, state);

            // Datapack-defined variants, which a dedicated server's client has no other way to see.
            MorphNetworking.sendVariantsTo(player);

            // The joiner learns every face in use, and everybody learns theirs. The join message has already
            // gone out under the right name by now — it reads the map, not the entity.
            MorphDisguise.onJoin(player);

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
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            MorphDisguise.onLeave(handler.getPlayer().getUuid());
            MorphBorrowedTrinkets.forget(handler.getPlayer().getUuid());
            MorphEquipmentSync.forget(handler.getPlayer().getUuid());
        });

        // A form survives death: the player comes back as whatever they died as. It used to be cleared here,
        // which unmasked a disguise at exactly the moment everybody was looking — the death message named the
        // face, and the body that stood up was the wearer's own.
        //
        // The new entity is a fresh one, so everything that lives on the entity rather than in this manager is
        // put back the way a relog puts it back: the form on the holder here, the rest once the respawn has
        // reached the client (AFTER_RESPAWN below). Anything that was part-way through ends with the death —
        // a lit fuse, a transformation — because the new entity starts with none.
        ServerPlayerEvents.COPY_FROM.register((oldPlayer, newPlayer, alive) -> {
            MorphState state = get(newPlayer.getUuid());
            applyToHolder(newPlayer, state);

            if (!alive) {
                restoreWorn(newPlayer, state);
            }
        });

        // After the respawn packet, like a world change: before it, a sync would land on the client entity that
        // is about to be replaced, and nobody tracks themselves to be sent it again.
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            if (alive) return;

            MorphState state = get(newPlayer.getUuid());
            BlockMorphHandler.onJoin(newPlayer);
            MorphTraits.onJoin(newPlayer);
            // Borrowed modifiers are temporary, and died with the old entity.
            applyBorrowedKit(newPlayer, state);

            if (state.isActive()) {
                MorphNetworking.broadcast(newPlayer, state);
                shareAppearance(newPlayer, state);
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
            // And a sleeping cat would stand up for them.
            MorphResting.sendTo(viewer, subject);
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

    /**
     * The look {@code entity}'s transformations are drawn in, and those they cause in others: the look config's
     * character map's, if it names them by hand; else the one their style forms things in (their domains', and their
     * character's own over it: {@link MorphSwayConfig#lookFor}, a sweep the mischief look, pixel by pixel the chaos one).
     */
    public static String lookOf(LivingEntity entity) {
        String set = MorphSwayConfig.overrideFor(parzival.cataclysm.character.CharacterSpellBookAssigner.characterOf(entity).orElse(null));
        return set != null ? set : MorphSwayConfig.lookFor(PowerStyles.of(MorphingPower.INSTANCE, entity).formation());
    }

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
        // Chat, death and join names read the map, so they change here on their own; the tab list has to
        // be told.
        MorphDisguise.refresh(player);
        markDirty();
        return true;
    }

    /**
     * Changes a worn block to another state of itself — a door opening, a lever flicking, a furnace
     * lighting — without putting a new form on.
     *
     * <p>{@link #apply} is a costume change: kit, scale, tab list. A door swinging is none of those,
     * and some of these come from redstone and machines rather than from anybody pressing a key, so
     * this does only what a new state needs: the room check, the holder (and so the box), the sync,
     * and the save.</p>
     *
     * @return false if the wearer is not a block, or the new state does not fit where they stand
     */
    public static boolean switchBlock(ServerPlayerEntity player, BlockState next) {
        MorphState current = get(player.getUuid());
        if (current.kind() != MorphState.Kind.BLOCK) return false;
        if (current.blockState() == next) return true;

        MorphState state = MorphState.ofBlock(next);
        if (!fits(player, state)) return false;

        MORPHS.put(player.getUuid(), state);
        applyToHolderQuietly(player, state);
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
        return beginTransition(player, target, 0);
    }

    /**
     * The same, over a chosen number of ticks.
     *
     * @param heldTicks how long the key was held, or zero for the length the two forms imply
     */
    /**
     * Rebuilds a player's box for the size they are now, and leaves them standing where they were.
     *
     * <p>{@code calculateDimensions} alone is not enough, because Pehkui hooks it: whenever a box gets
     * <em>wider</em>, Pehkui moves the entity to the nearest place the new box fits, measured from the
     * middle of the <em>old</em> box. A body that gets wider and shorter at once — an armour stand
     * turning back into a player, a player turning into a block — lands half the lost height higher,
     * a little more on each tick of the change. On the changing player's own client gravity pulls
     * them straight back down, and the server takes its position from that client, so neither ever
     * showed it. A client watching them has nothing pulling them down: they climbed for the length of
     * the change and stood in the air, hitbox and all, until the server next sent where they were. A
     * probe logging the height every tick on all three sides found it (2026-10-16): only the watcher
     * was ever off, and Pehkui's {@code calculateDimensions} handler was what moved them.</p>
     *
     * <p>Vanilla does nothing of the kind for a player, whose position is their own client's to decide,
     * so putting them back is no loss. Common: every side resizes its own copy.</p>
     */
    public static void resize(PlayerEntity player) {
        double x = player.getX();
        double y = player.getY();
        double z = player.getZ();
        player.calculateDimensions();
        if (player.getX() != x || player.getY() != y || player.getZ() != z) {
            player.setPosition(x, y, z);
        }
    }

    /**
     * Throws {@code player} out of their form and back into themselves, almost at once: a block form
     * broken, a TNT form gone off. See {@link MorphTransition#ofEject}.
     */
    public static boolean eject(ServerPlayerEntity player) {
        return beginTransition(player, MorphState.NONE, EJECTED);
    }

    /** Passed as the held time by {@link #eject}, for the transformation that is over in a moment. */
    private static final int EJECTED = -1;

    public static boolean beginTransition(ServerPlayerEntity player, MorphState target, int heldTicks) {
        return beginTransition(player, target, heldTicks, null);
    }

    /**
     * As {@link #beginTransition(ServerPlayerEntity, MorphState, int)}, drawn as the look called
     * {@code look} rather than the changer's own: somebody Kjenta changes is changed in her chaos.
     */
    public static boolean beginTransition(ServerPlayerEntity player, MorphState target, int heldTicks,
                                          @org.jetbrains.annotations.Nullable String look) {
        // A block arriving on a set-down wearer is turned before it starts arriving, not at the swap,
        // or the transformation draws it facing the wrong way and it snaps round halfway through.
        if (target.kind() == MorphState.Kind.BLOCK && BlockMorphHandler.isSnapped(player)) {
            target = MorphState.ofBlock(parzival.cataclysm.character.build.power.morphing.block.BlockFormToggles.settle(target.blockState(),
                    new parzival.cataclysm.character.build.power.morphing.block.BlockFormToggles.Place(player.getWorld(),
                            player.getBlockPos(), player.getYaw())));
        } else if (target.kind() == MorphState.Kind.BLOCK && player.isOnGround()) {
            // Likewise a button or torch chosen on a wall but arriving on the floor: it arrives as the
            // floor's, rather than drawn on a wall that is not there until the swap puts it down.
            target = MorphState.ofBlock(parzival.cataclysm.character.build.power.morphing.block.BlockFormToggles.grounded(target.blockState(),
                    new parzival.cataclysm.character.build.power.morphing.block.BlockFormToggles.Place(player.getWorld(),
                            player.getBlockPos(), player.getYaw())));
        }

        if (target.isActive() && !fits(player, target)) {
            return false;
        }

        MorphState current = get(player.getUuid());
        if (current.equals(target)) {
            return true;
        }

        // Drawn as the changer's own transformation (lookOf): their style, or the look config's
        // character map if it names them. Decided here, once, so every viewer draws the same one.
        String character = parzival.cataclysm.character.CharacterSpellBookAssigner.characterOf(player).orElse(null);
        if (look == null) {
            look = lookOf(player);
        }
        MorphTransition transition = heldTicks == EJECTED
                ? MorphTransition.ofEject(current, target)
                : (heldTicks > 0
                        ? MorphTransition.ofHeld(current, target, heldTicks)
                        : MorphTransition.of(current, target))
                        // A look can run faster than the derived length: chaos runs at twice it.
                        .paced(parzival.cataclysm.character.build.power.morphing.config.MorphSwayConfig.style(look).pace);
        transition.styled(look);
        // In the changer's own colours, when their character has them: the line in both, the light in the accent.
        parzival.cataclysm.character.build.power.sorcery.SorceryTheme theme = parzival.cataclysm.character.build.power.sorcery.SorceryThemes.of(character);
        if (theme != null) transition.coloured(theme.primary(), theme.secondary());
        ((MorphHolder) player).cataclysm$setTransition(transition);

        // The camera's distance is Pehkui's, and it was being moved when the form applied — partway
        // through, over four ticks of its own — while the box and the eye height eased from the very
        // start. Two cameras' worth of movement at two different times is the judder. Started here
        // instead, over exactly the window the body settles in, so the whole view moves once.
        MorphScaling.apply(player, target, transition.settlingTicksLeft());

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
            MorphTransition transition = ((MorphHolder) player).cataclysm$getTransition();

            // Which kit is on is a question about the transformation, not only about the form. The
            // handover happens part-way through a change and does not wait for the body to swap —
            // which, for a player becoming a player, does not happen until 83% of the way in.
            MorphState inForce = MorphTransition.kitInForce(transition, get(player.getUuid()));
            boolean borrowed = inForce.kind() == MorphState.Kind.PLAYER && inForce.profile() != null;

            UUID face = borrowed ? inForce.profile().getId() : null;
            MorphLoadout loadout = borrowed
                    ? ((MorphHolder) player).cataclysm$getLoadoutFor(face)
                    : MorphLoadout.NONE;

            MorphBorrowedTrinkets.advance(player, face, loadout);
        }
    }

    private static void tickTransitions(MinecraftServer server) {
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                MorphHolder holder = (MorphHolder) player;
            MorphTransition transition = holder.cataclysm$getTransition();
            if (!transition.isRunning()) continue;

            boolean wasPastMidpoint = transition.isPastMidpoint();
            transition.advance();

            // The box is blended across the change, and a box is only rebuilt when something asks
            // for it to be. Nothing does, once per tick, for a player who is standing still.
            resize(player);

            // The one tick where traits, pace and abilities change together — partway through rather
            // than at the end, so most of a transformation is spent as the thing being become.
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

        MorphBorrowedTrinkets.advance(player, state.profile().getId(),
                ((MorphHolder) player).cataclysm$getLoadoutFor(state.profile().getId()));
    }

    private static MorphLoadout snapshot(ServerPlayerEntity player, UUID target, boolean refresh) {
        if (!(player instanceof MorphHolder holder)) return null;

        MorphLoadout held = holder.cataclysm$getLoadoutFor(target);
        if (!refresh && !held.isEmpty()) return held;

        MinecraftServer server = player.getServer();
        if (server == null) return held.isEmpty() ? null : held;

        // Through the character seam rather than straight at the player file: a character its account is
        // not playing right now is in no player file at all, and reading one would answer with whichever
        // of that account's characters is being played instead. See CharacterFaces#loadoutFor.
        MorphLoadout fresh = parzival.cataclysm.character.CharacterFaces.loadoutFor(server, target);
        holder.cataclysm$putLoadout(target, fresh);

        // Recorded here rather than by the callers. Doing it at the call sites missed the one that
        // matters: a transformation photographs its destination in beginTransition, and that is the
        // reading actually worn, so a relog restored something else or nothing at all.
        WORN.put(player.getUuid(), new Worn(target, fresh));
        markDirty();

        return fresh;
    }

    /**
     * Puts a worn face's photograph back on a new player entity — after a relog, or a respawn.
     *
     * <p>Restored rather than re-read. Taking a fresh reading was what redressed a relogged disguise in the
     * imitated player's newer trinkets; a face is a photograph, and a photograph does not update because you
     * looked away — or died.</p>
     */
    private static void restoreWorn(ServerPlayerEntity player, MorphState state) {
        if (state.kind() != MorphState.Kind.PLAYER || state.profile() == null) return;

        UUID face = state.profile().getId();
        Worn kept = WORN.get(player.getUuid());

        if (kept != null && kept.face().equals(face) && !kept.loadout().isEmpty()) {
            ((MorphHolder) player).cataclysm$putLoadout(face, kept.loadout());
        } else {
            // Nothing kept for this face: a save written before photographs were persisted.
            // A new reading is better than none, even though it may differ from what was worn.
            snapshot(player, face, true);
        }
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

        // A block form's box is every block it is made of, turned the way it lies: a bed's two.
        Box target = state.kind() == MorphState.Kind.BLOCK
                ? BlockFormShape.boxFor(player, state.blockState())
                : dimensions.getBoxAt(player.getX(), player.getY(), player.getZ());
        return player.getWorld().isSpaceEmpty(player, target);
    }

    public static void clear(ServerPlayerEntity player) {
        boolean had = MORPHS.remove(player.getUuid()) != null;
        WORN.remove(player.getUuid());
        MorphResting.clear(player);
        MorphTraits.onMorphEnded(player);
        // Unmorphing does not go through apply(), so this has its own removal or a borrowed trinket's
        // modifiers outlive the face that granted them — two extra hearts that never go away.
        MorphBorrowedTrinkets.removeModifiers(player);
        applyToHolder(player, MorphState.NONE);
        MorphNetworking.broadcast(player, MorphState.NONE);
        MorphDisguise.refresh(player);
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
    /**
     * The one place a form lands on a player entity — and therefore the one place its size is set.
     *
     * <p>Every route in gets here: an applied form, a transformation's swap, a relog, a respawn, a resync.
     * Sizing anywhere else would mean finding all of them again and missing one. See {@link MorphScaling};
     * the scales are interpolated by Pehkui, so a swap tick still reads as a change rather than a jump.</p>
     */
    /** The holder and the box, without the scale: a block switching state stays the size it was. */
    private static void applyToHolderQuietly(PlayerEntity player, MorphState state) {
        if (player instanceof MorphHolder holder) {
            holder.cataclysm$setMorph(state);
            resize(player);
        }
    }

    private static void applyToHolder(PlayerEntity player, MorphState state) {
        if (player instanceof MorphHolder holder) {
            holder.cataclysm$setMorph(state);
            resize(player);
        }

        if (player instanceof ServerPlayerEntity serverPlayer) {
            MorphScaling.apply(serverPlayer, state, SCALE_TICKS);
        }
    }

    /**
     * How long the body takes to reach its new size.
     *
     * <p>Short: this is the tail of a change that has already happened, not the change itself. The swap
     * lands on one tick by design and the box follows it over the next few, which is enough that the
     * camera does not snap and little enough that nobody stands in a box they cannot see.</p>
     */
    private static final int SCALE_TICKS = 4;

    // -------------------------------------------------------------------------
    // Persistence
    // -------------------------------------------------------------------------

    /** Where a worn face's photograph sits inside that player's saved morph state. */
    private static final String LOADOUT_KEY = "Loadout";

    /** Which face that photograph is of, so it is never applied to a different one. */
    private static final String LOADOUT_FACE_KEY = "LoadoutFace";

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
        WORN.clear();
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
                    NbtCompound entry = root.getCompound(key);
                    MorphState state = MorphState.fromNbt(entry);
                    if (state.isActive()) {
                        UUID uuid = UUID.fromString(key);
                        MORPHS.put(uuid, state);

                        // Written inside the state's own compound rather than beside it, so a save
                        // from before this existed still reads as a morph with no photograph.
                        if (entry.contains(LOADOUT_KEY, NbtCompound.COMPOUND_TYPE)
                                && entry.containsUuid(LOADOUT_FACE_KEY)) {
                            WORN.put(uuid, new Worn(entry.getUuid(LOADOUT_FACE_KEY),
                                    MorphLoadout.fromNbt(entry.getCompound(LOADOUT_KEY))));
                        }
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
        MORPHS.forEach((uuid, state) -> {
            NbtCompound entry = state.toNbt();

            Worn worn = WORN.get(uuid);
            if (worn != null && !worn.loadout().isEmpty()) {
                entry.put(LOADOUT_KEY, worn.loadout().toNbt());
                entry.putUuid(LOADOUT_FACE_KEY, worn.face());
            }

            root.put(uuid.toString(), entry);
        });

        Path path = getDataPath(server);
        try {
            Files.createDirectories(path.getParent());
            NbtIo.write(root, path.toFile());
        } catch (IOException e) {
            Cataclysm.LOGGER.error("[Morph] Failed to save morph state to {}", path, e);
        }
    }
}
