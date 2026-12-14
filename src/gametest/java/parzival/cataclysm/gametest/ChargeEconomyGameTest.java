package parzival.cataclysm.gametest;

import java.util.UUID;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.character.build.power.illagerrts.ability.*;
import parzival.cataclysm.character.build.power.illagerrts.rts.*;
import parzival.cataclysm.combat.kinetic.CrookedBlockEntity;

public final class ChargeEconomyGameTest implements FabricGameTest {
    @GameTest(templateName=EMPTY_STRUCTURE, batchId="charge_economy", tickLimit=100)
    public void passiveMaterialsThresholdPersistenceAndOverflow(TestContext context) {
        var config = RtsConfig.INSTANCE;
        var state = new RtsState();
        state.grantedPopulation = config.passiveMaterialsPopulation - 1;
        RtsEngine.advanceMaterials(state, config.passiveMaterialsTicks * 10L);
        context.assertTrue(state.materials == 0 && state.materialsTicks == 0, "Below threshold must not bank time or generate income");
        state.grantedPopulation++;
        RtsEngine.advanceMaterials(state, config.passiveMaterialsTicks - 1);
        context.assertTrue(state.materials == 0, "Income must wait the entire interval");
        state = RtsState.load(state.writeNbt(new NbtCompound()));
        RtsEngine.advanceMaterials(state, 1);
        context.assertTrue(state.materials == 1 && state.materialsTicks == 0, "Saved partial timer must finish at exactly one interval");
        state.grantedPopulation--;
        RtsEngine.advanceMaterials(state, 800);
        context.assertTrue(state.materials == 1, "Dropping below threshold must pause income");
        state.grantedPopulation++;
        RtsEngine.advanceMaterials(state, config.passiveMaterialsTicks * 2L + 20);
        context.assertTrue(state.materials == 3 && state.materialsTicks == 20, "Accrual must preserve remainder");
        state.materials = Integer.MAX_VALUE - 1;
        RtsEngine.advanceMaterials(state, config.passiveMaterialsTicks * 10L);
        context.assertTrue(state.materials == Integer.MAX_VALUE, "Income must saturate without integer overflow");
        context.assertTrue(RtsState.load(new NbtCompound()).materialsTicks == 0, "Old saves must start with an empty timer");
        context.complete();
    }

