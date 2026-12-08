package parzival.cataclysm.mixin.character.build.power.illagerrts.raid;

import net.minecraft.entity.Entity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.World;
import net.minecraft.world.explosion.Explosion;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.illagerrts.rts.RtsProtection;

@Mixin(Explosion.class)
public abstract class RtsExplosionProtectionMixin {
    @Shadow @Final private World world;
    @Shadow @Final private Entity entity;
    @Inject(method="affectWorld",at=@At("HEAD"))
    private void cataclysm$protectRaidStructures(boolean particles,CallbackInfo ci) {
        if(world instanceof ServerWorld server&&RtsProtection.isRaidSource(entity))
            ((Explosion)(Object)this).getAffectedBlocks().removeIf(pos->RtsProtection.contains(server,pos));
    }
}
