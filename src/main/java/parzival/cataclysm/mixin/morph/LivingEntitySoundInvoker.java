package parzival.cataclysm.mixin.morph;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.sound.SoundEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Reaches a mob's own voice, which vanilla keeps protected.
 *
 * <p>A morph has to sound like what it looks like, and the only thing that knows a zombie's groan is
 * a zombie. These are read off the throwaway probe entity {@code MorphTraits} already builds, so the
 * sounds are captured for free at the moment the type is classified.</p>
 */
@Mixin(LivingEntity.class)
public interface LivingEntitySoundInvoker {

    @Invoker("getHurtSound")
    SoundEvent cataclysm$getHurtSound(DamageSource source);

    @Invoker("getDeathSound")
    SoundEvent cataclysm$getDeathSound();

    @Invoker("getSoundVolume")
    float cataclysm$getSoundVolume();
}
