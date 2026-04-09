package parzival.cataclysm.character;

import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;

import java.util.List;
import java.util.Optional;

public final class CharacterSpellBookAssigner {
    private static final String ASSIGNED_TAG = "CataclysmAssignedSpellBook";
    private static final String BOOK_KEY_TAG = "CataclysmSpellBookKey";
    private static final String OWNER_UUID_TAG = "CataclysmBoundOwner";

    private CharacterSpellBookAssigner() {
    }

    public static void register() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> ensureAssignedBook(handler.player));
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> ensureAssignedBook(newPlayer));
    }

    private static void ensureAssignedBook(ServerPlayerEntity player) {
        Optional<String> maybeBookKey = CharacterSpellBookRegistry.getBookKey(player.getUuid());
        if (maybeBookKey.isEmpty()) {
            return;
        }

        String bookKey = maybeBookKey.get();
        Optional<Item> maybeBookItem = resolveSpellBookItem(bookKey);
        if (maybeBookItem.isEmpty()) {
            Cataclysm.LOGGER.warn("Could not resolve spell book item for key {}", bookKey);
            return;
        }

        Item bookItem = maybeBookItem.get();
        if (hasAssignedBook(player, bookItem, bookKey)) {
            return;
        }

        ItemStack stack = new ItemStack(bookItem);
        NbtCompound nbt = stack.getOrCreateNbt();
        nbt.putBoolean(ASSIGNED_TAG, true);
        nbt.putString(BOOK_KEY_TAG, bookKey);
        nbt.putUuid(OWNER_UUID_TAG, player.getUuid());

        player.giveItemStack(stack);
        player.playerScreenHandler.sendContentUpdates();
        player.sendMessage(Text.literal("Your character spell book answers your call."), true);
    }

    private static boolean hasAssignedBook(ServerPlayerEntity player, Item bookItem, String bookKey) {
        for (int i = 0; i < player.getInventory().size(); i++) {
            ItemStack stack = player.getInventory().getStack(i);
            if (stack.isEmpty() || stack.getItem() != bookItem) {
                continue;
            }

            if (!stack.hasNbt()) {
                continue;
            }

            NbtCompound nbt = stack.getNbt();
            if (nbt == null) {
                continue;
            }

            if (!nbt.getBoolean(ASSIGNED_TAG)) {
                continue;
            }

            if (!bookKey.equals(nbt.getString(BOOK_KEY_TAG))) {
                continue;
            }

            if (!nbt.containsUuid(OWNER_UUID_TAG) || !player.getUuid().equals(nbt.getUuid(OWNER_UUID_TAG))) {
                continue;
            }

            return true;
        }

        return false;
    }

    private static Optional<Item> resolveSpellBookItem(String bookKey) {
        List<Identifier> candidates = List.of(
                new Identifier(Cataclysm.MOD_ID, bookKey + "_spell_book"),
                new Identifier(Cataclysm.MOD_ID, "spell_book/" + bookKey),
                new Identifier(Cataclysm.MOD_ID, bookKey)
        );

        for (Identifier id : candidates) {
            Optional<Item> item = Registries.ITEM.getOrEmpty(id);
            if (item.isPresent()) {
                return item;
            }
        }

        return Optional.empty();
    }
}
