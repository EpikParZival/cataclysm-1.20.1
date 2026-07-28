package parzival.cataclysm.egghunt.events;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.projectile.FireworkRocketEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.scoreboard.ServerScoreboard;
import net.minecraft.scoreboard.Team;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.BlockPos;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.egghunt.EggHunt;
import parzival.cataclysm.egghunt.compat.BlastCompat;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

public class EggHuntHandler {
    private static final Set<UUID> participants = new HashSet<>();
    private static final Random RANDOM = new Random();

    private static UUID currentHolder = null;
    private static long holdStartTick = -1L;
    private static boolean eggStateDirty = true;
    private static long nextForcedHolderRefreshTick = 0L;
    private static long lastBossBarUpdateTick = -20L;
    private static long lastGlowRefreshTick = -40L;
    private static boolean eggTrackerActive = false;

    private static final int DEFAULT_WIN_SECONDS = 30 * 60;
    private static final int MAX_WIN_SECONDS = Integer.MAX_VALUE / 20;
    private static int winTicks = secondsToTicks(DEFAULT_WIN_SECONDS);
    private static final int FORCED_HOLDER_REFRESH_TICKS = 20 * 60;
    private static final int BOSSBAR_UPDATE_INTERVAL_TICKS = 20;
    private static final int GLOW_REFRESH_INTERVAL_TICKS = 40;
    private static final String TEAM_NAME = "eggHuntPurple";
    private static final String DATA_FILE = "cataclysm/egghunt.dat";
    private static final String WINNER_COMPASS_KEY = "CataclysmEggHuntWinnerCompass";

    /** The winner of the last completed hunt, persisted to the save (see save/loadState). */
    private static UUID winnerUuid = null;
    private static String winnerName = null;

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
    public static final Text NOT_PARTICIPANT_MSG = Text.literal("You were not part of the Egg Hunt event.").formatted(Formatting.YELLOW);

    private static final ServerBossBar holderBossBar = new ServerBossBar(
            Text.literal("Holding the Dragon Egg..."),
            BossBar.Color.PURPLE,
            BossBar.Style.PROGRESS
    );

    private static final ServerBossBar spectatorBossBar = new ServerBossBar(
            Text.literal(""),
            BossBar.Color.PURPLE,
            BossBar.Style.PROGRESS
    );

    private static final HashMap<UUID, Integer> pickupMessageCooldowns = new HashMap<>();
    private static final int PICKUP_MESSAGE_COOLDOWN_TICKS = 100;

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(EggHuntHandler::onTick);

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayerEntity player = handler.getPlayer();

