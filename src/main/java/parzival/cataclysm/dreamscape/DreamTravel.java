package parzival.cataclysm.dreamscape;

import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.PowerSync;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Going into a dream and coming out of it.
 *
 * <p>A scene holds one dreamer at a time. When they leave, everything their visit changed is put back
 * before anyone else can arrive, so every visit finds the place as it was built.</p>
 */
final class DreamTravel {

    enum Wake {
        /** The dream ran its length. */
        TIME,
        /** Walked out through one of the scene's exits. */
        EXIT,
        /** Fell off the edge of the scene. */
        FELL,
        /** Would have died. */
        DIED,
        COMMAND,
        /** Logged out mid-dream, and is back. */
        RETURNED
    }

    /** Scene id to whoever is in it. */
    private static final Map<String, UUID> OCCUPANTS = new HashMap<>();
    /** Scenes whose last visit is being put right; nobody goes in until it is. */
    private static final Set<String> RESETTING = new HashSet<>();
    /** Moved by this class right now, so the world-change event is ours and not a way out. */
    private static final Set<UUID> TRAVELLING = new HashSet<>();
    private static final Map<UUID, Wake> PENDING = new LinkedHashMap<>();
    /** Health to set a tick after waking, once whatever adds hearts has been put back on. */
    private static final Map<UUID, Float> HEALTH = new HashMap<>();

    private DreamTravel() {
    }

