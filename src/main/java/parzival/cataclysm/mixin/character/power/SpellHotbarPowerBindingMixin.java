package parzival.cataclysm.mixin.character.power;

import net.minecraft.client.option.KeyBinding;
import net.spell_engine.api.spell.SpellInfo;
import net.spell_engine.client.input.SpellHotbar;
import net.spell_engine.client.input.WrappedKeybinding;
import net.spell_engine.internals.casting.SpellCast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import parzival.cataclysm.character.power.client.ClientPowerSlots;
import parzival.cataclysm.character.power.client.PowerKeybindHandler;

/**
 * Casts a hotbar power on its own key instead of on right-click.
 *
 * <h2>Why right-click was firing it</h2>
 * <p>Spell Engine hands the <b>first</b> spell on the bar to the use key, by building its slot with
 * {@code new WrappedKeybinding(deadKey, VanillaAlternative.USE_KEY)}. A power slot is normally
 * empty, and an empty hand has nothing to use — which is why this stayed hidden until an Arsenal
 * back weapon was equipped, because Arsenal overrides {@code getMainHandStack} to return the
 * back-slot stack while it is drawn. Suddenly there was a real item in hand, right-click became a
 * live use, and the power went off.</p>
 *
 * <p>The binding is decided once, in the {@code Slot} record, and both the input handling and the
 * icon's key hint read it from there. So redirecting the construction fixes the cause rather than
 * suppressing the symptom: the power is bound to its own key, right-click goes back to the item,
 * and casting through Spell Engine keeps the cast sound, the cooldown sweep and the cast bar that
 * our own packet never had.</p>
 *
 * <p><b>The modifier is left null deliberately.</b> Spell Engine treats it as a key that must be
 * <em>held</em>, so putting the secondary key there would demand both at once to cast. The second
 * key is shown on the icon by {@code SpellHotbarPowerKeysMixin}, which is display only — the two
 * mixins are separate because one is about what fires and the other about what is advertised.</p>
 */
@Mixin(SpellHotbar.class)
public class SpellHotbarPowerBindingMixin {

    @Redirect(
            method = "update",
            at = @At(value = "NEW",
                    target = "(Lnet/spell_engine/api/spell/SpellInfo;"
                            + "Lnet/spell_engine/internals/casting/SpellCast$Mode;"
                            + "Lnet/spell_engine/client/input/WrappedKeybinding;"
                            + "Lnet/minecraft/client/option/KeyBinding;)"
                            + "Lnet/spell_engine/client/input/SpellHotbar$Slot;"))
    private SpellHotbar.Slot cataclysm$bindPowerToItsOwnKey(SpellInfo spell, SpellCast.Mode mode,
                                                            WrappedKeybinding keybinding,
                                                            KeyBinding modifier) {
        if (spell != null && ClientPowerSlots.isPowerSpell(spell.id())) {
            // No vanilla alternative: this key is ours outright, not a stand-in for use or attack.
            return new SpellHotbar.Slot(spell, mode,
                    new WrappedKeybinding(PowerKeybindHandler.primary(), null), null);
        }

        return new SpellHotbar.Slot(spell, mode, keybinding, modifier);
    }
}
