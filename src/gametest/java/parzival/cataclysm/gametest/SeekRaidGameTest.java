package parzival.cataclysm.gametest;

import com.mojang.authlib.GameProfile;
import dev.emi.trinkets.api.TrinketsApi;
import java.util.ArrayList;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.TntEntity;
import net.minecraft.entity.mob.PillagerEntity;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.village.raid.Raid;
import net.minecraft.world.GameRules;
import parzival.cataclysm.character.CharacterSpellBookAssigner;
import parzival.cataclysm.character.build.power.illagerrts.ability.RavagerRiding;
import parzival.cataclysm.character.build.power.illagerrts.pillager_plus.PillagerPlusRegistry.PillagerPlusState;
import parzival.cataclysm.character.build.power.illagerrts.raid.*;
import parzival.cataclysm.mixin.character.build.power.illagerrts.raid.RaidManagerAccessor;

public final class SeekRaidGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 100)
    public void seekHornStartsRealWavesOutsideVillages(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos center = context.getAbsolutePos(new BlockPos(0, 80, 0));
        floor(world, center.down(), 36);
        ServerPlayerEntity owner = player(world, UUID.fromString("51d795cf-b240-485c-bf52-fd291e9b79aa"), "Rafiu9", center);
        ServerPlayerEntity outsider = player(world, UUID.randomUUID(), "Outsider", center);
        ItemStack seek = horn("seek");
        context.assertTrue(SeekHornRaid.soundHorn(owner, seek) == null, "Equipped owner book is required");
        equipBook(owner);
        context.assertTrue(SeekHornRaid.soundHorn(outsider, seek) == null, "Other accounts cannot call the raid");
        context.assertTrue(SeekHornRaid.soundHorn(owner, horn("ponder")) == null, "Only the Seek instrument works");
        context.assertTrue(!world.isNearOccupiedPointOfInterest(center), "Fixture must be outside a village");
        Raid normal = new Raid(99999, world, center);
        normal.tick();
        context.assertTrue(normal.hasStopped(), "Normal raids must retain vanilla village requirements");

        owner.setStackInHand(Hand.MAIN_HAND, seek);
        seek.getItem().use(world, owner, Hand.MAIN_HAND); // Exercises the actual GoatHornItem mixin.
        Raid raid = world.getRaidAt(center);
        context.assertTrue(raid != null && owner.getUuid().equals(((CommandedRaid) raid).cataclysm$getCommander()),
                "Blowing Seek must register a real commanded vanilla Raid");
        context.assertTrue(SeekHornRaid.soundHorn(owner, seek) == null, "Horn spam cannot stack active raids");
        for (int i = 0; i < 305; i++) raid.tick();
        context.assertTrue(raid.getGroupsSpawned() == 1 && !raid.hasLost(), "First wave must spawn without village POIs");
        assertWave(context, raid);
        NbtCompound saved = raid.writeNbt(new NbtCompound());
        Raid restored = new Raid(world, saved);
        context.assertTrue(owner.getUuid().equals(((CommandedRaid) restored).cataclysm$getCommander()),
                "Commanded-raid state must survive a save and reload");
        context.assertTrue(restored.getGroupsSpawned() == 1, "Wave progress must survive reload");
        removeWave(raid);
        for (int i = 0; i < 305; i++) raid.tick();
        context.assertTrue(raid.getGroupsSpawned() == 2, "A full second normal raid wave must follow");
        assertWave(context, raid);
        removeWave(raid);
        raid.invalidate();
        ((RaidManagerAccessor) world.getRaidManager()).cataclysm$getRaids().remove(raid.getRaidId());
        owner.discard();
        outsider.discard();
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 100)
    public void playersFirstAndPillagerPlusProtected(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos center = context.getAbsolutePos(new BlockPos(0, 140, 0));
        floor(world, center.down(), 20);
        PillagerEntity raider = pillager(world, center, null);
        raider.setAiDisabled(true);
        ZombieEntity zombie = EntityType.ZOMBIE.create(world);
        zombie.setPosition(Vec3d.ofBottomCenter(center.east(2)));
        zombie.setAiDisabled(true);
        world.spawnEntity(zombie);
        var villager = EntityType.VILLAGER.create(world);
        villager.setPosition(Vec3d.ofBottomCenter(center.west(3)));
        villager.setAiDisabled(true);
        world.spawnEntity(villager);
        var golem = EntityType.IRON_GOLEM.create(world);
        golem.setPosition(Vec3d.ofBottomCenter(center.south(4)));
        golem.setAiDisabled(true);
        world.spawnEntity(golem);
        ServerPlayerEntity enemy = player(world, UUID.randomUUID(), "Enemy", center.east(12));
        ServerPlayerEntity ally = player(world, UUID.randomUUID(), "Ally", center.east(1));
        world.spawnEntity(enemy);
        world.spawnEntity(ally);
        PillagerPlusState state = world.getServer().getOverworld().getPersistentStateManager().getOrCreate(
                PillagerPlusState::fromNbt, PillagerPlusState::new, "cataclysm_pillager_plus");
        NbtCompound previous = state.writeNbt(new NbtCompound());
        try {
            state.setMembers(Set.of(ally.getUuid()));
            context.assertTrue(SeekHornRaid.findTarget(raider) == enemy, "Farther hostile player must outrank nearby undead, villagers and iron golems");
            raider.setAttacker(ally);
            SeekRaidTargetGoal targetGoal = new SeekRaidTargetGoal(raider);
            targetGoal.start();
            context.assertTrue(raider.getTarget() == enemy, "Revenge must not override Pillager Plus protection");
            context.assertTrue(!SeekHornRaid.validTarget(raider, ally), "Pillager Plus member must never be a target");
            state.setMembers(Set.of(ally.getUuid(), enemy.getUuid()));
            targetGoal.tick();
            context.assertTrue(raider.getTarget() != enemy, "Membership changes must revoke an existing target immediately");
            context.assertTrue(SeekHornRaid.findTarget(raider) == zombie, "Undead become targets when no hostile player is available");
            zombie.discard();
            context.assertTrue(SeekHornRaid.findTarget(raider) == villager, "Villagers are valid fallback targets");
            villager.discard();
            targetGoal.start();
            context.assertTrue(raider.getTarget() == golem, "Normal summoned illagers must acquire iron golems as targets");
            TntEntity tnt = new TntEntity(world, center.getX(), center.getY(), center.getZ(), null);
            tnt.addCommandTag(SeekHornRaid.TNT_TAG);
            float health = ally.getHealth();
            ally.damage(world.getDamageSources().explosion(tnt, null), 10);
            context.assertTrue(ally.getHealth() == health, "Tagged TNT must not hurt Pillager Plus, even without an igniter");
            tnt.discard();
        } finally {
            world.getServer().getOverworld().getPersistentStateManager().set("cataclysm_pillager_plus", PillagerPlusState.fromNbt(previous));
            raider.discard(); zombie.discard(); villager.discard(); golem.discard(); enemy.discard(); ally.discard();
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 180)
    public void visibleToolsSwordFallbackAndTntEscape(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos center = context.getAbsolutePos(new BlockPos(0, 220, 0));
        floor(world, center.down(), 28);
        PillagerEntity arsonist = pillager(world, center, SeekHornRaid.FIRESTARTER_TAG);
        RaidSabotageGoal fireGoal = new RaidSabotageGoal(arsonist);
        context.assertTrue(!fireGoal.canStart(), "Natural stone must not count as a building");
        context.assertTrue(arsonist.getMainHandStack().isOf(Items.IRON_SWORD), "No building means iron sword fallback");
        world.setBlockState(center.east(2), Blocks.OAK_PLANKS.getDefaultState());
        fireGoal = new RaidSabotageGoal(arsonist);
        context.assertTrue(fireGoal.canStart(), "Reachable wooden construction must be found");
        fireGoal.start();
        context.assertTrue(arsonist.getMainHandStack().isOf(Items.TORCH), "Arsonist must visibly hold a torch");
        for (int i = 0; i < 31; i++) fireGoal.tick();
        var torches=world.getEntitiesByType(EntityType.SNOWBALL,new Box(center).expand(10),e->e.getCommandTags().contains(RaidFireProjectiles.TORCH));
        context.assertTrue(torches.size()==1&&torches.get(0).getStack().isOf(Items.TORCH),"Pyromaniac must throw a real visible torch");
        for(int step=0;step<40;step++)for(var torch:torches)if(!torch.isRemoved())torch.tick();
        boolean lit = false;
        for (BlockPos pos : BlockPos.iterate(center.add(-3, -1, -3), center.add(4, 2, 3))) {
            if (world.getBlockState(pos).isOf(Blocks.FIRE)) { lit = true; world.setBlockState(pos, Blocks.AIR.getDefaultState()); }
        }
        context.assertTrue(lit, "Thrown torch must ignite the building on collision");
        fireGoal.stop();
        context.assertTrue(arsonist.getMainHandStack().isOf(Items.IRON_SWORD), "Arsonist returns to sword after ignition");
        arsonist.discard();
        world.setBlockState(center.east(2), Blocks.AIR.getDefaultState());

        PillagerEntity bomber = pillager(world, center, SeekHornRaid.BOMBER_TAG);
        PillagerEntity ordinary = pillager(world, center.west(2), null);
        ordinary.getCommandTags().remove(SeekHornRaid.RAIDER_TAG); // A normal non-summoned pillager must flee too.
        world.setBlockState(center.east(2), Blocks.STONE_BRICKS.getDefaultState());
        RaidSabotageGoal bombGoal = new RaidSabotageGoal(bomber);
        context.assertTrue(bombGoal.canStart(), "Bomber must find crafted stone bricks");
        bombGoal.start();
        context.assertTrue(bomber.getMainHandStack().isOf(Items.TNT), "Bomber must visibly hold TNT while placing it");
        for (int i = 0; i < 31; i++) bombGoal.tick();
        var bombs = world.getEntitiesByClass(TntEntity.class, new Box(center).expand(8), SeekHornRaid::isRaidTnt);
        context.assertTrue(bombs.size() == 1, "Bomber must place one real primed TNT");
        TntEntity tnt = bombs.get(0);
        context.assertTrue(tnt.getOwner() == bomber && tnt.getFuse() == 100, "TNT needs attribution and evacuation time");
        bombGoal.stop();
        context.assertTrue(bomber.getMainHandStack().isOf(Items.IRON_SWORD), "Bomber returns to sword after placement");
        context.assertTrue(new RaidTntEscapeGoal(ordinary).canStart(), "Ordinary pillagers must recognise the TNT danger");
        BlockPos explosion = tnt.getBlockPos();
        float bomberHealth = bomber.getHealth(), ordinaryHealth = ordinary.getHealth();
        context.waitAndRun(70, () -> {
            context.assertTrue(!bomber.isRemoved() && !ordinary.isRemoved(), "Escape fixtures must remain in the world");
            context.assertTrue(bomber.squaredDistanceTo(Vec3d.ofCenter(explosion)) > 64,
                    "Bomber must physically run outside the blast radius before detonation");
            context.assertTrue(ordinary.squaredDistanceTo(Vec3d.ofCenter(explosion)) > 64,
                    "Ordinary pillager must physically evade the TNT too");
        });
        context.waitAndRun(110, () -> {
            context.assertTrue(tnt.isRemoved(), "Placed TNT must actually detonate");
            context.assertTrue(bomber.getHealth() == bomberHealth && ordinary.getHealth() == ordinaryHealth,
                    "Evacuating pillagers should survive without blast damage");
            bomber.discard(); ordinary.discard();
            context.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 50)
    public void sabotageRespectsRulesAndNaturalBlocks(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos center = context.getAbsolutePos(new BlockPos(0, 280, 0));
        floor(world, center.down(), 5);
        PillagerEntity mob = pillager(world, center, SeekHornRaid.BOMBER_TAG);
        BlockPos building = center.east(2), site = center.east();
        world.setBlockState(building, Blocks.STONE.getDefaultState());
        context.assertTrue(!RaidSabotageGoal.placeSabotage(world, mob, building, site, true), "Natural terrain must not trigger TNT");
        world.setBlockState(building, Blocks.STONE_BRICKS.getDefaultState());
        boolean previous = world.getGameRules().getBoolean(GameRules.DO_MOB_GRIEFING);
        world.getGameRules().get(GameRules.DO_MOB_GRIEFING).set(false, world.getServer());
        try {
            context.assertTrue(!RaidSabotageGoal.placeSabotage(world, mob, building, site, true), "mobGriefing=false must block sabotage");
        } finally {
            world.getGameRules().get(GameRules.DO_MOB_GRIEFING).set(previous, world.getServer());
            mob.discard();
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 100)
    public void specialistsFightWithSwordsWithoutBuildings(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos center = context.getAbsolutePos(new BlockPos(0, 280, 64));
        floor(world, center.down(), 12);
        PillagerEntity arsonist = pillager(world, center.west(), SeekHornRaid.FIRESTARTER_TAG);
        PillagerEntity bomber = pillager(world, center.east(), SeekHornRaid.BOMBER_TAG);
        ZombieEntity target = EntityType.ZOMBIE.create(world);
        target.setPosition(Vec3d.ofBottomCenter(center.south(3)));
        target.setAiDisabled(true);
        target.setPersistent();
        target.getAttributeInstance(net.minecraft.entity.attribute.EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(100);
        target.setHealth(100);
        target.equipStack(net.minecraft.entity.EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        world.spawnEntity(target);
        context.waitAndRun(70, () -> {
            context.assertTrue(!arsonist.isRemoved() && !bomber.isRemoved() && !target.isRemoved(), "Combat fixtures must remain in the world");
            context.assertTrue(arsonist.getTarget() == target && bomber.getTarget() == target,
                    "Both specialist goal selectors must choose undead when no hostile player is present");
            context.assertTrue(target.getHealth() < 100, "Sword fallback must actually attack, not just display the sword: distances="
                    + arsonist.distanceTo(target) + "," + bomber.distanceTo(target) + "; attacking="
                    + arsonist.isAttacking() + "," + bomber.isAttacking() + "; navigation="
                    + arsonist.getNavigation().isIdle() + "," + bomber.getNavigation().isIdle()
                    + "; positions=" + arsonist.getPos() + "," + bomber.getPos() + "," + target.getPos()
                    + "; speed=" + arsonist.getMovementSpeed() + "; hurt=" + target.hurtTime);
            context.assertTrue(arsonist.getMainHandStack().isOf(Items.IRON_SWORD) && bomber.getMainHandStack().isOf(Items.IRON_SWORD),
                    "Both specialists must keep iron swords when no building is nearby");
            arsonist.discard(); bomber.discard(); target.discard();
            context.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 200)
    public void normalPillagerShootsIronGolem(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos center = context.getAbsolutePos(new BlockPos(0, 280, 112));
        floor(world, center.down(), 12);
        PillagerEntity pillager = pillager(world, center, null);
        pillager.equipStack(net.minecraft.entity.EquipmentSlot.MAINHAND, new ItemStack(Items.CROSSBOW));
        var golem = EntityType.IRON_GOLEM.create(world);
        golem.setPosition(Vec3d.ofBottomCenter(center.south(5)));
        golem.setAiDisabled(true);
        golem.setPersistent();
        world.spawnEntity(golem);
        float health = golem.getHealth();
        context.waitAndRun(160, () -> {
            context.assertTrue(!pillager.isRemoved() && !golem.isRemoved(), "Combat fixtures must remain in the world");
            context.assertTrue(pillager.getTarget() == golem, "Normal crossbow pillager must keep targeting the iron golem");
            context.assertTrue(golem.getHealth() < health, "Normal pillager must actually shoot and damage the iron golem");
            pillager.discard(); golem.discard();
            context.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 100)
    public void stopCommandStartsRetreatAndClearsRaidHazards(TestContext context)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerWorld world = context.getWorld();
        BlockPos center = context.getAbsolutePos(new BlockPos(0, 140, 0));
        floor(world, center.down(), 12);
        RaidManagerAccessor manager = (RaidManagerAccessor) world.getRaidManager();
        Raid raid = new Raid(manager.cataclysm$nextRaidId(), world, center);
        ((CommandedRaid) raid).cataclysm$setCommander(UUID.fromString("51d795cf-b240-485c-bf52-fd291e9b79aa"));
        manager.cataclysm$getRaids().put(raid.getRaidId(), raid);
        var evoker = EntityType.EVOKER.create(world);
        raid.addRaider(1, evoker, center.down(), false);
        var vex = EntityType.VEX.create(world);
        vex.setPosition(Vec3d.ofBottomCenter(center.up(2)));
        vex.setOwner(evoker);
        world.spawnEntity(vex);
        context.assertTrue(StoppedRaids.belongsTo(vex, raid.getRaidId()), "Summoned vex must retain the raid ID for cleanup after reload");
        TntEntity tnt = new TntEntity(world, center.getX(), center.getY(), center.getZ(), evoker);
        tnt.addCommandTag(SeekHornRaid.TNT_TAG);
        StoppedRaids.bind(tnt, raid.getRaidId());
        world.spawnEntity(tnt);
        TntEntity legacyTnt = new TntEntity(world, center.getX(), center.getY(), center.getZ(), evoker);
        legacyTnt.addCommandTag(SeekHornRaid.TNT_TAG);
        world.spawnEntity(legacyTnt);
        NbtCompound savedMob = new NbtCompound(), savedTnt = new NbtCompound(), savedVex = new NbtCompound();
        evoker.writeNbt(savedMob); tnt.writeNbt(savedTnt); vex.writeNbt(savedVex);
        savedMob.remove("Tags"); // Simulate a raider saved before explicit raid ID tags existed.

        Raid other = new Raid(manager.cataclysm$nextRaidId(), world, center.east(40));
        manager.cataclysm$getRaids().put(other.getRaidId(), other);
        var unrelated = EntityType.PILLAGER.create(world);
        other.addRaider(1, unrelated, center.down().east(5), false);
        ServerPlayerEntity owner = player(world, UUID.fromString("51d795cf-b240-485c-bf52-fd291e9b79aa"), "Rafiu9", center);
        ServerPlayerEntity stranger = player(world, UUID.randomUUID(), "Stranger", center);
        var dispatcher = world.getServer().getCommandManager().getDispatcher();
        boolean denied = false;
        try { dispatcher.execute("seekraid stop", stranger.getCommandSource().withLevel(0)); }
        catch (com.mojang.brigadier.exceptions.CommandSyntaxException expected) { denied = true; }
        context.assertTrue(denied && !raid.hasStopped(), "Unprivileged strangers must not stop a raid");
        equipBook(owner);
        context.assertTrue(dispatcher.execute("seekraid stop", owner.getCommandSource().withLevel(0)) == 1,
                "An equipped Illager book must grant raid-stop access without OP");
        context.assertTrue(raid.hasStopped() && manager.cataclysm$getRaids().get(raid.getRaidId()) == null,
                "Stopping must remove the raid from its manager and stop the boss bar/waves");
        context.assertTrue(!evoker.isRemoved() && parzival.cataclysm.character.build.power.illagerrts.rts.RaidAftermath.active(evoker),
                "Stopping must keep raiders alive for the retreat");
        context.assertTrue(vex.isRemoved() && tnt.isRemoved() && legacyTnt.isRemoved(),
                "Stopping must remove summoned vexes and primed TNT, including older untagged TNT");
        context.assertTrue(!unrelated.isRemoved() && !other.hasStopped(), "Stopping one raid must preserve other raids and their mobs");
        raid.tick();
        context.assertTrue(raid.getRaiderCount() == 0, "A stopped raid must not spawn another wave");
        context.assertTrue(StoppedRaids.read(StoppedRaids.get(world).writeNbt(new NbtCompound())).contains(raid.getRaidId()),
                "Stopped raid IDs must persist across server restarts");
        var reloadedMob = EntityType.EVOKER.create(world); reloadedMob.readNbt(savedMob); reloadedMob.setUuid(UUID.randomUUID()); world.spawnEntity(reloadedMob);
        var reloadedTnt = EntityType.TNT.create(world); reloadedTnt.readNbt(savedTnt); world.spawnEntity(reloadedTnt);
        var reloadedVex = EntityType.VEX.create(world); reloadedVex.readNbt(savedVex); world.spawnEntity(reloadedVex);
        context.assertTrue(!reloadedMob.isRemoved() && parzival.cataclysm.character.build.power.illagerrts.rts.RaidAftermath.active(reloadedMob),
                "Unloaded legacy raiders must join the retreat when they load");
        context.assertTrue(reloadedTnt.isRemoved() && reloadedVex.isRemoved(),
                "Raid hazards loading later must still be discarded");
        evoker.discard(); reloadedMob.discard();
        context.assertTrue(dispatcher.execute("seekraid stop", owner.getCommandSource().withLevel(0)) == 0,
                "Repeating stop with no owned raid must be harmless");
        context.assertTrue(dispatcher.execute("seekraid stop", stranger.getCommandSource().withLevel(2)) == 1
                && other.hasStopped() && unrelated.isRemoved(), "Operators may stop the nearby vanilla raid too");
        owner.discard(); stranger.discard();
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 100)
    public void onlyPillagerPlacedTntCreatesFire(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos origin = context.getAbsolutePos(new BlockPos(0, 280, 160));
        floor(world,origin.west(12).down(),8);
        floor(world,origin.east(12).down(),8);
        whenArenaReady(context,origin,20,()->{
        for (boolean pillagerPlaced : new boolean[]{false, true}) {
            BlockPos center = origin.add(pillagerPlaced ? 12 : -12, 0, 0);

            // An indestructible floor leaves plenty of surfaces for vanilla explosion fire.
            for (BlockPos pos : BlockPos.iterate(center.add(-7, -1, -7), center.add(7, -1, 7))) {
                world.setBlockState(pos, Blocks.BEDROCK.getDefaultState());
            }
            BlockPos building = center.south();
            world.setBlockState(building, Blocks.STONE_BRICKS.getDefaultState());
            world.setBlockState(center.north(), Blocks.DIRT.getDefaultState());
            PillagerEntity bomber = pillager(world, center.west(2), SeekHornRaid.BOMBER_TAG);
            TntEntity bomb;
            if (pillagerPlaced) {
                context.assertTrue(RaidSabotageGoal.placeSabotage(world, bomber, building, center, true),
                        "Fixture must use actual pillager TNT placement");
                TntEntity placed = world.getEntitiesByClass(TntEntity.class, new Box(center).expand(2), SeekHornRaid::isRaidTnt).get(0);
                NbtCompound saved = new NbtCompound(); placed.writeNbt(saved); placed.discard();
                bomb = EntityType.TNT.create(world); bomb.readNbt(saved);
                context.assertTrue(SeekHornRaid.isRaidTnt(bomb) && bomb.getOwner() == null,
                        "Fiery TNT must retain its marker after reload, independently of the igniter");
            } else {
                // A pillager being the igniter alone must not change ordinary, untagged TNT.
                bomb = new TntEntity(world, center.getX() + 0.5, center.getY(), center.getZ() + 0.5, bomber);
            }
            bomber.discard();
            var victim = EntityType.VILLAGER.create(world);
            victim.setPosition(Vec3d.ofBottomCenter(center.east(3)));
            victim.getAttributeInstance(net.minecraft.entity.attribute.EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(100);
            victim.setHealth(100); victim.setAiDisabled(true); victim.setPersistent(); world.spawnEntity(victim);
            bomb.setVelocity(Vec3d.ZERO); bomb.setNoGravity(true); bomb.setFuse(1); world.spawnEntity(bomb);
            bomb.tick();
            context.assertTrue(bomb.isRemoved() && victim.getHealth() < 100, "Both TNT variants must still explode and deal normal blast damage: tagged="+pillagerPlaced+" removed="+bomb.isRemoved()+" health="+victim.getHealth()+" protected="+parzival.cataclysm.character.build.power.illagerrts.rts.RtsProtection.protects(victim));
            context.assertTrue(!world.getBlockState(center.north()).isOf(Blocks.DIRT), "Fiery TNT must retain normal block destruction");
            int fires = 0;
            for (BlockPos pos : BlockPos.iterate(center.add(-7, 0, -7), center.add(7, 4, 7))) {
                if (world.getBlockState(pos).isOf(Blocks.FIRE)) fires++;
            }
            context.assertTrue(pillagerPlaced ? fires > 0 : fires == 0,
                    "Only TNT placed by the raid bomber may leave fire; observed fires=" + fires + ", pillagerPlaced=" + pillagerPlaced);
            victim.discard();
        }
        context.complete();
        });
    }

    private static void assertWave(TestContext context, Raid raid) {
        context.assertTrue(raid.getAllRaiders().size() > 2, "Wave needs normal raid mobs as well as specialists");
        for (String role : new String[]{SeekHornRaid.FIRESTARTER_TAG, SeekHornRaid.BOMBER_TAG}) {
            var specialists = raid.getAllRaiders().stream().filter(mob -> mob.getCommandTags().contains(role)).toList();
            context.assertTrue(specialists.size() == 1, "Each wave must add exactly one specialist of each kind");
            RaiderEntity specialist = specialists.get(0);
            context.assertTrue(specialist.getType() == EntityType.PILLAGER && specialist.getMainHandStack().isOf(Items.IRON_SWORD),
                    "Specialists use normal pillager models and iron swords");
            NbtCompound saved = new NbtCompound(); specialist.writeNbt(saved);
            saved.remove("RaidId"); // Do not attach this unspawned copy to the running test wave.
            PillagerEntity restored = EntityType.PILLAGER.create(specialist.getWorld()); restored.readNbt(saved);
            context.assertTrue(restored.getCommandTags().contains(role) && SeekHornRaid.isCommanded(restored), "Role must survive entity reload");
        }
        context.assertTrue(raid.getAllRaiders().stream().allMatch(SeekHornRaid::isCommanded), "All summoned raid mobs use commanded target rules");
    }
    private static void removeWave(Raid raid) {
        for (RaiderEntity mob : new ArrayList<>(raid.getAllRaiders())) { raid.removeFromWave(mob, true); mob.discard(); }
    }
    private static ItemStack horn(String type) {
        ItemStack stack = new ItemStack(Items.GOAT_HORN);
        stack.getOrCreateNbt().putString("instrument", "minecraft:" + type + "_goat_horn");
        return stack;
    }
    static void floor(ServerWorld world, BlockPos center, int radius) {
        // AI must keep ticking while enemies flee beyond the tiny template's ticket area.
        for (int x = (center.getX() - radius - 16) >> 4; x <= (center.getX() + radius + 16) >> 4; x++) {
            for (int z = (center.getZ() - radius - 16) >> 4; z <= (center.getZ() + radius + 16) >> 4; z++) {
                // Refresh saved force-load entries so each test gets active chunk tickets.
                world.setChunkForced(x, z, false);
                world.setChunkForced(x, z, true);
            }
        }
        // GameTest worlds are reused by Gradle. Clear leftovers from interrupted assertions.
        Box area = new Box(center).expand(radius, 0, radius).stretch(0, 5, 0);
        for (var entity : world.getOtherEntities(null, area)) entity.discard();
        for (BlockPos pos : BlockPos.iterate(center.add(-radius, 0, -radius), center.add(radius, 0, radius))) {
            world.setBlockState(pos, Blocks.STONE.getDefaultState());
            for (int y = 1; y <= 4; y++) world.setBlockState(pos.up(y), Blocks.AIR.getDefaultState());
        }
    }
    /** A FULL block chunk can load several ticks before the server admits entities in it. */
    static void whenArenaReady(TestContext ctx,BlockPos center,int radius,Runnable ready){
        ctx.createTimedTaskRunner().createAndAdd(()->{
            var world=ctx.getWorld();
            for(int x=(center.getX()-radius)>>4;x<=(center.getX()+radius)>>4;x++)
                for(int z=(center.getZ()-radius)>>4;z<=(center.getZ()+radius)>>4;z++)
                    ctx.assertTrue(world.shouldTickEntity(new BlockPos((x<<4)+8,center.getY(),(z<<4)+8)),
                        "Waiting for entity-ticking arena chunk "+x+", "+z);
        }).createAndAddReported(ready);
    }
    static ServerPlayerEntity player(ServerWorld world, UUID uuid, String name, BlockPos pos) {
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name));
        player.networkHandler = new ServerPlayNetworkHandler(world.getServer(), new ClientConnection(NetworkSide.SERVERBOUND), player);
        player.setPosition(Vec3d.ofBottomCenter(pos));
        return player;
    }
    static void equipBook(ServerPlayerEntity owner) {
        ItemStack book = new ItemStack(Registries.ITEM.get(new Identifier("cataclysm", "character/illager_spell_book")));
        book.getOrCreateNbt().putBoolean("CataclysmAssignedSpellBook", true);
        book.getOrCreateNbt().putString("CataclysmSpellBookKey", "Illager");
        book.getOrCreateNbt().putUuid("CataclysmBoundOwner", owner.getUuid());
        var slot = TrinketsApi.getTrinketComponent(owner).orElseThrow().getInventory().get("spell").get("book");
        CharacterSpellBookAssigner.runInternalBookMutation(() -> slot.setStack(0, book));
    }
    private static PillagerEntity pillager(ServerWorld world, BlockPos pos, String role) {
        PillagerEntity mob = EntityType.PILLAGER.create(world);
        mob.setPersistent(); // These standalone fixtures do not have a Raid preventing distance despawn.
        mob.addCommandTag(SeekHornRaid.RAIDER_TAG);
        if (role != null) mob.addCommandTag(role);
        mob.setPosition(Vec3d.ofBottomCenter(pos));
        mob.setOnGround(true);
        SeekHornRaid.equipSword(mob);
        world.spawnEntity(mob);
        return mob;
    }
}
