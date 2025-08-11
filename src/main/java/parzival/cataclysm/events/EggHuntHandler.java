package parzival.cataclysm.events;

import ladysnake.blast.common.entity.ConfettiBombEntity;
import ladysnake.blast.common.init.BlastEntities;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.scoreboard.ServerScoreboard;
import net.minecraft.scoreboard.Team;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public class EggHuntHandler {

    private static final Set<UUID> participants = new HashSet<>();
    private static UUID currentHolder = null;
    private static int holdTicks = 0;
    private static final int WIN_TICKS = 36000; // 30 Minutes (20 ticks/sec)
    private static final Identifier BOSSBAR_ID = new Identifier("cataclysm", "egg_timer");
    private static final Identifier SPECTATOR_BOSSBAR_ID = new Identifier("cataclysm", "egg_timer_spectator");

    public static final Text NOT_PARTICIPANT_MSG = Text.literal("You were not part of the Egg Hunt event.").formatted(Formatting.YELLOW);

    private static final ServerBossBar holderBossBar = new ServerBossBar(Text.literal("Holding the Dragon Egg..."), BossBar.Color.PURPLE, BossBar.Style.PROGRESS);
    private static final ServerBossBar spectatorBossBar = new ServerBossBar(Text.literal(""), BossBar.Color.PURPLE, BossBar.Style.PROGRESS);

    private static final String TEAM_NAME = "eggHuntPurple";

    private static final int FIREWORK_COUNT = 45;
    private static final int CONFETTI_COUNT = 30;
    private static final int FIREWORK_DELAY_TICKS = 3;
    private static final int CONFETTI_DELAY_TICKS = 5;

    private static UUID showWinner = null;
    private static int fireworkIndex = 0;
    private static int fireworkDelay = 0;
    private static int confettiIndex = 0;
    private static int confettiDelay = 0;

    public static boolean eventCompleted = false;
    private static final String DATA_FILE = "cataclysm_egghunt.dat";

    private static final HashMap<UUID, Integer> pickupMessageCooldowns = new HashMap<>();
    private static final int PICKUP_MESSAGE_COOLDOWN_TICKS = 100; // 5 seconds cooldown

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(EggHuntHandler::onTick);
    }

    public static boolean isParticipant(ServerPlayerEntity player) {
        return participants.contains(player.getUuid());
    }

    public static void onServerStart(MinecraftServer server) {
        loadState(server);
    }

    private static Path getDataPath(MinecraftServer server) {
        return server.getSavePath(WorldSavePath.ROOT).resolve(DATA_FILE);
    }

    public static void loadState(MinecraftServer server) {
        Path dataPath = getDataPath(server);
        if (Files.exists(dataPath)) {
            try (BufferedReader reader = Files.newBufferedReader(dataPath)) {
                String line = reader.readLine();
                eventCompleted = Boolean.parseBoolean(line);
                System.out.println("[EggHunt] Loaded eventCompleted = " + eventCompleted);
            } catch (IOException e) {
                System.err.println("[EggHunt] Failed to load egg hunt state");
                e.printStackTrace();
            }
        } else {
            eventCompleted = false;
            System.out.println("[EggHunt] No egg hunt save found — starting fresh.");
        }
    }

    public static void saveState(MinecraftServer server) {
        Path dataPath = getDataPath(server);
        try {
            Files.createDirectories(dataPath.getParent());
            try (BufferedWriter writer = Files.newBufferedWriter(dataPath)) {
                writer.write(Boolean.toString(eventCompleted));
            }
        } catch (IOException e) {
            System.err.println("[EggHunt] Failed to save egg hunt state");
            e.printStackTrace();
        }
    }

    public static void addParticipant(ServerPlayerEntity player) {
        if (eventCompleted) {
            player.sendMessage(Text.literal("The Dragon Egg Hunt event has already been completed!").formatted(Formatting.RED), false);
            return;
        }

        if (participants.add(player.getUuid())) {
            ServerScoreboard scoreboard = player.getServer().getScoreboard();
            Team team = scoreboard.getTeam(TEAM_NAME);
            if (team == null) {
                team = scoreboard.addTeam(TEAM_NAME);
                team.setColor(Formatting.LIGHT_PURPLE);
            }
            scoreboard.addPlayerToTeam(player.getEntityName(), team);
            player.sendMessage(Text.literal("You're in the egg hunt!").formatted(Formatting.LIGHT_PURPLE), false);
        } else {
            player.sendMessage(Text.literal("You're already in the egg hunt!").formatted(Formatting.YELLOW), false);
        }
    }

    public static boolean removeParticipant(ServerPlayerEntity player) {
        if (!participants.remove(player.getUuid())) return false;

        ServerScoreboard scoreboard = player.getServer().getScoreboard();
        Team team = scoreboard.getTeam(TEAM_NAME);
        if (team != null) {
            scoreboard.removePlayerFromTeam(player.getEntityName(), team);
        }

        player.sendMessage(Text.literal("You have left the Egg Hunt event.").formatted(Formatting.GRAY), false);
        return true;
    }

    private static void onTick(MinecraftServer server) {
        pickupMessageCooldowns.replaceAll((uuid, ticks) -> ticks + 1);
        pickupMessageCooldowns.entrySet().removeIf(e -> e.getValue() > PICKUP_MESSAGE_COOLDOWN_TICKS);

        if (!eventCompleted) { // Only glow eggs if event is active
            for (ServerWorld world : server.getWorlds()) {
                var border = world.getWorldBorder();
                Vec3d center = new Vec3d(border.getCenterX(), 0, border.getCenterZ());
                double radius = border.getSize() / 2;
                Box borderBox = new Box(
                        center.x - radius, 0, center.z - radius,
                        center.x + radius, world.getHeight(), center.z + radius
                );

                ServerScoreboard scoreboard = world.getServer().getScoreboard();
                Team purpleTeam = scoreboard.getTeam("eggHuntPurple");
                if (purpleTeam == null) {
                    purpleTeam = scoreboard.addTeam("eggHuntPurple");
                    purpleTeam.setColor(Formatting.LIGHT_PURPLE);
                }

                List<ItemEntity> eggs = world.getEntitiesByClass(ItemEntity.class, borderBox,
                        (ItemEntity item) -> item.getStack().getItem() == Items.DRAGON_EGG);

                for (ItemEntity egg : eggs) {
                    if (!egg.isGlowing()) {
                        egg.setGlowing(true);
                    }
                    if (!purpleTeam.getScoreboard().containsObjective(egg.getUuid().toString())) {
                        scoreboard.addPlayerToTeam(egg.getUuid().toString(), purpleTeam);
                    }
                }
            }
        }



        if (eventCompleted && showWinner == null) {
            participants.clear();
            currentHolder = null;
            holdTicks = 0;
            holderBossBar.clearPlayers();
            spectatorBossBar.clearPlayers();
            pickupMessageCooldowns.clear();
            return;
        }

        ServerPlayerEntity holder = getEggHolder(server);

        if (!eventCompleted) {
            if (holder != null) {
                UUID holderUuid = holder.getUuid();

                if (currentHolder == null || !currentHolder.equals(holderUuid)) {
                    currentHolder = holderUuid;
                    holdTicks = 0;
                    announceHolderToParticipants(server, holder);
                } else {
                    holdTicks++;
                }

                if (!participants.contains(holderUuid)) {
                    Integer ticksSinceLastMsg = pickupMessageCooldowns.getOrDefault(holderUuid, PICKUP_MESSAGE_COOLDOWN_TICKS);
                    if (ticksSinceLastMsg >= PICKUP_MESSAGE_COOLDOWN_TICKS) {
                        holder.sendMessage(Text.literal("You are not part of the Egg Hunt! Please drop the Dragon Egg!").formatted(Formatting.RED), false);
                        pickupMessageCooldowns.put(holderUuid, 0);
                    }
                    holder.removeStatusEffect(StatusEffects.GLOWING);
                    holderBossBar.clearPlayers();
                    spectatorBossBar.clearPlayers();
                    return;
                }

                if (!holder.hasStatusEffect(StatusEffects.GLOWING)) {
                    holder.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 60, 0, false, false));
                }

                // Update holder boss bar:
                int secondsLeft = Math.max((WIN_TICKS - holdTicks) / 20, 0);
                holderBossBar.setName(Text.literal("Holding the Dragon Egg... " + formatTime(secondsLeft)));
                holderBossBar.setPercent(holdTicks / (float) WIN_TICKS);

                if (!holderBossBar.getPlayers().contains(holder)) {
                    holderBossBar.clearPlayers();
                    holderBossBar.addPlayer(holder);
                }

                int spectatorSecondsLeft = secondsLeft;
                float spectatorPercent = (WIN_TICKS - holdTicks) / (float) WIN_TICKS; // counts down

                Text spectatorBarName = Text.literal(holder.getName().getString() + " has the Dragon Egg! Time left: " + formatTime(spectatorSecondsLeft)).formatted(Formatting.LIGHT_PURPLE);
                spectatorBossBar.setName(spectatorBarName);
                spectatorBossBar.setPercent(spectatorPercent);

                for (UUID participantUUID : participants) {
                    if (participantUUID.equals(holderUuid)) continue; // skip holder

                    ServerPlayerEntity participant = server.getPlayerManager().getPlayer(participantUUID);
                    if (participant != null && !spectatorBossBar.getPlayers().contains(participant)) {
                        spectatorBossBar.addPlayer(participant);
                    }
                }

                List<ServerPlayerEntity> toRemove = new ArrayList<>();
                for (ServerPlayerEntity player : spectatorBossBar.getPlayers()) {
                    if (!participants.contains(player.getUuid()) || player.getUuid().equals(holderUuid)) {
                        toRemove.add(player);
                    }
                }
                for (ServerPlayerEntity player : toRemove) {
                    spectatorBossBar.removePlayer(player);
                }

                // Check win
                if (holdTicks >= WIN_TICKS) {
                    eventCompleted = true;
                    saveState(server);
                    announceVictory(server, holder);
                    return;
                }

            } else {
                // No one holding the egg
                currentHolder = null;
                holdTicks = 0;
                holderBossBar.clearPlayers();
                spectatorBossBar.clearPlayers();
            }
        }

        if (showWinner != null) {
            ServerPlayerEntity winnerPlayer = server.getPlayerManager().getPlayer(showWinner);
            if (winnerPlayer != null) {
                if (fireworkDelay > 0) fireworkDelay--;
                else if (fireworkIndex < FIREWORK_COUNT) {
                    spawnFirework(winnerPlayer);
                    fireworkIndex++;
                    fireworkDelay = FIREWORK_DELAY_TICKS;
                }

                if (confettiDelay > 0) confettiDelay--;
                else if (confettiIndex < CONFETTI_COUNT) {
                    spawnConfettiBomb(winnerPlayer);
                    confettiIndex++;
                    confettiDelay = CONFETTI_DELAY_TICKS;
                }

                if (fireworkIndex >= FIREWORK_COUNT && confettiIndex >= CONFETTI_COUNT) {
                    showWinner = null;
                    reset(server);
                }
            } else {
                showWinner = null;
                reset(server);
            }

        }
    }


    private static void announceHolderToParticipants(MinecraftServer server, ServerPlayerEntity holder) {
        Text msg = Text.literal(holder.getName().getString() + " has the Dragon Egg!").formatted(Formatting.BOLD);
        for (UUID participantUUID : participants) {
            ServerPlayerEntity participant = server.getPlayerManager().getPlayer(participantUUID);
            if (participant != null) {
                participant.sendMessage(msg, false);
            }
        }
    }

    private static void announceVictory(MinecraftServer server, ServerPlayerEntity winner) {
        if (showWinner != null) return; // already announced
        Text msg = Text.literal(winner.getName().getString() + " has won the Dragon Egg Hunt!").formatted(Formatting.GOLD, Formatting.BOLD);
        server.getPlayerManager().broadcast(msg, false);
        winner.playSound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);

        showWinner = winner.getUuid();
        fireworkIndex = 0;
        fireworkDelay = 0;
        confettiIndex = 0;
        confettiDelay = 0;
    }

    private static void cleanupEggTeams(MinecraftServer server) {
        ServerScoreboard scoreboard = server.getScoreboard();
        Team purpleTeam = scoreboard.getTeam("eggHuntPurple");
        if (purpleTeam != null) {
            for (ServerWorld world : server.getWorlds()) {
                List<ItemEntity> eggs = world.getEntitiesByClass(ItemEntity.class,
                        new Box(0, 0, 0, 0, 0, 0), // or any bounding box, or just clear all below
                        item -> item.getStack().getItem() == Items.DRAGON_EGG);
                for (ItemEntity egg : eggs) {
                    scoreboard.removePlayerFromTeam(egg.getUuid().toString(), purpleTeam);
                }
            }
        }
    }

    private static void spawnFirework(ServerPlayerEntity player) {
        ServerWorld world = player.getServerWorld();
        BlockPos pos = player.getBlockPos();

        net.minecraft.item.ItemStack firework = createRandomFirework();

        net.minecraft.entity.projectile.FireworkRocketEntity rocket =
                new net.minecraft.entity.projectile.FireworkRocketEntity(world,
                        pos.getX() + (Math.random() - 0.5) * 6,
                        pos.getY() + 1 + Math.random() * 4,
                        pos.getZ() + (Math.random() - 0.5) * 6,
                        firework);

        rocket.setVelocity((Math.random() - 0.5) * 0.4, 0.5 + Math.random() * 0.7, (Math.random() - 0.5) * 0.4);
        world.spawnEntity(rocket);
    }

    private static net.minecraft.item.ItemStack createRandomFirework() {
        net.minecraft.item.ItemStack firework = new net.minecraft.item.ItemStack(Items.FIREWORK_ROCKET);
        NbtCompound fireworkTag = new NbtCompound();
        NbtList explosions = new NbtList();

        int explosionCount = 1 + (int) (Math.random() * 3);
        int[] colors = {11743532, 3887386, 14602026, 16711680, 16776960, 255, 10592673, 15790320};

        for (int i = 0; i < explosionCount; i++) {
            NbtCompound explosion = new NbtCompound();
            explosion.putInt("Type", (int) (Math.random() * 5));
            explosion.putBoolean("Flicker", Math.random() < 0.5);
            explosion.putBoolean("Trail", Math.random() < 0.5);

            int colorCount = 1 + (int) (Math.random() * 3);
            int[] chosenColors = new int[colorCount];
            for (int c = 0; c < colorCount; c++) chosenColors[c] = colors[(int) (Math.random() * colors.length)];
            explosion.putIntArray("Colors", chosenColors);

            if (Math.random() < 0.5) {
                int fadeCount = 1 + (int) (Math.random() * 2);
                int[] fadeColors = new int[fadeCount];
                for (int f = 0; f < fadeCount; f++) fadeColors[f] = colors[(int) (Math.random() * colors.length)];
                explosion.putIntArray("FadeColors", fadeColors);
            }

            explosions.add(explosion);
        }

        NbtCompound fireworks = new NbtCompound();
        fireworks.put("Explosions", explosions);
        fireworks.putByte("Flight", (byte) (1 + (int) (Math.random() * 2)));

        fireworkTag.put("Fireworks", fireworks);
        firework.setNbt(fireworkTag);
        return firework;
    }

    private static void spawnConfettiBomb(ServerPlayerEntity player) {
        ServerWorld world = player.getServerWorld();
        Vec3d pos = player.getPos().add(0, 1 + Math.random() * 2, 0);

        ConfettiBombEntity confettiBomb = new ConfettiBombEntity(BlastEntities.CONFETTI_BOMB, world);
        confettiBomb.setPos(pos.x + (Math.random() - 0.5) * 4, pos.y, pos.z + (Math.random() - 0.5) * 4);
        confettiBomb.setVelocity((Math.random() - 0.5) * 0.3, 0.5 + Math.random() * 0.5, (Math.random() - 0.5) * 0.3);

        world.spawnEntity(confettiBomb);
    }

    private static void reset(MinecraftServer server) {
        currentHolder = null;
        holdTicks = 0;
        participants.clear();
        holderBossBar.clearPlayers();
        spectatorBossBar.clearPlayers();
        pickupMessageCooldowns.clear();

        Team team = server.getScoreboard().getTeam(TEAM_NAME);
        if (team != null) server.getScoreboard().removeTeam(team);
    }


    private static ServerPlayerEntity getEggHolder(MinecraftServer server) {
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            boolean hasEggInInventory = player.getInventory().contains(new net.minecraft.item.ItemStack(Items.DRAGON_EGG));
            boolean hasEggOnCursor = player.currentScreenHandler != null && player.currentScreenHandler.getCursorStack().getItem() == Items.DRAGON_EGG;

            if (hasEggInInventory || hasEggOnCursor) {
                return player;
            }
        }
        return null;
    }

    private static String formatTime(int totalSeconds) {
        int mins = totalSeconds / 60;
        int secs = totalSeconds % 60;
        return mins > 0 ? String.format("%d:%02d", mins, secs) : String.format("0:%02d", secs);
    }

}