    static void register() {
        // Dying in a dream wakes you. Never inside the damage call itself: the wake moves the player.
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
            if (!(entity instanceof ServerPlayerEntity player) || !Dreamscape.isDreaming(player)) return true;
            player.setHealth(1.0F);
            PENDING.putIfAbsent(player.getUuid(), Wake.DIED);
            return false;
        });

        // Out of the dream by any other way (a command, another mod's teleport): everything comes back
        // wherever they are.
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) -> {
            if (!TRAVELLING.contains(player.getUuid()) && Dreamscape.isDreaming(player)) {
                DreamScene scene = sceneOf(player);
                if (scene == null || destination.getRegistryKey() != scene.worldKey()) finish(player, Wake.COMMAND);
            }
        });

        // The dream stays on the player through a logout, saved with them, and ends when they are back.
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            Dream dream = ((DreamHolder) handler.player).cataclysm$getDream();
            if (dream != null) release(dream.scene, handler.player.getUuid());
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (Dreamscape.isDreaming(handler.player)) wake(handler.player, Wake.RETURNED);
        });

        // A new player entity (back from the End, or respawned) carries the dream on.
        ServerPlayerEvents.COPY_FROM.register((oldPlayer, newPlayer, alive) -> {
            DreamHolder from = (DreamHolder) oldPlayer;
            DreamHolder to = (DreamHolder) newPlayer;
            to.cataclysm$setDream(from.cataclysm$getDream());
            to.cataclysm$getDreamsVisited().addAll(from.cataclysm$getDreamsVisited());
        });
        // Only a death that got past ALLOW_DEATH lands here dreaming; the stash comes back at the respawn.
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            if (Dreamscape.isDreaming(newPlayer)) finish(newPlayer, Wake.DIED);
        });
    }

    static void reset() {
        OCCUPANTS.clear();
        RESETTING.clear();
        TRAVELLING.clear();
        PENDING.clear();
        HEALTH.clear();
    }

    @Nullable
    static UUID occupant(DreamScene scene) {
        return OCCUPANTS.get(scene.id());
    }

    @Nullable
    static DreamScene sceneOf(ServerPlayerEntity player) {
        Dream dream = ((DreamHolder) player).cataclysm$getDream();
        return dream == null ? null : DreamScenes.find(dream.scene);
    }

    static boolean isFree(DreamScene scene) {
        return !OCCUPANTS.containsKey(scene.id()) && !RESETTING.contains(scene.id());
    }

    /** @return null if they are on their way, else why not */
    @Nullable
    static Text enter(ServerPlayerEntity player, DreamScene scene) {
        MinecraftServer server = player.getServer();
        if (Dreamscape.isDreaming(player)) return Text.literal(player.getName().getString() + " is already dreaming");
        if (!player.isAlive() || player.isSpectator()) return Text.literal(player.getName().getString() + " cannot dream right now");
        ServerWorld world = server.getWorld(scene.worldKey());
        if (world == null) return Text.literal(scene + " has no world");
        if (!SceneBuilder.isReady(server, scene)) return Text.literal(scene + " is not built yet");
        if (!isFree(scene)) return Text.literal("Someone is already in " + scene);

        if (player.isSleeping()) player.wakeUp(true, true);
        player.closeHandledScreen();
        player.stopRiding();

        Dream dream = Dream.of(player, scene);
        // From here on they have no powers: every character check reads this.
        ((DreamHolder) player).cataclysm$setDream(dream);
        dream.strip(player);
        OCCUPANTS.put(scene.id(), player.getUuid());

        Vec3d at = scene.spawnInWorld();
        TRAVELLING.add(player.getUuid());
        try {
            player.teleport(world, at.x, at.y, at.z, scene.yaw(), 0.0F);
        } finally {
            TRAVELLING.remove(player.getUuid());
        }
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 40, 0, false, false, false));
        ((DreamHolder) player).cataclysm$getDreamsVisited().add(scene.number());
        PowerSync.sync(player);
        scene.feature().onEnter(player, world);
        Cataclysm.LOGGER.info("[Dreamscape] {} slipped into {}", player.getName().getString(), scene);
        return null;
    }

    /** Back where they fell asleep, with everything they had. */
    static void wake(ServerPlayerEntity player, Wake why) {
        Dream dream = ((DreamHolder) player).cataclysm$getDream();
        if (dream == null) return;
        MinecraftServer server = player.getServer();

        DreamScene scene = DreamScenes.find(dream.scene);
        if (scene != null && player.getWorld().getRegistryKey() == scene.worldKey()) {
            scene.feature().onWake(player, player.getServerWorld());
        }
        player.closeHandledScreen();
        player.stopRiding();

        ServerWorld home = server.getWorld(dream.returnWorld);
        Vec3d to = dream.returnPos;
        float yaw = dream.returnYaw;
        float pitch = dream.returnPitch;
        if (home == null) {
            home = server.getOverworld();
            to = Vec3d.ofBottomCenter(home.getSpawnPos());
        }
        TRAVELLING.add(player.getUuid());
        try {
            player.teleport(home, to.x, to.y, to.z, yaw, pitch);
        } finally {
            TRAVELLING.remove(player.getUuid());
        }
        finish(player, why);
    }

    /** Everything back on the player, wherever they are, and the scene freed. */
    private static void finish(ServerPlayerEntity player, Wake why) {
        DreamHolder holder = (DreamHolder) player;
        Dream dream = holder.cataclysm$getDream();
        if (dream == null) return;
        dream.restore(player);
        holder.cataclysm$setDream(null);
        HEALTH.put(player.getUuid(), dream.keptHealth());
        release(dream.scene, player.getUuid());
        PowerSync.sync(player);
        Cataclysm.LOGGER.info("[Dreamscape] {} woke from {} ({})", player.getName().getString(), dream.scene,
                why.name().toLowerCase(java.util.Locale.ROOT));
    }

    private static void release(String scene, UUID player) {
        if (player.equals(OCCUPANTS.get(scene))) {
            OCCUPANTS.remove(scene);
            RESETTING.add(scene);
        }
    }

    static void tick(MinecraftServer server) {
        // The scenes left last tick, now that their dreamer is gone from them.
        if (!RESETTING.isEmpty()) {
            for (String id : RESETTING) {
                DreamScene scene = DreamScenes.find(id);
                ServerWorld world = scene == null ? null : server.getWorld(scene.worldKey());
                if (world != null) SceneBuilder.putBack(world);
            }
            RESETTING.clear();
        }

        if (!HEALTH.isEmpty()) {
            for (Map.Entry<UUID, Float> entry : HEALTH.entrySet()) {
                ServerPlayerEntity player = server.getPlayerManager().getPlayer(entry.getKey());
                if (player != null && player.isAlive() && !Dreamscape.isDreaming(player)) player.setHealth(entry.getValue());
            }
            HEALTH.clear();
        }

        if (!PENDING.isEmpty()) {
            Map<UUID, Wake> due = new LinkedHashMap<>(PENDING);
            PENDING.clear();
            due.forEach((uuid, why) -> {
                ServerPlayerEntity player = server.getPlayerManager().getPlayer(uuid);
                if (player != null) wake(player, why);
            });
        }

        long now = server.getOverworld().getTime();
        long longest = DreamscapeConfig.get().maxTicks();
        List<ServerPlayerEntity> players = new ArrayList<>(server.getPlayerManager().getPlayerList());
        for (ServerPlayerEntity player : players) {
            Dream dream = ((DreamHolder) player).cataclysm$getDream();
            if (dream == null) continue;
            DreamScene scene = DreamScenes.find(dream.scene);
            if (scene == null) {
                wake(player, Wake.COMMAND);
                continue;
            }
            if (player.getWorld().getRegistryKey() != scene.worldKey()) {
                // Dreaming, but not in the dream: put right where they stand.
                finish(player, Wake.COMMAND);
                continue;
            }
            long ticks = now - dream.startedAt;
            if (ticks >= longest) {
                wake(player, Wake.TIME);
            } else if (player.getY() < DreamScene.ORIGIN.getY() - 32) {
                wake(player, Wake.FELL);
            } else if (scene.inExit(player.getBoundingBox())) {
                wake(player, Wake.EXIT);
            } else {
                scene.feature().tick(player, player.getServerWorld(), ticks);
            }
        }
    }
}
