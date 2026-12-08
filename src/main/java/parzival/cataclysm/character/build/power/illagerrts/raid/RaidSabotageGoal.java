package parzival.cataclysm.character.build.power.illagerrts.raid;

import parzival.cataclysm.character.build.power.illagerrts.rts.RtsProtection;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import net.fabricmc.fabric.api.registry.FlammableBlockRegistry;
import net.minecraft.block.AbstractFireBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.TntEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.ai.pathing.Path;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameRules;
import net.minecraft.world.event.GameEvent;

/** Bounded building search, reachable placement, visible preparation, then a cooldown. */
public final class RaidSabotageGoal extends Goal {
    public static final TagKey<Block> BUILDING_BLOCKS = TagKey.of(RegistryKeys.BLOCK,
            new Identifier("cataclysm", "raid_building_blocks"));
    private final RaiderEntity mob;
    private BlockPos building;
    private BlockPos placement;
    private Path path;
    private long nextAttempt;
    private int elapsed;
    private int preparation;

    public RaidSabotageGoal(RaiderEntity mob) {
        this.mob = mob;
        setControls(EnumSet.of(Control.MOVE, Control.LOOK));
    }

    private boolean bomber() { return mob.getCommandTags().contains(SeekHornRaid.BOMBER_TAG); }
    private boolean allowed() {
        return SeekHornRaid.isSpecialist(mob) && !RaidOrders.defensive(mob) && mob.getWorld().getGameRules().getBoolean(GameRules.DO_MOB_GRIEFING)
                && !(mob.getTarget() instanceof PlayerEntity);
    }

    @Override public boolean canStart() {
        if (!allowed() || mob.getWorld().getTime() < nextAttempt) return false;
        nextAttempt = mob.getWorld().getTime() + 60;
        List<BlockPos> candidates = new ArrayList<>();
        BlockPos origin = mob.getBlockPos();
        for (BlockPos pos : BlockPos.iterate(origin.add(-8, -3, -8), origin.add(8, 3, 8))) {
            if (isBuilding(mob.getWorld().getBlockState(pos), bomber())) candidates.add(pos.toImmutable());
        }
        candidates.sort(Comparator.comparingDouble(pos -> pos.getSquaredDistance(origin)));
        int pathsChecked = 0;
        for (BlockPos candidate : candidates) {
            for (Direction direction : Direction.values()) {
                BlockPos site = candidate.offset(direction);
                if (!validSite(candidate, site)) continue;
                if (++pathsChecked > 16) return false;
                Path approach = mob.getNavigation().findPathTo(site, 1);
                if (approach != null && approach.reachesTarget()) {
                    building = candidate;
                    placement = site;
                    path = approach;
                    return true;
                }
            }
        }
        SeekHornRaid.equipSword(mob);
        return false;
    }

    public static boolean isBuilding(BlockState state, boolean bomber) {
        if (!state.isIn(BUILDING_BLOCKS)) return false;
        var flammability = FlammableBlockRegistry.getDefaultInstance().get(state.getBlock());
        return bomber || (flammability != null && flammability.getBurnChance() > 0);
    }

    private boolean validSite(BlockPos building, BlockPos site) {
        if (RtsProtection.contains((ServerWorld)mob.getWorld(),building)||RtsProtection.contains((ServerWorld)mob.getWorld(),site)
                || !isBuilding(mob.getWorld().getBlockState(building), bomber())
                || !mob.getWorld().getWorldBorder().contains(site) || !mob.getWorld().isAir(site)
                || !mob.getWorld().getFluidState(site).isEmpty()) return false;
        if (bomber()) {
            return mob.getWorld().getBlockState(site.down()).isSideSolidFullSquare(mob.getWorld(), site.down(), Direction.UP)
                    && mob.getWorld().getEntitiesByClass(TntEntity.class, mob.getBoundingBox().expand(12),
                            SeekHornRaid::isRaidTnt).isEmpty();
        }
        return AbstractFireBlock.getState(mob.getWorld(), site).canPlaceAt(mob.getWorld(), site);
    }

