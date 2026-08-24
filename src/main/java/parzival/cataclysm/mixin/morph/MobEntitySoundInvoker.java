package parzival.cataclysm.mixin.morph;

import net.minecraft.entity.mob.MobEntity;
import net.minecraft.sound.SoundEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The idle noise a mob makes. Protected on {@code MobEntity}; see {@link LivingEntitySoundInvoker}. */
@Mixin(MobEntity.class)
public interface MobEntitySoundInvoker {

    @Invoker("getAmbientSound")
    SoundEvent cataclysm$getAmbientSound();
}
