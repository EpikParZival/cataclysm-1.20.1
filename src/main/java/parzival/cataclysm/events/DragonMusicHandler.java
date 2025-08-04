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

    // Track currently alive dragons
    private static final Set<EnderDragonEntity> activeDragons = new HashSet<>();
    // Track worlds where a respawn ritual is happening
    private static final Map<ServerWorld, Integer> respawnTimers = new HashMap<>();

    private static final int INTRO_LENGTH_TICKS = 20 * 40; // 40 seconds intro

    public static void init() {

        // Detect crystal placement starting the ritual
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            ServerWorld serverWorld = (ServerWorld) world;

            // Detect first crystal for respawn ritual
            if (entity.getType() == EntityType.END_CRYSTAL && world.getRegistryKey() == ServerWorld.END) {
                // Start countdown for intro if not already started
                if (!respawnTimers.containsKey(serverWorld)) {
                    respawnTimers.put(serverWorld, INTRO_LENGTH_TICKS);

                    // Play intro to all players in The End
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

            // Track dragons for ending
            if (entity.getType() == EntityType.ENDER_DRAGON && !world.isClient) {
                EnderDragonEntity dragon = (EnderDragonEntity) entity;
                activeDragons.add(dragon);
            }
        });

        // Tick loop handles looping music and endings
        ServerTickEvents.END_SERVER_TICK.register((MinecraftServer server) -> {
            ServerWorld end = server.getWorld(ServerWorld.END);
            if (end == null) return;

            // Handle intro -> loop transition
            if (respawnTimers.containsKey(end)) {
                int timer = respawnTimers.get(end) - 1;
                if (timer <= 0) {
                    respawnTimers.remove(end);

                    // Start looping music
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

            // Check for dead dragons -> play ending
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
