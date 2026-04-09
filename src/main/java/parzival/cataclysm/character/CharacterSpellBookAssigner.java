package parzival.cataclysm.character;

import dev.emi.trinkets.api.TrinketInventory;
import dev.emi.trinkets.api.TrinketsApi;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.type.parzival.ability.SwimmingDisablility;
import parzival.cataclysm.character.type.rafiu.ability.PillagerAura;

import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class CharacterSpellBookAssigner {
    private static final String ASSIGNED_TAG = "CataclysmAssignedSpellBook";
    private static final String BOOK_KEY_TAG = "CataclysmSpellBookKey";
    private static final String OWNER_UUID_TAG = "CataclysmBoundOwner";

    private static final String SPELL_GROUP = "spell";
    private static final String BOOK_SLOT = "book";

    private CharacterSpellBookAssigner() {
    }

    public static void register() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> ensureAssignedBook(handler.player));
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> ensureAssignedBook(newPlayer));

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                ensureAssignedBook(player);
                tickCharacterAbilities(player);
            }
        });
    }

    private static void tickCharacterAbilities(ServerPlayerEntity player) {
        Optional<String> maybeBookKey = CharacterSpellBookRegistry.getBookKey(player.getUuid());
        if (maybeBookKey.isEmpty()) {
            return;
        }

        String bookKey = maybeBookKey.get();
        if (!isAssignedBookEquipped(player, bookKey)) {
            return;
        }

        switch (bookKey) {
            case "parzival" -> SwimmingDisablility.applyTo(player);
            case "rafiu" -> PillagerAura.tick(player);
        }
    }

    private static void ensureAssignedBook(ServerPlayerEntity player) {
        Optional<String> maybeBookKey = CharacterSpellBookRegistry.getBookKey(player.getUuid());
        if (maybeBookKey.isEmpty()) {
            return;
        }

        String bookKey = maybeBookKey.get();
        Optional<Item> maybeBookItem = resolveSpellBookItem(bookKey);
        if (maybeBookItem.isEmpty()) {
            Cataclysm.LOGGER.warn("Could not resolve character spell book item for key {}", bookKey);
            return;
        }

        Optional<TrinketInventory> maybeSpellBookSlot = getSpellBookSlot(player);
        if (maybeSpellBookSlot.isEmpty()) {
            Cataclysm.LOGGER.warn("Could not resolve Trinkets spell/book slot for {}", player.getName().getString());
            return;
        }

        Item bookItem = maybeBookItem.get();
        TrinketInventory spellBookSlot = maybeSpellBookSlot.get();
        ItemStack equipped = spellBookSlot.getStack(0);

        if (isAssignedBookStack(player, equipped, bookItem, bookKey)) {
            return;
        }

        if (!equipped.isEmpty()) {
            ItemStack displaced = equipped.copy();
            if (!player.getInventory().insertStack(displaced)) {
                return;
            }
            spellBookSlot.setStack(0, ItemStack.EMPTY);
        }

        ItemStack assignedBook = takeAssignedBookFromInventory(player, bookItem, bookKey)
                .orElseGet(() -> createAssignedBook(bookItem, bookKey, player));

        spellBookSlot.setStack(0, assignedBook);
        spellBookSlot.markDirty();
        player.playerScreenHandler.sendContentUpdates();
        player.sendMessage(Text.literal("Your character spell book answers your call."), true);

        removeDuplicateAssignedBooksFromInventory(player, bookItem, bookKey);
    }

    private static boolean isAssignedBookEquipped(ServerPlayerEntity player, String bookKey) {
        Optional<Item> maybeBookItem = resolveSpellBookItem(bookKey);
        if (maybeBookItem.isEmpty()) {
            return false;
        }

        Optional<TrinketInventory> maybeSpellBookSlot = getSpellBookSlot(player);
        if (maybeSpellBookSlot.isEmpty()) {
            return false;
        }

        return isAssignedBookStack(player, maybeSpellBookSlot.get().getStack(0), maybeBookItem.get(), bookKey);
    }

    private static Optional<TrinketInventory> getSpellBookSlot(ServerPlayerEntity player) {
        Optional<Map<String, Map<String, TrinketInventory>>> maybeInventoryMap = TrinketsApi.getTrinketComponent(player)
                .map(component -> component.getInventory());

        if (maybeInventoryMap.isEmpty()) {
            return Optional.empty();
        }

        Map<String, Map<String, TrinketInventory>> inventoryMap = maybeInventoryMap.get();
        Map<String, TrinketInventory> spellGroup = inventoryMap.get(SPELL_GROUP);
        if (spellGroup == null) {
            return Optional.empty();
        }

        return Optional.ofNullable(spellGroup.get(BOOK_SLOT));
    }

    private static Optional<ItemStack> takeAssignedBookFromInventory(ServerPlayerEntity player, Item bookItem, String bookKey) {
        for (int i = 0; i < player.getInventory().size(); i++) {
            ItemStack stack = player.getInventory().getStack(i);
            if (!isAssignedBookStack(player, stack, bookItem, bookKey)) {
                continue;
            }

            ItemStack removed = stack.copy();
            player.getInventory().setStack(i, ItemStack.EMPTY);
            return Optional.of(removed);
        }

        return Optional.empty();
    }

    private static void removeDuplicateAssignedBooksFromInventory(ServerPlayerEntity player, Item bookItem, String bookKey) {
        boolean foundOne = false;

        for (int i = 0; i < player.getInventory().size(); i++) {
            ItemStack stack = player.getInventory().getStack(i);
            if (!isAssignedBookStack(player, stack, bookItem, bookKey)) {
                continue;
            }

            if (!foundOne) {
                foundOne = true;
                continue;
            }

            player.getInventory().setStack(i, ItemStack.EMPTY);
        }
    }

    private static ItemStack createAssignedBook(Item bookItem, String bookKey, ServerPlayerEntity player) {
        ItemStack stack = new ItemStack(bookItem);
        NbtCompound nbt = stack.getOrCreateNbt();
        nbt.putBoolean(ASSIGNED_TAG, true);
        nbt.putString(BOOK_KEY_TAG, bookKey);
        nbt.putUuid(OWNER_UUID_TAG, player.getUuid());
        return stack;
    }

    private static boolean isAssignedBookStack(ServerPlayerEntity player, ItemStack stack, Item bookItem, String bookKey) {
        if (stack.isEmpty() || stack.getItem() != bookItem) {
            return false;
        }

        if (!stack.hasNbt()) {
            return false;
        }

        NbtCompound nbt = stack.getNbt();
        if (nbt == null) {
            return false;
        }

        if (!nbt.getBoolean(ASSIGNED_TAG)) {
            return false;
        }

        if (!bookKey.equals(nbt.getString(BOOK_KEY_TAG))) {
            return false;
        }

        return nbt.containsUuid(OWNER_UUID_TAG) && player.getUuid().equals(nbt.getUuid(OWNER_UUID_TAG));
    }

    private static Optional<Item> resolveSpellBookItem(String bookKey) {
        List<Identifier> candidates = List.of(
                new Identifier(Cataclysm.MOD_ID, bookKey),
                new Identifier(Cataclysm.MOD_ID, bookKey + "_spell_book")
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