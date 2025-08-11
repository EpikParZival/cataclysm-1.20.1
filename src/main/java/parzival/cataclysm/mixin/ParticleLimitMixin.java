package parzival.cataclysm.mixin;

import net.minecraft.client.particle.ParticleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ParticleManager.class)
public class ParticleLimitMixin {

    @Inject(method = "<init>", at = @At("RETURN"))
    private void onInit(CallbackInfo ci) {
        try {
            java.lang.reflect.Field field = ParticleManager.class.getDeclaredField("maxParticles"); // or obf name
            field.setAccessible(true);
            field.setInt(this, 40000);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}


