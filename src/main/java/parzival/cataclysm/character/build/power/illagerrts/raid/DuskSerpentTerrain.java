package parzival.cataclysm.character.build.power.illagerrts.raid;

import net.minecraft.block.BlockState;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.jetbrains.annotations.Nullable;

/** Emergence points are on the actual collision face, also on slabs, stairs and roofs. */
public final class DuskSerpentTerrain {
    private DuskSerpentTerrain() {}
    public record Anchor(Vec3d point, Direction face) {}

    /** 0 tries the floor first, 1 the walls, 2 the underside of a roof. */
    @Nullable public static Anchor find(ServerWorld w, LivingEntity target, int variant) {
        if (target.getWorld() != w || target.isRemoved()) return null;
        Vec3d from = target.getPos().add(0, Math.min(1.05, target.getHeight() * .58), 0);
        int start = Math.floorMod(variant, 3);
        double angle = (target.getId() * .73 + variant * 2.40) % (2 * Math.PI);
        for (int attempt = 0; attempt < 3; attempt++) {
            int type = (start + attempt) % 3;
            if (type == 1) {
                Anchor fallback = null;
                for (int i = 0; i < 12; i++) {
                    double a = angle + i * Math.PI / 6;
                    Anchor hit = cast(w, target, from, from.add(Math.cos(a) * 8, 0, Math.sin(a) * 8));
                    if (hit == null || !hit.face().getAxis().isHorizontal()) continue;
                    if (from.squaredDistanceTo(hit.point()) >= 16) return hit;
                    if (fallback == null || from.squaredDistanceTo(hit.point()) > from.squaredDistanceTo(fallback.point()))
                        fallback = hit;
                }
                if (fallback != null) return fallback;
            } else {
                double dy = type == 0 ? -4.5 : 6.5;
                Direction face = type == 0 ? Direction.UP : Direction.DOWN;
                // First probe at a distance for the leaping bite. Try closer launch sites indoors.
                for (double distance : new double[]{5, 3, 1.5, 0}) {
                    int probes = distance == 0 ? 1 : 4;
                    for (int i = 0; i < probes; ++i) {
                        double a = angle + i * Math.PI / 2;
                        Vec3d launch = from.add(Math.cos(a)*distance, 0, Math.sin(a)*distance);
                        if (distance > 0 && cast(w, target, from, launch) != null) continue;
                        Anchor hit = cast(w, target, launch, launch.add(0, dy, 0));
                        if (hit == null || hit.face() != face) continue;
                        Vec3d exposed = hit.point().add(Vec3d.of(face.getVector()).multiply(.12));
                        if (cast(w, target, from, exposed) == null) return hit;
                    }
                }
            }
        }
        return null;
    }

    @Nullable static BlockHitResult floorBelow(ServerWorld w, LivingEntity t, Vec3d p, double distance) {
        Vec3d from = p.add(0, .18, 0);
        BlockHitResult hit = ray(w, t, from, p.add(0, -distance, 0));
        return hit != null && hit.getSide() == Direction.UP ? hit : null;
    }

    @Nullable private static Anchor cast(ServerWorld w, LivingEntity t, Vec3d from, Vec3d to) {
        BlockHitResult hit = ray(w, t, from, to);
        if (hit == null) return null;
        return new Anchor(hit.getPos(), hit.getSide());
    }

    @Nullable private static BlockHitResult ray(ServerWorld w, LivingEntity t, Vec3d from, Vec3d to) {
        Box bounds = new Box(from, to);
        if (!w.isRegionLoaded(BlockPos.ofFloored(bounds.minX,bounds.minY,bounds.minZ),
                              BlockPos.ofFloored(bounds.maxX,bounds.maxY,bounds.maxZ))) return null;
        var hit = w.raycast(new RaycastContext(from,to,RaycastContext.ShapeType.COLLIDER,RaycastContext.FluidHandling.NONE,t));
        if (hit.getType() != HitResult.Type.BLOCK || hit.isInsideBlock() ||
            !w.getWorldBorder().contains(hit.getBlockPos())) return null;
        BlockState state = w.getBlockState(hit.getBlockPos());
        return state.getFluidState().isEmpty() ? hit : null;
    }
}
