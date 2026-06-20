package parzival.cataclysm.character;

import dev.emi.trinkets.api.TrinketComponent;
import dev.emi.trinkets.api.TrinketInventory;
import dev.emi.trinkets.api.TrinketsApi;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.screen.slot.Slot;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.type.parzival.ability.SwimmingDisablility;
import parzival.cataclysm.character.type.rafiu.ability.PillagerAura;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class CharacterSpellBookAssigner {
    private static final String ASSIGNED_TAG = "CataclysmAssignedSpellBook";
    private static final String BOOK_KEY_TAG = "CataclysmSpellBookKey";
    private static final String OWNER_UUID_TAG = "CataclysmBoundOwner";

    private static final String SPELL_GROUP = "spell";
    private static final String BOOK_SLOT = "book";
    private static final int MAX_ASSIGNMENT_RETRIES = 200;
    private static final int REDUNDANCY_CHECK_INTERVAL = 20;

    private static final Map<UUID, Integer> PENDING_ASSIGNMENTS = new HashMap<>();
    private static final ThreadLocal<Integer> INTERNAL_BOOK_MUTATION_DEPTH = ThreadLocal.withInitial(() -> 0);

    private CharacterSpellBookAssigner() {
    }

    public static void register() {
        PillagerAura.register();

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> queueAssignment(handler.player));
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> queueAssignment(newPlayer));

        UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (world.isClient() || !(player instanceof ServerPlayerEntity serverPlayer)) {
                return ActionResult.PASS;
            }

            handleCharacterInteraction(serverPlayer, entity);
            return ActionResult.PASS;
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            processPendingAssignments(server);

            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                Optional<String> maybeBookKey = CharacterSpellBookRegistry.getBookKey(player.getUuid());
                if (maybeBookKey.isEmpty()) {
                    continue;
                }

                if (player.age % REDUNDANCY_CHECK_INTERVAL == 0 && !hasEquippedAssignedBook(player, maybeBookKey.get())) {
                    ensureAssignedBook(player);
                }

                tickCharacterAbilities(player);
            }
        });
    }

    public static boolean isInternalBookMutation() {
        return INTERNAL_BOOK_MUTATION_DEPTH.get() > 0;
    }

    public static void runInternalBookMutation(Runnable action) {
        INTERNAL_BOOK_MUTATION_DEPTH.set(INTERNAL_BOOK_MUTATION_DEPTH.get() + 1);
        try {
            action.run();
        } finally {
            INTERNAL_BOOK_MUTATION_DEPTH.set(Math.max(0, INTERNAL_BOOK_MUTATION_DEPTH.get() - 1));
        }
    }

    public static boolean hasEquippedAssignedBook(ServerPlayerEntity player, String bookKey) {
        Optional<Item> maybeBookItem = resolveSpellBookItem(bookKey);
        if (maybeBookItem.isEmpty()) {
            return false;
        }

        Optional<SpellBookSlotTarget> maybeSlot = findSpellBookSlot(player);
        if (maybeSlot.isEmpty()) {
            return false;
        }

        SpellBookSlotTarget slot = maybeSlot.get();
        return isAssignedBookStack(player, slot.getStack(), maybeBookItem.get(), bookKey);
    }

    public static boolean shouldLockCharacterSpellBookInventory(TrinketInventory inventory) {
        if (!isSpellBookSlot(inventory)) {
            return false;
        }

        if (inventory.getComponent() == null || inventory.getComponent().getEntity() == null) {
            return false;
        }

        if (!(inventory.getComponent().getEntity() instanceof ServerPlayerEntity player)) {
            return false;
        }

        return CharacterSpellBookRegistry.getBookKey(player.getUuid()).isPresent();
    }

    public static boolean shouldLockCharacterSpellBookScreenSlot(Slot slot) {
        if (!(slot.inventory instanceof TrinketInventory trinketInventory)) {
            return false;
        }

        if (!isSpellBookSlot(trinketInventory)) {
            return false;
        }

        if (trinketInventory.getComponent() == null || trinketInventory.getComponent().getEntity() == null) {
            return false;
        }

        if (!(trinketInventory.getComponent().getEntity() instanceof ServerPlayerEntity player)) {
            return false;
        }

        return CharacterSpellBookRegistry.getBookKey(player.getUuid()).isPresent();
    }

    public static boolean isAssignedCharacterBook(ItemStack stack, PlayerEntity player) {
        if (stack.isEmpty() || !stack.hasNbt()) {
            return false;
        }

        NbtCompound nbt = stack.getNbt();
        if (nbt == null || !nbt.getBoolean(ASSIGNED_TAG)) {
            return false;
        }

        return nbt.containsUuid(OWNER_UUID_TAG) && player.getUuid().equals(nbt.getUuid(OWNER_UUID_TAG));
    }

    public static void purgeAssignedBooks(ServerPlayerEntity player) {
        Optional<String> maybeBookKey = CharacterSpellBookRegistry.getBookKey(player.getUuid());
        if (maybeBookKey.isEmpty()) {
            return;
        }

        Optional<Item> maybeBookItem = resolveSpellBookItem(maybeBookKey.get());
        if (maybeBookItem.isEmpty()) {
            return;
        }

        Item bookItem = maybeBookItem.get();

        Optional<SpellBookSlotTarget> maybeSlot = findSpellBookSlot(player);
        if (maybeSlot.isPresent()) {
            SpellBookSlotTarget slot = maybeSlot.get();
            if (isAssignedBookStack(player, slot.getStack(), bookItem, maybeBookKey.get())) {
                runInternalBookMutation(() -> {
                    slot.setStack(ItemStack.EMPTY);
                    slot.markDirty();
                });
            }
        }

        removeAssignedBooksFromInventory(player, bookItem, maybeBookKey.get());
        player.playerScreenHandler.sendContentUpdates();
    }

    private static void queueAssignment(ServerPlayerEntity player) {
        if (CharacterSpellBookRegistry.getBookKey(player.getUuid()).isPresent()) {
            PENDING_ASSIGNMENTS.put(player.getUuid(), MAX_ASSIGNMENT_RETRIES);
        }
    }

    private static void processPendingAssignments(MinecraftServer server) {
        Iterator<Map.Entry<UUID, Integer>> iterator = PENDING_ASSIGNMENTS.entrySet().iterator();

        while (iterator.hasNext()) {
            Map.Entry<UUID, Integer> entry = iterator.next();
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(entry.getKey());

            if (player == null) {
                iterator.remove();
                continue;
            }

            if (ensureAssignedBook(player)) {
                iterator.remove();
                continue;
            }

            int retriesLeft = entry.getValue() - 1;
            if (retriesLeft <= 0) {
                Cataclysm.LOGGER.warn("Failed to assign spell book slot for {}", player.getName().getString());
                iterator.remove();
            } else {
                entry.setValue(retriesLeft);
            }
        }
    }

    private static void tickCharacterAbilities(ServerPlayerEntity player) {
        Optional<String> maybeBookKey = CharacterSpellBookRegistry.getBookKey(player.getUuid());
        if (maybeBookKey.isEmpty()) {
            return;
        }

        String bookKey = maybeBookKey.get();
        if (!hasEquippedAssignedBook(player, bookKey)) {
            return;
        }

        switch (bookKey) {
            case "parzival" -> SwimmingDisablility.applyTo(player);
            case "rafiu" -> PillagerAura.tick(player);
        }
    }

    private static void handleCharacterInteraction(ServerPlayerEntity player, Entity entity) {
        Optional<String> maybeBookKey = CharacterSpellBookRegistry.getBookKey(player.getUuid());
        if (maybeBookKey.isEmpty()) {
            return;
        }

        String bookKey = maybeBookKey.get();
        if (!hasEquippedAssignedBook(player, bookKey)) {
            return;
        }

        switch (bookKey) {
            case "rafiu" -> PillagerAura.onUseEntity(player, entity);
        }
    }

    private static boolean ensureAssignedBook(ServerPlayerEntity player) {
        Optional<String> maybeBookKey = CharacterSpellBookRegistry.getBookKey(player.getUuid());
        if (maybeBookKey.isEmpty()) {
            return true;
        }

        String bookKey = maybeBookKey.get();
        Optional<Item> maybeBookItem = resolveSpellBookItem(bookKey);
        if (maybeBookItem.isEmpty()) {
            Cataclysm.LOGGER.warn("Could not resolve character spell book item for key {}", bookKey);
            return true;
        }

        Optional<SpellBookSlotTarget> maybeSlot = findSpellBookSlot(player);
        if (maybeSlot.isEmpty()) {
            return false;
        }

        Item bookItem = maybeBookItem.get();
        SpellBookSlotTarget slot = maybeSlot.get();
        ItemStack equipped = slot.getStack();

        if (isAssignedBookStack(player, equipped, bookItem, bookKey)) {
            removeAssignedBooksFromInventory(player, bookItem, bookKey);
            return true;
        }

        if (!equipped.isEmpty()) {
            ItemStack displaced = equipped.copy();
            if (!player.getInventory().insertStack(displaced)) {
                return false;
            }
        }

        ItemStack assignedBook = takeAssignedBookFromInventory(player, bookItem, bookKey)
                .orElseGet(() -> createAssignedBook(bookItem, bookKey, player));

        runInternalBookMutation(() -> {
            slot.setStack(assignedBook);
            slot.markDirty();
        });

        removeAssignedBooksFromInventory(player, bookItem, bookKey);
        player.playerScreenHandler.sendContentUpdates();
        return true;
    }

    private static Optional<SpellBookSlotTarget> findSpellBookSlot(ServerPlayerEntity player) {
        for (Slot slot : player.playerScreenHandler.slots) {
            if (slot.inventory instanceof TrinketInventory trinketInventory && isSpellBookSlot(trinketInventory)) {
                return Optional.of(SpellBookSlotTarget.fromScreenSlot(slot, trinketInventory));
            }
        }

        Optional<TrinketComponent> maybeComponent = TrinketsApi.getTrinketComponent(player);
        if (maybeComponent.isEmpty()) {
            return Optional.empty();
        }

        Map<String, Map<String, TrinketInventory>> inventoryMap = maybeComponent.get().getInventory();
        for (Map<String, TrinketInventory> group : inventoryMap.values()) {
            if (group == null) {
                continue;
            }

            for (TrinketInventory inventory : group.values()) {
                if (inventory != null && isSpellBookSlot(inventory)) {
                    return Optional.of(SpellBookSlotTarget.fromInventory(inventory, 0));
                }
            }
        }

        return Optional.empty();
    }

    private static boolean isSpellBookSlot(TrinketInventory inventory) {
        String group = inventory.getSlotType().getGroup();
        String name = inventory.getSlotType().getName();

        boolean groupMatches = SPELL_GROUP.equals(group)
                || group.endsWith(":" + SPELL_GROUP)
                || group.contains(SPELL_GROUP);

        boolean nameMatches = BOOK_SLOT.equals(name)
                || name.endsWith(":" + BOOK_SLOT)
                || name.contains(BOOK_SLOT);

        return groupMatches && nameMatches && inventory.size() > 0;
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

    private static void removeAssignedBooksFromInventory(ServerPlayerEntity player, Item bookItem, String bookKey) {
        for (int i = 0; i < player.getInventory().size(); i++) {
            ItemStack stack = player.getInventory().getStack(i);
            if (isAssignedBookStack(player, stack, bookItem, bookKey)) {
                player.getInventory().setStack(i, ItemStack.EMPTY);
            }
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
                new Identifier(Cataclysm.MOD_ID, bookKey + "_spell_book"),
                new Identifier(Cataclysm.MOD_ID, bookKey),
                new Identifier(Cataclysm.MOD_ID, "spell_book/" + bookKey)
        );

        for (Identifier id : candidates) {
            Optional<Item> item = Registries.ITEM.getOrEmpty(id);
            if (item.isPresent()) {
                return item;
            }
        }

        return Optional.empty();
    }

    private static final class SpellBookSlotTarget {
        private final TrinketInventory inventory;
        private final int index;

        private SpellBookSlotTarget(TrinketInventory inventory, int index) {
            this.inventory = inventory;
            this.index = index;
        }

        public static SpellBookSlotTarget fromScreenSlot(Slot slot, TrinketInventory inventory) {
            return new SpellBookSlotTarget(inventory, slot.getIndex());
        }

        public static SpellBookSlotTarget fromInventory(TrinketInventory inventory, int index) {
            return new SpellBookSlotTarget(inventory, index);
        }

        public ItemStack getStack() {
            return inventory.getStack(index);
        }

        public void setStack(ItemStack stack) {
            inventory.setStack(index, stack);
        }

        public void markDirty() {
            inventory.markUpdate();
        }
    }
}