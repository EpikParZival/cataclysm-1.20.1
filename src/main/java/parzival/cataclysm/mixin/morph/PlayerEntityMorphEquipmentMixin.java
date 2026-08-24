package parzival.cataclysm.mixin.morph;

import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.morph.MorphHolder;
import parzival.cataclysm.morph.MorphLoadout;
import parzival.cataclysm.morph.MorphState;
import parzival.cataclysm.morph.client.render.MorphFormOverride;

/**
 * Dresses a player-form morph in the kit of the person it is imitating — and means it.
 *
 * <h2>Common, and that is the whole change</h2>
 * <p>This used to be registered client-side, which made the illusion structural: the server never ran
 * it, so nothing it returned could reach armour values, durability, enchantments or drops. It now runs
 * on <b>both sides</b>, so vanilla resolves the borrowed gear the same way it resolves anybody's —
 * {@code getArmor} adds up the borrowed pieces, {@code EnchantmentHelper} reads the borrowed
 * enchantments, and the attribute modifiers that come with them are applied on the equipment change.
 * Morphing into somebody in Protection IV netherite makes you as hard to kill as they are.</p>
 *
 * <p>That is a deliberate reversal of the earlier rule and it costs the safety that came with it. What
 * remains true: the <b>wearer's own inventory is never touched</b>. Their hotbar, armour slots and
 * off-hand still hold exactly what they held, so what drops on death is theirs, and the borrowed copy
 * takes any durability damage instead of the original — borrowed armour does not wear out, because
 * there is nothing real behind it to wear.</p>
 *
 * <h2>No render scoping any more</h2>
 * <p>The client half used to be gated on {@code MorphRenderContext} so the answer only applied while a
 * body was being drawn — otherwise the disguise leaked into the wearer's own HUD and into Spell
 * Engine's idea of what was equipped. Those reads are now <em>correct</em> rather than leaks: the gear
 * genuinely is what is equipped, and everything asking deserves the same answer as the server's.</p>
 *
 * <h2>An empty slot is part of the disguise</h2>
 * <p>A borrowed loadout that names a slot with nothing in it means the person being imitated has
 * nothing there, so the wearer has nothing there. Falling back to their own item on empty would leak
 * their kit through the illusion in exactly the places somebody checking would look.</p>
 *
 * <p>{@link MorphFormOverride} is consulted before the player's own state, because a transformation
 * draws two bodies at once and each is wearing a different loadout. It is client-only state and reads
 * as null on the server, which is what makes this one class correct on both sides.</p>
 */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntityMorphEquipmentMixin {

    /**
     * Armour only, and the off-hand is deliberately excluded.
     *
     * <h2>The off-hand cost somebody their items</h2>
     * <p>It was borrowed here briefly and it destroyed inventory. {@code getStackInHand} is
     * {@code getEquippedStack} underneath, and swapping hands is read-then-write:</p>
     *
     * <pre>
     * ItemStack held = player.getStackInHand(OFF_HAND);   // answered with the BORROWED stack
     * player.setStackInHand(OFF_HAND, mainHandStack);     // the real item is overwritten
     * player.setStackInHand(MAIN_HAND, held);             // and a copy of somebody else's appears
     * </pre>
     *
     * <p>So one press of F duplicated a borrowed item into the main hand and deleted whatever was
     * really in the off-hand, permanently, in survival. <b>Any slot that is written as well as read
     * cannot be lied to on the server.</b></p>
     *
     * <p>Armour is safe because it is read for protection and enchantments and written through
     * {@code equipStack}, which goes to the inventory rather than back through this. The off-hand is
     * still borrowed for <em>appearance</em> — see the client-side mixin, which is scoped to drawing —
     * and that is where the earlier reasoning for dropping it entirely was right all along.</p>
     */
    private static final EquipmentSlot[] CATACLYSM$REAL = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    @Inject(method = "getEquippedStack", at = @At("HEAD"), cancellable = true)
    private void cataclysm$borrowedEquipment(EquipmentSlot slot, CallbackInfoReturnable<ItemStack> cir) {
        if (slot.getType() != EquipmentSlot.Type.ARMOR) return;
        if (!(this instanceof MorphHolder holder)) return;

        MorphState override = MorphFormOverride.get();
        MorphState state = override != null ? override : holder.cataclysm$getMorph();

        if (state.kind() != MorphState.Kind.PLAYER || state.profile() == null) return;

        MorphLoadout loadout = holder.cataclysm$getLoadoutFor(state.profile().getId());

        // Slots the disguise does not cover are left entirely alone. "Not borrowed" is not the same
        // as "borrowed as nothing" — reading them the same way blanked the main hand.
        if (!loadout.covers(slot)) return;

        cir.setReturnValue(loadout.get(slot));
    }
}
