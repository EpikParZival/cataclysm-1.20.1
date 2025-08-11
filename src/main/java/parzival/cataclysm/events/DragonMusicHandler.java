/* package parzival.cataclysm.events;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class DragonMusicHandler {

    private static final Identifier INTRO_ID = new Identifier("cataclysm", "for_whom_intro");
    private static final Identifier LOOP_ID = new Identifier("cataclysm", "for_whom_loop");
    private static final Identifier ENDING_ID = new Identifier("cataclysm", "for_whom_ending");

    private static final Set<EnderDragonEntity> activeDragons = new HashSet<>();
    private static final Map<ServerWorld, Integer> respawnTimers = new HashMap<>();

    private static final int INTRO_LENGTH_TICKS = 20 * 40;

    public static void init() {

        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            ServerWorld serverWorld = (ServerWorld) world;

            if (entity.getType() == EntityType.END_CRYSTAL && world.getRegistryKey() == ServerWorld.END) {
                if (!respawnTimers.containsKey(serverWorld)) {
                    respawnTimers.put(serverWorld, INTRO_LENGTH_TICKS);

                    for (ServerPlayerEntity player : serverWorld.getPlayers()) {
                        serverWorld.playSound(
                                null,
                                player.getBlockPos(),
                                SoundEvent.of(INTRO_ID),
                                SoundCategory.MUSIC,
                                1.0f,
                                1.0f
                        );
                    }
                }
            }

            if (entity.getType() == EntityType.ENDER_DRAGON && !world.isClient) {
                EnderDragonEntity dragon = (EnderDragonEntity) entity;
                activeDragons.add(dragon);
            }
        });

        ServerTickEvents.END_SERVER_TICK.register((MinecraftServer server) -> {
            ServerWorld end = server.getWorld(ServerWorld.END);
            if (end == null) return;

            if (respawnTimers.containsKey(end)) {
                int timer = respawnTimers.get(end) - 1;
                if (timer <= 0) {
                    respawnTimers.remove(end);

                    for (ServerPlayerEntity player : end.getPlayers()) {
                        end.playSound(
                                null,
                                player.getBlockPos(),
                                SoundEvent.of(LOOP_ID),
                                SoundCategory.MUSIC,
                                1.0f,
                                1.0f
                        );
                    }
                } else {
                    respawnTimers.put(end, timer);
                }
            }

            activeDragons.removeIf(dragon -> {
                if (!dragon.isAlive() || dragon.isRemoved()) {
                    for (ServerPlayerEntity player : end.getPlayers()) {
                        end.playSound(
                                null,
                                player.getBlockPos(),
                                SoundEvent.of(ENDING_ID),
                                SoundCategory.MUSIC,
                                1.0f,
                                1.0f
                        );
                    }
                    return true;
                }
                return false;
            });
        });
    }
} */
