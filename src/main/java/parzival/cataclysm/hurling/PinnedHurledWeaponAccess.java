package parzival.cataclysm.hurling;

import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

public interface PinnedHurledWeaponAccess {
    void cataclysm$restorePinnedPlayer(ServerPlayerEntity player, Vec3d position);

    boolean cataclysm$isProtectingPinnedBlock(BlockPos pos);
}
