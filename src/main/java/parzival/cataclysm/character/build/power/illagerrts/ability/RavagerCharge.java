package parzival.cataclysm.character.build.power.illagerrts.ability;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.mob.RavagerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/** Server-only, short collision sweeps prevent charging through stone or unloaded terrain. */
public final class RavagerCharge {
    private RavagerCharge() {}

    public static boolean move(RavagerEntity mount, Vec3d direction, double speed, boolean rushing) {
        if (!(mount.getWorld() instanceof net.minecraft.server.world.ServerWorld world)) return false;
        Vec3d step = direction.multiply(speed / 4);
        for (int i = 0; i < 4; i++) {
            Box before = mount.getBoundingBox().contract(.001);
            Box next = before.offset(step);
            RavagerStoneCollision.Contact obstruction = null;
            var wood = new java.util.ArrayList<BlockPos>();
            for (BlockPos pos : BlockPos.iterate((int)Math.floor(next.minX), (int)Math.floor(next.minY),
                    (int)Math.floor(next.minZ), (int)Math.floor(next.maxX), (int)Math.floor(next.maxY), (int)Math.floor(next.maxZ))) {
                if (!world.isChunkLoaded(pos)) return false;
                var state = world.getBlockState(pos);
                var hit = RavagerStoneCollision.contact(world, mount, pos, before, next, step);
                if (hit == null) continue;
                if (!rushing) return false;
                if (RavagerStoneCollision.canBreakWood(world,pos,state)) wood.add(pos.toImmutable());
                else obstruction = RavagerStoneCollision.first(obstruction,hit);
            }
            if (obstruction != null) {
                if (!RavagerStoneCollision.hit(mount,obstruction)) RavagerImpact.wall(mount,obstruction.pos(),direction);
                return false;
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
