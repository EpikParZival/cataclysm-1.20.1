package parzival.cataclysm.mixin.character.type.illager.client;

import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.type.illager.client.IncendiaryArrowVisuals;
import parzival.cataclysm.character.type.illager.raid.IncendiaryArrows;

@Mixin(ClientWorld.class)
public abstract class IncendiaryArrowTrailMixin {
    @Inject(method="tickEntity",at=@At("TAIL"))
    private void cataclysm$recordFireArrow(Entity entity,CallbackInfo ci){
        if(entity instanceof PersistentProjectileEntity arrow && IncendiaryArrows.hasFireTrail(arrow))
            IncendiaryArrowVisuals.sample(arrow);
    }
}
