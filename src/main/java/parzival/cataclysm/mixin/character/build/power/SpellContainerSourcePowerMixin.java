package parzival.cataclysm.mixin.character.build.power;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.entity.player.PlayerEntity;
import net.spell_engine.internals.container.SpellContainerSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import parzival.cataclysm.character.build.power.PowerSpellSource;

/**
 * Makes a character power castable because of the <b>slot</b> the player has selected, not because of
 * what they happen to be holding (Spell Engine 1.10; see {@link PowerSpellSource} for the whole of it).
 *
 * <p>{@code SpellContainerSource.update} works out, on both sides, what the player can cast, and only
 * from the held item; the result it stores is what the server declares to the client and what the spell
 * bar shows. Changing that result just before it is stored is the one place that reaches all of it: the
 * options, the icon, the keys, the cast. It runs only when something changed, which our own source makes
 * sure of whenever the selected slot or its power does.</p>
 */
@Mixin(SpellContainerSource.class)
public class SpellContainerSourcePowerMixin {
    @ModifyArg(
            method = "update",
            at = @At(value = "INVOKE",
                    target = "Lnet/spell_engine/internals/container/SpellContainerSource$Owner;"
                            + "setSpellContainers(Lnet/spell_engine/internals/container/SpellContainerSource$Result;)V"))
    private static SpellContainerSource.Result cataclysm$offerSelectedSlotPower(SpellContainerSource.Result result,
                                                                               @Local(argsOnly = true) PlayerEntity player) {
        return PowerSpellSource.withPower(player, result);
    }
}
