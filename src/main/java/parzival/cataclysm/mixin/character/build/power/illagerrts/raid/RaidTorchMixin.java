package parzival.cataclysm.mixin.character.build.power.illagerrts.raid;
import net.minecraft.entity.projectile.thrown.SnowballEntity;
import net.minecraft.util.hit.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.illagerrts.raid.RaidFireProjectiles;
@Mixin(SnowballEntity.class)
public abstract class RaidTorchMixin {
    @Inject(method="onCollision",at=@At("HEAD")) private void cataclysm$ignite(HitResult hit,CallbackInfo ci){RaidFireProjectiles.hit((SnowballEntity)(Object)this,hit);}
}
