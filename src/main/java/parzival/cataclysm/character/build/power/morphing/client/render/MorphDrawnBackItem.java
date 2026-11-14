package parzival.cataclysm.character.build.power.morphing.client.render;

import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.entity.player.PlayerEntity;
import parzival.cataclysm.compat.ArsenalBackSlotCompat;
import parzival.cataclysm.character.build.power.morphing.MorphHolder;
import parzival.cataclysm.character.build.power.morphing.MorphLoadout;
import parzival.cataclysm.character.build.power.morphing.MorphState;

/**
 * What a disguise appears to be holding once it has drawn the borrowed back-slot weapon.
 *
 * <h2>Appearance only, and that is the request</h2>
 * <p>Everything else borrowed is real — armour points, enchantments, attribute modifiers all resolve
 * from the imitated player's kit. <b>This one is not.</b> Drawing a borrowed back slot still puts your
 * own weapon in your hand and still swings it; only the model in the hand is theirs. Imitating somebody
 * carrying a piece of mutton should not disarm you, and the slot itself is left showing your real item
 * so nothing about the inventory lies.</p>
 *
 * <p>Which makes this the one place the illusion is deliberately thinner than the rest, rather than an
 * oversight: a hand render is cosmetic by nature, and swapping the item underneath it would mean writing
 * to the wearer's real inventory and restoring it afterwards.</p>
 */
public final class MorphDrawnBackItem {

    private MorphDrawnBackItem() {
    }

    /**
     * The stack to draw in {@code player}'s hand in place of {@code held}, or {@code held} itself.
     *
     * <p>Answers unchanged unless all of it lines up: a player form is worn, its loadout has an opinion
     * about the back slot, and Arsenal says this player currently has their back weapon in hand. The
     * last check is what keeps an ordinary sword from turning into somebody else's mutton.</p>
     */
    public static ItemStack substitute(PlayerEntity player, ItemStack held) {
        if (held.isEmpty()) return held;
        if (!ArsenalBackSlotCompat.isHoldingBackWeapon(player)) return held;
        if (!(player instanceof MorphHolder holder)) return held;

        MorphState override = MorphRenderScopes.formOverride();
        MorphState state = override != null ? override : holder.cataclysm$getMorph();
        if (state.kind() != MorphState.Kind.PLAYER || state.profile() == null) return held;

        MorphLoadout loadout = holder.cataclysm$getLoadoutFor(state.profile().getId());
        if (!loadout.coversBack()) return held;

        ItemStack borrowed = loadout.backOrEmpty();
        // An imitated player with an empty back slot leaves the wearer's own weapon alone rather than
        // emptying their hands: the disguise has nothing to show there, not nothing to hold.
        return borrowed.isEmpty() ? held : borrowed;
    }

    /** Off-hand is borrowed outright, so it needs none of this. Kept for the reader's benefit. */
    static final EquipmentSlot HANDLED_ELSEWHERE = EquipmentSlot.OFFHAND;
}
