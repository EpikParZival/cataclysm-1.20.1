package parzival.cataclysm.character.type.parzival.ability;

import net.minecraft.block.BlockState;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

public final class SwimmingDisablility {

    private SwimmingDisablility() {
    }

    public static void applyTo(ServerPlayerEntity player) {
        if (!player.isTouchingWater()) return;

        boolean isTouchingWall = isTouchingBlock(player);

        player.setSwimming(false);

        Vec3d velocity = player.getVelocity();

        if (!isTouchingWall) {
            double y = Math.min(velocity.y, -0.1);
            player.setVelocity(velocity.x, y, velocity.z);
            player.velocityModified = true;
        } else {
            if (velocity.y > 0.42) {
                player.setVelocity(velocity.x, 0.42, velocity.z);
                player.velocityModified = true;
            }
        }

        if (player.isFallFlying()) {
            player.stopFallFlying();
        }
    }

    private static boolean isTouchingBlock(ServerPlayerEntity player) {
        BlockPos pos = player.getBlockPos();

        for (Direction dir : Direction.values()) {
            if (dir == Direction.UP || dir == Direction.DOWN) continue;

            BlockPos offset = pos.offset(dir);
            BlockState state = player.getWorld().getBlockState(offset);

            if (!state.isAir() && !state.getCollisionShape(player.getWorld(), offset).isEmpty()) {
                return true;
            }
        }

        return false;
    }
}