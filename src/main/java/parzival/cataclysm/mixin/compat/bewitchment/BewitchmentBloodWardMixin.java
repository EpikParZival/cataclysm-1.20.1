package parzival.cataclysm.mixin.compat.bewitchment;

import moriyashiine.bewitchment.common.registry.BWDamageSources;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.build.domain.overlay.vampire.GrandVampireBlood;

/**
 * Scott no longer pays blood to survive a killing blow.
 *
 * <p>{@code handleVampireDamage} is Bewitchment's death ward: a blow that would kill a vampire, from anything
 * that is not "effective" against one, is shaved down one point at a time for one blood each until it does
 * not. Returning the damage untouched skips all of it, for Scott only. See {@link GrandVampireBlood}.</p>
 *
 * <p>Bewitchment's own method name, so {@code remap = false}. Applied only where Bewitchment is installed
 * ({@code BewitchmentMixinPlugin}), and {@code require = 0} like the other compat mixins, so a Bewitchment
 * that renamed it degrades to the old ward instead of stopping the server — the plugin checks after applying
 * and logs a warning if the hook did not land.</p>
 */
@Mixin(value = BWDamageSources.class, remap = false)
public abstract class BewitchmentBloodWardMixin {

    @Inject(method = "handleVampireDamage", at = @At("HEAD"), cancellable = true, require = 0)
    private static void cataclysm$scottPaysNoBlood(LivingEntity entity, DamageSource source, float amount,
                                                   CallbackInfoReturnable<Float> cir) {
        if (entity instanceof ServerPlayerEntity player && GrandVampireBlood.appliesTo(player)) {
            cir.setReturnValue(amount);
        }
    }
}
