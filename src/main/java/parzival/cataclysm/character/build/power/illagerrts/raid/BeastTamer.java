package parzival.cataclysm.character.build.power.illagerrts.raid;

import java.util.function.Consumer;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.entity.*;
import net.minecraft.block.Blocks;
import net.minecraft.block.BlockState;
import parzival.cataclysm.combat.kinetic.CrookedBlockEntity;
import parzival.cataclysm.combat.kinetic.CrookedBlock;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.world.World;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.PillagerEntity;
import net.minecraft.entity.mob.RavagerEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.illagerrts.rts.RaidAftermath;

public final class BeastTamer {
    public static final String TAG = "cataclysm_beast_tamer";
    public static final float SCALE = 1.18F;
    public static final EntityType<WarbeastEntity> WARBEAST = FabricEntityTypeBuilder
        .create(SpawnGroup.MONSTER, WarbeastEntity::new)
        .dimensions(EntityDimensions.fixed(1.95F*SCALE, 2.2F*SCALE))
        .trackRangeBlocks(96).trackedUpdateRate(2).build();
    public static Consumer<WarbeastEntity> clientRoar = mount -> {};
    private BeastTamer() {}

    public static void register() {
        Registry.register(Registries.ENTITY_TYPE, Cataclysm.id("tamer_warbeast"), WARBEAST);
        FabricDefaultAttributeRegistry.register(WARBEAST, RavagerEntity.createRavagerAttributes());
    }

    /** Create both members atomically. The caller must attach both to the same raid or escort. */
    @Nullable public static PillagerEntity create(ServerWorld world, Vec3d pos) {
        var mount = WARBEAST.create(world);
        var rider = EntityType.PILLAGER.create(world);
        if (mount == null || rider == null) return null;
        float yaw = world.random.nextFloat()*360;
        for (RaiderEntity mob : new RaiderEntity[]{mount,rider}) {
            mob.refreshPositionAndAngles(pos.x,pos.y,pos.z,yaw,0);
            mob.initialize(world,world.getLocalDifficulty(BlockPos.ofFloored(pos)),SpawnReason.EVENT,null,null);
            mob.setCanPickUpLoot(false);
            mob.setPersistent();
            mob.setPatrolLeader(false);
            mob.equipStack(EquipmentSlot.HEAD, ItemStack.EMPTY);
            mob.addCommandTag(SeekHornRaid.RAIDER_TAG);
            mob.setAbleToJoinRaid(false);
        }
        rider.addCommandTag(TAG);
        rider.setCustomName(Text.literal("The Beast Tamer"));
        rider.equipStack(EquipmentSlot.MAINHAND,BeastTamerVolley.crossbow());
        rider.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(36);
        rider.setHealth(36);
        mount.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(72);
        mount.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE).setBaseValue(7);
        mount.setHealth(72);
        mount.setCustomName(Text.literal("Tamer's Warbeast"));
        mount.setTamer(rider);
        var mountBox=mount.getBoundingBox();
        var riderBox=rider.getBoundingBox().offset(0,mount.getMountedHeightOffset()+rider.getHeightOffset(),0);
        if (!world.getWorldBorder().contains(mountBox) || !world.isSpaceEmpty(mount,mountBox)
                || !world.isSpaceEmpty(rider,riderBox)) return null;
        if (!world.spawnEntity(mount) || !world.spawnEntity(rider) || !rider.startRiding(mount,true)) {
            rider.discard();
            mount.discard();
            return null;
        }
        mount.updatePassengerPosition(rider);
        return rider;
    }
    /** Sample the first exposed surface only. Dust sampling never edits the terrain. */
    @Nullable public static BlockPos dustSurface(World world,double x,double originY,double z){
        var at=BlockPos.ofFloored(x,originY+1.6,z).mutableCopy();
        if(!world.isChunkLoaded(at))return null;
        for(int i=0;i<7;i++,at.move(net.minecraft.util.math.Direction.DOWN)){
            var state=world.getBlockState(at);
            if(!(state.getBlock() instanceof CrookedBlock) && state.getCollisionShape(world,at).isEmpty())continue;
            state=dustMaterial(world,at);
            return (state.isIn(BlockTags.DIRT)||state.isOf(Blocks.GRAVEL)||state.isIn(BlockTags.SAND))
                && world.getBlockState(at.up()).getCollisionShape(world,at.up()).isEmpty()?at.toImmutable():null;
        }
        return null;
    }
    public static BlockState dustMaterial(World world,BlockPos pos){
        var state=world.getBlockState(pos);
        return state.getBlock() instanceof CrookedBlock && world.getBlockEntity(pos) instanceof CrookedBlockEntity dent
            ? dent.original() : state;
    }
    public static boolean isCaptain(Entity e) { return e instanceof PillagerEntity && e.getCommandTags().contains(TAG); }
    public static boolean isMount(Entity e) { return e instanceof WarbeastEntity; }
    @Nullable public static WarbeastEntity mount(PillagerEntity e) {
        return e.getVehicle() instanceof WarbeastEntity mount ? mount : null;
    }
    public static void discardMount(PillagerEntity rider) {
        WarbeastEntity mount = mount(rider);
        if (mount != null) { rider.stopRiding(); mount.discard(); }
    }
    public static void tick(RaiderEntity mob) {
        if (!(mob.getWorld() instanceof ServerWorld world)) return;
        if (mob instanceof WarbeastEntity mount) mount.tickAbilities(world);
        else if (mob instanceof PillagerEntity p && isCaptain(p)) BeastTamerVolley.tick(world,p);
    }
}
