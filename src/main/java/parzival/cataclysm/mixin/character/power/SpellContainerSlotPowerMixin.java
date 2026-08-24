package parzival.cataclysm.mixin.character.power;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.spell_engine.api.spell.SpellContainer;
import net.spell_engine.internals.SpellContainerHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.power.client.ClientPowerSlots;

/**
 * Makes a character power's spell appear on the spell hotbar because of the <b>slot</b> the player
 * has selected, not because of what they happen to be holding.
 *
 * <h2>Why here</h2>
 * <p>{@code SpellHotbar.update} — the client tick that decides what the spell bar shows and which
 * keys cast it — opens with {@code getEquipped(player.getMainHandStack(), player)}, and everything
 * downstream is derived from that one container. Injecting at its return is therefore the single
 * point that reaches the icon, the keybind labels, the cooldown sweep and the cast request together.
 * Hooking the HUD widget alone would have drawn an icon that no key would fire.</p>
 *
 * <p>Spell Engine offers no API for this — its public surface is combat events and item config, with
 * nothing that lets a mod contribute to a container — so a mixin is the only route.</p>
 *
 * <h2>Client-only, and that is enough</h2>
 * <p>Registered in the client mixin list because {@code getEquipped(ItemStack, PlayerEntity)} has
 * exactly two callers in the jar, {@code SpellHotbar} and {@code TrinketsCompat}, and the first is
 * client-side input. It needs no server counterpart because <b>the server never checks spell
 * ownership at all</b>: {@code SpellHelper.attemptCasting} tests the registry, the cooldown and
 * ammo, then performs whatever spell the client asked for. The real gate is the book check in
 * {@code PowerSpellCasting}, which is where it has to stay — this mixin only decides what the
 * player is <em>offered</em>.</p>
 */
@Mixin(SpellContainerHelper.class)
public class SpellContainerSlotPowerMixin {

    @Inject(
            method = "getEquipped(Lnet/minecraft/item/ItemStack;Lnet/minecraft/entity/player/PlayerEntity;)Lnet/spell_engine/api/spell/SpellContainer;",
            at = @At("RETURN"),
            cancellable = true)
    private static void cataclysm$offerSelectedSlotPower(ItemStack stack, PlayerEntity player,
                                                         CallbackInfoReturnable<SpellContainer> cir) {
        SpellContainer merged = ClientPowerSlots.merge(player, cir.getReturnValue());
        if (merged != null) {
            cir.setReturnValue(merged);
        }
    }
}
