package parzival.cataclysm.mixin.morph;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.morph.MorphSounds;

/**
 * A morphed player yelps in the voice of whatever they are wearing.
 *
 * <p>The player's own hurt sound is <b>replaced</b>, not layered under it: hearing a human grunt and
 * a zombie groan at the same moment is the single most obvious way to give the disguise away.</p>
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMorphHurtSoundMixin {

    @Inject(method = "playHurtSound", at = @At("HEAD"), cancellable = true)
    private void cataclysm$hurtInTheMorphsVoice(DamageSource source, CallbackInfo ci) {
        if (!((Object) this instanceof PlayerEntity player) || player.getWorld().isClient) {
            return;
        }

        SoundEvent sound = MorphSounds.hurtSoundFor(player, source);
        if (sound == null) {
            return;
        }

        player.getWorld().playSoundFromEntity(null, player, sound, SoundCategory.PLAYERS,
                MorphSounds.volumeFor(player), MorphSounds.pitchFor(player));
        ci.cancel();
    }
}
