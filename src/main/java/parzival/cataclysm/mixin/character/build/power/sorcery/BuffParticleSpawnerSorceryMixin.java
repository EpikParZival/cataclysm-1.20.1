package parzival.cataclysm.mixin.character.build.power.sorcery;

import net.minecraft.entity.LivingEntity;
import net.spell_engine.api.render.BuffParticleSpawner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.sorcery.client.SorceryClient;

/**
 * The particles of a status effect on a sorcerer keep the effect's colours: they say what is on them,
 * burning or frozen, not whose spell it is ({@code ParticleHelperSorceryMixin} tints the rest).
 */
@Mixin(BuffParticleSpawner.class)
public abstract class BuffParticleSpawnerSorceryMixin {

    @Inject(method = "spawnParticles", at = @At("HEAD"), require = 0)
    private void cataclysm$effectColours(LivingEntity livingEntity, int amplifier, CallbackInfo ci) {
        SorceryClient.untinted = true;
    }

    @Inject(method = "spawnParticles", at = @At("RETURN"), require = 0)
    private void cataclysm$effectColoursDone(LivingEntity livingEntity, int amplifier, CallbackInfo ci) {
        SorceryClient.untinted = false;
    }
}
