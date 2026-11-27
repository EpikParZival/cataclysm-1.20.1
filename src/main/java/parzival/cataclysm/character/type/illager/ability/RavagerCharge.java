package parzival.cataclysm.character.type.illager.ability;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.mob.RavagerEntity;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/** Server-only, short collision sweeps prevent charging through stone or unloaded terrain. */
public final class RavagerCharge {
    private RavagerCharge() {}

    public static boolean move(RavagerEntity mount, Vec3d direction, double speed, boolean rushing) {
        var world = mount.getWorld();
        if (world.isClient) return false;
        Vec3d step = direction.multiply(speed / 4);
        for (int i = 0; i < 4; i++) {
            Box next = mount.getBoundingBox().offset(step).contract(0.001);
            var wood = new java.util.ArrayList<BlockPos>();
            for (BlockPos pos : BlockPos.iterate((int)Math.floor(next.minX), (int)Math.floor(next.minY),
                    (int)Math.floor(next.minZ), (int)Math.floor(next.maxX), (int)Math.floor(next.maxY), (int)Math.floor(next.maxZ))) {
                if (!world.isChunkLoaded(pos)) return false;
                var state = world.getBlockState(pos);
                boolean collides = state.getCollisionShape(world, pos).getBoundingBoxes().stream()
                        .anyMatch(box -> box.offset(pos).intersects(next));
                if (!collides) continue;
                if (rushing && (state.isIn(BlockTags.LOGS) || state.isIn(BlockTags.PLANKS))) wood.add(pos.toImmutable());
                else {if(rushing)RavagerImpact.wall(mount,pos,direction);return false;}
            }
            for (BlockPos pos : wood) world.breakBlock(pos, true, mount);
            mount.move(MovementType.SELF, step);
            if (rushing) {
                RavagerImpact.ground(mount);
                for (LivingEntity target : world.getEntitiesByClass(LivingEntity.class,
                        mount.getBoundingBox().expand(0.25), e -> e != mount && e.isAlive()
                                && !e.isSpectator() && !mount.hasPassenger(e)&&RavagerImpact.canHit(mount,e))) {
                    Vec3d side = new Vec3d(direction.z, 0, -direction.x);
                    if (target.getPos().subtract(mount.getPos()).dotProduct(side) < 0) side = side.negate();
                    Vec3d push = side.multiply(1.1).add(direction.multiply(0.4));
                    if(RavagerImpact.push(mount,target,push))continue;
                    target.setVelocity(push.x, Math.max(target.getVelocity().y, 0.35), push.z);
                    target.velocityModified = true;
                }
            }
        }
        double vertical = mount.isOnGround() ? -0.08 : Math.max(-1.5, mount.getVelocity().y - 0.08);
        mount.move(MovementType.SELF, new Vec3d(0, vertical, 0));
        mount.setVelocity(0, mount.isOnGround() ? 0 : vertical * 0.98, 0);
        mount.velocityDirty = true;
        return true;
    }
}
