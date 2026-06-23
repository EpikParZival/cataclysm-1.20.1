package parzival.cataclysm.character;

import dev.emi.trinkets.api.TrinketInventory;
import dev.emi.trinkets.api.TrinketsApi;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.enchantment.Enchantments;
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
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.world.World;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.type.parzival.ability.SwimmingDisablility;
import parzival.cataclysm.character.type.rafiu.ability.PillagerAura;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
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

    private static final Identifier SPELL_ENGINE_BOOK_ID = new Identifier("spell_engine", "book");

    private static final Map<UUID, Integer> PENDING_ASSIGNMENTS = new HashMap<>();
    private static final ThreadLocal<Integer> INTERNAL_BOOK_MUTATION_DEPTH = ThreadLocal.withInitial(() -> 0);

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

    public static boolean isAssignedCharacterBook(ItemStack stack, PlayerEntity player) {
        return isOwnedAssignedBook(player, stack, null);
    }

    public static boolean shouldLockCharacterSpellBookScreenSlot(Slot slot) {
        if (!(slot.inventory instanceof TrinketInventory trinketInventory)) {
            return false;
        }

        if (!isSpellBookSlot(trinketInventory)) {
            return false;
        }

        Entity entity = trinketInventory.getComponent().getEntity();
        if (!(entity instanceof PlayerEntity player)) {
            return false;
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

    public static void purgeAssignedBooks(ServerPlayerEntity player) {
        CharacterSpellBookRegistry.getBookKey(player.getUuid()).ifPresent(bookKey -> {
            removeOwnedAssignedBooksFromInventory(player, bookKey);

            findSpellBookSlot(player).ifPresent(target -> {
                ItemStack equipped = target.getStack();

                if (isOwnedAssignedBook(player, equipped, bookKey)) {
                    runInternalBookMutation(() -> {
                        target.setStack(ItemStack.EMPTY);
                        target.markDirty();
                    });

                    player.playerScreenHandler.sendContentUpdates();
                }
            });
        });
    }

    public static boolean hasEquippedAssignedBook(ServerPlayerEntity player, String bookKey) {
        Optional<Item> maybeBookItem = resolveSpellBookItem(bookKey);
        if (maybeBookItem.isEmpty()) {
            return false;
        }

        return findSpellBookSlot(player)
                .map(slot -> isAssignedBookStack(player, slot.getStack(), maybeBookItem.get(), bookKey))
                .orElse(false);
    }

    private static void queueAssignment(ServerPlayerEntity player) {
        CharacterSpellBookRegistry.getBookKey(player.getUuid())
                .ifPresent(bookKey -> PENDING_ASSIGNMENTS.put(player.getUuid(), MAX_ASSIGNMENT_RETRIES));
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
                        "Could not assign character spell book to {} after {} retries",
                        player.getGameProfile().getName(),
                        MAX_ASSIGNMENT_RETRIES
                );
                iterator.remove();
            } else {
                entry.setValue(retriesLeft);
            }
        }
    }

    private static ActionResult handleCharacterInteraction(PlayerEntity player, World world, Hand hand, Entity entity, EntityHitResult hitResult) {
        if (world.isClient() || !(player instanceof ServerPlayerEntity serverPlayer)) {
            return ActionResult.PASS;
        }

        Optional<String> maybeBookKey = CharacterSpellBookRegistry.getBookKey(serverPlayer.getUuid());
        if (maybeBookKey.isEmpty()) {
            return ActionResult.PASS;
        }

        String bookKey = maybeBookKey.get();

        if (!hasEquippedAssignedBook(serverPlayer, bookKey)) {
            if (!ensureAssignedBook(serverPlayer) || !hasEquippedAssignedBook(serverPlayer, bookKey)) {
                return ActionResult.PASS;
            }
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

        if (!hasEquippedAssignedBook(player, bookKey)) {
            if (!ensureAssignedBook(player) || !hasEquippedAssignedBook(player, bookKey)) {
                return;
            }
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
            Cataclysm.LOGGER.warn("No spell book item found for character key '{}'", bookKey);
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
            removeOwnedAssignedBooksFromInventory(player, bookKey);
            return true;
        }

        if (!equipped.isEmpty()) {
            ItemStack displaced = equipped.copy();
            if (!player.getInventory().insertStack(displaced)) {
                player.dropItem(displaced, false);
            }
        }

        ItemStack assignedBook = takeAssignedBookFromInventory(player, bookItem, bookKey)
                .orElseGet(() -> createAssignedBook(bookItem, bookKey, player));

        stampAssignedBook(assignedBook, bookKey, player);

        runInternalBookMutation(() -> {
            slot.setStack(assignedBook);
            slot.markDirty();
        });

        removeOwnedAssignedBooksFromInventory(player, bookKey);
        player.playerScreenHandler.sendContentUpdates();

        return true;
    }

    private static Optional<Item> resolveSpellBookItem(String bookKey) {
        Identifier[] candidates = new Identifier[] {
                new Identifier(Cataclysm.MOD_ID, bookKey + "_spell_book"),
                new Identifier(Cataclysm.MOD_ID, bookKey),
                new Identifier(Cataclysm.MOD_ID, "spell_book/" + bookKey),
                SPELL_ENGINE_BOOK_ID
        };

        for (Identifier candidate : candidates) {
            Optional<Item> item = Registries.ITEM.getOrEmpty(candidate);
            if (item.isPresent()) {
                return item;
            }
        }

        return Optional.empty();
    }

    private static Optional<SpellBookSlotTarget> findSpellBookSlot(ServerPlayerEntity player) {
        for (Slot slot : player.playerScreenHandler.slots) {
            if (slot.inventory instanceof TrinketInventory trinketInventory && isSpellBookSlot(trinketInventory)) {
                return Optional.of(SpellBookSlotTarget.fromScreenSlot(slot, trinketInventory));
            }
        }

        return TrinketsApi.getTrinketComponent(player).flatMap(component -> {
            Map<String, Map<String, TrinketInventory>> inventory = component.getInventory();

            for (Map<String, TrinketInventory> groupInventory : inventory.values()) {
                for (TrinketInventory trinketInventory : groupInventory.values()) {
                    if (isSpellBookSlot(trinketInventory) && trinketInventory.size() > 0) {
                        return Optional.of(SpellBookSlotTarget.fromInventory(trinketInventory));
                    }
                }
            }

            return Optional.empty();
        });
    }

    private static boolean isSpellBookSlot(TrinketInventory inventory) {
        String group = normalizeSlotName(inventory.getSlotType().getGroup());
        String name = normalizeSlotName(inventory.getSlotType().getName());

        return SPELL_GROUP.equals(group) && BOOK_SLOT.equals(name);
    }

    private static String normalizeSlotName(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }

    private static ItemStack createAssignedBook(Item bookItem, String bookKey, ServerPlayerEntity player) {
        ItemStack stack = new ItemStack(bookItem);

        stampAssignedBook(stack, bookKey, player);
        stack.addEnchantment(Enchantments.BINDING_CURSE, 1);

        return stack;
    }

    private static void stampAssignedBook(ItemStack stack, String bookKey, ServerPlayerEntity player) {
        NbtCompound nbt = stack.getOrCreateNbt();

        nbt.putBoolean(ASSIGNED_TAG, true);
        nbt.putString(BOOK_KEY_TAG, bookKey);
        nbt.putUuid(OWNER_UUID_TAG, player.getUuid());
        nbt.putBoolean("Unbreakable", true);
    }

    private static Optional<ItemStack> takeAssignedBookFromInventory(ServerPlayerEntity player, Item bookItem, String bookKey) {
        for (int i = 0; i < player.getInventory().size(); i++) {
            ItemStack stack = player.getInventory().getStack(i);

            if (!isAssignedBookStack(player, stack, bookItem, bookKey)) {
                continue;
            }

            ItemStack removed = stack.copy();
            removed.setCount(1);

            player.getInventory().setStack(i, ItemStack.EMPTY);
            player.getInventory().markDirty();

            return Optional.of(removed);
        }

        return Optional.empty();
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

    private static boolean isAssignedBookStack(ServerPlayerEntity player, ItemStack stack, Item bookItem, String bookKey) {
        return !stack.isEmpty()
                && stack.getItem() == bookItem
                && isOwnedAssignedBook(player, stack, bookKey);
    }

    private static boolean isOwnedAssignedBook(PlayerEntity player, ItemStack stack, String expectedBookKey) {
        if (stack.isEmpty()) {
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

    private record SpellBookSlotTarget(Slot screenSlot, TrinketInventory inventory) {
        private static SpellBookSlotTarget fromScreenSlot(Slot slot, TrinketInventory inventory) {
            return new SpellBookSlotTarget(slot, inventory);
        }

        private static SpellBookSlotTarget fromInventory(TrinketInventory inventory) {
            return new SpellBookSlotTarget(null, inventory);
        }

        private ItemStack getStack() {
            if (screenSlot != null) {
                return screenSlot.getStack();
            }

            return inventory.getStack(0);
        }

        private void setStack(ItemStack stack) {
            if (screenSlot != null) {
                screenSlot.setStack(stack);
            } else {
                inventory.setStack(0, stack);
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