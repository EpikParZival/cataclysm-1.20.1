package parzival.cataclysm.mixin.character.power;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Identifier;
import net.spell_engine.client.gui.HudRenderHelper.SpellHotBarWidget;
import net.spell_engine.client.gui.HudRenderHelper.SpellHotBarWidget.KeyBindingViewModel;
import net.spell_engine.client.gui.HudRenderHelper.SpellHotBarWidget.SpellViewModel;
import net.spell_engine.client.gui.HudRenderHelper.SpellHotBarWidget.ViewModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import parzival.cataclysm.character.power.client.ClientPowerSlots;
import parzival.cataclysm.character.power.client.PowerKeybindHandler;

/**
 * Makes the spell hotbar advertise the keys that actually fire a hotbar power.
 *
 * <h2>The icon was telling the truth about the wrong thing</h2>
 * <p>Spell Engine hands the first spell on the bar to the <b>use key</b> and labels the icon
 * accordingly, so a power slot came up saying "right-click". That is Spell Engine's binding, not
 * ours: a power is fired by {@code X} and its menu opened by {@code Z}, through our own packet,
 * precisely so a power is not hostage to whatever item happens to be in the slot. An icon naming a
 * third key that does something else is worse than no icon.</p>
 *
 * <h2>Nothing is drawn by hand</h2>
 * <p>{@code SpellViewModel} already carries <em>two</em> key hints — {@code keybinding} and
 * {@code modifier} — because Spell Engine supports modifier-plus-key bindings, and {@code render}
 * null-checks the second and draws it when present. So both keys are simply handed over, and they
 * come out in Spell Engine's own key-cap styling with its own spacing. A custom overlay drawn next
 * to the icon would have had to track their layout forever and would have looked foreign the first
 * time they changed it.</p>
 *
 * <p>Only spells belonging to a hotbar power are touched, so a genuine spell weapon held in the
 * same slot keeps its own, correct, key hint. Matching is on the <b>icon texture</b>, because that
 * is what {@code SpellViewModel} stores — {@code iconId} is {@code SpellRender.iconTexture(spellId)}
 * and not the spell id, which is a difference that fails silently rather than loudly.</p>
 *
 * <h2>Two containers for a power that is two actions</h2>
 * <p>A power that declares a {@code secondaryIcon} (shapeshift: pick a form, wear it) is drawn as
 * two containers instead of one icon with two key caps, each carrying its own key. It is purely a
 * drawing. This list only feeds {@code render}, the widget sizes its frame from the list's length,
 * and Spell Engine's input still sees the one spell it built. The secondary container fires nothing
 * through Spell Engine; its key is ours, as it always was.</p>
 */
@Mixin(SpellHotBarWidget.class)
public class SpellHotbarPowerKeysMixin {

    /**
     * Index 3 is the {@code ViewModel} argument of the static
     * {@code render(DrawContext, int, int, ViewModel)}.
     *
     * <p>Deliberately captures no trailing parameters. A partial or mistyped capture list is a
     * mixin <em>apply</em> error rather than a compile error, which is a crash on load with a
     * green build behind it — this pack has already paid for that lesson once.</p>
     */
    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, index = 3)
    private static ViewModel cataclysm$showPowerKeys(ViewModel original) {
        if (original == null || original.isEmpty()) return original;

        List<SpellViewModel> spells = original.spells();
        List<SpellViewModel> rebuilt = null;

        for (int i = 0; i < spells.size(); i++) {
            SpellViewModel spell = spells.get(i);
            if (!ClientPowerSlots.isPowerSpellIcon(spell.iconId())) {
                if (rebuilt != null) rebuilt.add(spell);
                continue;
            }

            // Copied lazily: a bar with no power on it keeps the very list Spell Engine built.
            if (rebuilt == null) {
                rebuilt = new ArrayList<>(spells.subList(0, i));
            }

            KeyBindingViewModel primary = KeyBindingViewModel.from(PowerKeybindHandler.primary());
            KeyBindingViewModel secondary = KeyBindingViewModel.from(PowerKeybindHandler.secondary());

            Identifier secondaryIcon = ClientPowerSlots.secondaryIconFor(spell.iconId());
            if (secondaryIcon == null) {
                // One container carrying both keys.
                rebuilt.add(new SpellViewModel(
                        spell.iconId(), spell.itemStack(), spell.cooldown(), primary, secondary));
                continue;
            }

            // Two containers. Choosing comes before wearing, so it reads left to right, and with the
            // default keys Z sits left of X as well. The secondary gets no cooldown sweep: it is a
            // menu, not a cast, and the sweep belongs to the power it was drawn next to.
            rebuilt.add(new SpellViewModel(secondaryIcon, spell.itemStack(), 0.0F, secondary, null));
            rebuilt.add(new SpellViewModel(spell.iconId(), spell.itemStack(), spell.cooldown(), primary, null));
        }

        return rebuilt == null ? original : new ViewModel(rebuilt);
    }
}
