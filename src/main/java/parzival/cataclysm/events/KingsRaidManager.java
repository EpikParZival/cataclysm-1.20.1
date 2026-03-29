package parzival.cataclysm.events;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityData;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.ai.pathing.Path;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.EvokerEntity;
import net.minecraft.entity.mob.IllusionerEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.PillagerEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.entity.mob.RavagerEntity;
import net.minecraft.entity.mob.VexEntity;
import net.minecraft.entity.mob.VindicatorEntity;
import net.minecraft.entity.mob.WitchEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class KingsRaidManager {
    private static final Map<RegistryKey<World>, List<KingsRaidInstance>> ACTIVE_RAIDS = new HashMap<>();

    private static final int MAX_WAVES = 5;
    private static final int INITIAL_DELAY_TICKS = 70;
    private static final int BETWEEN_WAVE_DELAY_TICKS = 90;
    private static final int RAID_BLOCK_RADIUS = 120;
    private static final int BOSSBAR_RADIUS = 128;
    private static final int TARGET_REFRESH_INTERVAL = 15;
    private static final double TARGET_RADIUS = 56.0D;
    private static final double PLAYER_COUNT_RADIUS = 72.0D;

    private KingsRaidManager() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(KingsRaidManager::onServerTick);
    }

    public static boolean startRaid(ServerWorld world, BlockPos center, UUID ownerUuid) {
        if (hasRaidNear(world, center)) {
            return false;
        }

        KingsRaidInstance raid = new KingsRaidInstance(world.getRegistryKey(), center, ownerUuid, MAX_WAVES, INITIAL_DELAY_TICKS);
        ACTIVE_RAIDS.computeIfAbsent(world.getRegistryKey(), key -> new ArrayList<>()).add(raid);

        broadcastToNearbyPlayers(
                world,
                center,
                Text.literal("A King's Siege is gathering...")
                        .formatted(Formatting.DARK_RED, Formatting.BOLD)
        );

        world.playSound(
                null,
                center,
                SoundEvents.EVENT_RAID_HORN.value(),
                SoundCategory.HOSTILE,
                1.6F,
                0.75F
        );

        return true;
    }

    public static void clearAllRaids() {
        for (List<KingsRaidInstance> raids : ACTIVE_RAIDS.values()) {
            for (KingsRaidInstance raid : raids) {
                raid.getBossBar().clearPlayers();
                raid.finish();
            }
        }
        ACTIVE_RAIDS.clear();
    }

    private static void onServerTick(MinecraftServer server) {
        Iterator<Map.Entry<RegistryKey<World>, List<KingsRaidInstance>>> worldIterator = ACTIVE_RAIDS.entrySet().iterator();

        while (worldIterator.hasNext()) {
            Map.Entry<RegistryKey<World>, List<KingsRaidInstance>> entry = worldIterator.next();
            ServerWorld world = server.getWorld(entry.getKey());

            if (world == null) {
                worldIterator.remove();
                continue;
            }

            List<KingsRaidInstance> raids = entry.getValue();
            Iterator<KingsRaidInstance> raidIterator = raids.iterator();

            while (raidIterator.hasNext()) {
                KingsRaidInstance raid = raidIterator.next();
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

    private static void tickRaid(ServerWorld world, KingsRaidInstance raid) {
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

    private static void spawnNextWave(ServerWorld world, KingsRaidInstance raid) {
        raid.clearSiegeMobs();
        raid.incrementWave();
        raid.setSpellReinforcementCooldown(160);
        raid.resetSpellReinforcementsUsed();

        int nearbyPlayers = getNearbyActivePlayerCount(world, raid.getCenter());
        double scale = getPlayerScale(nearbyPlayers);

        int spawned = switch (raid.getCurrentWave()) {
            case 1 -> spawnWaveOne(world, raid, nearbyPlayers, scale);
            case 2 -> spawnWaveTwo(world, raid, nearbyPlayers, scale);
            case 3 -> spawnWaveThree(world, raid, nearbyPlayers, scale);
            case 4 -> spawnWaveFour(world, raid, nearbyPlayers, scale);
            default -> spawnWaveFive(world, raid, nearbyPlayers, scale);
        };

        if (spawned <= 0) {
            raid.finish();
            return;
        }

        raid.setCurrentWaveSpawnCount(spawned);
        raid.setTicksUntilNextWave(BETWEEN_WAVE_DELAY_TICKS);

        raid.getBossBar().setName(
                Text.literal("King's Siege - Wave " + raid.getCurrentWave() + " - " + getWaveName(raid.getCurrentWave()))
                        .formatted(Formatting.RED, Formatting.BOLD)
        );
        raid.getBossBar().setPercent(1.0F);

        broadcastToNearbyPlayers(
                world,
                raid.getCenter(),
                Text.literal("Wave " + raid.getCurrentWave() + ": " + getWaveName(raid.getCurrentWave()))
                        .formatted(Formatting.RED, Formatting.BOLD)
        );

        world.playSound(
                null,
                raid.getCenter(),
                SoundEvents.EVENT_RAID_HORN.value(),
                SoundCategory.HOSTILE,
                1.8F,
                Math.max(0.55F, 0.95F - (raid.getCurrentWave() * 0.06F))
        );

        retargetSiegeUnits(world, raid);
    }

    private static int spawnWaveOne(ServerWorld world, KingsRaidInstance raid, int nearbyPlayers, double scale) {
        int spawned = 0;
        spawned += spawnMobsInRing(world, raid, net.minecraft.entity.EntityType.PILLAGER, scaledCount(6, scale), 9.0D, nearbyPlayers);
        spawned += spawnMobsInRing(world, raid, net.minecraft.entity.EntityType.VINDICATOR, scaledCount(2, scale * 0.75D), 7.0D, nearbyPlayers);
        spawned += spawnMobsInRing(world, raid, net.minecraft.entity.EntityType.WITCH, 1 + (nearbyPlayers >= 3 ? 1 : 0), 6.0D, nearbyPlayers);
        return spawned;
    }

    private static int spawnWaveTwo(ServerWorld world, KingsRaidInstance raid, int nearbyPlayers, double scale) {
        int spawned = 0;
        spawned += spawnMobsInRing(world, raid, net.minecraft.entity.EntityType.PILLAGER, scaledCount(6, scale), 9.5D, nearbyPlayers);
        spawned += spawnMobsInRing(world, raid, net.minecraft.entity.EntityType.VINDICATOR, scaledCount(3, scale * 0.9D), 7.2D, nearbyPlayers);
        spawned += spawnMobsInRing(world, raid, net.minecraft.entity.EntityType.WITCH, 1 + (nearbyPlayers >= 2 ? 1 : 0), 6.3D, nearbyPlayers);
        spawned += spawnMobsInRing(world, raid, net.minecraft.entity.EntityType.RAVAGER, 1 + (nearbyPlayers >= 4 ? 1 : 0), 8.0D, nearbyPlayers);
        return spawned;
    }

    private static int spawnWaveThree(ServerWorld world, KingsRaidInstance raid, int nearbyPlayers, double scale) {
        int spawned = 0;
        spawned += spawnMobsInRing(world, raid, net.minecraft.entity.EntityType.PILLAGER, scaledCount(6, scale), 10.0D, nearbyPlayers);
        spawned += spawnMobsInRing(world, raid, net.minecraft.entity.EntityType.VINDICATOR, scaledCount(3, scale), 7.4D, nearbyPlayers);
        spawned += spawnMobsInRing(world, raid, net.minecraft.entity.EntityType.WITCH, 2 + (nearbyPlayers >= 3 ? 1 : 0), 6.5D, nearbyPlayers);
        spawned += spawnMobsInRing(world, raid, net.minecraft.entity.EntityType.EVOKER, 1 + (nearbyPlayers >= 4 ? 1 : 0), 5.8D, nearbyPlayers);
        spawned += spawnMobsInRing(world, raid, net.minecraft.entity.EntityType.ILLUSIONER, 1, 5.0D, nearbyPlayers);
        spawned += spawnMobsInRing(world, raid, net.minecraft.entity.EntityType.VEX, scaledCount(4, scale * 0.85D), 4.6D, nearbyPlayers);
        return spawned;
    }

    private static int spawnWaveFour(ServerWorld world, KingsRaidInstance raid, int nearbyPlayers, double scale) {
        int spawned = 0;
        spawned += spawnMobsInRing(world, raid, net.minecraft.entity.EntityType.PILLAGER, scaledCount(7, scale), 10.5D, nearbyPlayers);
        spawned += spawnMobsInRing(world, raid, net.minecraft.entity.EntityType.VINDICATOR, scaledCount(4, scale), 7.7D, nearbyPlayers);
        spawned += spawnMobsInRing(world, raid, net.minecraft.entity.EntityType.WITCH, 2 + (nearbyPlayers >= 3 ? 1 : 0), 6.7D, nearbyPlayers);
        spawned += spawnMobsInRing(world, raid, net.minecraft.entity.EntityType.EVOKER, 1 + (nearbyPlayers >= 2 ? 1 : 0), 5.9D, nearbyPlayers);
        spawned += spawnMobsInRing(world, raid, net.minecraft.entity.EntityType.ILLUSIONER, 1, 5.1D, nearbyPlayers);
        spawned += spawnMobsInRing(world, raid, net.minecraft.entity.EntityType.RAVAGER, 1 + (nearbyPlayers >= 3 ? 1 : 0), 8.2D, nearbyPlayers);
        spawned += spawnMobsInRing(world, raid, net.minecraft.entity.EntityType.VEX, scaledCount(5, scale), 4.8D, nearbyPlayers);
        return spawned;
    }

    private static int spawnWaveFive(ServerWorld world, KingsRaidInstance raid, int nearbyPlayers, double scale) {
        int spawned = 0;
        spawned += spawnMobsInRing(world, raid, net.minecraft.entity.EntityType.PILLAGER, scaledCount(8, scale), 11.0D, nearbyPlayers);
        spawned += spawnMobsInRing(world, raid, net.minecraft.entity.EntityType.VINDICATOR, scaledCount(5, scale), 8.0D, nearbyPlayers);
        spawned += spawnMobsInRing(world, raid, net.minecraft.entity.EntityType.WITCH, 2 + (nearbyPlayers >= 2 ? 1 : 0), 6.8D, nearbyPlayers);
        spawned += spawnMobsInRing(world, raid, net.minecraft.entity.EntityType.EVOKER, 2 + (nearbyPlayers >= 4 ? 1 : 0), 6.0D, nearbyPlayers);
        spawned += spawnMobsInRing(world, raid, net.minecraft.entity.EntityType.ILLUSIONER, 1, 5.2D, nearbyPlayers);
        spawned += spawnMobsInRing(world, raid, net.minecraft.entity.EntityType.RAVAGER, 2 + (nearbyPlayers >= 3 ? 1 : 0), 8.4D, nearbyPlayers);
        spawned += spawnMobsInRing(world, raid, net.minecraft.entity.EntityType.VEX, scaledCount(6, scale), 5.0D, nearbyPlayers);
        return spawned;
    }

    private static int spawnMobsInRing(ServerWorld world, KingsRaidInstance raid, net.minecraft.entity.EntityType<? extends MobEntity> entityType, int count, double baseRadius, int nearbyPlayers) {
        int spawned = 0;

        for (int i = 0; i < count; i++) {
            double angle = ((Math.PI * 2.0D) / count) * i + (world.random.nextDouble() * 0.35D);
            double radius = baseRadius + world.random.nextDouble() * 2.2D;

            int x = MathHelper.floor(raid.getCenter().getX() + 0.5D + Math.cos(angle) * radius);
            int z = MathHelper.floor(raid.getCenter().getZ() + 0.5D + Math.sin(angle) * radius);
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

            prepareSiegeMob(mob, raid.getCurrentWave(), nearbyPlayers);

            if (!world.spawnEntity(mob)) {
                continue;
            }

            spawnSummonPoof(world, spawnPos);
            raid.addSiegeMob(mob.getUuid());
            spawned++;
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
                (NbtCompound) null
        );
        mob.setPersistent();
        return mob;
    }

    private static void prepareSiegeMob(MobEntity mob, int wave, int nearbyPlayers) {
        applyWaveBuffs(mob, wave, nearbyPlayers);

        if (mob instanceof PillagerEntity pillager) {
            equipPillager(pillager, wave);
        } else if (mob instanceof VindicatorEntity vindicator) {
            equipVindicator(vindicator, wave);
        } else if (mob instanceof EvokerEntity evoker) {
            equipEvoker(evoker, wave);
        } else if (mob instanceof IllusionerEntity illusioner) {
            equipIllusioner(illusioner, wave);
        } else if (mob instanceof WitchEntity witch) {
            equipWitch(witch, wave);
        } else if (mob instanceof RavagerEntity ravager) {
            ravager.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 20 * 120, 2));
            ravager.addStatusEffect(new StatusEffectInstance(StatusEffects.STRENGTH, 20 * 120, 1));
            ravager.addStatusEffect(new StatusEffectInstance(StatusEffects.HEALTH_BOOST, 20 * 120, nearbyPlayers >= 3 ? 4 : 3));
        } else if (mob instanceof VexEntity vex) {
            vex.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 20 * 120, 1));
            vex.addStatusEffect(new StatusEffectInstance(StatusEffects.STRENGTH, 20 * 120, wave >= 4 ? 1 : 0));
            vex.addStatusEffect(new StatusEffectInstance(StatusEffects.HEALTH_BOOST, 20 * 120, nearbyPlayers >= 3 ? 2 : 1));
        }
    }

    private static void applyWaveBuffs(MobEntity mob, int wave, int nearbyPlayers) {
        if (wave >= 2) {
            mob.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 20 * 120, 0));
        }

        if (wave >= 3) {
            mob.addStatusEffect(new StatusEffectInstance(StatusEffects.STRENGTH, 20 * 120, 0));
        }

        if (wave >= 4) {
            mob.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 20 * 120, 0));
        }

        if (wave >= 5) {
            mob.addStatusEffect(new StatusEffectInstance(StatusEffects.HEALTH_BOOST, 20 * 120, 1));
        }

        if (nearbyPlayers >= 2) {
            mob.addStatusEffect(new StatusEffectInstance(StatusEffects.HEALTH_BOOST, 20 * 120, 1));
        }

        if (nearbyPlayers >= 4) {
            mob.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 20 * 120, 1));
        }
    }

    private static void equipPillager(PillagerEntity pillager, int wave) {
        pillager.equipStack(EquipmentSlot.HEAD, new ItemStack(wave >= 4 ? Items.DIAMOND_HELMET : Items.IRON_HELMET));

        if (wave >= 3) {
            pillager.equipStack(EquipmentSlot.CHEST, new ItemStack(wave >= 5 ? Items.DIAMOND_CHESTPLATE : Items.IRON_CHESTPLATE));
        }

        if (wave >= 5) {
            pillager.equipStack(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
            pillager.equipStack(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
        }
    }

    private static void equipVindicator(VindicatorEntity vindicator, int wave) {
        vindicator.equipStack(EquipmentSlot.HEAD, new ItemStack(wave >= 4 ? Items.DIAMOND_HELMET : Items.IRON_HELMET));
        vindicator.equipStack(EquipmentSlot.CHEST, new ItemStack(wave >= 4 ? Items.DIAMOND_CHESTPLATE : Items.IRON_CHESTPLATE));

        if (wave >= 3) {
            vindicator.equipStack(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
            vindicator.equipStack(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
        }
    }

    private static void equipEvoker(EvokerEntity evoker, int wave) {
        evoker.equipStack(EquipmentSlot.HEAD, new ItemStack(wave >= 5 ? Items.DIAMOND_HELMET : Items.IRON_HELMET));

        if (wave >= 4) {
            evoker.equipStack(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        }

        evoker.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 20 * 120, wave >= 4 ? 2 : 1));
        evoker.addStatusEffect(new StatusEffectInstance(StatusEffects.HEALTH_BOOST, 20 * 120, wave >= 4 ? 3 : 2));
    }

    private static void equipIllusioner(IllusionerEntity illusioner, int wave) {
        illusioner.equipStack(EquipmentSlot.HEAD, new ItemStack(wave >= 5 ? Items.DIAMOND_HELMET : Items.IRON_HELMET));

        if (wave >= 4) {
            illusioner.equipStack(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        }

        illusioner.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 20 * 120, wave >= 5 ? 2 : 1));
        illusioner.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 20 * 120, 1));
        illusioner.addStatusEffect(new StatusEffectInstance(StatusEffects.HEALTH_BOOST, 20 * 120, wave >= 5 ? 3 : 2));
    }

    private static void equipWitch(WitchEntity witch, int wave) {
        if (wave >= 4) {
            witch.equipStack(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        }

        witch.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 20 * 120, wave >= 4 ? 2 : 1));
        witch.addStatusEffect(new StatusEffectInstance(StatusEffects.HEALTH_BOOST, 20 * 120, wave >= 4 ? 2 : 1));
    }

    private static void retargetSiegeUnits(ServerWorld world, KingsRaidInstance raid) {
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

    private static LivingEntity findPriorityTarget(ServerWorld world, KingsRaidInstance raid, MobEntity mob) {
        Box searchBox = mob.getBoundingBox().expand(TARGET_RADIUS);

        List<LivingEntity> candidates = world.getEntitiesByClass(
                LivingEntity.class,
                searchBox,
                candidate -> isValidSiegeTarget(raid, mob, candidate)
        );

        LivingEntity bestPlayer = null;
        LivingEntity bestVillager = null;
        LivingEntity bestOther = null;

        double bestPlayerDistance = Double.MAX_VALUE;
        double bestVillagerDistance = Double.MAX_VALUE;
        double bestOtherDistance = Double.MAX_VALUE;

        for (LivingEntity candidate : candidates) {
            if (!isReachableTarget(mob, candidate)) {
                continue;
            }

            double distance = mob.squaredDistanceTo(candidate);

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

        if (bestPlayer != null) {
            return bestPlayer;
        }

        if (bestVillager != null) {
            return bestVillager;
        }

        return bestOther;
    }

    private static boolean isValidSiegeTarget(KingsRaidInstance raid, MobEntity attacker, LivingEntity candidate) {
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
        if (attacker instanceof VexEntity) {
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

    private static void tickSpellcasterPressure(ServerWorld world, KingsRaidInstance raid) {
        if (raid.getCurrentWave() < 3) {
            return;
        }

        int maxReinforcements = switch (raid.getCurrentWave()) {
            case 3 -> 2;
            case 4 -> 3;
            default -> 4;
        };

        if (raid.getSpellReinforcementsUsed() >= maxReinforcements) {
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
        int vexCount = raid.getCurrentWave() >= 5 ? 3 : 2;

        if (nearbyPlayers >= 3) {
            vexCount++;
        }

        int spawned = spawnMobsAroundAnchor(world, raid, anchor.getBlockPos(), vexCount, nearbyPlayers);

        if (spawned > 0) {
            raid.addToCurrentWaveSpawnCount(spawned);
            raid.incrementSpellReinforcementsUsed();
            raid.setSpellReinforcementCooldown(raid.getCurrentWave() >= 5 ? 120 : 160);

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

    private static List<MobEntity> getLivingSpellcasterAnchors(ServerWorld world, KingsRaidInstance raid) {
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

    private static int spawnMobsAroundAnchor(ServerWorld world, KingsRaidInstance raid, BlockPos anchorPos, int count, int nearbyPlayers) {
        int spawned = 0;

        for (int i = 0; i < count; i++) {
            double angle = world.random.nextDouble() * Math.PI * 2.0D;
            double radius = 2.0D + world.random.nextDouble() * 2.5D;

            int x = MathHelper.floor(anchorPos.getX() + 0.5D + Math.cos(angle) * radius);
            int z = MathHelper.floor(anchorPos.getZ() + 0.5D + Math.sin(angle) * radius);
            int y = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);

            BlockPos spawnPos = new BlockPos(x, y, z);
            MobEntity mob = createMob(world, net.minecraft.entity.EntityType.VEX, spawnPos);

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

            prepareSiegeMob(mob, raid.getCurrentWave(), nearbyPlayers);

            if (!world.spawnEntity(mob)) {
                continue;
            }

            spawnSummonPoof(world, spawnPos);
            raid.addSiegeMob(mob.getUuid());
            spawned++;
        }

        return spawned;
    }

    private static void spawnSummonPoof(ServerWorld world, BlockPos pos) {
        double x = pos.getX() + 0.5D;
        double y = pos.getY() + 0.5D;
        double z = pos.getZ() + 0.5D;

        world.spawnParticles(ParticleTypes.LARGE_SMOKE, x, y, z, 24, 0.45D, 0.55D, 0.45D, 0.04D);
        world.spawnParticles(ParticleTypes.CLOUD, x, y, z, 18, 0.30D, 0.24D, 0.30D, 0.03D);
        world.spawnParticles(ParticleTypes.SMOKE, x, y, z, 16, 0.26D, 0.32D, 0.26D, 0.02D);

        world.playSound(
                null,
                pos,
                SoundEvents.ENTITY_EVOKER_PREPARE_SUMMON,
                SoundCategory.HOSTILE,
                1.0F,
                1.0F
        );
    }

    private static void cleanupDeadSiegeMobs(ServerWorld world, KingsRaidInstance raid) {
        Iterator<UUID> iterator = raid.getSiegeMobUuids().iterator();

        while (iterator.hasNext()) {
            UUID uuid = iterator.next();
            Entity entity = world.getEntity(uuid);

            if (!(entity instanceof LivingEntity living) || !living.isAlive()) {
                iterator.remove();
            }
        }
    }

    private static void updateCountdownBossBar(KingsRaidInstance raid) {
        float totalDelay = raid.getCurrentWave() == 0 ? INITIAL_DELAY_TICKS : BETWEEN_WAVE_DELAY_TICKS;
        float elapsed = totalDelay - raid.getTicksUntilNextWave();
        float percent = MathHelper.clamp(elapsed / totalDelay, 0.0F, 1.0F);

        raid.getBossBar().setName(
                Text.literal("King's Siege - " + getUpcomingWaveName(raid))
                        .formatted(Formatting.DARK_RED, Formatting.BOLD)
        );
        raid.getBossBar().setPercent(percent);
    }

    private static void updateWaveBossBar(KingsRaidInstance raid) {
        int alive = raid.getRemainingSiegeMobs();
        int total = Math.max(raid.getCurrentWaveSpawnCount(), 1);
        float percent = MathHelper.clamp((float) alive / (float) total, 0.0F, 1.0F);

        raid.getBossBar().setName(
                Text.literal("King's Siege - Wave " + raid.getCurrentWave() + " - " + getWaveName(raid.getCurrentWave()))
                        .formatted(Formatting.RED, Formatting.BOLD)
        );
        raid.getBossBar().setPercent(percent);
    }

    private static void finishRaid(ServerWorld world, KingsRaidInstance raid) {
        raid.getBossBar().setName(
                Text.literal("King's Siege - Broken")
                        .formatted(Formatting.GOLD, Formatting.BOLD)
        );
        raid.getBossBar().setPercent(1.0F);

        broadcastToNearbyPlayers(
                world,
                raid.getCenter(),
                Text.literal("The King's Siege has been broken.")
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

    private static void syncBossBarPlayers(ServerWorld world, KingsRaidInstance raid) {
        double centerX = raid.getCenter().getX() + 0.5D;
        double centerY = raid.getCenter().getY() + 0.5D;
        double centerZ = raid.getCenter().getZ() + 0.5D;
        double maxDistanceSq = BOSSBAR_RADIUS * BOSSBAR_RADIUS;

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
        double maxDistanceSq = BOSSBAR_RADIUS * BOSSBAR_RADIUS;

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
        double maxDistanceSq = KingsRaidManager.PLAYER_COUNT_RADIUS * KingsRaidManager.PLAYER_COUNT_RADIUS;
        int count = 0;

        for (ServerPlayerEntity player : world.getPlayers()) {
            if (!player.isCreative() && !player.isSpectator() && player.squaredDistanceTo(centerX, centerY, centerZ) <= maxDistanceSq) {
                count++;
            }
        }

        return Math.max(count, 1);
    }

    private static double getPlayerScale(int nearbyPlayers) {
        return 1.0D + (Math.max(0, nearbyPlayers - 1) * 0.55D);
    }

    private static int scaledCount(int base, double scale) {
        return Math.max(1, (int) Math.ceil(base * scale));
    }

    private static boolean hasRaidNear(ServerWorld world, BlockPos center) {
        List<KingsRaidInstance> raids = ACTIVE_RAIDS.get(world.getRegistryKey());

        if (raids == null || raids.isEmpty()) {
            return false;
        }

        double maxDistanceSq = KingsRaidManager.RAID_BLOCK_RADIUS * KingsRaidManager.RAID_BLOCK_RADIUS;

        for (KingsRaidInstance raid : raids) {
            if (raid.getCenter().getSquaredDistance(center) <= maxDistanceSq) {
                return true;
            }
        }

        return false;
    }

    private static String getWaveName(int wave) {
        return switch (wave) {
            case 1 -> "Siege Vanguard";
            case 2 -> "Breaching Line";
            case 3 -> "Arcane Pressure";
            case 4 -> "Royal Advance";
            default -> "King's Wrath";
        };
    }

    private static String getUpcomingWaveName(KingsRaidInstance raid) {
        int nextWave = Math.min(raid.getCurrentWave() + 1, raid.getMaxWaves());
        return "Next: " + getWaveName(nextWave);
    }
}