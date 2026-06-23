package parzival.cataclysm.character;

import dev.emi.trinkets.api.TrinketComponent;
import dev.emi.trinkets.api.TrinketInventory;
import dev.emi.trinkets.api.TrinketsApi;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.world.World;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.type.parzival.ability.SwimmingDisablility;
import parzival.cataclysm.character.type.rafiu.ability.PillagerAura;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public final class CharacterSpellBookAssigner {
    private static final String ASSIGNED_TAG = "CataclysmAssignedSpellBook";
    private static final String BOOK_KEY_TAG = "CataclysmSpellBookKey";
    private static final String OWNER_UUID_TAG = "CataclysmBoundOwner";

    private static final String SPELL_GROUP = "spell";
    private static final String BOOK_SLOT = "book";

    private static final int MAX_ASSIGNMENT_RETRIES = 600;
    private static final int REDUNDANCY_CHECK_INTERVAL = 10;

    private static final Map<UUID, Integer> PENDING_ASSIGNMENTS = new HashMap<>();
    private static final ThreadLocal<Integer> INTERNAL_BOOK_MUTATION_DEPTH = ThreadLocal.withInitial(() -> 0);
    private static final Set<UUID> LOGGED_MISSING_SLOTS = new HashSet<>();

    private CharacterSpellBookAssigner() {
    }

    public static void register() {
        PillagerAura.register();

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> queueAssignment(handler.player));
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> queueAssignment(newPlayer));
        UseEntityCallback.EVENT.register(CharacterSpellBookAssigner::handleCharacterInteraction);

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            processPendingAssignments(server);

            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                Optional<String> maybeBookKey = CharacterSpellBookRegistry.getBookKey(player.getUuid());
                if (maybeBookKey.isEmpty()) {
                    continue;
                }

                if (player.age % REDUNDANCY_CHECK_INTERVAL == 0) {
                    ensureAssignedBook(player);
                }

                tickCharacterAbilities(player);
            }
        });
    }

    public static boolean isInternalBookMutation() {
        return INTERNAL_BOOK_MUTATION_DEPTH.get() > 0;
    }

    public static boolean isInternalSpellBookMutation() {
        return isInternalBookMutation();
    }

    public static void runInternalBookMutation(Runnable action) {
        INTERNAL_BOOK_MUTATION_DEPTH.set(INTERNAL_BOOK_MUTATION_DEPTH.get() + 1);

        try {
            action.run();
        } finally {
            INTERNAL_BOOK_MUTATION_DEPTH.set(Math.max(0, INTERNAL_BOOK_MUTATION_DEPTH.get() - 1));
        }
    }

    public static boolean isAssignedCharacterBook(ItemStack stack) {
        return hasAssignedBookTag(stack);
    }

    public static boolean isAssignedCharacterBook(ItemStack stack, PlayerEntity player) {
        return isOwnedAssignedBook(player, stack, null);
    }

    public static boolean shouldLockCharacterSpellBookScreenSlot(Slot slot) {
        if (!(slot.inventory instanceof TrinketInventory trinketInventory)) {
            return false;
        }

        return shouldLockCharacterSpellBookInventory(trinketInventory);
    }

    public static boolean shouldLockCharacterSpellBookScreenSlot(Slot slot, PlayerEntity player) {
        if (!(slot.inventory instanceof TrinketInventory trinketInventory)) {
            return false;
        }

        if (!isSpellBookSlot(trinketInventory)) {
            return false;
        }

        Entity entity = trinketInventory.getComponent().getEntity();
        if (entity instanceof PlayerEntity owner) {
            return CharacterSpellBookRegistry.getBookKey(owner.getUuid()).isPresent();
        }

        return CharacterSpellBookRegistry.getBookKey(player.getUuid()).isPresent();
    }

    public static boolean shouldLockCharacterSpellBookInventory(TrinketInventory inventory) {
        if (!isSpellBookSlot(inventory)) {
            return false;
        }

        Entity entity = inventory.getComponent().getEntity();
        if (!(entity instanceof PlayerEntity player)) {
            return false;
        }

        return CharacterSpellBookRegistry.getBookKey(player.getUuid()).isPresent();
    }

    public static boolean shouldBlockCharacterSpellBookSlotClick(ScreenHandler handler, int slotIndex, int button, SlotActionType actionType, PlayerEntity player) {
        if (isInternalBookMutation()) {
            return false;
        }

        if (player == null || CharacterSpellBookRegistry.getBookKey(player.getUuid()).isEmpty()) {
            return false;
        }

        if (hasAssignedBookTag(handler.getCursorStack())) {
            return true;
        }

        if (slotIndex < 0 || slotIndex >= handler.slots.size()) {
            return false;
        }

        Slot clickedSlot = handler.slots.get(slotIndex);
        if (shouldLockCharacterSpellBookScreenSlot(clickedSlot, player)) {
            return true;
        }

        return actionType == SlotActionType.SWAP && button >= 0 && button < player.getInventory().main.size()
                && isAssignedCharacterBook(player.getInventory().main.get(button), player);
    }

    public static void purgeAssignedBooks(ServerPlayerEntity player) {
        Optional<String> maybeBookKey = CharacterSpellBookRegistry.getBookKey(player.getUuid());
        if (maybeBookKey.isEmpty()) {
            return;
        }

        String bookKey = maybeBookKey.get();
        Optional<Item> maybeBookItem = resolveSpellBookItem(bookKey);
        if (maybeBookItem.isPresent()) {
            removeDuplicateCharacterBooksFromInventory(player, maybeBookItem.get(), bookKey);
        } else {
            removeOwnedAssignedBooksFromInventory(player, bookKey);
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

        Item bookItem = maybeBookItem.get();
        SpellBookSlotTarget slot = maybeSlot.get();
        ItemStack equipped = slot.getStack();

        if (isAssignedBookStack(player, equipped, bookItem, bookKey)) {
            return true;
        }

        if (isBookStackForCharacter(player, equipped, bookItem, bookKey)) {
            stampAssignedBook(equipped, bookKey, player);
            addBindingCurseIfMissing(equipped);
            runInternalBookMutation(slot::markDirty);
            syncPlayer(player);
            return true;
        }

        return false;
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
                Cataclysm.LOGGER.warn(
                        "Could not assign character spell book to {} / {} after {} retries",
                        player.getGameProfile().getName(),
                        player.getUuidAsString(),
                        MAX_ASSIGNMENT_RETRIES
                );
                logAvailableTrinketSlots(player);
                iterator.remove();
            } else {
                entry.setValue(retriesLeft);
            }
        }
    }

    private static ActionResult handleCharacterInteraction(PlayerEntity player, World world, Hand hand, Entity entity, EntityHitResult hitResult) {
        if (world.isClient || !(player instanceof ServerPlayerEntity serverPlayer)) {
            return ActionResult.PASS;
        }

        Optional<String> maybeBookKey = CharacterSpellBookRegistry.getBookKey(serverPlayer.getUuid());
        if (maybeBookKey.isEmpty()) {
            return ActionResult.PASS;
        }

        String bookKey = maybeBookKey.get();
        ensureAssignedBook(serverPlayer);

        if (!hasEquippedAssignedBook(serverPlayer, bookKey)) {
            return ActionResult.PASS;
        }

        switch (bookKey) {
            case "rafiu" -> PillagerAura.onUseEntity(serverPlayer, entity);
            default -> {
            }
        }

        return ActionResult.PASS;
    }

    private static void tickCharacterAbilities(ServerPlayerEntity player) {
        Optional<String> maybeBookKey = CharacterSpellBookRegistry.getBookKey(player.getUuid());
        if (maybeBookKey.isEmpty()) {
            return;
        }

        String bookKey = maybeBookKey.get();
        ensureAssignedBook(player);

        if (!hasEquippedAssignedBook(player, bookKey)) {
            return;
        }

        switch (bookKey) {
            case "parzival" -> SwimmingDisablility.applyTo(player);
            case "rafiu" -> PillagerAura.tick(player);
            default -> {
            }
        }
    }

    private static boolean ensureAssignedBook(ServerPlayerEntity player) {
        Optional<String> maybeBookKey = CharacterSpellBookRegistry.getBookKey(player.getUuid());
        if (maybeBookKey.isEmpty()) {
            return false;
        }

        String bookKey = maybeBookKey.get();

        Optional<Item> maybeBookItem = resolveSpellBookItem(bookKey);
        if (maybeBookItem.isEmpty()) {
            Cataclysm.LOGGER.warn("Could not resolve character spell book item for key '{}'", bookKey);
            return false;
        }

        Item bookItem = maybeBookItem.get();

        Optional<SpellBookSlotTarget> maybeSlot = findSpellBookSlot(player);
        if (maybeSlot.isEmpty()) {
            if (LOGGED_MISSING_SLOTS.add(player.getUuid())) {
                Cataclysm.LOGGER.warn(
                        "Could not find spell/book Trinkets slot for {} / {}. The character book will not be put in normal inventory.",
                        player.getGameProfile().getName(),
                        player.getUuidAsString()
                );
                logAvailableTrinketSlots(player);
            }
            return false;
        }

        SpellBookSlotTarget slot = maybeSlot.get();
        ItemStack equipped = slot.getStack();

        if (isAssignedBookStack(player, equipped, bookItem, bookKey)) {
            removeDuplicateCharacterBooksFromInventory(player, bookItem, bookKey);
            syncPlayer(player);
            return true;
        }

        if (isBookStackForCharacter(player, equipped, bookItem, bookKey)) {
            stampAssignedBook(equipped, bookKey, player);
            addBindingCurseIfMissing(equipped);
            runInternalBookMutation(slot::markDirty);
            removeDuplicateCharacterBooksFromInventory(player, bookItem, bookKey);
            syncPlayer(player);
            return true;
        }

        if (!equipped.isEmpty()) {
            ItemStack displaced = equipped.copy();

            runInternalBookMutation(() -> {
                slot.setStack(ItemStack.EMPTY);
                slot.markDirty();
            });

            if (!player.getInventory().insertStack(displaced)) {
                player.dropItem(displaced, false);
            }
        }

        ItemStack assignedBook = takeCharacterBookFromInventory(player, bookItem, bookKey)
                .orElseGet(() -> createAssignedBook(bookItem, bookKey, player));

        stampAssignedBook(assignedBook, bookKey, player);
        addBindingCurseIfMissing(assignedBook);

        runInternalBookMutation(() -> {
            slot.setStack(assignedBook);
            slot.markDirty();
        });

        removeDuplicateCharacterBooksFromInventory(player, bookItem, bookKey);
        syncPlayer(player);
        return true;
    }

    private static Optional<SpellBookSlotTarget> findSpellBookSlot(ServerPlayerEntity player) {
        Optional<SpellBookSlotTarget> directComponentSlot = findSpellBookSlotInTrinketComponent(player);
        if (directComponentSlot.isPresent()) {
            return directComponentSlot;
        }

        Optional<SpellBookSlotTarget> currentScreenSlot = findSpellBookSlotInScreenHandler(player.currentScreenHandler);
        if (currentScreenSlot.isPresent()) {
            return currentScreenSlot;
        }

        if (player.currentScreenHandler != player.playerScreenHandler) {
            return findSpellBookSlotInScreenHandler(player.playerScreenHandler);
        }

        return Optional.empty();
    }

    private static Optional<SpellBookSlotTarget> findSpellBookSlotInTrinketComponent(ServerPlayerEntity player) {
        return TrinketsApi.getTrinketComponent(player).flatMap(component -> {
            Map<String, Map<String, TrinketInventory>> inventoryMap = component.getInventory();

            for (Map.Entry<String, Map<String, TrinketInventory>> groupEntry : inventoryMap.entrySet()) {
                String groupKey = normalizeSlotName(groupEntry.getKey());
                Map<String, TrinketInventory> groupInventory = groupEntry.getValue();
                if (groupInventory == null) {
                    continue;
                }

                for (Map.Entry<String, TrinketInventory> slotEntry : groupInventory.entrySet()) {
                    String slotKey = normalizeSlotName(slotEntry.getKey());
                    TrinketInventory trinketInventory = slotEntry.getValue();

                    if (trinketInventory == null || trinketInventory.size() <= 0) {
                        continue;
                    }

                    if (isSpellBookSlotKey(groupKey, slotKey) || isSpellBookSlot(trinketInventory)) {
                        return Optional.of(SpellBookSlotTarget.fromInventory(trinketInventory, 0));
                    }
                }
            }

            return Optional.empty();
        });
    }

    private static Optional<SpellBookSlotTarget> findSpellBookSlotInScreenHandler(ScreenHandler screenHandler) {
        if (screenHandler == null) {
            return Optional.empty();
        }

        for (Slot slot : screenHandler.slots) {
            if (slot.inventory instanceof TrinketInventory trinketInventory && isSpellBookSlot(trinketInventory)) {
                return Optional.of(SpellBookSlotTarget.fromScreenSlot(slot, trinketInventory));
            }
        }

        return Optional.empty();
    }

    private static boolean isSpellBookSlot(TrinketInventory inventory) {
        if (inventory == null || inventory.getSlotType() == null || inventory.size() <= 0) {
            return false;
        }

        String group = normalizeSlotName(inventory.getSlotType().getGroup());
        String name = normalizeSlotName(inventory.getSlotType().getName());

        return isSpellBookSlotKey(group, name);
    }

    private static boolean isSpellBookSlotKey(String group, String name) {
        boolean groupMatches = SPELL_GROUP.equals(group)
                || group.endsWith(":" + SPELL_GROUP)
                || group.contains(SPELL_GROUP);

        boolean nameMatches = BOOK_SLOT.equals(name)
                || name.endsWith(":" + BOOK_SLOT)
                || name.contains(BOOK_SLOT)
                || name.contains("spellbook")
                || name.contains("spell_book");

        return groupMatches && nameMatches;
    }

    private static String normalizeSlotName(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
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

    private static ItemStack createAssignedBook(Item bookItem, String bookKey, ServerPlayerEntity player) {
        ItemStack stack = new ItemStack(bookItem);
        stampAssignedBook(stack, bookKey, player);
        addBindingCurseIfMissing(stack);
        return stack;
    }

    private static void stampAssignedBook(ItemStack stack, String bookKey, ServerPlayerEntity player) {
        NbtCompound nbt = stack.getOrCreateNbt();
        nbt.putBoolean(ASSIGNED_TAG, true);
        nbt.putString(BOOK_KEY_TAG, bookKey);
        nbt.putUuid(OWNER_UUID_TAG, player.getUuid());
        nbt.putBoolean("Unbreakable", true);
    }

    private static void addBindingCurseIfMissing(ItemStack stack) {
        if (EnchantmentHelper.getLevel(Enchantments.BINDING_CURSE, stack) <= 0) {
            stack.addEnchantment(Enchantments.BINDING_CURSE, 1);
        }
    }

    private static Optional<ItemStack> takeCharacterBookFromInventory(ServerPlayerEntity player, Item bookItem, String bookKey) {
        for (int i = 0; i < player.getInventory().size(); i++) {
            ItemStack stack = player.getInventory().getStack(i);

            if (!isInventoryDuplicateForCharacterBook(player, stack, bookItem, bookKey)) {
                continue;
            }

            ItemStack removed = stack.copy();
            removed.setCount(1);
            stampAssignedBook(removed, bookKey, player);
            addBindingCurseIfMissing(removed);

            player.getInventory().setStack(i, ItemStack.EMPTY);
            player.getInventory().markDirty();
            return Optional.of(removed);
        }

        return Optional.empty();
    }

    private static void removeDuplicateCharacterBooksFromInventory(ServerPlayerEntity player, Item bookItem, String bookKey) {
        boolean changed = false;

        for (int i = 0; i < player.getInventory().size(); i++) {
            ItemStack stack = player.getInventory().getStack(i);

            if (isInventoryDuplicateForCharacterBook(player, stack, bookItem, bookKey)) {
                player.getInventory().setStack(i, ItemStack.EMPTY);
                changed = true;
            }
        }

        if (changed) {
            player.getInventory().markDirty();
        }
    }

    private static void removeOwnedAssignedBooksFromInventory(ServerPlayerEntity player, String bookKey) {
        boolean changed = false;

        for (int i = 0; i < player.getInventory().size(); i++) {
            ItemStack stack = player.getInventory().getStack(i);

            if (isOwnedAssignedBook(player, stack, bookKey)) {
                player.getInventory().setStack(i, ItemStack.EMPTY);
                changed = true;
            }
        }

        if (changed) {
            player.getInventory().markDirty();
        }
    }

    private static boolean isInventoryDuplicateForCharacterBook(PlayerEntity player, ItemStack stack, Item bookItem, String bookKey) {
        if (stack.isEmpty() || stack.getItem() != bookItem) {
            return false;
        }

        NbtCompound nbt = stack.getNbt();
        if (nbt == null || !nbt.getBoolean(ASSIGNED_TAG)) {
            return true;
        }

        if (!bookKey.equals(nbt.getString(BOOK_KEY_TAG))) {
            return false;
        }

        return !nbt.containsUuid(OWNER_UUID_TAG) || player.getUuid().equals(nbt.getUuid(OWNER_UUID_TAG));
    }

    private static boolean isBookStackForCharacter(PlayerEntity player, ItemStack stack, Item bookItem, String bookKey) {
        if (stack.isEmpty() || stack.getItem() != bookItem) {
            return false;
        }

        NbtCompound nbt = stack.getNbt();
        if (nbt == null || !nbt.getBoolean(ASSIGNED_TAG)) {
            return true;
        }

        if (!bookKey.equals(nbt.getString(BOOK_KEY_TAG))) {
            return false;
        }

        return !nbt.containsUuid(OWNER_UUID_TAG) || player.getUuid().equals(nbt.getUuid(OWNER_UUID_TAG));
    }

    private static boolean isAssignedBookStack(ServerPlayerEntity player, ItemStack stack, Item bookItem, String bookKey) {
        return !stack.isEmpty()
                && stack.getItem() == bookItem
                && isOwnedAssignedBook(player, stack, bookKey);
    }

    private static boolean hasAssignedBookTag(ItemStack stack) {
        if (stack.isEmpty() || !stack.hasNbt()) {
            return false;
        }

        NbtCompound nbt = stack.getNbt();
        return nbt != null && nbt.getBoolean(ASSIGNED_TAG);
    }

    private static boolean isOwnedAssignedBook(PlayerEntity player, ItemStack stack, String expectedBookKey) {
        if (stack.isEmpty() || !stack.hasNbt()) {
            return false;
        }

        NbtCompound nbt = stack.getNbt();
        if (nbt == null || !nbt.getBoolean(ASSIGNED_TAG)) {
            return false;
        }

        if (expectedBookKey != null && !expectedBookKey.equals(nbt.getString(BOOK_KEY_TAG))) {
            return false;
        }

        return nbt.containsUuid(OWNER_UUID_TAG) && player.getUuid().equals(nbt.getUuid(OWNER_UUID_TAG));
    }

    private static void syncPlayer(ServerPlayerEntity player) {
        TrinketsApi.getTrinketComponent(player).ifPresent(TrinketComponent::update);
        player.getInventory().markDirty();
        player.playerScreenHandler.sendContentUpdates();

        if (player.currentScreenHandler != player.playerScreenHandler) {
            player.currentScreenHandler.sendContentUpdates();
        }
    }

    private static void logAvailableTrinketSlots(ServerPlayerEntity player) {
        TrinketsApi.getTrinketComponent(player).ifPresentOrElse(component -> {
            Map<String, Map<String, TrinketInventory>> inventoryMap = component.getInventory();
            if (inventoryMap.isEmpty()) {
                Cataclysm.LOGGER.warn("No Trinkets inventories found for {}", player.getName().getString());
                return;
            }

            for (Map.Entry<String, Map<String, TrinketInventory>> groupEntry : inventoryMap.entrySet()) {
                Map<String, TrinketInventory> groupInventory = groupEntry.getValue();
                if (groupInventory == null) {
                    continue;
                }

                for (Map.Entry<String, TrinketInventory> slotEntry : groupInventory.entrySet()) {
                    TrinketInventory inventory = slotEntry.getValue();
                    if (inventory == null || inventory.getSlotType() == null) {
                        Cataclysm.LOGGER.warn(
                                "Available Trinkets slot: groupKey='{}', slotKey='{}', inventory=null-or-no-slot-type",
                                groupEntry.getKey(),
                                slotEntry.getKey()
                        );
                        continue;
                    }

                    Cataclysm.LOGGER.warn(
                            "Available Trinkets slot: groupKey='{}', slotKey='{}', slotTypeGroup='{}', slotTypeName='{}', size={}",
                            groupEntry.getKey(),
                            slotEntry.getKey(),
                            inventory.getSlotType().getGroup(),
                            inventory.getSlotType().getName(),
                            inventory.size()
                    );
                }
            }
        }, () -> Cataclysm.LOGGER.warn("No Trinkets component found for {}", player.getName().getString()));
    }

    private static final class SpellBookSlotTarget {
        private final Slot screenSlot;
        private final TrinketInventory inventory;
        private final int index;

        private SpellBookSlotTarget(Slot screenSlot, TrinketInventory inventory, int index) {
            this.screenSlot = screenSlot;
            this.inventory = inventory;
            this.index = index;
        }

        private static SpellBookSlotTarget fromScreenSlot(Slot slot, TrinketInventory inventory) {
            return new SpellBookSlotTarget(slot, inventory, 0);
        }

        private static SpellBookSlotTarget fromInventory(TrinketInventory inventory, int index) {
            return new SpellBookSlotTarget(null, inventory, index);
        }

        private ItemStack getStack() {
            if (screenSlot != null) {
                return screenSlot.getStack();
            }

            return inventory.getStack(index);
        }

        private void setStack(ItemStack stack) {
            if (screenSlot != null) {
                screenSlot.setStack(stack);
            } else {
                inventory.setStack(index, stack);
            }
        }

        private void markDirty() {
            if (screenSlot != null) {
                screenSlot.markDirty();
            }

            inventory.markUpdate();
        }
    }
}
