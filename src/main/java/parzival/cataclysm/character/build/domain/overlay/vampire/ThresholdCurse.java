package parzival.cataclysm.character.build.domain.overlay.vampire;

import com.mojang.authlib.GameProfile;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.network.packet.s2c.play.BlockUpdateS2CPacket;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.chunk.WorldChunk;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.CharacterSpellBookAssigner;
import parzival.cataclysm.character.build.domain.overlay.vampire.threshold.Dwelling;
import parzival.cataclysm.character.build.domain.overlay.vampire.threshold.DwellingScanner;
import parzival.cataclysm.character.build.domain.overlay.vampire.threshold.ThresholdBarriers;
import parzival.cataclysm.character.build.domain.overlay.vampire.threshold.ThresholdCommand;
import parzival.cataclysm.character.build.domain.overlay.vampire.threshold.ThresholdInvitations;
import parzival.cataclysm.character.build.domain.overlay.vampire.threshold.ThresholdPhrases;
import parzival.cataclysm.character.build.domain.overlay.vampire.threshold.ThresholdState;
import parzival.cataclysm.compat.speech.SpeechPack;
import parzival.cataclysm.config.CataclysmPowersConfig;
import parzival.cataclysm.hurling.entity.HurledWeaponEntity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Scott cannot cross a threshold uninvited.
 *
 * <h2>What bars him</h2>
 * <p>A <b>threshold</b> is a door or a trapdoor with an owner — whoever placed it, or claimed it with
 * {@code /threshold claim} (see {@link ThresholdState} for why doors older than this need claiming). Behind
 * each one {@link DwellingScanner} looks for an enclosed <b>home</b>. Scott may not open the threshold, may
 * not stand in it when it is open, and may not be anywhere inside the home — however he got there: walking,
 * flying in over an open roof, an ender pearl, logging in. He is put back where he last stood outside, or at
 * the nearest place that is outside. He may not break the home's blocks, nor build inside it.</p>
 *
 * <p>His client is sent the homes that bar him and treats them as solid ({@link ThresholdBarriers}), so none
 * of this is a flicker: the door does not swing, the block does not crack, and over an open courtyard he
 * stands on air instead of falling in and being put back. Being put back remains for everything the walls
 * cannot stop — an ender pearl, a login, an invitation revoked while he is inside.</p>
 *
 * <p>Nothing he shoots or throws gets in either. Arrows and tridents are turned back at the boundary, a hurled
 * weapon is recalled, and anything else — snowballs, potions, pearls, fireballs, spell projectiles — fizzles
 * out.</p>
 *
 * <h2>What lets him in</h2>
 * <ul>
 *   <li><b>An invitation to a door.</b> An owner saying "come in" opens <em>that</em> threshold, and so the
 *       home behind it, until they revoke it ({@link ThresholdInvitations}) — not everything else they own.
 *       Any invited threshold opens the whole home it belongs to, so a house with two doors is opened by
 *       either of them.</li>
 *   <li><b>His own home.</b> A home whose only owned thresholds are his own. One door of his on somebody
 *       else's house is not enough — that would be a way in rather than a home.</li>
 *   <li><b>No owner.</b> Unowned thresholds — villages, ruins, every door built before this — bar nobody.</li>
 * </ul>
 *
 * <h2>Asking</h2>
 * <p>When he is turned away Scott is offered <b>[Ask to come in]</b>; typing "can I come in?" (or the Dutch)
 * near the door does the same. The owner hears a knock and gets a private message with <b>[Invite in]</b> /
 * <b>[Turn away]</b>; typing "come in" or "stay out" answers it too ({@link ThresholdPhrases}).</p>
 *
 * <p><b>Out loud</b>, over Simple Voice Chat ({@code ThresholdVoiceChatPlugin}): with the speech pack on the
 * server ({@link SpeechPack}), Scott saying "Can I come in?" at the door knocks, and the owner saying "Yes, of
 * course, come in" lets him in — or "go away", or, straight after he asked and within earshot of him, a bare
 * "yes" or "no" — and, with nobody knocking, a clear "go away" sends out a guest already invited, who has to
 * be near enough to have heard it. English and Dutch both, though it answers in English either way. Only
 * Scott at a door that bars him and the owners he is waiting on are listened to, and only for those phrases.
 * Without the pack, Voice Chat says only that someone is speaking, so Scott talking at the door is the knock
 * and the answer is a click or chat.</p>
 *
 * <p><b>Typed, the same words work</b>, and "get out" / "ga eruit" in chat is {@code /threshold revoke}
 * without the command: it sends out the guests standing near enough to be meant by it, or, if none are, every
 * guest that player has invited.</p>
 *
 * <p><b>Asking and answering are a conversation</b>, so both of them have to be there for it. An owner too
 * far off to hear the knock <b>is not home</b>: Scott is told so and they are told nothing, since a knock
 * that far away could only be answered with the command anyway. An answer, said or typed, counts only for a
 * guest within earshot ({@link #withinEarshot}), and it opens <b>the door that guest is standing
 * nearest</b>, which is the one they knocked on unless they have moved. Two people at two different doors of
 * the same owner cannot answer each other by accident. The <b>command</b> keeps no such rule: it is aimed by
 * hand, at the door of the knock or the one being looked at.</p>
 *
 * <p><b>Spoken business stays out of chat.</b> What is asked and answered aloud is said back over the hotbar
 * and nowhere else, kept there a few seconds by {@link #overBar}; only what someone typed, or asked for with
 * a command, is answered in chat, where the <b>[Invite in]</b> buttons have to live anyway.</p>
 *
 * <h2>Cost</h2>
 * <p>Only Scott is checked, and only against owned thresholds within {@value #NEAR_RADIUS} blocks, found
 * through a per-chunk index. Homes are scanned at most once per tick across the whole server and kept for a
 * minute — a stale home is used rather than none while a rescan waits its turn.</p>
 */
public final class ThresholdCurse {

    private static final int NEAR_RADIUS = 48;
    private static final long HOME_LIFETIME_TICKS = 20L * 60L;
    private static final int SCANS_PER_TICK = 1;
    private static final int FORGET_RADIUS = 64;
    /** A home with nothing enclosed yet is forgotten when a block changes this near its threshold. */
    private static final int UNENCLOSED_FORGET_RADIUS = 24;

    private static final long ACTION_BAR_INTERVAL_TICKS = 20L;
    private static final long PROMPT_INTERVAL_TICKS = 20L * 30L;
    private static final long ASK_COOLDOWN_TICKS = 20L * 20L;
    private static final long REQUEST_LIFETIME_TICKS = 20L * 120L;
    /** Speaking this soon after being turned away counts as asking the door that turned him away. */
    private static final long VOICE_WINDOW_TICKS = 20L * 20L;
    private static final long LAST_BLOCKED_ASK_WINDOW_TICKS = 20L * 60L;
    private static final double ASK_REACH = 8.0D;
    /** Speaking this close to a door he has not tried yet also counts. */
    private static final double VOICE_REACH = 3.5D;
    private static final long VOICE_THROTTLE_MILLIS = 750L;
    /** A bare "yes" or "no" said aloud answers only a request this fresh... */
    private static final long BARE_ANSWER_WINDOW_TICKS = 20L * 30L;
    /** ...from a host within this many blocks of Scott, until Voice Chat says how far voices carry. */
    private static final double DEFAULT_VOICE_DISTANCE = 48.0D;

    private static Predicate<ServerPlayerEntity> cursedCheck = player -> false;
    private static boolean registered;
    @Nullable
    private static volatile MinecraftServer server;
    private static int scansLeftThisTick;

    private static final Map<RegistryKey<World>, Long2ObjectOpenHashMap<Dwelling>> HOMES = new HashMap<>();
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    /** Host → guest → what they are waiting on. */
    private static final Map<UUID, Map<UUID, Request>> REQUESTS = new HashMap<>();

    /** A knock waiting to be answered: the tick it lapses, and the threshold it was made at. */
    private record Request(long lapsesAt, long door) {
    }

    /** Projectiles already turned back once; a second try fizzles. Cleared with the other housekeeping. */
    private static final Set<UUID> TURNED_BACK = new HashSet<>();

    /** Lines over the hotbar, re-sent until they lapse: one showing is gone in about three seconds. */
    private static final Map<UUID, Announcement> ANNOUNCED = new HashMap<>();

    private record Announcement(Text line, long untilTick) {
    }

    // Read from Voice Chat's own thread, hence concurrent.
    private static final Set<UUID> CURSED_ONLINE = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, Long> VOICE_SEEN = new ConcurrentHashMap<>();
    /** Whose words the recognizer hears: Scott at a door that bars him... */
    private static final Set<UUID> LISTENING_ASKERS = ConcurrentHashMap.newKeySet();
    /** ...and every owner he is waiting on. */
    private static final Set<UUID> LISTENING_HOSTS = ConcurrentHashMap.newKeySet();
    /** The speech pack is installed, working and switched on. Refreshed every second on the server thread. */
    private static volatile boolean understandsSpeech;
    private static volatile double voiceDistance = DEFAULT_VOICE_DISTANCE;

    private enum Via { COMMAND, CHAT, VOICE }

    /** What the curse remembers about one cursed player between ticks. */
    private static final class Session {
        @Nullable RegistryKey<World> world;
        @Nullable Vec3d lastSafe;
        List<Dwelling> barred = List.of();
        @Nullable Dwelling lastBlocked;
        long lastBlockedTick = Long.MIN_VALUE / 2;
        long nextActionBarTick;
        final Long2LongOpenHashMap promptedAt = new Long2LongOpenHashMap();
        final Map<UUID, Long> askedAt = new HashMap<>();
        /** What his client was last told, so it is told again only on a change. */
        List<Object> sentKey = List.of();
        @Nullable RegistryKey<World> sentWorld;
    }

    private ThresholdCurse() {
    }

    // -------------------------------------------------------------------------
    // Lifecycle
    // -------------------------------------------------------------------------

    public static void register(Predicate<ServerPlayerEntity> cursed) {
        cursedCheck = cursed;
        if (registered) return;
        registered = true;

        if (SpeechPack.present()) {
            Map<String, String> grammars = new HashMap<>();
            for (String language : ThresholdPhrases.languages()) {
                String grammar = ThresholdPhrases.grammarJson(language);
                if (grammar != null) grammars.put(language, grammar);
            }
            SpeechPack.configure(grammars, (speaker, heard) -> {
                MinecraftServer current = server;
                if (current != null) current.execute(() -> onHeard(current, speaker, heard));
            });
        }

        ServerLifecycleEvents.SERVER_STARTED.register(started -> {
            server = started;
            refreshListening(started.getTicks());
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(stopped -> {
            server = null;
            HOMES.clear();
            SESSIONS.clear();
            REQUESTS.clear();
            TURNED_BACK.clear();
            CURSED_ONLINE.clear();
            VOICE_SEEN.clear();
            ANNOUNCED.clear();
            LISTENING_ASKERS.clear();
            LISTENING_HOSTS.clear();
            understandsSpeech = false;
            SpeechPack.shutdown();
        });
        ServerTickEvents.START_SERVER_TICK.register(ticking -> {
            scansLeftThisTick = SCANS_PER_TICK;
            if (ticking.getTicks() % 1200 == 0) prune(ticking.getTicks());
            if (ticking.getTicks() % 20 == 0) refreshListening(ticking.getTicks());
            if (ticking.getTicks() % 10 == 0) showAnnouncements(ticking, ticking.getTicks());
            releaseUncursed(ticking);
        });
        ServerTickEvents.END_WORLD_TICK.register(ThresholdCurse::turnBackProjectiles);
        ThresholdBarriers.setServerHomes(ThresholdCurse::barriersFor);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, ignored) -> {
            UUID uuid = handler.player.getUuid();
            SESSIONS.remove(uuid);
            CURSED_ONLINE.remove(uuid);
            VOICE_SEEN.remove(uuid);
            ANNOUNCED.remove(uuid);
            LISTENING_ASKERS.remove(uuid);
            LISTENING_HOSTS.remove(uuid);
        });

        UseBlockCallback.EVENT.register(ThresholdCurse::onUseBlock);
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) ->
                !(player instanceof ServerPlayerEntity breaker) || mayBreak(breaker, pos, state));
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
            if (!(world instanceof ServerWorld serverWorld)) return;
            if (DwellingScanner.isThreshold(state)) {
                onThresholdRemoved(serverWorld, DwellingScanner.normalize(pos, state));
            }
            forgetAround(serverWorld, pos);
        });
        ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) ->
                onChat(sender, message.getContent().getString()));

        ThresholdCommand.register();
    }

    public static boolean isCursed(ServerPlayerEntity player) {
        return !player.isSpectator()
                && cursedCheck.test(player)
                && CataclysmPowersConfig.isEnabled(CataclysmPowersConfig.Keys.SCOTT_THRESHOLD_CURSE);
    }

    // -------------------------------------------------------------------------
    // Per tick, for a cursed player
    // -------------------------------------------------------------------------

    public static void tick(ServerPlayerEntity player) {
        UUID uuid = player.getUuid();
        if (!isCursed(player)) {
            CURSED_ONLINE.remove(uuid);
            LISTENING_ASKERS.remove(uuid);
            Session session = SESSIONS.get(uuid);
            if (session != null) release(player, session);
            return;
        }
        CURSED_ONLINE.add(uuid);
        if (!player.isAlive()) return;

        ServerWorld world = player.getServerWorld();
        long now = player.server.getTicks();
        Session session = SESSIONS.computeIfAbsent(uuid, ignored -> new Session());
        if (session.world != world.getRegistryKey()) {
            session.world = world.getRegistryKey();
            session.lastSafe = null;
        }

        List<Dwelling> barred = barredNear(player, world, now);
        session.barred = barred;
        syncBarriers(player, session, world.getRegistryKey(), barred);
        listenForAsking(uuid, askTarget(player, ASK_REACH) != null);

        Vec3d pos = player.getPos();
        Dwelling inside = barringHome(world, barred, pos);
        if (inside == null) {
            session.lastSafe = pos;
            return;
        }
        repel(player, world, session, inside, barred, now);
    }

    private static List<Dwelling> barredNear(ServerPlayerEntity player, ServerWorld world, long now) {
        ThresholdState state = ThresholdState.get(world);
        if (state.size() == 0) return List.of();

        LongOpenHashSet near = new LongOpenHashSet();
        state.collectNear(player.getBlockPos(), NEAR_RADIUS, near);
        if (near.isEmpty()) return List.of();

        ThresholdInvitations invitations = ThresholdInvitations.get(player.server);
        UUID self = player.getUuid();
        List<Dwelling> barred = new ArrayList<>();
        // The doors of one house usually share one scanned home; list it once.
        Set<Dwelling> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (LongIterator it = near.iterator(); it.hasNext(); ) {
            long pos = it.nextLong();
            UUID owner = state.getOwner(pos);
            // A door of his own is no reason to skip the home: it may be somebody else's house.
            if (owner == null || invitations.isInvited(owner, self, pos)) continue;
            if (!stillThreshold(world, state, pos)) continue;

            Dwelling home = homeAt(world, state, pos, now);
            if (seen.add(home) && !welcomes(home, state, invitations, self)) barred.add(home);
        }
        return barred;
    }

    /**
     * A home lets him in if one of its owners invited him — or if the only doors owned in it are his own.
     *
     * <p><b>His own door does not open somebody else's house.</b> It used to: any threshold of his made the
     * home his, which meant a vampire could hang one door on a stranger's wall and walk through the rest of
     * it, and it happened by accident too — the pair who built the test house each owned one of its doors,
     * and the house stopped barring him altogether. An invitation still opens a home whoever else owns a
     * door of it, because an owner saying yes is the whole point.</p>
     */
    private static boolean welcomes(Dwelling home, ThresholdState state, ThresholdInvitations invitations,
                                    UUID self) {
        boolean his = false;
        boolean somebodyElse = false;
        for (LongIterator it = home.thresholds().iterator(); it.hasNext(); ) {
            long pos = it.nextLong();
            UUID owner = state.getOwner(pos);
            if (owner == null) continue;
            if (owner.equals(self)) {
                his = true;
            } else if (invitations.isInvited(owner, self, pos)) {
                // One invited threshold opens the home it belongs to, doors and walls and roof alike.
                return true;
            } else {
                somebodyElse = true;
            }
        }
        return his && !somebodyElse;
    }

    /** Drops an owner record whose block is no longer a threshold. Unloaded chunks are left alone. */
    private static boolean stillThreshold(ServerWorld world, ThresholdState state, long pos) {
        BlockPos blockPos = BlockPos.fromLong(pos);
        WorldChunk chunk = world.getChunkManager().getWorldChunk(blockPos.getX() >> 4, blockPos.getZ() >> 4);
        if (chunk == null) return false;
        if (DwellingScanner.isThreshold(chunk.getBlockState(blockPos))) return true;

        state.remove(pos);
        forgetNear(world, blockPos);
        return false;
    }

    private static Dwelling homeAt(ServerWorld world, ThresholdState state, long pos, long now) {
        Long2ObjectOpenHashMap<Dwelling> homes = homesIn(world);
        Dwelling cached = homes.get(pos);
        if (cached != null && now - cached.scannedAtTick < HOME_LIFETIME_TICKS) return cached;

        if (scansLeftThisTick > 0) {
            scansLeftThisTick--;
            return scanAndShare(world, state, BlockPos.fromLong(pos), now);
        }
        // A stale home is better than none while a rescan waits its turn.
        return cached != null ? cached : DwellingScanner.placeholder(world, BlockPos.fromLong(pos), now);
    }

    /**
     * Scans the home behind a threshold and files it under every threshold of it with the same owner — they
     * would all find the same home, so the other doors of the house need no scan of their own.
     */
    private static Dwelling scanAndShare(ServerWorld world, ThresholdState state, BlockPos threshold, long now) {
        UUID owner = state.getOwner(threshold);
        Dwelling fresh = DwellingScanner.scan(world, threshold, now, door -> {
            UUID doorOwner = state.getOwner(door);
            return doorOwner == null || doorOwner.equals(owner);
        });

        Long2ObjectOpenHashMap<Dwelling> homes = homesIn(world);
        homes.put(threshold.asLong(), fresh);
        if (owner != null && fresh.isEnclosed()) {
            for (LongIterator it = fresh.thresholds().iterator(); it.hasNext(); ) {
                long door = it.nextLong();
                if (owner.equals(state.getOwner(door))) homes.put(door, fresh);
            }
        }
        return fresh;
    }

    private static Long2ObjectOpenHashMap<Dwelling> homesIn(ServerWorld world) {
        return HOMES.computeIfAbsent(world.getRegistryKey(), ignored -> new Long2ObjectOpenHashMap<>());
    }

    /**
     * The home these feet are inside of: in its footprint, or standing in one of its thresholds while that
     * threshold is open. Walking over a shut hatch, or past a shut door, is not entering.
     */
    @Nullable
    private static Dwelling barringHome(ServerWorld world, List<Dwelling> homes, Vec3d pos) {
        for (Dwelling home : homes) {
            if (home.inFootprint(pos)) return home;
            if (!home.cellsBar()) continue;

            long threshold = home.thresholdAt(pos);
            if (threshold != Dwelling.NO_THRESHOLD
                    && DwellingScanner.isOpen(world.getBlockState(BlockPos.fromLong(threshold)))) {
                return home;
            }
        }
        return null;
    }

    private static void repel(ServerPlayerEntity player, ServerWorld world, Session session, Dwelling inside,
                              List<Dwelling> barred, long now) {
        Vec3d target = null;
        if (session.lastSafe != null && !DwellingScanner.insideAny(barred, session.lastSafe)) {
            target = session.lastSafe;
        }
        if (target == null && inside.exit != null) {
            Vec3d exit = Vec3d.ofBottomCenter(inside.exit);
            if (!DwellingScanner.insideAny(barred, exit)) target = exit;
        }
        if (target == null) {
            target = DwellingScanner.findOutside(world, barred, player.getBlockPos());
        }
        if (target == null) {
            Cataclysm.LOGGER.warn("[Threshold] {} is inside a home at {} with nowhere outside to put them",
                    player.getGameProfile().getName(), player.getBlockPos());
            return;
        }

        if (player.hasVehicle()) player.stopRiding();
        player.networkHandler.requestTeleport(target.x, target.y, target.z, player.getYaw(), player.getPitch());
        player.setVelocity(Vec3d.ZERO);
        player.velocityModified = true;
        player.fallDistance = 0.0F;
        session.lastSafe = target;

        noteTurnedAway(player, session, inside, now);
    }

    // -------------------------------------------------------------------------
    // Doors, breaking, building
    // -------------------------------------------------------------------------

    private static ActionResult onUseBlock(PlayerEntity player, World world, Hand hand, BlockHitResult hit) {
        if (world.isClient() || !(player instanceof ServerPlayerEntity cursed) || !isCursed(cursed)) {
            return ActionResult.PASS;
        }

        BlockPos clicked = hit.getBlockPos();
        BlockState state = world.getBlockState(clicked);
        if (!DwellingScanner.isThreshold(state)) return ActionResult.PASS;

        // Sneaking with something in hand places or uses that item against the door, and never opens it.
        if (cursed.shouldCancelInteraction()
                && !(cursed.getMainHandStack().isEmpty() && cursed.getOffHandStack().isEmpty())) {
            return ActionResult.PASS;
        }

        BlockPos threshold = DwellingScanner.normalize(clicked, state);
        Dwelling home = homeBarredBy(cursed, (ServerWorld) world, threshold);
        if (home == null) return ActionResult.PASS;

        // The client has already swung the door open in its own copy of the world; vanilla re-sends only the
        // clicked block, which leaves the other half of a door hanging open. Send both.
        cursed.networkHandler.sendPacket(new BlockUpdateS2CPacket(world, threshold));
        cursed.networkHandler.sendPacket(new BlockUpdateS2CPacket(world, threshold.up()));
        world.playSound(null, threshold, SoundEvents.BLOCK_WOODEN_DOOR_CLOSE, SoundCategory.BLOCKS, 0.9F, 0.7F);

        noteTurnedAway(cursed, session(cursed), home, cursed.server.getTicks());
        return ActionResult.FAIL;
    }

    /** The home a threshold keeps him out of, or null if he may use it. */
    @Nullable
    private static Dwelling homeBarredBy(ServerPlayerEntity player, ServerWorld world, BlockPos threshold) {
        long key = threshold.asLong();
        for (Dwelling home : session(player).barred) {
            if (home.thresholds().contains(key)) return home;
        }

        // Not looked at near him yet. An owned threshold bars him unless its home turns out to welcome him.
        ThresholdState state = ThresholdState.get(world);
        UUID owner = state.getOwner(key);
        ThresholdInvitations invitations = ThresholdInvitations.get(player.server);
        if (owner == null || invitations.isInvited(owner, player.getUuid(), key)) return null;

        Dwelling home = homeAt(world, state, key, player.server.getTicks());
        return welcomes(home, state, invitations, player.getUuid()) ? null : home;
    }

    private static boolean mayBreak(ServerPlayerEntity player, BlockPos pos, BlockState state) {
        if (!isCursed(player)) return true;

        boolean protectedBlock = coveredByBarredHome(player, pos)
                || (DwellingScanner.isThreshold(state)
                    && homeBarredBy(player, player.getServerWorld(), DwellingScanner.normalize(pos, state)) != null);
        if (protectedBlock) {
            player.sendMessage(Text.literal("This home is not yours to break into.").formatted(Formatting.DARK_RED), true);
        }
        return !protectedBlock;
    }

    /** Called from {@code BlockItemThresholdMixin} before a block is placed. */
    public static boolean mayPlace(ServerPlayerEntity player, BlockPos pos) {
        if (!isCursed(player) || !coveredByBarredHome(player, pos)) return true;
        player.sendMessage(Text.literal("You cannot build inside a home you were not invited into.")
                .formatted(Formatting.DARK_RED), true);
        return false;
    }

    private static boolean coveredByBarredHome(ServerPlayerEntity player, BlockPos pos) {
        for (Dwelling home : session(player).barred) {
            if (home.coversBlock(pos)) return true;
        }
        return false;
    }

    // -------------------------------------------------------------------------
    // Ownership changes
    // -------------------------------------------------------------------------

    /** Called from {@code BlockItemThresholdMixin} after a block was placed. */
    public static void onBlockPlaced(ServerWorld world, BlockPos pos, ServerPlayerEntity placer) {
        BlockState state = world.getBlockState(pos);
        if (!DwellingScanner.isThreshold(state)) {
            forgetAround(world, pos);
            return;
        }

        BlockPos threshold = DwellingScanner.normalize(pos, state);
        ThresholdState.get(world).setOwner(threshold, placer.getUuid());
        forgetNear(world, threshold);
    }

    /**
     * A block was built or broken: every home it could have changed is looked at again on its next use, rather
     * than a minute later. That is a home whose bounds it is in, and a home with nothing enclosed yet near its
     * threshold — the block may be the one that closes the last gap.
     */
    public static void forgetAround(ServerWorld world, BlockPos pos) {
        Long2ObjectOpenHashMap<Dwelling> homes = HOMES.get(world.getRegistryKey());
        if (homes == null || homes.isEmpty()) return;

        Vec3d center = Vec3d.ofCenter(pos);
        long radiusSquared = (long) UNENCLOSED_FORGET_RADIUS * UNENCLOSED_FORGET_RADIUS;
        homes.long2ObjectEntrySet().removeIf(entry -> {
            Dwelling home = entry.getValue();
            if (home.isEnclosed()) return home.bounds().expand(2.0D).contains(center);
            long dx = BlockPos.unpackLongX(home.origin) - pos.getX();
            long dz = BlockPos.unpackLongZ(home.origin) - pos.getZ();
            return dx * dx + dz * dz <= radiusSquared;
        });
    }

    public static void onThresholdRemoved(ServerWorld world, BlockPos threshold) {
        if (ThresholdState.get(world).remove(threshold.asLong())) {
            // The invitations were to this door; with the door gone there is nothing left to be let through.
            ThresholdInvitations.get(world.getServer()).forgetDoor(threshold.asLong());
            forgetNear(world, threshold);
        }
    }

    /** Throws away every home scanned near a changed threshold, so the next look sees the change. */
    public static void forgetNear(ServerWorld world, BlockPos pos) {
        Long2ObjectOpenHashMap<Dwelling> homes = HOMES.get(world.getRegistryKey());
        if (homes == null) return;

        long radiusSquared = (long) FORGET_RADIUS * FORGET_RADIUS;
        homes.long2ObjectEntrySet().removeIf(entry -> {
            long origin = entry.getLongKey();
            long dx = BlockPos.unpackLongX(origin) - pos.getX();
            long dz = BlockPos.unpackLongZ(origin) - pos.getZ();
            return dx * dx + dz * dz <= radiusSquared;
        });
    }

    /** A fresh scan, for {@code /threshold info}. Replaces the cached home. */
    public static Dwelling rescan(ServerWorld world, BlockPos threshold) {
        return scanAndShare(world, ThresholdState.get(world), threshold, world.getServer().getTicks());
    }

    // -------------------------------------------------------------------------
    // The homes as solid things, and on his client
    // -------------------------------------------------------------------------

    /** The homes that are solid to this player — what {@link ThresholdBarriers} asks on the server side. */
    private static List<Dwelling> barriersFor(ServerPlayerEntity player) {
        if (!isCursed(player)) return List.of();
        Session session = SESSIONS.get(player.getUuid());
        if (session == null || session.world != player.getWorld().getRegistryKey()) return List.of();
        return session.barred;
    }

    /** Tells his client the homes that bar him, when they have changed since it was last told. */
    private static void syncBarriers(ServerPlayerEntity player, Session session, RegistryKey<World> world,
                                     List<Dwelling> barred) {
        List<Object> key = new ArrayList<>(barred.size());
        for (Dwelling home : barred) {
            // A placeholder is made afresh every tick; what identifies it is its threshold.
            key.add(home.placeholder ? (Object) home.origin : home);
        }
        if (key.equals(session.sentKey) && world == session.sentWorld) return;

        session.sentKey = key;
        session.sentWorld = world;
        ThresholdBarriers.send(player, world, barred);
    }

    /** No longer cursed — a character switch, the power switched off: nothing bars him, and his client knows. */
    private static void release(ServerPlayerEntity player, Session session) {
        session.barred = List.of();
        if (!session.sentKey.isEmpty()) {
            syncBarriers(player, session, player.getWorld().getRegistryKey(), List.of());
        }
    }

    /**
     * {@link #tick} only runs while Scott's book does, so a player who stops being Scott is caught here — his
     * client would otherwise keep walls that no longer exist.
     */
    private static void releaseUncursed(MinecraftServer current) {
        for (Map.Entry<UUID, Session> entry : SESSIONS.entrySet()) {
            Session session = entry.getValue();
            if (session.sentKey.isEmpty() && session.barred.isEmpty()) continue;
            ServerPlayerEntity player = current.getPlayerManager().getPlayer(entry.getKey());
            if (player != null && !isCursed(player)) {
                CURSED_ONLINE.remove(entry.getKey());
                release(player, session);
            }
        }
    }

    /**
     * Nothing Scott shoots or throws gets into a home that bars him. Checked after every entity in the world
     * has moved, so a projectile that crossed in this tick is caught before anything notices it inside;
     * {@code prevX/Y/Z} is where it started the tick, outside.
     */
    private static void turnBackProjectiles(ServerWorld world) {
        if (SESSIONS.isEmpty()) return;

        for (Map.Entry<UUID, Session> entry : SESSIONS.entrySet()) {
            Session session = entry.getValue();
            if (session.barred.isEmpty() || session.world != world.getRegistryKey()) continue;
            UUID shooter = entry.getKey();

            for (Dwelling home : session.barred) {
                List<Dwelling> one = List.of(home);
                for (ProjectileEntity projectile : world.getEntitiesByClass(ProjectileEntity.class,
                        home.bounds().expand(1.0D),
                        candidate -> candidate.getOwner() != null && shooter.equals(candidate.getOwner().getUuid()))) {
                    if (barringHome(world, one, projectile.getPos()) != null) {
                        turnBack(world, projectile, one);
                    }
                }
            }
        }
    }

    private static void turnBack(ServerWorld world, ProjectileEntity projectile, List<Dwelling> home) {
        world.spawnParticles(ParticleTypes.SMOKE, projectile.getX(), projectile.getY(), projectile.getZ(),
                6, 0.1D, 0.1D, 0.1D, 0.01D);

        Vec3d from = new Vec3d(projectile.prevX, projectile.prevY, projectile.prevZ);
        boolean startedOutside = barringHome(world, home, from) == null;

        if (projectile instanceof HurledWeaponEntity weapon && startedOutside) {
            // Already flying home to him, and he is outside, so a recall passes; anything else is recalled.
            if (weapon.isRecalling()) return;
            weapon.setPosition(from);
            weapon.startRecall();
            return;
        }
        // An arrow or trident glances off once and drops outside, where it can be picked up. Once: one that
        // comes straight back — dropped into a courtyard from above, it falls in again — fizzles instead of
        // bouncing on the boundary for ever.
        if (projectile instanceof PersistentProjectileEntity arrow && startedOutside && TURNED_BACK.add(arrow.getUuid())) {
            arrow.setPosition(from);
            arrow.setVelocity(arrow.getVelocity().multiply(-0.2D));
            arrow.velocityModified = true;
            return;
        }

        world.playSound(null, projectile.getX(), projectile.getY(), projectile.getZ(),
                SoundEvents.BLOCK_FIRE_EXTINGUISH, SoundCategory.PLAYERS, 0.3F, 1.8F);
        projectile.discard();
    }

    // -------------------------------------------------------------------------
    // Being turned away, and asking
    // -------------------------------------------------------------------------

    private static Session session(ServerPlayerEntity player) {
        return SESSIONS.computeIfAbsent(player.getUuid(), ignored -> new Session());
    }

    private static void noteTurnedAway(ServerPlayerEntity player, Session session, Dwelling home, long now) {
        session.lastBlocked = home;
        session.lastBlockedTick = now;

        if (now >= session.nextActionBarTick) {
            session.nextActionBarTick = now + ACTION_BAR_INTERVAL_TICKS;
            player.sendMessage(Text.literal(understandsSpeech
                            ? "An unseen threshold holds you back. Say \"can I come in?\""
                            : "An unseen threshold holds you back.").formatted(Formatting.DARK_RED), true);
            player.playSound(SoundEvents.BLOCK_RESPAWN_ANCHOR_DEPLETE.value(), SoundCategory.PLAYERS, 0.35F, 1.6F);
        }

        // The written offer is for when he cannot simply ask out loud; the line above already says how.
        if (understandsSpeech) return;

        long promptedAt = session.promptedAt.getOrDefault(home.origin, Long.MIN_VALUE / 2);
        if (now - promptedAt < PROMPT_INTERVAL_TICKS) return;
        session.promptedAt.put(home.origin, now);

        UUID owner = ThresholdState.get(player.getServerWorld()).getOwner(home.origin);
        if (owner == null) return;
        player.sendMessage(prefix()
                .append(Text.literal("This is " + nameOf(player.server, owner) + "'s home, and you have not been invited in. ")
                        .formatted(Formatting.GRAY))
                .append(button("[Ask to come in]", Formatting.RED, "/threshold ask",
                        "Knock, and ask " + nameOf(player.server, owner) + " to let you in")));
    }

    /** {@code /threshold ask}. */
    public static void askFromCommand(ServerPlayerEntity player) {
        if (!isCursed(player)) {
            player.sendMessage(Text.literal("No threshold bars you. Just go in.").formatted(Formatting.GRAY));
            return;
        }
        Dwelling home = askTarget(player, ASK_REACH);
        if (home == null) {
            player.sendMessage(Text.literal("There is no door here that bars you. Stand at the threshold to ask.")
                    .formatted(Formatting.GRAY));
            return;
        }
        ask(player, home, Via.COMMAND, null);
    }

    /** The door he was last turned away from, if recent and near; otherwise the nearest barred one. */
    @Nullable
    private static Dwelling askTarget(ServerPlayerEntity player, double reach) {
        Session session = session(player);
        long now = player.server.getTicks();
        Vec3d pos = player.getPos();

        if (session.lastBlocked != null
                && now - session.lastBlockedTick <= LAST_BLOCKED_ASK_WINDOW_TICKS
                && session.lastBlocked.squaredDistanceToOrigin(pos) <= reach * reach) {
            return session.lastBlocked;
        }
        return nearestBarred(session, pos, reach);
    }

    @Nullable
    private static Dwelling nearestBarred(Session session, Vec3d pos, double reach) {
        Dwelling nearest = null;
        double best = reach * reach;
        for (Dwelling home : session.barred) {
            double distance = home.squaredDistanceToOrigin(pos);
            if (distance <= best) {
                best = distance;
                nearest = home;
            }
        }
        return nearest;
    }

    /** {@code words}: what he was heard to say, when he asked aloud and it was understood. */
    private static void ask(ServerPlayerEntity guest, Dwelling home, Via via, @Nullable String words) {
        MinecraftServer current = guest.server;
        ServerWorld world = guest.getServerWorld();
        UUID host = ThresholdState.get(world).getOwner(home.origin);
        if (host == null) return;

        Session session = session(guest);
        long now = current.getTicks();
        Long asked = session.askedAt.get(host);
        if (asked != null && now - asked < ASK_COOLDOWN_TICKS) {
            if (via != Via.VOICE) {
                guest.sendMessage(Text.literal("You have only just asked. Give them a moment.").formatted(Formatting.GRAY));
            }
            return;
        }
        session.askedAt.put(host, now);

        BlockPos door = BlockPos.fromLong(home.origin);
        world.playSound(null, door, SoundEvents.ENTITY_ZOMBIE_ATTACK_WOODEN_DOOR, SoundCategory.BLOCKS, 0.45F, 1.7F);

        String hostName = nameOf(current, host);
        ServerPlayerEntity hostPlayer = current.getPlayerManager().getPlayer(host);
        // Asked out loud and understood, so the answer will be spoken too and chat stays out of it.
        boolean spoken = via == Via.VOICE && words != null;

        // Nobody is knocked up from across the world: an owner too far away to hear him is not home, and is
        // told nothing at all. Answering needs the two of them within earshot anyway, so a knock sent that
        // far could only be answered with the command.
        if (hostPlayer == null || !withinEarshot(guest, hostPlayer)) {
            Text notHome = Text.literal(hostName + " is not home.").formatted(Formatting.GRAY);
            if (spoken) {
                overBar(guest, notHome, 3);
            } else {
                guest.sendMessage(prefix().append(notHome));
            }
            return;
        }

        REQUESTS.computeIfAbsent(host, ignored -> new HashMap<>())
                .put(guest.getUuid(), new Request(now + REQUEST_LIFETIME_TICKS, home.origin));
        if (understandsSpeech && LISTENING_HOSTS.add(host)) SpeechPack.prepare();
        String guestName = guest.getGameProfile().getName();
        String shownName = characterOrName(guest.getUuid(), guestName);

        if (spoken) {
            overBar(guest, Text.literal("You knock, and " + hostName + " hears you.").formatted(Formatting.GRAY), 4);
            // Keep "an unseen threshold holds you back" off the hotbar while that stands.
            session.nextActionBarTick = Math.max(session.nextActionBarTick, now + 80L);
            overBar(hostPlayer, Text.literal(shownName + ": \"" + quote(words) + "\". Say \"come in\".")
                    .formatted(Formatting.YELLOW), 10);
            hostPlayer.playSound(SoundEvents.BLOCK_NOTE_BLOCK_BELL.value(), SoundCategory.PLAYERS, 0.7F, 1.2F);
            return;
        }

        guest.sendMessage(prefix().append(Text.literal("You knock, and ask " + hostName + " if you may come in.")
                .formatted(Formatting.GRAY)));

        String where = door.getX() + ", " + door.getY() + ", " + door.getZ();
        String heard = via == Via.VOICE ? " and asks aloud" : " and asks";
        hostPlayer.sendMessage(prefix()
                .append(Text.literal(shownName).formatted(Formatting.RED))
                .append(Text.literal(" is at your door").formatted(Formatting.GRAY)
                        .styled(style -> style.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                Text.literal(where + " in " + world.getRegistryKey().getValue())))))
                .append(Text.literal(heard + ": ").formatted(Formatting.GRAY))
                .append(Text.literal("\"" + (words != null ? quote(words) : "May I come in?") + "\"")
                        .formatted(Formatting.ITALIC, Formatting.WHITE))
                .append(Text.literal("\n  "))
                .append(button("[Invite in]", Formatting.GREEN, "/threshold invite " + guestName,
                        "Let " + shownName + " into your homes until you revoke it"))
                .append(Text.literal("  "))
                .append(button("[Turn away]", Formatting.GRAY, "/threshold refuse " + guestName,
                        "Leave " + shownName + " outside"))
                .append(Text.literal("  or say \"come in\"").formatted(Formatting.DARK_GRAY)));
        hostPlayer.playSound(SoundEvents.BLOCK_NOTE_BLOCK_BELL.value(), SoundCategory.PLAYERS, 0.7F, 1.2F);
    }

    // -------------------------------------------------------------------------
    // Answers
    // -------------------------------------------------------------------------

    public static void invite(MinecraftServer current, UUID host, GameProfile guest, long door) {
        invite(current, host, guest, door, null);
    }

    /** The threshold a knock is waiting at, for {@code /threshold invite}; null when none is. */
    @Nullable
    public static Long knockedAt(UUID host, UUID guest) {
        Map<UUID, Request> pending = REQUESTS.get(host);
        Request request = pending == null ? null : pending.get(guest);
        return request == null ? null : request.door();
    }

    /**
     * Opens one door to him. {@code heard}: the words that let him in, when the host said them aloud — then
     * both of them are told over the hotbar rather than in chat, since neither of them was typing.
     */
    public static void invite(MinecraftServer current, UUID host, GameProfile guest, long door,
                              @Nullable String heard) {
        boolean added = ThresholdInvitations.get(current).invite(host, guest.getId(), door);
        clearRequest(host, guest.getId());

        ServerPlayerEntity hostPlayer = current.getPlayerManager().getPlayer(host);
        if (hostPlayer != null) {
            String shown = characterOrName(guest.getId(), guest.getName());
            if (heard != null) {
                overBar(hostPlayer, Text.literal("Heard \"" + quote(heard) + "\". " + (added
                        ? shown + " may come in here."
                        : shown + " is already welcome here.")).formatted(Formatting.GRAY), 4);
            } else {
                hostPlayer.sendMessage(prefix().append(Text.literal(added
                        ? "You have invited " + shown + " in at this door. /threshold revoke " + shown
                          + " closes your doors again."
                        : shown + " is already welcome at this door.").formatted(Formatting.GRAY)));
            }
        }

        ServerPlayerEntity guestPlayer = current.getPlayerManager().getPlayer(guest.getId());
        if (guestPlayer != null && added) {
            if (heard != null) {
                overBar(guestPlayer, Text.literal(nameOf(current, host) + " invites you in.")
                        .formatted(Formatting.GREEN), 4);
            } else {
                guestPlayer.sendMessage(prefix().append(Text.literal(nameOf(current, host)
                        + " invites you in. This home of theirs is open to you.").formatted(Formatting.GREEN)));
            }
            guestPlayer.playSound(SoundEvents.BLOCK_WOODEN_DOOR_OPEN, SoundCategory.PLAYERS, 0.8F, 1.0F);
        }
    }

    public static void refuse(MinecraftServer current, UUID host, GameProfile guest) {
        refuse(current, host, guest, null);
    }

    /** {@code heard}: as {@link #invite}, the words that turned him away when they were said aloud. */
    public static void refuse(MinecraftServer current, UUID host, GameProfile guest, @Nullable String heard) {
        boolean hadRequest = clearRequest(host, guest.getId());
        ServerPlayerEntity hostPlayer = current.getPlayerManager().getPlayer(host);
        if (hostPlayer != null) {
            String shown = characterOrName(guest.getId(), guest.getName());
            if (heard != null) {
                if (hadRequest) {
                    overBar(hostPlayer, Text.literal("Heard \"" + quote(heard) + "\". " + shown + " is left outside.")
                            .formatted(Formatting.GRAY), 4);
                }
            } else {
                hostPlayer.sendMessage(prefix().append(Text.literal(hadRequest
                        ? "You leave " + shown + " outside."
                        : shown + " has not asked to come in.").formatted(Formatting.GRAY)));
            }
        }

        ServerPlayerEntity guestPlayer = current.getPlayerManager().getPlayer(guest.getId());
        if (guestPlayer != null && hadRequest) {
            if (heard != null) {
                overBar(guestPlayer, Text.literal(nameOf(current, host) + " will not let you in.")
                        .formatted(Formatting.GRAY), 4);
            } else {
                guestPlayer.sendMessage(prefix().append(Text.literal(nameOf(current, host) + " will not let you in.")
                        .formatted(Formatting.GRAY)));
            }
        }
    }

    public static void revoke(MinecraftServer current, UUID host, GameProfile guest) {
        revoke(current, host, guest, null);
    }

    /** {@code heard}: the words that sent him out, when the host said them aloud. */
    public static void revoke(MinecraftServer current, UUID host, GameProfile guest, @Nullable String heard) {
        boolean removed = ThresholdInvitations.get(current).revoke(host, guest.getId());
        ServerPlayerEntity hostPlayer = current.getPlayerManager().getPlayer(host);
        if (hostPlayer != null) {
            String shown = characterOrName(guest.getId(), guest.getName());
            if (heard != null) {
                if (removed) {
                    overBar(hostPlayer, Text.literal("Heard \"" + quote(heard) + "\". " + shown + " is sent out.")
                            .formatted(Formatting.GRAY), 4);
                }
            } else {
                hostPlayer.sendMessage(prefix().append(Text.literal(removed
                        ? shown + " is no longer welcome in your home."
                        : shown + " was not invited in.").formatted(Formatting.GRAY)));
            }
        }

        ServerPlayerEntity guestPlayer = current.getPlayerManager().getPlayer(guest.getId());
        if (guestPlayer != null && removed) {
            if (heard != null) {
                overBar(guestPlayer, Text.literal(nameOf(current, host) + " sends you out.")
                        .formatted(Formatting.DARK_RED), 4);
            } else {
                guestPlayer.sendMessage(prefix().append(Text.literal(nameOf(current, host)
                        + " has withdrawn their invitation. Their home is closed to you.").formatted(Formatting.DARK_RED)));
            }
        }
    }

    private static boolean clearRequest(UUID host, UUID guest) {
        Map<UUID, Request> pending = REQUESTS.get(host);
        if (pending == null) return false;
        boolean had = pending.remove(guest) != null;
        if (pending.isEmpty()) {
            REQUESTS.remove(host);
            LISTENING_HOSTS.remove(host);
        }
        return had;
    }

    // -------------------------------------------------------------------------
    // Chat and voice
    // -------------------------------------------------------------------------

    private static void onChat(ServerPlayerEntity sender, String raw) {
        if (isCursed(sender) && ThresholdPhrases.asks(raw)) {
            Dwelling home = askTarget(sender, ASK_REACH);
            if (home != null) ask(sender, home, Via.CHAT, null);
            return;
        }
        answer(sender, raw, false);
    }

    /**
     * A host's reply, typed or said, to whoever waits at their door. A clear answer ("come in", "stay out")
     * goes to every waiting guest. A bare "yes" or "no" only counts said aloud, within
     * {@value #BARE_ANSWER_WINDOW_TICKS} ticks of the asking and within earshot of the guest — near enough
     * for Voice Chat to carry his question to the host and the answer back — because "yes" is said to all
     * sorts of people about all sorts of things.
     */
    private static void answer(ServerPlayerEntity host, String said, boolean aloud) {
        ThresholdPhrases.Answer answer = ThresholdPhrases.answer(said);
        if (answer != ThresholdPhrases.Answer.NONE) answer(host, answer, said, aloud);
    }

    private static void answer(ServerPlayerEntity host, ThresholdPhrases.Answer answer, String said, boolean aloud) {
        if (!answer.clear && !aloud) return;
        MinecraftServer current = host.server;
        long now = current.getTicks();
        // Said aloud, so the words go back over the hotbar with what they did, and chat stays quiet.
        String heard = aloud ? said : null;

        Map<UUID, Request> pending = REQUESTS.get(host.getUuid());
        Map<UUID, Long> answered = new LinkedHashMap<>();
        if (pending != null) {
            pending.forEach((guest, request) -> {
                if (request.lapsesAt() <= now) return;
                ServerPlayerEntity waiting = guest(current, guest);
                // Answering is talking to somebody: they have to be near enough to be talked to.
                if (!withinEarshot(host, waiting)) return;
                boolean fresh = now - (request.lapsesAt() - REQUEST_LIFETIME_TICKS) <= BARE_ANSWER_WINDOW_TICKS;
                if (!answer.clear && !fresh) return;
                answered.put(guest, doorSpokenOf(host, waiting, request.door()));
            });
        }

        if (!answered.isEmpty()) {
            for (Map.Entry<UUID, Long> guest : answered.entrySet()) {
                GameProfile profile = profileOf(current, guest.getKey());
                if (profile == null) continue;
                if (answer.yes) {
                    invite(current, host.getUuid(), profile, guest.getValue(), heard);
                } else {
                    refuse(current, host.getUuid(), profile, heard);
                }
            }
            return;
        }

        // Nobody is waiting at the door, so a clear "go away" is aimed at whoever was let in before.
        if (answer.clear && !answer.yes) sendOut(current, host, heard, aloud);
    }

    /**
     * "Get out", with nobody knocking: the invitation is withdrawn. Said aloud it can only mean the guests
     * standing near enough to have heard it. <b>Typed</b>, it is a command in all but name — so with nobody
     * near it withdraws from everyone that player has invited, which is what {@code /threshold revoke} would
     * have been typed for.
     */
    private static void sendOut(MinecraftServer current, ServerPlayerEntity host, @Nullable String heard,
                                boolean aloud) {
        Set<UUID> invited = ThresholdInvitations.get(current).guestsOf(host.getUuid());
        if (invited.isEmpty()) return;

        List<UUID> near = new ArrayList<>();
        for (UUID guest : invited) {
            if (withinEarshot(host, guest(current, guest))) near.add(guest);
        }
        // A copy either way: revoking edits the very set guestsOf handed over.
        List<UUID> leaving = !near.isEmpty() ? near : aloud ? List.of() : List.copyOf(invited);

        for (UUID guest : leaving) {
            GameProfile profile = profileOf(current, guest);
            if (profile != null) revoke(current, host.getUuid(), profile, heard);
        }
    }

    @Nullable
    private static ServerPlayerEntity guest(MinecraftServer current, UUID uuid) {
        return current.getPlayerManager().getPlayer(uuid);
    }

    /**
     * Which of the host's doors an answer is about: the one the guest is standing nearest, within
     * {@value #ASK_REACH} blocks — he is at a door when he is being answered — and otherwise the one he
     * knocked on.
     */
    private static long doorSpokenOf(ServerPlayerEntity host, ServerPlayerEntity guest, long knocked) {
        ThresholdState state = ThresholdState.get(guest.getServerWorld());
        LongOpenHashSet near = new LongOpenHashSet();
        state.collectNear(guest.getBlockPos(), (int) Math.ceil(ASK_REACH), near);

        long nearest = knocked;
        double best = ASK_REACH * ASK_REACH;
        Vec3d pos = guest.getPos();
        for (LongIterator it = near.iterator(); it.hasNext(); ) {
            long door = it.nextLong();
            if (!host.getUuid().equals(state.getOwner(door))) continue;
            double distance = pos.squaredDistanceTo(Vec3d.ofCenter(BlockPos.fromLong(door)));
            if (distance <= best) {
                best = distance;
                nearest = door;
            }
        }
        return nearest;
    }

    /** Near enough for Voice Chat to carry one's voice to the other. */
    private static boolean withinEarshot(ServerPlayerEntity host, @Nullable ServerPlayerEntity guest) {
        return guest != null
                && guest.getWorld() == host.getWorld()
                && guest.squaredDistanceTo(host) <= voiceDistance * voiceDistance;
    }

    /**
     * A line over the hotbar, held there for {@code seconds} by re-sending it: one sending fades after about
     * three. Anything newer for the same player replaces it.
     */
    private static void overBar(ServerPlayerEntity player, Text line, int seconds) {
        player.sendMessage(line, true);
        ANNOUNCED.put(player.getUuid(), new Announcement(line, player.server.getTicks() + seconds * 20L));
    }

    private static void showAnnouncements(MinecraftServer current, long now) {
        if (ANNOUNCED.isEmpty()) return;
        for (Iterator<Map.Entry<UUID, Announcement>> it = ANNOUNCED.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Announcement> shown = it.next();
            ServerPlayerEntity player = current.getPlayerManager().getPlayer(shown.getKey());
            if (player == null || shown.getValue().untilTick() <= now) {
                it.remove();
                continue;
            }
            player.sendMessage(shown.getValue().line(), true);
        }
    }

    /** Heard words as a line of dialogue: "can i come in" → "Can I come in?". */
    private static String quote(String words) {
        String line = (" " + words + " ").replace(" i ", " I ").trim();
        if (line.isEmpty()) return line;
        line = Character.toUpperCase(line.charAt(0)) + line.substring(1);
        boolean question = line.startsWith("Can ") || line.startsWith("May ") || line.startsWith("Could ")
                || line.startsWith("Will ");
        return question ? line + "?" : line;
    }

    // Recognised speech. The speech worker hands phrases to onHeard via the server thread; Voice Chat's
    // thread asks understandsSpeech and isListeningTo for every packet, which is why they read only
    // volatile and concurrent state.

    /** Whether spoken words are understood, rather than speaking only noticed. Voice Chat's thread. */
    public static boolean understandsSpeech() {
        return understandsSpeech;
    }

    /** Whether this player's audio should go to the recognizer. Voice Chat's thread. */
    public static boolean isListeningTo(UUID speaker) {
        return LISTENING_ASKERS.contains(speaker) || LISTENING_HOSTS.contains(speaker);
    }

    /** How far Voice Chat carries a voice, which is how near a bare "yes" has to be said. */
    public static void setVoiceDistance(double blocks) {
        if (blocks > 0.0D) voiceDistance = blocks;
    }

    private static void listenForAsking(UUID uuid, boolean atDoor) {
        if (!atDoor || !understandsSpeech) {
            LISTENING_ASKERS.remove(uuid);
        } else if (LISTENING_ASKERS.add(uuid)) {
            // Load the model while he is still walking up, not after he has spoken.
            SpeechPack.prepare();
        }
    }

    /** Once a second: is speech on, and which hosts still have someone waiting. */
    private static void refreshListening(long now) {
        understandsSpeech = SpeechPack.usable()
                && CataclysmPowersConfig.isEnabled(CataclysmPowersConfig.Keys.SCOTT_THRESHOLD_SPEECH);
        if (!understandsSpeech) {
            LISTENING_ASKERS.clear();
            LISTENING_HOSTS.clear();
            return;
        }
        MinecraftServer current = server;
        if (current == null) return;

        // An owner is worth listening to while someone waits at their door, and while a guest they invited
        // is near enough to be sent out again by "go away".
        Set<UUID> listening = new HashSet<>();
        REQUESTS.forEach((host, pending) -> {
            if (pending.values().stream().anyMatch(request -> request.lapsesAt() > now)) listening.add(host);
        });
        for (UUID cursed : CURSED_ONLINE) {
            ServerPlayerEntity guest = current.getPlayerManager().getPlayer(cursed);
            if (guest == null) continue;
            for (UUID host : ThresholdInvitations.get(current).hostsOf(cursed)) {
                ServerPlayerEntity hostPlayer = current.getPlayerManager().getPlayer(host);
                if (hostPlayer != null && withinEarshot(hostPlayer, guest)) listening.add(host);
            }
        }
        LISTENING_HOSTS.retainAll(listening);
        LISTENING_HOSTS.addAll(listening);
    }

    /**
     * One thing said by someone worth listening to, as each language heard it. Server thread.
     *
     * <p>The languages are weighed against each other rather than believed one at a time — see
     * {@link ThresholdPhrases#weigh} — because they are all listening to the same voice and only one of them
     * is the language it spoke in.</p>
     */
    private static void onHeard(MinecraftServer current, UUID speaker, List<SpeechPack.Heard> heard) {
        ServerPlayerEntity player = current.getPlayerManager().getPlayer(speaker);
        if (player == null) return;
        Cataclysm.LOGGER.info("[Threshold] heard {}: {}", player.getGameProfile().getName(), heard);

        List<ThresholdPhrases.Said> said = heard.stream()
                .map(one -> new ThresholdPhrases.Said(one.text(), one.confidence()))
                .toList();

        if (isCursed(player)) {
            String asked = ThresholdPhrases.askedIn(said);
            if (asked == null) return;
            Dwelling home = askTarget(player, ASK_REACH);
            if (home != null) ask(player, home, Via.VOICE, asked);
            return;
        }

        ThresholdPhrases.Reply reply = ThresholdPhrases.weigh(said);
        if (reply != null) answer(player, reply.answer(), reply.words(), true);
    }

    /**
     * Called from Voice Chat's thread for every audio packet. Only a cursed player's voice is passed on, at
     * most every {@value #VOICE_THROTTLE_MILLIS} ms, and the rest happens on the server thread.
     */
    public static void onVoiceActivity(UUID speaker) {
        MinecraftServer current = server;
        if (current == null || !CURSED_ONLINE.contains(speaker)) return;

        long nowMillis = System.currentTimeMillis();
        Long last = VOICE_SEEN.get(speaker);
        if (last != null && nowMillis - last < VOICE_THROTTLE_MILLIS) return;
        VOICE_SEEN.put(speaker, nowMillis);

        current.execute(() -> onSpoke(current, speaker));
    }

    private static void onSpoke(MinecraftServer current, UUID speaker) {
        ServerPlayerEntity player = current.getPlayerManager().getPlayer(speaker);
        if (player == null || !isCursed(player)) return;

        Session session = SESSIONS.get(speaker);
        if (session == null) return;

        long now = current.getTicks();
        Vec3d pos = player.getPos();
        Dwelling home = null;
        if (session.lastBlocked != null
                && now - session.lastBlockedTick <= VOICE_WINDOW_TICKS
                && session.lastBlocked.squaredDistanceToOrigin(pos) <= ASK_REACH * ASK_REACH) {
            home = session.lastBlocked;
        }
        if (home == null) home = nearestBarred(session, pos, VOICE_REACH);
        if (home != null) ask(player, home, Via.VOICE, null);
    }

    // -------------------------------------------------------------------------
    // Housekeeping and helpers
    // -------------------------------------------------------------------------

    private static void prune(long now) {
        TURNED_BACK.clear();
        for (Long2ObjectOpenHashMap<Dwelling> homes : HOMES.values()) {
            homes.long2ObjectEntrySet().removeIf(entry -> now - entry.getValue().scannedAtTick > HOME_LIFETIME_TICKS * 5);
        }
        for (Iterator<Map.Entry<UUID, Map<UUID, Request>>> it = REQUESTS.entrySet().iterator(); it.hasNext(); ) {
            Map<UUID, Request> pending = it.next().getValue();
            pending.values().removeIf(request -> request.lapsesAt() <= now);
            if (pending.isEmpty()) it.remove();
        }
    }

    public static MutableText prefix() {
        return Text.literal("[Threshold] ").formatted(Formatting.DARK_RED);
    }

    private static MutableText button(String label, Formatting color, String command, String hover) {
        return Text.literal(label).formatted(color, Formatting.BOLD).styled(style -> style
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.literal(hover))));
    }

    /**
     * The character this player is, as the others know them: the one whose book they wear, or wore when last seen
     * ({@link CharacterSpellBookAssigner#lastShownAs}); with no character, their name.
     */
    public static String characterOrName(UUID uuid, String name) {
        return CharacterSpellBookAssigner.lastShownAs(uuid).orElse(name);
    }

    /** How a player is named in threshold messages: by their character when they play one. */
    public static String nameOf(MinecraftServer current, UUID uuid) {
        GameProfile profile = profileOf(current, uuid);
        return characterOrName(uuid, profile != null ? profile.getName() : uuid.toString().substring(0, 8));
    }

    @Nullable
    public static GameProfile profileOf(MinecraftServer current, UUID uuid) {
        ServerPlayerEntity online = current.getPlayerManager().getPlayer(uuid);
        if (online != null) return online.getGameProfile();
        return current.getUserCache() == null ? null : current.getUserCache().getByUuid(uuid).orElse(null);
    }
}