    @Override public boolean shouldContinue() {
        return placement != null && allowed() && elapsed < 160 && validSite(building, placement);
    }
    @Override public boolean shouldRunEveryTick() { return true; }
    @Override public void start() {
        elapsed = preparation = 0;
        mob.clearActiveItem();
        mob.equipStack(EquipmentSlot.MAINHAND, new ItemStack(bomber() ? Items.TNT : Items.TORCH));
        mob.getNavigation().startMovingAlong(path, 1.0);
    }
    @Override public void tick() {
        elapsed++;
        if (placement == null) return;
        mob.getLookControl().lookAt(Vec3d.ofCenter(placement));
        if (mob.squaredDistanceTo(Vec3d.ofCenter(placement)) > 9.0) {
            preparation = 0;
            if (mob.getNavigation().isIdle()) elapsed = 160;
            return;
        }
        mob.getNavigation().stop();
        mob.setAttacking(!bomber());
        if (++preparation < 30) return; // Keep the tool visible for 1.5 seconds before acting.
        if (bomber()?placeSabotage((ServerWorld) mob.getWorld(), mob, building, placement, true):RaidFireProjectiles.throwTorch((ServerWorld)mob.getWorld(),mob,building)) {
            mob.swingHand(Hand.MAIN_HAND);
            nextAttempt = mob.getWorld().getTime() + (bomber() ? 300 : 200);
        }
        placement = null;
    }

    /** Revalidate immediately before changing the world, including reach and mobGriefing. */
    public static boolean placeSabotage(ServerWorld world, RaiderEntity mob, BlockPos building,
                                         BlockPos site, boolean bomber) {
        if (RtsProtection.contains(world,building)||RtsProtection.contains(world,site)
                || !SeekHornRaid.isSpecialist(mob) || RaidOrders.defensive(mob) || !world.getGameRules().getBoolean(GameRules.DO_MOB_GRIEFING)
                || !isBuilding(world.getBlockState(building), bomber) || !world.isAir(site)
                || !world.getWorldBorder().contains(site) || !world.getFluidState(site).isEmpty()
                || building.getManhattanDistance(site) != 1 || mob.squaredDistanceTo(Vec3d.ofCenter(site)) > 9) return false;
        if (bomber) {
            if (!world.getBlockState(site.down()).isSideSolidFullSquare(world, site.down(), Direction.UP)) return false;
            TntEntity tnt = new TntEntity(world, site.getX() + 0.5, site.getY(), site.getZ() + 0.5, mob);
            tnt.addCommandTag(SeekHornRaid.TNT_TAG);
            if (mob.getRaid() != null) StoppedRaids.bind(tnt, mob.getRaid().getRaidId());
            tnt.setFuse(100); // Five seconds gives nearby pillagers time to evacuate.
            if (!world.spawnEntity(tnt)) return false;
            IllagerBattleSounds.at(mob,site.toCenterPos(),IllagerBattleSounds.Cue.TNT_PLACE);
            mob.playSound(SoundEvents.ENTITY_TNT_PRIMED, 1.0F, 1.0F);
            world.emitGameEvent(mob, GameEvent.PRIME_FUSE, site);
        } else {
            BlockState fire = AbstractFireBlock.getState(world, site);
            if (!fire.canPlaceAt(world, site) || !world.setBlockState(site, fire, Block.NOTIFY_ALL)) return false;
            parzival.cataclysm.character.build.power.illagerrts.rts.RtsVillageRewards.noteFire(world,site,parzival.cataclysm.character.build.power.illagerrts.rts.RtsVillageRewards.raidId(mob));
            mob.playSound(SoundEvents.ITEM_FLINTANDSTEEL_USE, 1.0F, 1.0F);
            world.emitGameEvent(mob, GameEvent.BLOCK_PLACE, site);
        }
        return true;
    }

    @Override public void stop() {
        mob.getNavigation().stop();mob.setAttacking(false);
        SeekHornRaid.equipSword(mob);
        placement = building = null;
    }
}
