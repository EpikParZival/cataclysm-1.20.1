package parzival.cataclysm.character.build.power.illagerrts;

import dev.emi.trinkets.api.TrinketInventory;
import dev.emi.trinkets.api.TrinketsApi;
import java.util.UUID;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.character.CharacterFaces;
import parzival.cataclysm.character.CharacterSelectionManager;
import parzival.cataclysm.character.CharacterSpellBookAssigner;
import parzival.cataclysm.character.type.IllagerCharacter;

/**
 * The Illager's character book. It works exactly as every other character's book does (2026-12-08: "The pillager
 * book should work exactly like the rest"): stamped for whoever plays the Illager and bound, put on and kept on by
 * their selection, taken away when they switch to someone else, and whoever wears a stamped one is the Illager
 * ({@link CharacterSpellBookAssigner#characterOf}). The item grants the character only stamped; a username never does.
 *
 * <p>Books from before were portable: issued once, never bound, and their owner taken off them. {@link #update} makes
 * each one found like the rest: owned (by whoever plays the Illager and holds it, else by the account the Illager is
 * registered to) and bound. This is the character's book only; the Pillager Plus book of names is another thing.</p>
 */
public final class IllagerBook {
    private static final Identifier ITEM = new Identifier("cataclysm", "character/illager_spell_book");
    private static final java.util.Map<ServerPlayerEntity, Boolean> wearers = new java.util.WeakHashMap<>();

    private IllagerBook() {}

    public static boolean isBook(ItemStack stack) {
        return !stack.isEmpty() && ITEM.equals(Registries.ITEM.getId(stack.getItem()));
    }

    public static boolean isBookSlot(TrinketInventory inventory) {
        var type = inventory.getSlotType();
        return type != null && (("spell".equals(type.getGroup()) && "book".equals(type.getName()))
                || ("charm".equals(type.getGroup()) && "spell_book".equals(type.getName())));
    }

    /**
     * Whether {@code player} is the Illager: wears a stamped Illager book. On the server that is who they are
     * ({@link CharacterSpellBookAssigner#characterOf}, so nobody in a dream); on the client, which only draws and asks,
     * the stamped book in their book slot.
     */
    public static boolean isWearing(@Nullable PlayerEntity player) {
        if (player == null || !player.isAlive() || player.isSpectator()) return false;
        if (player instanceof ServerPlayerEntity serverPlayer) {
            return CharacterSpellBookAssigner.characterOf(serverPlayer).filter(IllagerCharacter.BOOK_KEY::equalsIgnoreCase).isPresent();
        }
        return TrinketsApi.getTrinketComponent(player).map(component ->
                component.getInventory().values().stream().flatMap(group -> group.values().stream())
                        .filter(IllagerBook::isBookSlot).anyMatch(inventory -> {
                            for (int i = 0; i < inventory.size(); i++) if (isStamped(inventory.getStack(i))) return true;
                            return false;
                        })).orElse(false);
    }

    private static boolean isStamped(ItemStack stack) {
        if (!isBook(stack)) return false;
        NbtCompound nbt = stack.getNbt();
        return nbt != null && nbt.getBoolean(CharacterSpellBookAssigner.ASSIGNED_TAG)
                && IllagerCharacter.BOOK_KEY.equalsIgnoreCase(nbt.getString(CharacterSpellBookAssigner.BOOK_KEY_TAG));
    }

    /**
     * An old portable book, held by {@code holder}, made like the rest: its owner and its binding back, everything
     * else on it kept. False if it is not one.
     */
    public static boolean migrate(ItemStack stack, ServerPlayerEntity holder) {
        if (!isBook(stack)) return false;
        NbtCompound nbt = stack.getNbt();
        if (nbt == null || !nbt.getBoolean(CharacterSpellBookAssigner.ASSIGNED_TAG)
                || nbt.containsUuid(CharacterSpellBookAssigner.OWNER_UUID_TAG)) return false;
        boolean playsIt = CharacterSelectionManager.getActiveBookKey(holder.getUuid())
                .filter(IllagerCharacter.BOOK_KEY::equalsIgnoreCase).isPresent();
        UUID owner = playsIt ? holder.getUuid() : CharacterFaces.accountOf(IllagerCharacter.BOOK_KEY).orElse(holder.getUuid());
        nbt.putUuid(CharacterSpellBookAssigner.OWNER_UUID_TAG, owner);
        nbt.putString(CharacterSpellBookAssigner.BOOK_KEY_TAG, "Illager");
        nbt.putBoolean("Unbreakable", true);
        if (!EnchantmentHelper.hasBindingCurse(stack)) stack.addEnchantment(Enchantments.BINDING_CURSE, 1);
        return true;
    }

    /** Every old portable book {@code player} has on them, in their inventory or worn, made like the rest. */
    public static void update(ServerPlayerEntity player) {
        boolean changed = false;
        for (int i = 0; i < player.getInventory().size(); i++) changed |= migrate(player.getInventory().getStack(i), player);
        if (changed) player.getInventory().markDirty();
        TrinketsApi.getTrinketComponent(player).ifPresent(component -> {
            for (var group : component.getInventory().values()) for (var inventory : group.values()) {
                boolean worn = false;
                for (int i = 0; i < inventory.size(); i++) worn |= migrate(inventory.getStack(i), player);
                if (worn) CharacterSpellBookAssigner.runInternalBookMutation(inventory::markDirty);
            }
        });
    }

    /** Refresh command suggestions when the equipment-based permissions change. */
    public static void refreshAccess(ServerPlayerEntity player) {
        boolean wearing = isWearing(player);
        Boolean previous = wearers.put(player, wearing);
        if (previous == null || previous != wearing) player.getServer().getCommandManager().sendCommandTree(player);
    }
}
