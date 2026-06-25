package parzival.cataclysm.mixin.egghunt;

import net.minecraft.block.Blocks;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.boss.dragon.EnderDragonFight;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;
import net.minecraft.world.gen.feature.EndPortalFeature;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.egghunt.events.DragonEggTracker;
import parzival.cataclysm.egghunt.events.EggHuntHandler;

@Mixin(EnderDragonFight.class)
public abstract class EnderDragonFightMixin {
    @Shadow
    @Final
    private ServerWorld world;

    @Shadow
    @Final
    private BlockPos origin;

    @Inject(method = "dragonKilled", at = @At("TAIL"))
    private void egghunt$trackSpawnedDragonEgg(EnderDragonEntity dragon, CallbackInfo ci) {
        BlockPos eggPos = this.world.getTopPosition(
                Heightmap.Type.MOTION_BLOCKING,
                EndPortalFeature.offsetOrigin(this.origin)
        );

        if (this.world.getBlockState(eggPos).isOf(Blocks.DRAGON_EGG)) {
            DragonEggTracker.trackPlacedEgg(this.world, eggPos);
            DragonEggTracker.forceCompassRefresh(this.world.getServer());
            EggHuntHandler.onEggTargetAvailable(this.world.getServer());
        }
    }
}