            if (eventCompleted) {
                // Clean up leftover participant trackers, but never the winner's
                // trophy compass — it should persist across relogs like any item.
                removeNonWinnerEggTrackers(player);
            } else if (eggTrackerActive && participants.contains(player.getUuid())) {
                giveEggTracker(player, false);
            }
        });
    }

    public static void markEggStateDirty(MinecraftServer server) {
        eggStateDirty = true;
    }

    public static void onEggTargetAvailable(MinecraftServer server) {
        if (eventCompleted) return;

        eggTrackerActive = true;
        giveEggTrackerToParticipants(server);
    }

    public static boolean isParticipant(ServerPlayerEntity player) {
        return participants.contains(player.getUuid());
    }

    public static int getTimerSeconds() {
        return Math.max(1, winTicks / 20);
    }

    public static void setTimerSeconds(MinecraftServer server, int seconds) {
        winTicks = secondsToTicks(seconds);
        lastBossBarUpdateTick = -20L;
        saveState(server);

        ServerPlayerEntity holder = currentHolder != null ? server.getPlayerManager().getPlayer(currentHolder) : null;
        if (holder != null && participants.contains(holder.getUuid()) && holdStartTick >= 0L) {
            long heldTicks = Math.max(0L, server.getTicks() - holdStartTick);
            updateBossBars(server, holder, heldTicks);
        }
    }

    public static String formatTimerSeconds(int totalSeconds) {
        return formatTime(totalSeconds);
    }

    private static int secondsToTicks(int seconds) {
        int clampedSeconds = Math.max(1, Math.min(seconds, MAX_WIN_SECONDS));
        return clampedSeconds * 20;
    }

    private static Path getDataPath(MinecraftServer server) {
        return server.getSavePath(WorldSavePath.ROOT).resolve(DATA_FILE);
    }

    public static void loadState(MinecraftServer server) {
        Path dataPath = getDataPath(server);
        if (!Files.exists(dataPath)) {
            eventCompleted = false;
            Cataclysm.LOGGER.info("[EggHunt] No egg hunt save found — starting fresh.");
            return;
        }

        try (BufferedReader reader = Files.newBufferedReader(dataPath)) {
            String line = reader.readLine();
            eventCompleted = Boolean.parseBoolean(line);

            String timerLine = reader.readLine();
            if (timerLine != null && !timerLine.isBlank()) {
                try {
                    winTicks = secondsToTicks(Integer.parseInt(timerLine.trim()));
                } catch (NumberFormatException e) {
                    winTicks = secondsToTicks(DEFAULT_WIN_SECONDS);
                    Cataclysm.LOGGER.warn("[EggHunt] Invalid saved timer value '{}'. Resetting timer to default.",
                            timerLine.trim());
                }
            } else {
                winTicks = secondsToTicks(DEFAULT_WIN_SECONDS);
            }

            // Winner (optional; present only after a hunt has been won).
            String winnerUuidLine = reader.readLine();
            winnerUuid = null;
            if (winnerUuidLine != null && !winnerUuidLine.isBlank()) {
                try {
                    winnerUuid = UUID.fromString(winnerUuidLine.trim());
                } catch (IllegalArgumentException ignored) {
                    Cataclysm.LOGGER.warn("[EggHunt] Invalid saved winner UUID '{}'.", winnerUuidLine.trim());
                }
            }
            String winnerNameLine = reader.readLine();
            winnerName = (winnerNameLine == null || winnerNameLine.isBlank()) ? null : winnerNameLine.trim();

            Cataclysm.LOGGER.info("[EggHunt] Loaded eventCompleted = {}, timerSeconds = {}{}",
                    eventCompleted, getTimerSeconds(),
                    winnerName != null ? ", winner = " + winnerName + " (" + winnerUuid + ")" : "");
        } catch (IOException e) {
            Cataclysm.LOGGER.error("[EggHunt] Failed to load egg hunt state from {}", dataPath, e);
        }
    }

    public static void saveState(MinecraftServer server) {
        Path dataPath = getDataPath(server);
        try {
            Files.createDirectories(dataPath.getParent());
            try (BufferedWriter writer = Files.newBufferedWriter(dataPath)) {
                writer.write(Boolean.toString(eventCompleted));
                writer.newLine();
                writer.write(Integer.toString(getTimerSeconds()));
                writer.newLine();
                writer.write(winnerUuid == null ? "" : winnerUuid.toString());
                writer.newLine();
                writer.write(winnerName == null ? "" : winnerName);
            }
        } catch (IOException e) {
            Cataclysm.LOGGER.error("[EggHunt] Failed to save egg hunt state to {}", dataPath, e);
        }
    }

    public static void addParticipant(ServerPlayerEntity player) {
        if (eventCompleted) {
            player.sendMessage(Text.literal("The Dragon Egg Hunt event has already been completed!").formatted(Formatting.RED), false);
            return;
        }

        if (!participants.add(player.getUuid())) {
            player.sendMessage(Text.literal("You're already in the egg hunt!").formatted(Formatting.YELLOW), false);
            return;
        }

        ServerScoreboard scoreboard = player.getServer().getScoreboard();
        Team team = scoreboard.getTeam(TEAM_NAME);
        if (team == null) {
            team = scoreboard.addTeam(TEAM_NAME);
            team.setColor(Formatting.LIGHT_PURPLE);
        }

        scoreboard.addPlayerToTeam(player.getName().getString(), team);
        player.sendMessage(Text.literal("You're in the egg hunt!").formatted(Formatting.LIGHT_PURPLE), false);

        if (eggTrackerActive) {
            giveEggTracker(player, false);
        }

        Text joinMsg = Text.literal(player.getName().getString() + " has joined the Egg Hunt!").formatted(Formatting.LIGHT_PURPLE, Formatting.ITALIC);
        for (UUID participantUuid : participants) {
            if (participantUuid.equals(player.getUuid())) continue;

            ServerPlayerEntity participant = player.getServer().getPlayerManager().getPlayer(participantUuid);
            if (participant != null) {
                participant.sendMessage(joinMsg, false);
            }
        }
    }

    public static boolean removeParticipant(ServerPlayerEntity player) {
        if (!participants.remove(player.getUuid())) return false;

        ServerScoreboard scoreboard = player.getServer().getScoreboard();
        Team team = scoreboard.getTeam(TEAM_NAME);
        if (team != null) {
            scoreboard.removePlayerFromTeam(player.getName().getString(), team);
        }

        holderBossBar.removePlayer(player);
        spectatorBossBar.removePlayer(player);
        player.removeStatusEffect(StatusEffects.GLOWING);
        player.sendMessage(Text.literal("You have left the Egg Hunt event.").formatted(Formatting.GRAY), false);

        Text leaveMsg = Text.literal(player.getName().getString() + " has left the Egg Hunt.").formatted(Formatting.RED, Formatting.BOLD);
        for (UUID participantUuid : participants) {
            ServerPlayerEntity participant = player.getServer().getPlayerManager().getPlayer(participantUuid);
            if (participant != null) {
                participant.sendMessage(leaveMsg, false);
            }
        }

        return true;
    }

    private static ServerPlayerEntity findEggHolder(MinecraftServer server) {
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (DragonEggTracker.playerIsCarryingEgg(player)) {
                return player;
            }
        }
        return null;
    }

    private static void onTick(MinecraftServer server) {
        pickupMessageCooldowns.replaceAll((uuid, ticks) -> ticks + 1);
        pickupMessageCooldowns.entrySet().removeIf(entry -> entry.getValue() > PICKUP_MESSAGE_COOLDOWN_TICKS);

        if (eventCompleted && showWinner == null) {
            resetRuntime(server);
            return;
        }

        long currentTick = server.getTicks();
        if (eggStateDirty || currentTick >= nextForcedHolderRefreshTick) {
            refreshEggHolder(server);
        }

        ServerPlayerEntity holder = currentHolder != null ? server.getPlayerManager().getPlayer(currentHolder) : null;

        if (!eventCompleted) {
            if (holder != null) {
                tickHolder(server, holder);
            } else {
                holdStartTick = -1L;
                holderBossBar.clearPlayers();
                spectatorBossBar.clearPlayers();
            }
        }

        tickCelebration(server);
    }

    private static void refreshEggHolder(MinecraftServer server) {
        eggStateDirty = false;
        nextForcedHolderRefreshTick = server.getTicks() + FORCED_HOLDER_REFRESH_TICKS;

        ServerPlayerEntity newHolder = findEggHolder(server);
        UUID newHolderUuid = newHolder != null ? newHolder.getUuid() : null;

        if (newHolderUuid != null && newHolderUuid.equals(currentHolder)) {
            return;
        }

        ServerPlayerEntity oldHolder = currentHolder != null ? server.getPlayerManager().getPlayer(currentHolder) : null;
        if (oldHolder != null) {
            oldHolder.removeStatusEffect(StatusEffects.GLOWING);
        }

        currentHolder = newHolderUuid;
        holdStartTick = newHolderUuid != null ? server.getTicks() : -1L;
        lastBossBarUpdateTick = -20L;
        lastGlowRefreshTick = -40L;
        holderBossBar.clearPlayers();
        spectatorBossBar.clearPlayers();

        if (newHolder != null) {
            announceHolderToParticipants(server, newHolder);
        }
    }

    private static void tickHolder(MinecraftServer server, ServerPlayerEntity holder) {
        UUID holderUuid = holder.getUuid();

        if (!DragonEggTracker.playerIsCarryingEgg(holder)) {
            markEggStateDirty(server);
            refreshEggHolder(server);
            return;
        }

        if (!participants.contains(holderUuid)) {
            int ticksSinceLastMsg = pickupMessageCooldowns.getOrDefault(holderUuid, PICKUP_MESSAGE_COOLDOWN_TICKS);
            if (ticksSinceLastMsg >= PICKUP_MESSAGE_COOLDOWN_TICKS) {
                holder.sendMessage(Text.literal("You are not part of the Egg Hunt! Please drop the Dragon Egg!").formatted(Formatting.RED), false);
                pickupMessageCooldowns.put(holderUuid, 0);
            }

            holdStartTick = server.getTicks();
            holder.removeStatusEffect(StatusEffects.GLOWING);
            holderBossBar.clearPlayers();
            spectatorBossBar.clearPlayers();
            return;
        }

        if (holdStartTick < 0L) {
            holdStartTick = server.getTicks();
        }

        long heldTicks = Math.max(0L, server.getTicks() - holdStartTick);

        if (server.getTicks() - lastGlowRefreshTick >= GLOW_REFRESH_INTERVAL_TICKS) {
            holder.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 80, 0, false, false));
            lastGlowRefreshTick = server.getTicks();
        }

        if (server.getTicks() - lastBossBarUpdateTick >= BOSSBAR_UPDATE_INTERVAL_TICKS || heldTicks >= winTicks) {
            updateBossBars(server, holder, heldTicks);
            lastBossBarUpdateTick = server.getTicks();
        }

        if (heldTicks >= winTicks) {
            eventCompleted = true;
            saveState(server);
            announceVictory(server, holder);
        }
    }

    private static void updateBossBars(MinecraftServer server, ServerPlayerEntity holder, long heldTicks) {
        UUID holderUuid = holder.getUuid();
        int secondsLeft = Math.max((int) ((winTicks - heldTicks) / 20L), 0);

        holderBossBar.setName(Text.literal("Holding the Dragon Egg... " + formatTime(secondsLeft)));
        holderBossBar.setPercent(Math.min(heldTicks / (float) winTicks, 1.0F));

        if (!holderBossBar.getPlayers().contains(holder)) {
            holderBossBar.clearPlayers();
            holderBossBar.addPlayer(holder);
        }

        spectatorBossBar.setName(Text.literal(holder.getName().getString() + " has the Dragon Egg! Time left: " + formatTime(secondsLeft)).formatted(Formatting.LIGHT_PURPLE));
        spectatorBossBar.setPercent(Math.max((winTicks - heldTicks) / (float) winTicks, 0.0F));

        for (UUID participantUuid : participants) {
            if (participantUuid.equals(holderUuid)) continue;

            ServerPlayerEntity participant = server.getPlayerManager().getPlayer(participantUuid);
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
        toRemove.forEach(spectatorBossBar::removePlayer);
    }

    private static void tickCelebration(MinecraftServer server) {
        if (showWinner == null) return;

        ServerPlayerEntity winner = server.getPlayerManager().getPlayer(showWinner);
        if (winner == null) {
            showWinner = null;
            resetRuntime(server);
            return;
        }

        if (fireworkDelay > 0) {
            fireworkDelay--;
        } else if (fireworkIndex < FIREWORK_COUNT) {
            spawnFirework(winner);
            fireworkIndex++;
            fireworkDelay = FIREWORK_DELAY_TICKS;
        }

        if (confettiDelay > 0) {
            confettiDelay--;
        } else if (confettiIndex < CONFETTI_COUNT) {
            spawnConfettiBurst(winner);
            confettiIndex++;
            confettiDelay = CONFETTI_DELAY_TICKS;
        }

        if (fireworkIndex >= FIREWORK_COUNT && confettiIndex >= CONFETTI_COUNT) {
            showWinner = null;
            resetRuntime(server);
        }
    }

    private static void announceHolderToParticipants(MinecraftServer server, ServerPlayerEntity holder) {
        Text msg = Text.literal(holder.getName().getString() + " has the Dragon Egg!").formatted(Formatting.BOLD);
        for (UUID participantUuid : participants) {
            ServerPlayerEntity participant = server.getPlayerManager().getPlayer(participantUuid);
            if (participant != null) {
                participant.sendMessage(msg, false);
            }
        }
    }

    private static void announceVictory(MinecraftServer server, ServerPlayerEntity winner) {
        if (showWinner != null) return;

        Text msg = Text.literal(winner.getName().getString() + " has won the Dragon Egg Hunt!").formatted(Formatting.GOLD, Formatting.BOLD);
        server.getPlayerManager().broadcast(msg, false);
        winner.playSound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0F, 1.0F);
        finishEndCompassEvent(server, winner);

        // Record the winner (persisted to egghunt.dat) for later reference.
        winnerUuid = winner.getUuid();
        winnerName = winner.getName().getString();
        Cataclysm.LOGGER.info("[EggHunt] Winner: {} ({})", winnerName, winnerUuid);
        saveState(server);

        showWinner = winner.getUuid();
        fireworkIndex = 0;
        fireworkDelay = 0;
        confettiIndex = 0;
        confettiDelay = 0;
    }

    private static void spawnFirework(ServerPlayerEntity player) {
        ServerWorld world = player.getServerWorld();
        BlockPos pos = player.getBlockPos();
        ItemStack firework = createRandomFirework();

        FireworkRocketEntity rocket = new FireworkRocketEntity(
                world,
                pos.getX() + (RANDOM.nextDouble() - 0.5D) * 6.0D,
                pos.getY() + 1.0D + RANDOM.nextDouble() * 4.0D,
                pos.getZ() + (RANDOM.nextDouble() - 0.5D) * 6.0D,
                firework
        );

        rocket.setVelocity(
                (RANDOM.nextDouble() - 0.5D) * 0.4D,
                0.5D + RANDOM.nextDouble() * 0.7D,
                (RANDOM.nextDouble() - 0.5D) * 0.4D
        );
        world.spawnEntity(rocket);
    }

    private static ItemStack createRandomFirework() {
        ItemStack firework = new ItemStack(Items.FIREWORK_ROCKET);
        NbtCompound fireworksNbt = firework.getOrCreateSubNbt("Fireworks");
        NbtList explosions = new NbtList();
        int explosionCount = 1 + RANDOM.nextInt(3);
        int[] colors = {11743532, 3887386, 14602026, 16711680, 16776960, 255, 10592673, 15790320};

        for (int i = 0; i < explosionCount; i++) {
            NbtCompound explosion = new NbtCompound();

            int colorCount = 1 + RANDOM.nextInt(3);
            int[] chosenColors = new int[colorCount];
            for (int c = 0; c < colorCount; c++) {
                chosenColors[c] = colors[RANDOM.nextInt(colors.length)];
            }

            int fadeCount = RANDOM.nextBoolean() ? 1 + RANDOM.nextInt(2) : 0;
            int[] fadeColors = new int[fadeCount];
            for (int f = 0; f < fadeCount; f++) {
                fadeColors[f] = colors[RANDOM.nextInt(colors.length)];
            }

            explosion.putByte("Type", (byte) RANDOM.nextInt(5));
            explosion.putIntArray("Colors", chosenColors);
            if (fadeColors.length > 0) {
                explosion.putIntArray("FadeColors", fadeColors);
            }
            explosion.putBoolean("Trail", RANDOM.nextBoolean());
            explosion.putBoolean("Flicker", RANDOM.nextBoolean());
            explosions.add(explosion);
        }

        fireworksNbt.putByte("Flight", (byte) (1 + RANDOM.nextInt(2)));
        fireworksNbt.put("Explosions", explosions);
        return firework;
    }

    private static void spawnConfettiBurst(ServerPlayerEntity player) {
        if (BlastCompat.spawnConfettiBombNear(player, RANDOM)) {
            return;
        }

        ServerWorld world = player.getServerWorld();
        double x = player.getX() + (RANDOM.nextDouble() - 0.5D) * 4.0D;
        double y = player.getY() + 1.0D + RANDOM.nextDouble() * 2.0D;
        double z = player.getZ() + (RANDOM.nextDouble() - 0.5D) * 4.0D;

        world.spawnParticles(ParticleTypes.FIREWORK, x, y, z, 20, 0.9D, 0.9D, 0.9D, 0.05D);
        world.spawnParticles(ParticleTypes.HAPPY_VILLAGER, x, y, z, 25, 0.9D, 0.9D, 0.9D, 0.08D);
    }

    public static void resetEvent(MinecraftServer server) {
        eventCompleted = false;
        winnerUuid = null;
        winnerName = null;
        removeEggTrackersFromOnlinePlayers(server);
        resetRuntime(server);
        saveState(server);
    }


    private static void giveEggTrackerToParticipants(MinecraftServer server) {
        for (UUID participantUuid : participants) {
            ServerPlayerEntity participant = server.getPlayerManager().getPlayer(participantUuid);
            if (participant != null) {
                giveEggTracker(participant, false);
            }
        }
    }

    private static void finishEndCompassEvent(MinecraftServer server, ServerPlayerEntity winner) {
        removeEggTrackersFromOnlinePlayers(server);
        eggTrackerActive = false;
        giveEggTracker(winner, true);
    }

    private static void removeEggTrackersFromOnlinePlayers(MinecraftServer server) {
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            removeEggTrackers(player);
        }
    }

    private static void removeEggTrackers(ServerPlayerEntity player) {
        for (int i = 0; i < player.getInventory().size(); i++) {
            ItemStack stack = player.getInventory().getStack(i);
            if (isEggTracker(stack)) {
                player.getInventory().setStack(i, ItemStack.EMPTY);
            }
        }

        if (player.currentScreenHandler != null && isEggTracker(player.currentScreenHandler.getCursorStack())) {
            player.currentScreenHandler.setCursorStack(ItemStack.EMPTY);
        }

        player.getInventory().markDirty();
    }

    private static void giveEggTracker(ServerPlayerEntity player, boolean winnerCompass) {
        if (!winnerCompass && hasEggTracker(player)) return;

        ItemStack compass = new ItemStack(EggHunt.EGG_TRACKER);
        compass.setCustomName(
                winnerCompass
                        ? Text.literal("Egg Tracker").formatted(Formatting.GOLD, Formatting.BOLD)
                        : Text.literal("Egg Tracker").formatted(Formatting.LIGHT_PURPLE)
        );

        if (winnerCompass) {
            // Mark the winner's trophy compass so cleanup never strips it. It's a
            // plain keepsake item after this — never re-granted, so moving it to a
            // chest and relogging leaves it there instead of it reappearing.
            compass.getOrCreateNbt().putBoolean(WINNER_COMPASS_KEY, true);
        }

        if (!player.getInventory().insertStack(compass)) {
            player.dropItem(compass, false);
        }
    }

    private static boolean isWinnerCompass(ItemStack stack) {
        return isEggTracker(stack) && stack.getNbt() != null && stack.getNbt().getBoolean(WINNER_COMPASS_KEY);
    }

    /** Removes normal trackers but leaves a winner's trophy compass in place. */
    private static void removeNonWinnerEggTrackers(ServerPlayerEntity player) {
        for (int i = 0; i < player.getInventory().size(); i++) {
            ItemStack stack = player.getInventory().getStack(i);
            if (isEggTracker(stack) && !isWinnerCompass(stack)) {
                player.getInventory().setStack(i, ItemStack.EMPTY);
            }
        }

        if (player.currentScreenHandler != null) {
            ItemStack cursor = player.currentScreenHandler.getCursorStack();
            if (isEggTracker(cursor) && !isWinnerCompass(cursor)) {
                player.currentScreenHandler.setCursorStack(ItemStack.EMPTY);
            }
        }

        player.getInventory().markDirty();
    }

    private static boolean hasEggTracker(ServerPlayerEntity player) {
        for (int i = 0; i < player.getInventory().size(); i++) {
            if (isEggTracker(player.getInventory().getStack(i))) {
                return true;
            }
        }

        return player.currentScreenHandler != null && isEggTracker(player.currentScreenHandler.getCursorStack());
    }

    private static boolean isEggTracker(ItemStack stack) {
        return !stack.isEmpty() && stack.isOf(EggHunt.EGG_TRACKER);
    }

    private static void resetRuntime(MinecraftServer server) {
        currentHolder = null;
        holdStartTick = -1L;
        eggStateDirty = true;
        nextForcedHolderRefreshTick = 0L;
        lastBossBarUpdateTick = -20L;
        lastGlowRefreshTick = -40L;
        eggTrackerActive = false;
        participants.clear();
        holderBossBar.clearPlayers();
        spectatorBossBar.clearPlayers();
        pickupMessageCooldowns.clear();

        Team team = server.getScoreboard().getTeam(TEAM_NAME);
        if (team != null) {
            server.getScoreboard().removeTeam(team);
        }
    }

    private static String formatTime(int totalSeconds) {
        int mins = totalSeconds / 60;
        int secs = totalSeconds % 60;
        return mins > 0 ? String.format("%d:%02d", mins, secs) : String.format("0:%02d", secs);
    }
}