    @GameTest(templateName=EMPTY_STRUCTURE, batchId="ravager_charge", tickLimit=100)
    public void chargeBackstepWoodStonePushAndCancellation(TestContext context) {
        var world = context.getWorld();
        BlockPos origin = context.getAbsolutePos(new BlockPos(0, 180, 650));
        SeekRaidGameTest.floor(world, origin.down(), 32);
        var owner = SeekRaidGameTest.player(world, UUID.fromString("51d795cf-b240-485c-bf52-fd291e9b79aa"), "Rafiu9", origin);
        SeekRaidGameTest.equipBook(owner);
        var mount = EntityType.RAVAGER.create(world);
        mount.refreshPositionAndAngles(origin.getX()+0.5, origin.getY(), origin.getZ()+0.5, 0, 0);
        mount.setPersistent(); world.spawnEntity(mount);
        var control = (RavagerMountControl)mount;
        var enemy = EntityType.VILLAGER.create(world);
        enemy.setPosition(mount.getPos().add(0.5, 0, 3)); enemy.setAiDisabled(true); world.spawnEntity(enemy);
        Runnable cleanup=()->{owner.discard();mount.discard();enemy.discard();};
        try {
            context.assertTrue(!control.cataclysm$beginCharge(), "Unridden mounts must reject charge");
            context.assertTrue(RavagerRiding.tryMount(owner, mount), "Book owner must mount");
            mount.setOnGround(true);
            context.assertTrue(RavagerRiding.useAbility(owner, RavagerRiding.CHARGE), "Charge must start");
            context.assertTrue(mount.getControllingPassenger() == null, "Charge movement must be server authoritative");
            context.assertTrue(!RavagerRiding.useAbility(owner, RavagerRiding.CHARGE), "Spam must not reset charge");
            context.assertTrue(!RavagerRiding.useAbility(owner, RavagerRiding.BITE), "Bite cannot interrupt charge");
            Vec3d start = mount.getPos();
            for (int tick=0; tick<20; tick++) mount.tickMovement();
            context.assertTrue(mount.getZ() < start.z - 2, "Charge must take several steps backward");
            Vec3d back = mount.getPos();
            owner.setYaw(90);
            for (int tick=0; tick<20; tick++) mount.tickMovement();
            context.assertTrue(mount.getPos().squaredDistanceTo(back) < 0.01, "Roar windup must remain stationary");
            context.assertTrue(mount.getRoarTick() == 0, "Roar animation must finish before rushing");
            for (int x=-2;x<=2;x++) for (int y=0;y<3;y++) {
                world.setBlockState(origin.add(x,y,5), Blocks.OAK_LOG.getDefaultState());
                world.setBlockState(origin.add(x,y,7), Blocks.OAK_PLANKS.getDefaultState());
                world.setBlockState(origin.add(x,y,11), Blocks.STONE_BRICKS.getDefaultState());
                world.setBlockState(origin.add(x,y,12), Blocks.OAK_PLANKS.getDefaultState());
            }
            for (int tick=0;tick<24 && control.cataclysm$isCharging();tick++) mount.tickMovement();
            context.assertTrue(world.getBlockState(origin.add(0,0,5)).isAir(), "Charge must break logs");
            context.assertTrue(world.getBlockState(origin.add(0,0,7)).isAir(), "Charge must break planks");
            var face=origin.add(0,0,11);var stone=Blocks.STONE_BRICKS.getDefaultState();
            context.assertTrue(world.getBlockEntity(face) instanceof CrookedBlockEntity dent && dent.isWallImpact()
                            && dent.original()==stone && dent.offset().z>0 && dent.offset().x==0 && dent.offset().y==0
                            && dent.until()>world.getTime() && world.getBlockState(face).getCollisionShape(world,face)
                                .getBoundingBoxes().equals(stone.getCollisionShape(world,face).getBoundingBoxes()),
                    "The stone brick must absorb the southbound charge into its north face and keep its solid collision");
            context.assertTrue(world.getBlockState(origin.add(0,0,12)).isOf(Blocks.OAK_PLANKS), "Wood behind stone must remain intact");
            context.assertTrue(mount.getZ() < origin.getZ()+11 && !control.cataclysm$isCharging(), "Stone must stop the rush");
            context.assertTrue(enemy.getVelocity().horizontalLengthSquared() > 0.5, "Nearby mobs must be shoved aside");
            context.assertTrue(mount.getYaw() == 0, "Rider cannot steer a running charge");
            context.assertTrue(!control.cataclysm$beginCharge(), "Cooldown must remain after collision");
            context.assertTrue(control.cataclysm$stoneStunned(),"A stone collision must also start the independent two-second stagger");
            long collided=world.getTime();
            context.createTimedTaskRunner().createAndAdd(()->context.assertTrue(world.getTime()>=collided+40,"Waiting for the real stone-impact stun clock"))
                .createAndAddReported(()->{
                    try {
                        context.assertTrue(!control.cataclysm$stoneStunned()&&!control.cataclysm$beginCharge(),"The 40-tick stun must wear off before the 200-tick charge cooldown");
                        for(int tick=0;tick<201;tick++)mount.tickMovement();
                        mount.setOnGround(true);
                        context.assertTrue(control.cataclysm$beginCharge(), "Charge must recover after cooldown");
                        owner.stopRiding();mount.tickMovement();
                        context.assertTrue(!control.cataclysm$isCharging(), "Dismount must cancel charge");
                        context.complete();
                    }finally{cleanup.run();}
                });
        } catch(RuntimeException|Error failure){cleanup.run();throw failure;}
    }
}
