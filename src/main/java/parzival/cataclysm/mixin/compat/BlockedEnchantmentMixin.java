package parzival.cataclysm.mixin.compat;

import java.util.Set;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Hard-disables enchantments whose own config switch doesn't actually turn them off.
 *
 * <h2>Why this exists</h2>
 * <p>Spell Power's {@code config/spell_power/enchantments.json} has an {@code enabled} flag per
 * enchantment, and for seven of the eight it works — {@code AmplifierEnchantment} folds
 * {@code config.enabled} into {@code isAvailableForRandomSelection()},
 * {@code isAvailableForEnchantedBookOffer()} and {@code getMaxLevel()}, which is enough to keep them
 * out of enchanting tables, {@code enchant_with_levels} loot and villager book trades.</p>
 *
 * <p><b>{@code spell_power:magic_protection} is the exception.</b> It's a
 * {@code MagicProtectionEnchantment extends ProtectionEnchantment}, and that class overrides neither
 * availability method — its {@code getMaxLevel()} returns {@code config.max_level} with no
 * {@code enabled} check at all. Setting {@code "enabled": false} on it changes nothing; it keeps
 * rolling onto armour. Which is a shame, because armour is the only thing it goes on.</p>
 *
 * <p>{@code "max_level": 0} isn't a fix either. It does drop the enchantment out of
 * {@code EnchantmentHelper.getPossibleEntries} — that loop runs {@code maxLevel} down to
 * {@code minLevel} and never executes — so tables and {@code enchant_with_levels} are covered. But
 * {@code EnchantRandomlyLootFunction} and the villager book factory both go through
 * {@code MathHelper.nextInt(random, minLevel, maxLevel)}, which is
 * {@code min >= max ? min : random.nextInt(max - min + 1) + min}. With min 1 and max 0 that returns
 * <em>1</em>, so those paths keep handing out level-one Magic Protection instead of skipping it.</p>
 *
 * <h2>What this covers</h2>
 * <p>Three hooks, because no single one closes every door:</p>
 * <ul>
 *   <li>{@code isAvailableForRandomSelection} — enchanting tables and {@code enchant_with_levels}
 *       (via {@code getPossibleEntries}), and {@code enchant_randomly}, which filters on it directly.</li>
 *   <li>{@code isAvailableForEnchantedBookOffer} — librarian book trades.</li>
 *   <li>{@code isAcceptableItem} — anvils, {@code /enchant}, and {@code enchant_randomly}'s second
 *       filter. Note this is <em>not</em> what {@code getPossibleEntries} consults: that one asks
 *       {@code enchantment.type.isAcceptableItem(Item)}, the {@code EnchantmentTarget}, which is why
 *       the first hook is still needed.</li>
 * </ul>
 *
 * <p>Deliberately not touched: existing items. An enchantment already written into an item's NBT
 * keeps working — this only stops new ones being generated. Gear that already rolled these needs a
 * grindstone (or to simply be replaced).</p>
 *
 * <p>The blocked flag is resolved once per enchantment instance and cached, so the hot
 * {@code isAcceptableItem} path costs a null check after the first call. Add ids to {@link #BLOCKED}
 * to kill any other enchantment outright.</p>
 */
@Mixin(Enchantment.class)
public class BlockedEnchantmentMixin {

    /**
     * Enchantments that must never be generated, whatever their own config says.
     *
     * <p>The other Spell Power enchantments and Spell Engine's {@code infinity} are handled by
     * {@code "enabled": false} in their own configs and deliberately aren't listed here — leaving
     * them to the mod's own switch keeps the config file the source of truth for everything that
     * honours it.</p>
     */
    @Unique
    private static final Set<Identifier> CATACLYSM$BLOCKED = Set.of(
            new Identifier("spell_power", "magic_protection")
    );

    /** Null until first resolved; enchantments are queried far too often to look the id up each time. */
    @Unique
    private Boolean cataclysm$blocked;

    @Unique
    private boolean cataclysm$isBlocked() {
        if (this.cataclysm$blocked == null) {
            Identifier id = Registries.ENCHANTMENT.getId((Enchantment) (Object) this);
            this.cataclysm$blocked = id != null && CATACLYSM$BLOCKED.contains(id);
        }

        return this.cataclysm$blocked;
    }

    @Inject(method = "isAvailableForRandomSelection", at = @At("HEAD"), cancellable = true)
    private void cataclysm$blockRandomSelection(CallbackInfoReturnable<Boolean> cir) {
        if (cataclysm$isBlocked()) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "isAvailableForEnchantedBookOffer", at = @At("HEAD"), cancellable = true)
    private void cataclysm$blockBookOffer(CallbackInfoReturnable<Boolean> cir) {
        if (cataclysm$isBlocked()) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "isAcceptableItem(Lnet/minecraft/item/ItemStack;)Z", at = @At("HEAD"), cancellable = true)
    private void cataclysm$blockAcceptableItem(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (cataclysm$isBlocked()) {
            cir.setReturnValue(false);
        }
    }
}
