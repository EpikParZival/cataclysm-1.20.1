package parzival.cataclysm.mixin.character.build.power;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import net.spell_engine.api.spell.container.SpellContainer;
import net.spell_engine.api.spell.container.SpellContainerHelper;
import net.spell_engine.client.input.SpellHotbar;
import net.spell_engine.client.input.WrappedKeybinding;
import net.spell_engine.internals.container.SpellContainerSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.build.power.client.ClientPowerSlots;
import parzival.cataclysm.character.build.power.client.PowerKeybindHandler;

/**
 * Gives every spell on the bar the key it is cast with: a power its own key instead of right-click, the
 * held weapon's ability the number of the slot the weapon is in, and the held item's plain use no slot.
 *
 * <h2>Why right-click was firing a power</h2>
 * <p>Spell Engine hands the <b>first</b> spell on the bar to the use key ({@code spellHotbarUseKey}). A
 * power slot is normally empty, and an empty hand has nothing to use, which is why this stayed hidden
 * until an Arsenal back weapon was equipped: Arsenal overrides {@code getMainHandStack} to return the
 * back-slot stack while it is drawn. Suddenly there was a real item in hand, right-click became a live
 * use, and the power went off.</p>
 *
 * <h2>Why after the bar is built (Spell Engine 1.10)</h2>
 * <p>{@code update} gives each spell its key and then sorts the slots by it: the use key's slot is only
 * ever looked at when right-click is used ({@code handleUseKey}, from {@code interactItem}), the others on
 * every tick. So a power left in the use key's place, whatever key it was then given, would wait for a
 * right-click that never comes. The finished bar is put right instead: each power's slot bound to the
 * primary power key ({@code X}), no vanilla alternative, and moved among the slots handled every tick;
 * the use key's place goes back to the held item, or to nothing. Both the input handling and the icon's
 * key hint read the slot, so the hint says {@code X} too.</p>
 *
 * <h2>A weapon's ability on its slot's number (2026-10-21)</h2>
 * <p>Spell Engine numbers the rest of the bar's spells 1, 2, 3 in the order it lists them, on the hotbar's
 * own number keys: so with a power and a sword out, pressing 2 cast the sword's ability instead of picking
 * slot 2, whatever was in it. Now the held weapon's (first) ability is cast with the number of the slot the
 * weapon is in, the one key that otherwise does nothing while it is held, and a second with right-click if
 * that is free. Switching to a weapon with its number does not cast too: Spell Engine leaves a number that
 * picked a slot alone until it is let go of.</p>
 *
 * <h2>No slot for what has no spell</h2>
 * <p>Spell Engine puts the held item's own use on the bar too, so a steak in hand came up as a spell slot
 * showing a steak. Right-click eats it with or without a slot; the slot is dropped. Whether the bar changed
 * is then told by what is shown, not by what Spell Engine built: it counts the shown bar against its own
 * new one, and a dropped slot would have made that differ every tick, and every change makes item use
 * wait four ticks.</p>
 *
 * <p><b>No modifier.</b> Spell Engine treats it as a key that must be <em>held</em>, so putting the
 * secondary key there would demand both at once to cast. The second key is the power's own, shown by
 * nothing; see {@code SpellHotbarPowerKeysMixin}.</p>
 */
@Mixin(SpellHotbar.class)
public class SpellHotbarPowerBindingMixin {

    /** How many slots the bar showed before this update. */
    @Unique
    private int cataclysm$shownBefore;

    @Inject(method = "update", at = @At("HEAD"))
    private void cataclysm$countShown(ClientPlayerEntity player, GameOptions options, CallbackInfoReturnable<Boolean> cir) {
        cataclysm$shownBefore = ((SpellHotbar) (Object) this).slots.size();
    }

    @Inject(method = "update", at = @At("RETURN"), cancellable = true)
    private void cataclysm$bindPowersToTheirOwnKey(ClientPlayerEntity player, GameOptions options, CallbackInfoReturnable<Boolean> cir) {
        SpellHotbar self = (SpellHotbar) (Object) this;
        SpellHotbar.Slot onUse = self.structuredSlots.onUseKey();
        List<SpellHotbar.Slot> slots = new ArrayList<>(self.slots.size());
        List<SpellHotbar.Slot> other = new ArrayList<>(self.structuredSlots.other());
        int selected = player.getInventory().selectedSlot;
        KeyBinding slotKey = selected >= 0 && selected < options.hotbarKeys.length ? options.hotbarKeys[selected] : null;
        int weaponSpells = 0;
        SpellHotbar.Slot second = null;
        boolean changed = false;

        for (SpellHotbar.Slot slot : self.slots) {
            if (slot == null || slot.option() == null) {
                // The held item's own use: right-click does it anyway.
                if (slot != null && slot.equals(onUse)) onUse = null;
                changed = true;
                continue;
            }
            Identifier id = slot.option().id();
            SpellHotbar.Slot bound = slot;
            boolean power = false;
            if (ClientPowerSlots.isPowerSpell(id)) {
                bound = new SpellHotbar.Slot(slot.option(), slot.itemStack(),
                        new WrappedKeybinding(PowerKeybindHandler.primary(), null), null);
                power = true;
            } else if (cataclysm$fromMainHand(player, id)) {
                weaponSpells++;
                if (weaponSpells == 1 && slotKey != null) {
                    bound = new SpellHotbar.Slot(slot.option(), slot.itemStack(), new WrappedKeybinding(slotKey, null), null);
                } else if (weaponSpells == 2) {
                    second = slot;
                }
            }
            if (bound != slot) {
                if (slot.equals(onUse)) onUse = null;
                other.remove(slot);
                if (power) other.add(0, bound);
                else other.add(bound);
                changed = true;
            }
            slots.add(bound);
        }

        // A second ability of the weapon's on right-click, if nothing else is there now.
        if (second != null && onUse == null) {
            SpellHotbar.Slot bound = new SpellHotbar.Slot(second.option(), second.itemStack(),
                    new WrappedKeybinding(options.useKey, WrappedKeybinding.VanillaAlternative.USE_KEY), null);
            slots.set(slots.indexOf(second), bound);
            other.remove(second);
            onUse = bound;
            changed = true;
        }

        if (changed) {
            self.slots = slots;
            self.structuredSlots = new SpellHotbar.StructuredSlots(onUse, other);
        }
        cir.setReturnValue(cataclysm$shownBefore != self.slots.size());
    }

    /** Whether {@code spellId} is one the held weapon brings: in its own container, or the bar's main-hand source. */
    @Unique
    private static boolean cataclysm$fromMainHand(ClientPlayerEntity player, Identifier spellId) {
        ItemStack held = player.getMainHandStack();
        if (held.isEmpty()) return false;
        SpellContainer container = SpellContainerHelper.containerFromItemStack(held);
        if (container != null && container.contains(spellId)) return true;
        SpellContainerSource.SourcedContainer source = SpellContainerSource.getFirstSourceOfSpell(spellId, player);
        return source != null && SpellContainerSource.MAIN_HAND.name().equals(source.name());
    }
}
