package parzival.cataclysm.mixin.character.build.power.illagerrts.raid;
import net.minecraft.entity.projectile.thrown.ThrownEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.illagerrts.raid.RaidFireProjectiles;
@Mixin(ThrownEntity.class)
public abstract class RaidThrownTrailMixin {
    @Inject(method="tick",at=@At("TAIL")) private void cataclysm$trail(CallbackInfo ci){RaidFireProjectiles.tick((ThrownEntity)(Object)this);}
}
