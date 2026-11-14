package parzival.cataclysm.character.build.skill.swimming;

import net.minecraft.block.BlockState;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.character.build.power.morphing.MorphTraits;

public final class SwimmingDisablility {

    private SwimmingDisablility() {
    }

    public static void applyTo(ServerPlayerEntity player) {
        if (!player.isTouchingWater()) return;

        // A fish is not a bad swimmer. The curse is Parzival's own body's, and while he is wearing
        // something that breathes water it is not the body in the water — so it does not apply.
        // Anything with gills counts: fish, squid, dolphins, guardians, the drowned.
        if (MorphTraits.has(player, MorphTraits.Trait.AQUATIC)) return;

        // Nor is a bat. A flying form is already flying under its own power — dragging it down and
        // cancelling its flight the moment it clipped a puddle read as the ability breaking rather
        // than as a curse, and the curse is a curse on swimming, which is not what this is doing.
        if (MorphTraits.has(player, MorphTraits.Trait.FLIGHT)) return;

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