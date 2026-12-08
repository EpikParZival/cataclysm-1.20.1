package parzival.cataclysm.character.build.power.illagerrts;

import dev.emi.trinkets.api.TrinketInventory;
import dev.emi.trinkets.api.TrinketsApi;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import parzival.cataclysm.character.CharacterSelectionManager;
import parzival.cataclysm.character.type.IllagerCharacter;
import parzival.cataclysm.dreamscape.Dreamscape;

/** The item grants the character; a username or old bound-owner tag never does. */
public final class IllagerBook {
    private static final Identifier ITEM = new Identifier("cataclysm", "character/illager_spell_book");
    public static final String ISSUED = "cataclysm_illager_book_issued";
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

    public static boolean isWearing(PlayerEntity player) {
        if (player == null || !player.isAlive() || player.isSpectator()
                || player instanceof ServerPlayerEntity serverPlayer && Dreamscape.isDreaming(serverPlayer)) return false;
        return TrinketsApi.getTrinketComponent(player).map(component ->
                component.getInventory().values().stream().flatMap(group -> group.values().stream())
                        .filter(IllagerBook::isBookSlot).anyMatch(inventory -> {
                            for (int i = 0; i < inventory.size(); i++) if (isBook(inventory.getStack(i))) return true;
                            return false;
                        })).orElse(false);
    }

    public static boolean isSelected(PlayerEntity player) {
        return CharacterSelectionManager.getActiveBookKey(player.getUuid())
                .filter(IllagerCharacter.BOOK_KEY::equalsIgnoreCase).isPresent();
    }

    public static boolean unlocks(TrinketInventory inventory, PlayerEntity player) {
        if (isSelected(player)) return true;
        for (int i = 0; i < inventory.size(); i++) if (isBook(inventory.getStack(i))) return true;
        return false;
    }

    /** Migrate existing books without replacing them or losing their Pillager Plus data. */
    public static boolean normalize(ItemStack stack) {
        if (!isBook(stack)) return false;
        var nbt = stack.getOrCreateNbt();
        boolean changed = nbt.contains("CataclysmBoundOwner")
                || !"Illager".equals(nbt.getString("CataclysmSpellBookKey"));
        nbt.remove("CataclysmBoundOwner");
        nbt.putString("CataclysmSpellBookKey", "Illager");
        var enchantments = EnchantmentHelper.get(stack);
        if (enchantments.remove(Enchantments.BINDING_CURSE) != null) {
            EnchantmentHelper.set(enchantments, stack);
            changed = true;
        }
        return changed;
    }

    public static void update(ServerPlayerEntity player) {
        for (int i = 0; i < player.getInventory().size(); i++) {
            ItemStack stack = player.getInventory().getStack(i);
            if (isBook(stack)) player.addCommandTag(ISSUED);
            if (normalize(stack)) player.getInventory().markDirty();
        }
        TrinketsApi.getTrinketComponent(player).ifPresent(component -> {
            for (var group : component.getInventory().values()) for (var inventory : group.values()) {
                for (int i = 0; i < inventory.size(); i++) {
                    ItemStack stack = inventory.getStack(i);
                    if (isBook(stack)) player.addCommandTag(ISSUED);
                    if (normalize(stack)) inventory.markDirty();
                }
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
