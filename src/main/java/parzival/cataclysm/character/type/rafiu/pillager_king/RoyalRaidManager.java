package parzival.cataclysm.character.type.rafiu.pillager_king;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityData;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.ai.pathing.Path;
import net.minecraft.entity.mob.EvokerEntity;
import net.minecraft.entity.mob.IllusionerEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.WitchEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;
import parzival.cataclysm.character.type.rafiu.pillager_king.raidhorn.RaidHornTier;
import parzival.cataclysm.character.type.rafiu.pillager_king.tiers.DiamondRoyalRaidTierLogic;
import parzival.cataclysm.character.type.rafiu.pillager_king.tiers.GoldRoyalRaidTierLogic;
import parzival.cataclysm.character.type.rafiu.pillager_king.tiers.NetheriteRoyalRaidTierLogic;
import parzival.cataclysm.character.type.rafiu.pillager_king.tiers.RoyalRaidTierLogic;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class RoyalRaidManager {
    private static final Map<RegistryKey<World>, List<RoyalRaidInstance>> ACTIVE_RAIDS = new HashMap<>();
    private static final Map<RaidHornTier, RoyalRaidTierLogic> TIER_LOGIC = createTierLogicMap();

    private static final int RAID_BLOCK_RADIUS = 120;
    private static final int BOSSBAR_RADIUS = 128;
    private static final int TARGET_REFRESH_INTERVAL = 15;
    private static final double TARGET_RADIUS = 56.0D;
    private static final double PLAYER_COUNT_RADIUS = 72.0D;

    private RoyalRaidManager() {
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(RoyalRaidManager::onServerTick);
    }

    public static void clearAllRaids() {
        for (List<RoyalRaidInstance> raids : ACTIVE_RAIDS.values()) {
            for (RoyalRaidInstance raid : raids) {
                raid.getBossBar().clearPlayers();
                raid.finish();
            }
        }
        ACTIVE_RAIDS.clear();
    }

    public static boolean startRaid(ServerWorld world, BlockPos center, UUID ownerUuid, RaidHornTier tier) {
        if (hasRaidNear(world, center)) {
            return false;
        }

        RaidCallProfile profile = RaidCallProfile.forTier(tier);
        RoyalRaidInstance raid = new RoyalRaidInstance(
                world.getRegistryKey(),
                center,
                ownerUuid,
                tier,
                profile,
                profile.getInitialDelayTicks()
        );

        ACTIVE_RAIDS.computeIfAbsent(world.getRegistryKey(), key -> new ArrayList<>()).add(raid);

        RoyalRaidTierLogic logic = getTierLogic(tier);

        broadcastToNearbyPlayers(
                world,
                center,
                Text.literal(profile.getSiegeName() + " is gathering...")
                        .formatted(tier.getFormatting(), Formatting.BOLD)
        );

        world.playSound(
                null,
                center,
                SoundEvents.EVENT_RAID_HORN.value(),
                SoundCategory.HOSTILE,
                1.6F,
                logic.getGatheringHornPitch()
        );

        return true;
    }

    private static Map<RaidHornTier, RoyalRaidTierLogic> createTierLogicMap() {
        EnumMap<RaidHornTier, RoyalRaidTierLogic> map = new EnumMap<>(RaidHornTier.class);
        map.put(RaidHornTier.GOLD, new GoldRoyalRaidTierLogic());
        map.put(RaidHornTier.DIAMOND, new DiamondRoyalRaidTierLogic());
        map.put(RaidHornTier.NETHERITE, new NetheriteRoyalRaidTierLogic());
        return map;
    }

    private static RoyalRaidTierLogic getTierLogic(RaidHornTier tier) {
        RoyalRaidTierLogic logic = TIER_LOGIC.get(tier);
        if (logic == null) {
            throw new IllegalStateException("No raid tier logic registered for " + tier);
        }
        return logic;
    }

    private static void onServerTick(MinecraftServer server) {
        Iterator<Map.Entry<RegistryKey<World>, List<RoyalRaidInstance>>> worldIterator = ACTIVE_RAIDS.entrySet().iterator();

        while (worldIterator.hasNext()) {
            Map.Entry<RegistryKey<World>, List<RoyalRaidInstance>> entry = worldIterator.next();
            ServerWorld world = server.getWorld(entry.getKey());

            if (world == null) {
                worldIterator.remove();
                continue;
            }

            List<RoyalRaidInstance> raids = entry.getValue();
            Iterator<RoyalRaidInstance> raidIterator = raids.iterator();

            while (raidIterator.hasNext()) {
                RoyalRaidInstance raid = raidIterator.next();
                tickRaid(world, raid);

                if (raid.isFinished()) {
                    raid.getBossBar().clearPlayers();
                    raidIterator.remove();
                }
            }

            if (raids.isEmpty()) {
                worldIterator.remove();
            }
        }
    }

    private static void tickRaid(ServerWorld world, RoyalRaidInstance raid) {
        syncBossBarPlayers(world, raid);
        cleanupDeadSiegeMobs(world, raid);

        if (world.getTime() % TARGET_REFRESH_INTERVAL == 0L) {
            retargetSiegeUnits(world, raid);
        }

        if (raid.hasActiveSiegeMobs()) {
            tickSpellcasterPressure(world, raid);
            updateWaveBossBar(raid);
            return;
        }

        if (raid.getCurrentWave() >= raid.getMaxWaves()) {
            finishRaid(world, raid);
            return;
        }

        if (raid.getTicksUntilNextWave() > 0) {
            raid.decrementTicksUntilNextWave();
            updateCountdownBossBar(raid);

            if (raid.getTicksUntilNextWave() == 0) {
                spawnNextWave(world, raid);
            }
            return;
        }

        spawnNextWave(world, raid);
    }

    private static void spawnNextWave(ServerWorld world, RoyalRaidInstance raid) {
        raid.clearSiegeMobs();
        raid.incrementWave();
        raid.resetSpellReinforcementsUsed();
        raid.setSpellReinforcementCooldown(getTierLogic(raid.getTier()).getReinforcementCooldownTicks());

        int nearbyPlayers = getNearbyActivePlayerCount(world, raid.getCenter());
        int spawned = spawnWaveEntries(world, raid, raid.getProfile().getWaveEntries(raid.getCurrentWave()), nearbyPlayers);

        if (spawned <= 0) {
            raid.finish();
            return;
        }

        raid.setCurrentWaveSpawnCount(spawned);
        raid.setTicksUntilNextWave(raid.getProfile().getBetweenWaveDelayTicks());

        raid.getBossBar().setName(
                Text.literal(raid.getProfile().getSiegeName() + " - Wave " + raid.getCurrentWave() + " - " + raid.getProfile().getWaveName(raid.getCurrentWave()))
                        .formatted(raid.getTier().getFormatting(), Formatting.BOLD)
        );
        raid.getBossBar().setPercent(1.0F);

        broadcastToNearbyPlayers(
                world,
                raid.getCenter(),
                Text.literal("Wave " + raid.getCurrentWave() + ": " + raid.getProfile().getWaveName(raid.getCurrentWave()))
                        .formatted(raid.getTier().getFormatting(), Formatting.BOLD)
        );

        world.playSound(
                null,
                raid.getCenter(),
                SoundEvents.EVENT_RAID_HORN.value(),
                SoundCategory.HOSTILE,
                1.8F,
                getTierLogic(raid.getTier()).getWaveHornPitch(raid.getCurrentWave())
        );

        retargetSiegeUnits(world, raid);
    }

    private static int spawnWaveEntries(ServerWorld world, RoyalRaidInstance raid, List<RaidCallEntityEntry> entries, int nearbyPlayers) {
        int spawned = 0;
        RoyalRaidTierLogic logic = getTierLogic(raid.getTier());
        double playerScale = logic.getPlayerScale(nearbyPlayers);

        for (RaidCallEntityEntry entry : entries) {
            int spawnCount = entry.boss()
                    ? entry.count()
                    : entry.elite()
                    ? scaledCount(entry.count(), 1.0D + ((playerScale - 1.0D) * 0.65D))
                    : scaledCount(entry.count(), playerScale);

            for (int i = 0; i < spawnCount; i++) {
                double angle = ((Math.PI * 2.0D) / Math.max(spawnCount, 1)) * i + (world.random.nextDouble() * 0.35D);
                BlockPos spawnPos = findSpawnPositionAround(world, raid.getCenter(), raid.getTier(), angle);

                MobEntity mob = createMob(world, entry.entityType(), spawnPos);
                if (mob == null) {
                    continue;
                }

                mob.refreshPositionAndAngles(
                        spawnPos.getX() + 0.5D,
                        spawnPos.getY(),
                        spawnPos.getZ() + 0.5D,
                        world.random.nextFloat() * 360.0F,
                        0.0F
                );

                logic.prepareSiegeMob(mob, raid.getCurrentWave(), nearbyPlayers, entry);

                if (!world.spawnEntity(mob)) {
                    continue;
                }

                spawnSummonPoof(world, spawnPos);
                raid.addSiegeMob(mob.getUuid());
                spawned++;
            }
        }

        return spawned;
    }

    private static MobEntity createMob(ServerWorld world, net.minecraft.entity.EntityType<? extends MobEntity> entityType, BlockPos pos) {
        MobEntity mob = entityType.create(world);
        if (mob == null) {
            return null;
        }

        mob.initialize(
                world,
                world.getLocalDifficulty(pos),
                SpawnReason.EVENT,
                (EntityData) null,
                null
        );
        mob.setPersistent();
        return mob;
    }

    private static void retargetSiegeUnits(ServerWorld world, RoyalRaidInstance raid) {
        for (UUID uuid : raid.getSiegeMobUuids()) {
            Entity entity = world.getEntity(uuid);

            if (!(entity instanceof MobEntity mob) || !mob.isAlive()) {
                continue;
            }

            LivingEntity target = findPriorityTarget(world, raid, mob);
            if (target != null) {
                mob.setTarget(target);
            } else {
                mob.setTarget(null);
                mob.getNavigation().stop();
            }
        }
    }

    private static LivingEntity findPriorityTarget(ServerWorld world, RoyalRaidInstance raid, MobEntity mob) {
        Box searchBox = mob.getBoundingBox().expand(TARGET_RADIUS);

        List<LivingEntity> candidates = world.getEntitiesByClass(
                LivingEntity.class,
                searchBox,
                candidate -> isValidSiegeTarget(raid, mob, candidate)
        );

        LivingEntity ownerTarget = null;
        LivingEntity bestPlayer = null;
        LivingEntity bestVillager = null;
        LivingEntity bestOther = null;

        double bestOwnerDistance = Double.MAX_VALUE;
        double bestPlayerDistance = Double.MAX_VALUE;
        double bestVillagerDistance = Double.MAX_VALUE;
        double bestOtherDistance = Double.MAX_VALUE;

        for (LivingEntity candidate : candidates) {
            if (!isReachableTarget(mob, candidate)) {
                continue;
            }

            double distance = mob.squaredDistanceTo(candidate);

            if (candidate.getUuid().equals(raid.getOwnerUuid())) {
                if (distance < bestOwnerDistance) {
                    bestOwnerDistance = distance;
                    ownerTarget = candidate;
                }
                continue;
            }

            if (candidate instanceof ServerPlayerEntity) {
                if (distance < bestPlayerDistance) {
                    bestPlayerDistance = distance;
                    bestPlayer = candidate;
                }
            } else if (candidate instanceof VillagerEntity) {
                if (distance < bestVillagerDistance) {
                    bestVillagerDistance = distance;
                    bestVillager = candidate;
                }
            } else {
                if (distance < bestOtherDistance) {
                    bestOtherDistance = distance;
                    bestOther = candidate;
                }
            }
        }

        if (ownerTarget != null) {
            return ownerTarget;
        }

        if (bestPlayer != null) {
            return bestPlayer;
        }

        if (bestVillager != null) {
            return bestVillager;
        }

        return bestOther;
    }

    private static boolean isValidSiegeTarget(RoyalRaidInstance raid, MobEntity attacker, LivingEntity candidate) {
        if (candidate == null || !candidate.isAlive() || candidate == attacker || !candidate.canTakeDamage()) {
            return false;
        }

        if (raid.getSiegeMobUuids().contains(candidate.getUuid())) {
            return false;
        }

        if (candidate instanceof RaiderEntity) {
            return false;
        }

        if (candidate instanceof ServerPlayerEntity player) {
            return !player.isCreative() && !player.isSpectator();
        }

        return true;
    }

    private static boolean isReachableTarget(MobEntity attacker, LivingEntity candidate) {
        if (attacker instanceof net.minecraft.entity.mob.VexEntity) {
            return Math.abs(attacker.getY() - candidate.getY()) <= 24.0D;
        }

        if (Math.abs(attacker.getY() - candidate.getY()) > 6.0D) {
            return false;
        }

        if (attacker.canSee(candidate)) {
            return true;
        }

        Path path = attacker.getNavigation().findPathTo(candidate, 0);
        return path != null;
    }

    private static void tickSpellcasterPressure(ServerWorld world, RoyalRaidInstance raid) {
        int maxReinforcements = raid.getProfile().getMaxSpellReinforcementsForWave(raid.getCurrentWave());
        if (maxReinforcements <= 0 || raid.getSpellReinforcementsUsed() >= maxReinforcements) {
            return;
        }

        if (raid.getSpellReinforcementCooldown() > 0) {
            raid.decrementSpellReinforcementCooldown();
            return;
        }

        List<MobEntity> anchors = getLivingSpellcasterAnchors(world, raid);
        if (anchors.isEmpty()) {
            raid.setSpellReinforcementCooldown(80);
            return;
        }

        MobEntity anchor = anchors.get(world.random.nextInt(anchors.size()));
        int nearbyPlayers = getNearbyActivePlayerCount(world, raid.getCenter());
        int count = raid.getProfile().getReinforcementCountForWave(raid.getCurrentWave(), nearbyPlayers);

        int spawned = spawnMobsAroundAnchor(
                world,
                raid,
                anchor.getBlockPos(),
                raid.getProfile().getReinforcementEntityType(),
                count,
                nearbyPlayers
        );

        if (spawned > 0) {
            raid.addToCurrentWaveSpawnCount(spawned);
            raid.incrementSpellReinforcementsUsed();
            raid.setSpellReinforcementCooldown(getTierLogic(raid.getTier()).getReinforcementCooldownTicks());

            world.playSound(
                    null,
                    anchor.getBlockPos(),
                    SoundEvents.ENTITY_ILLUSIONER_MIRROR_MOVE,
                    SoundCategory.HOSTILE,
                    1.2F,
                    0.9F
            );
        } else {
            raid.setSpellReinforcementCooldown(80);
        }
    }

    private static List<MobEntity> getLivingSpellcasterAnchors(ServerWorld world, RoyalRaidInstance raid) {
        List<MobEntity> anchors = new ArrayList<>();

        for (UUID uuid : raid.getSiegeMobUuids()) {
            Entity entity = world.getEntity(uuid);

            if (!(entity instanceof MobEntity mob) || !mob.isAlive()) {
                continue;
            }

            if (mob instanceof IllusionerEntity || mob instanceof EvokerEntity || mob instanceof WitchEntity) {
                anchors.add(mob);
            }
        }

        return anchors;
    }

    private static int spawnMobsAroundAnchor(ServerWorld world,
                                             RoyalRaidInstance raid,
                                             BlockPos anchorPos,
                                             net.minecraft.entity.EntityType<? extends MobEntity> entityType,
                                             int count,
                                             int nearbyPlayers) {
        int spawned = 0;
        RoyalRaidTierLogic logic = getTierLogic(raid.getTier());

        for (int i = 0; i < count; i++) {
            double angle = world.random.nextDouble() * Math.PI * 2.0D;
            double radius = 2.0D + world.random.nextDouble() * 2.5D;

            int x = MathHelper.floor(anchorPos.getX() + 0.5D + Math.cos(angle) * radius);
            int z = MathHelper.floor(anchorPos.getZ() + 0.5D + Math.sin(angle) * radius);
            int y = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);

            BlockPos spawnPos = new BlockPos(x, y, z);
            MobEntity mob = createMob(world, entityType, spawnPos);

            if (mob == null) {
                continue;
            }

            mob.refreshPositionAndAngles(
                    spawnPos.getX() + 0.5D,
                    spawnPos.getY(),
                    spawnPos.getZ() + 0.5D,
                    world.random.nextFloat() * 360.0F,
                    0.0F
            );

            RaidCallEntityEntry reinforcementEntry = new RaidCallEntityEntry(entityType, null, 1, true, false);
            logic.prepareSiegeMob(mob, raid.getCurrentWave(), nearbyPlayers, reinforcementEntry);

            if (!world.spawnEntity(mob)) {
                continue;
            }

            spawnSummonPoof(world, spawnPos);
            raid.addSiegeMob(mob.getUuid());
            spawned++;
        }

        return spawned;
    }

    private static void cleanupDeadSiegeMobs(ServerWorld world, RoyalRaidInstance raid) {
        Iterator<UUID> iterator = raid.getSiegeMobUuids().iterator();

        while (iterator.hasNext()) {
            UUID uuid = iterator.next();
            Entity entity = world.getEntity(uuid);

            if (!(entity instanceof LivingEntity living) || !living.isAlive()) {
                iterator.remove();
            }
        }
    }

    private static void updateCountdownBossBar(RoyalRaidInstance raid) {
        float totalDelay = raid.getCurrentWave() == 0
                ? raid.getProfile().getInitialDelayTicks()
                : raid.getProfile().getBetweenWaveDelayTicks();
        float elapsed = totalDelay - raid.getTicksUntilNextWave();
        float percent = MathHelper.clamp(elapsed / totalDelay, 0.0F, 1.0F);

        raid.getBossBar().setName(
                Text.literal(raid.getProfile().getSiegeName() + " - Next: " + raid.getProfile().getWaveName(Math.min(raid.getCurrentWave() + 1, raid.getMaxWaves())))
                        .formatted(raid.getTier().getFormatting(), Formatting.BOLD)
        );
        raid.getBossBar().setPercent(percent);
    }

    private static void updateWaveBossBar(RoyalRaidInstance raid) {
        int alive = raid.getRemainingSiegeMobs();
        int total = Math.max(raid.getCurrentWaveSpawnCount(), 1);
        float percent = MathHelper.clamp((float) alive / (float) total, 0.0F, 1.0F);

        raid.getBossBar().setName(
                Text.literal(raid.getProfile().getSiegeName() + " - Wave " + raid.getCurrentWave() + " - " + raid.getProfile().getWaveName(raid.getCurrentWave()))
                        .formatted(raid.getTier().getFormatting(), Formatting.BOLD)
        );
        raid.getBossBar().setPercent(percent);
    }

    private static void finishRaid(ServerWorld world, RoyalRaidInstance raid) {
        raid.getBossBar().setName(
                Text.literal(raid.getProfile().getSiegeName() + " - Broken")
                        .formatted(Formatting.GOLD, Formatting.BOLD)
        );
        raid.getBossBar().setPercent(1.0F);

        broadcastToNearbyPlayers(
                world,
                raid.getCenter(),
                Text.literal("The " + raid.getProfile().getSiegeName() + " has been broken.")
                        .formatted(Formatting.GOLD, Formatting.BOLD)
        );

        world.playSound(
                null,
                raid.getCenter(),
                SoundEvents.ENTITY_PLAYER_LEVELUP,
                SoundCategory.PLAYERS,
                1.15F,
                0.8F
        );

        raid.finish();
    }

    private static void syncBossBarPlayers(ServerWorld world, RoyalRaidInstance raid) {
        double centerX = raid.getCenter().getX() + 0.5D;
        double centerY = raid.getCenter().getY() + 0.5D;
        double centerZ = raid.getCenter().getZ() + 0.5D;
        double maxDistanceSq = (double) BOSSBAR_RADIUS * BOSSBAR_RADIUS;

        for (ServerPlayerEntity player : world.getPlayers()) {
            if (!player.isCreative() && !player.isSpectator() && player.squaredDistanceTo(centerX, centerY, centerZ) <= maxDistanceSq) {
                raid.getBossBar().addPlayer(player);
            }
        }

        List<ServerPlayerEntity> currentPlayers = new ArrayList<>(raid.getBossBar().getPlayers());
        for (ServerPlayerEntity player : currentPlayers) {
            if (player.getWorld() != world || player.squaredDistanceTo(centerX, centerY, centerZ) > maxDistanceSq) {
                raid.getBossBar().removePlayer(player);
            }
        }
    }

    private static void broadcastToNearbyPlayers(ServerWorld world, BlockPos center, Text message) {
        double centerX = center.getX() + 0.5D;
        double centerY = center.getY() + 0.5D;
        double centerZ = center.getZ() + 0.5D;
        double maxDistanceSq = (double) BOSSBAR_RADIUS * BOSSBAR_RADIUS;

        for (ServerPlayerEntity player : world.getPlayers()) {
            if (player.squaredDistanceTo(centerX, centerY, centerZ) <= maxDistanceSq) {
                player.sendMessage(message, false);
            }
        }
    }

    private static int getNearbyActivePlayerCount(ServerWorld world, BlockPos center) {
        double centerX = center.getX() + 0.5D;
        double centerY = center.getY() + 0.5D;
        double centerZ = center.getZ() + 0.5D;
        double maxDistanceSq = PLAYER_COUNT_RADIUS * PLAYER_COUNT_RADIUS;
        int count = 0;

        for (ServerPlayerEntity player : world.getPlayers()) {
            if (!player.isCreative() && !player.isSpectator() && player.squaredDistanceTo(centerX, centerY, centerZ) <= maxDistanceSq) {
                count++;
            }
        }

        return Math.max(count, 1);
    }

    private static int scaledCount(int base, double scale) {
        return Math.max(1, (int) Math.ceil(base * scale));
    }

    private static boolean hasRaidNear(ServerWorld world, BlockPos center) {
        List<RoyalRaidInstance> raids = ACTIVE_RAIDS.get(world.getRegistryKey());

        if (raids == null || raids.isEmpty()) {
            return false;
        }

        double maxDistanceSq = (double) RAID_BLOCK_RADIUS * RAID_BLOCK_RADIUS;

        for (RoyalRaidInstance raid : raids) {
            if (raid.getCenter().getSquaredDistance(center) <= maxDistanceSq) {
                return true;
            }
        }

        return false;
    }

    private static BlockPos findSpawnPositionAround(ServerWorld world, BlockPos center, RaidHornTier tier, double angle) {
        for (int attempt = 0; attempt < 16; attempt++) {
            int radius = MathHelper.nextInt(world.random, tier.getMinSpawnRadius(), tier.getMaxSpawnRadius());
            double usedAngle = angle + (world.random.nextDouble() * 0.45D);
            int x = center.getX() + (int) Math.round(Math.cos(usedAngle) * radius);
            int z = center.getZ() + (int) Math.round(Math.sin(usedAngle) * radius);
            int y = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos candidate = new BlockPos(x, y, z);

            if (isValidSpawnSurface(world, candidate)) {
                return candidate;
            }
        }

        return center.up();
    }

    private static boolean isValidSpawnSurface(ServerWorld world, BlockPos pos) {
        BlockPos ground = pos.down();
        return !world.getBlockState(ground).isAir()
                && world.getBlockState(pos).isAir()
                && world.getBlockState(pos.up()).isAir();
    }

    private static void spawnSummonPoof(ServerWorld world, BlockPos pos) {
        double x = pos.getX() + 0.5D;
        double y = pos.getY() + 0.5D;
        double z = pos.getZ() + 0.5D;

        world.spawnParticles(net.minecraft.particle.ParticleTypes.LARGE_SMOKE, x, y, z, 24, 0.45D, 0.55D, 0.45D, 0.04D);
        world.spawnParticles(net.minecraft.particle.ParticleTypes.CLOUD, x, y, z, 18, 0.30D, 0.24D, 0.30D, 0.03D);
        world.spawnParticles(net.minecraft.particle.ParticleTypes.SMOKE, x, y, z, 16, 0.26D, 0.32D, 0.26D, 0.02D);

        world.playSound(
                null,
                pos,
                SoundEvents.ENTITY_EVOKER_PREPARE_SUMMON,
                SoundCategory.HOSTILE,
                1.0F,
                1.0F
        );
    }
}