package parzival.cataclysm.mixin.character.build.power.morphing.client;

import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.build.power.morphing.MorphHolder;
import parzival.cataclysm.character.build.power.morphing.MorphLoadout;
import parzival.cataclysm.character.build.power.morphing.MorphState;
import parzival.cataclysm.character.build.power.morphing.client.render.MorphRenderScopes;

/**
 * The borrowed off-hand item, for appearance and nothing else.
 *
 * <h2>Why this one is client-side and scoped, when the armour is not</h2>
 * <p>Borrowed armour is resolved on the server and genuinely applies. The off-hand cannot be, and the
 * reason is not caution — it is that {@code getStackInHand} is {@code getEquippedStack} underneath, and
 * swapping hands reads the off-hand and then writes to it. Answering that read with somebody else's
 * item made one press of F overwrite the real one and duplicate the borrowed one into the main hand.
 * <b>A slot that is written as well as read cannot be lied to.</b></p>
 *
 * <p>So this is client-only and bracketed by {@code MorphRenderScopes}: it answers only while a body is
 * actually being drawn, which is the one moment nothing is going to write the result back. Outside that
 * — the hotbar widget, the inventory screen, Spell Engine asking what is equipped, and every hand swap —
 * the wearer's own item is returned, because it is genuinely still theirs.</p>
 */
@Mixin(PlayerEntity.class)
public abstract class OffhandAppearanceMorphMixin {

    @Inject(method = "getEquippedStack", at = @At("HEAD"), cancellable = true)
    private void cataclysm$borrowedOffhandAppearance(EquipmentSlot slot,
                                                     CallbackInfoReturnable<ItemStack> cir) {
        if (slot != EquipmentSlot.OFFHAND) return;
        if (!MorphRenderScopes.isRendering()) return;
        if (!(this instanceof MorphHolder holder)) return;

        MorphState override = MorphRenderScopes.formOverride();
        MorphState state = override != null ? override : holder.cataclysm$getMorph();

        if (state.kind() != MorphState.Kind.PLAYER || state.profile() == null) return;

        MorphLoadout loadout = holder.cataclysm$getLoadoutFor(state.profile().getId());
        if (!loadout.covers(slot)) return;

        cir.setReturnValue(loadout.get(slot));
    }
}
