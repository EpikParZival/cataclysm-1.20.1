package parzival.cataclysm.mixin.compat;

import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import parzival.cataclysm.character.build.power.morphing.MorphDisguise;

/**
 * Incapacitated names a disguised player by the face they wear.
 *
 * <p>"X is incapacitated!", "X has been revived!" and the reviver's "Reviving X" bar are all built in
 * {@code AbstractedIncapacitation}, and all from {@code getEntityName()} — the profile name, which is the one
 * name a disguise must not change globally (scoreboards and teams key on it; see {@link MorphDisguise}). So
 * the calls in that one class are answered here instead. Its bleed-out death message goes through the
 * vanilla death message and needs nothing.</p>
 *
 * <p>Every method in the class is static, so the handler is too. {@code @Pseudo} and {@code require = 0}:
 * absent mod, moved class or renamed call all leave Incapacitated exactly as it was.</p>
 */
@Pseudo
@Mixin(targets = "com.cartoonishvillain.incapacitated.events.AbstractedIncapacitation")
public class IncapacitatedDisguisedNameMixin {

    @Redirect(method = "*",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/entity/player/PlayerEntity;getEntityName()Ljava/lang/String;",
                    remap = true),
            remap = false,
            require = 0)
    private static String cataclysm$shownName(PlayerEntity player) {
        String borrowed = MorphDisguise.shownName(player);
        return borrowed != null ? borrowed : player.getEntityName();
    }
}
