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
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.world.World;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.type.AceCharacter;
import parzival.cataclysm.character.type.AxelCharacter;
import parzival.cataclysm.character.type.GrandCharacter;
import parzival.cataclysm.character.type.KatyaCharacter;
import parzival.cataclysm.character.type.KjentaCharacter;
import parzival.cataclysm.character.type.ParzivalCharacter;
import parzival.cataclysm.character.type.IllagerCharacter;
import parzival.cataclysm.character.build.power.illagerrts.IllagerBook;
import parzival.cataclysm.character.type.ScottCharacter;
import parzival.cataclysm.character.type.ValtrCharacter;
import parzival.cataclysm.dreamscape.Dreamscape;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class CharacterSpellBookAssigner {
    private static final String ASSIGNED_TAG = "CataclysmAssignedSpellBook";
    private static final String BOOK_KEY_TAG = "CataclysmSpellBookKey";
    private static final String OWNER_UUID_TAG = "CataclysmBoundOwner";

    /** Spell Engine 1.10's spell book slot; and 0.15's, still looked for in case a pack keeps it. */
    private static final String SPELL_ENGINE_BOOK_GROUP = "spell";
    private static final String SPELL_ENGINE_BOOK_SLOT = "book";
    private static final String LEGACY_BOOK_GROUP = "charm";
    private static final String LEGACY_BOOK_SLOT = "spell_book";

    private static final int MAX_ASSIGNMENT_RETRIES = 600;
    private static final int REDUNDANCY_CHECK_INTERVAL = 20;

    private static final Identifier SPELL_ENGINE_BOOK_ID = new Identifier("spell_engine", "spell_book");

    private static final Map<UUID, Integer> PENDING_ASSIGNMENTS = new HashMap<>();

    /**
     * Resolved book key → item. The item registry is fixed once the game is up, but
     * resolving walks five candidate {@link Identifier}s (each of which validates its
     * path on construction) and this runs several times per player per tick via the
     * ability predicates. Concurrent because the lock/render mixins can reach it off
     * the server thread.
     */
    private static final Map<String, Item> RESOLVED_BOOK_ITEMS = new ConcurrentHashMap<>();
    private static final ThreadLocal<Integer> INTERNAL_BOOK_MUTATION_DEPTH = ThreadLocal.withInitial(() -> 0);

    private CharacterSpellBookAssigner() {
    }

    public static void register() {
        ParzivalCharacter.register();
        IllagerCharacter.register();
        AceCharacter.register();
        KatyaCharacter.register();
        KjentaCharacter.register();
        ValtrCharacter.register();
        AxelCharacter.register();
        GrandCharacter.register();
        ScottCharacter.register();

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> queueAssignment(handler.player));
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            if (oldPlayer.getCommandTags().contains(IllagerBook.ISSUED)) newPlayer.addCommandTag(IllagerBook.ISSUED);
            queueAssignment(newPlayer);
        });
        UseEntityCallback.EVENT.register(CharacterSpellBookAssigner::handleCharacterInteraction);

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            processPendingAssignments(server);

            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                // An operator's borrowed character is theirs only while they are one.
                if (player.age % REDUNDANCY_CHECK_INTERVAL == 0 && CharacterSelectionManager.isBorrowed(player.getUuid())
                        && !CharacterSelectionManager.isOperator(player)) {
                    returnBorrowedCharacter(player);
                }
                Optional<String> maybeBookKey = CharacterSelectionManager.getActiveBookKey(player.getUuid());
                if (player.age % REDUNDANCY_CHECK_INTERVAL == 0) {
                    IllagerBook.update(player);
                    if (maybeBookKey.isPresent()) ensureAssignedBook(player);
                }

                tickCharacterAbilities(player);
                IllagerBook.refreshAccess(player);
            }
        });
    }

    /**
     * The character a stamped book belongs to, or null if this is not one of ours.
     *
     * <p>Read straight off the stack, so it answers on the client too — which is the point: a
     * tooltip is drawn client-side and has nothing else to go on. It reports what the book
     * <em>says</em> it is and checks no ownership; anything that grants a power must still go
     * through {@link #hasEquippedAssignedBook}.</p>
     */
    @org.jetbrains.annotations.Nullable
    public static String bookKeyOf(ItemStack stack) {
        if (stack != null && IllagerBook.isBook(stack)) return "Illager";
        if (stack == null || stack.isEmpty() || !stack.hasNbt()) return null;

        NbtCompound nbt = stack.getNbt();
        if (nbt == null || !nbt.contains(BOOK_KEY_TAG)) return null;

        String key = nbt.getString(BOOK_KEY_TAG);
        return key.isEmpty() ? null : key;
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

        if (!isCharacterSpellBookSlot(trinketInventory)) {
            return false;
        }

        Entity entity = trinketInventory.getComponent().getEntity();
        if (!(entity instanceof PlayerEntity player)) {
            return false;
        }

        return !IllagerBook.unlocks(trinketInventory, player)
                && CharacterSelectionManager.getActiveBookKey(player.getUuid()).isPresent();
    }

    public static boolean shouldLockCharacterSpellBookScreenSlot(Slot slot, PlayerEntity player) {
        if (!(slot.inventory instanceof TrinketInventory trinketInventory)) {
            return false;
        }

        return isCharacterSpellBookSlot(trinketInventory)
                && player != null
                && !IllagerBook.unlocks(trinketInventory, player)
                && CharacterSelectionManager.getActiveBookKey(player.getUuid()).isPresent();
    }

    public static boolean shouldLockCharacterSpellBookInventory(TrinketInventory inventory) {
        if (!isCharacterSpellBookSlot(inventory)) {
            return false;
        }

        Entity entity = inventory.getComponent().getEntity();
        if (!(entity instanceof PlayerEntity player)) {
            return false;
        }

        return !IllagerBook.unlocks(inventory, player)
                && CharacterSelectionManager.getActiveBookKey(player.getUuid()).isPresent();
    }

    public static void purgeAssignedBooks(ServerPlayerEntity player) {
        CharacterSelectionManager.getActiveBookKey(player.getUuid()).ifPresent(bookKey -> {
            removeOwnedAssignedBooksFromInventory(player, bookKey);

            findSpellBookSlot(player).ifPresent(target -> {
                ItemStack equipped = target.getStack();
                if (isOwnedAssignedBook(player, equipped, bookKey)) {
                    runInternalBookMutation(() -> {
                        target.setStack(ItemStack.EMPTY);
                        target.markDirty();
                    });
                    syncPlayer(player);
                }
            });
        });
    }

    /**
     * Switches a player to another character: one of their own, or any for an operator
     * ({@link CharacterSelectionManager#canPlay(ServerPlayerEntity, String)}). Strips the
     * current character's bound book, records the new selection (persisted), and
     * assigns the new book. Their old character's hidden buffs simply lapse over the
     * next few seconds, since {@link #tickCharacterAbilities} now routes to the new
     * one. Returns false if the player may not play {@code newBookKey}.
     */
    public static boolean switchActiveCharacter(ServerPlayerEntity player, String newBookKey) {
        if (!CharacterSelectionManager.canPlay(player, newBookKey)) {
            return false;
        }
        // Asked for by either spelling, the username or the key: which character it is.
        String newKey = CharacterSpellBookRegistry.resolveKey(player.getUuid(), newBookKey)
                .or(() -> CharacterSpellBookRegistry.resolveAnyKey(newBookKey))
                .orElse(newBookKey);
        boolean toIllager = IllagerCharacter.BOOK_KEY.equalsIgnoreCase(newKey);

        // Copy the character being left while it is still the active one. From the next line on, this
        // account's player file belongs to the new character, so this is the last moment the old one's
        // look can be read for anybody who wears its face later. See CharacterAppearances.
        CharacterAppearances.capture(player);
        CharacterAppearances.save(player.getServer());

        // An explicit character switch may put the portable book away, but must not destroy it.
        // Passive assignment, by contrast, must never take an intentionally worn Illager book off.
        if (!toIllager) {
            putAwayIllagerBook(player);
        }

        // Purge while the OLD character is still the active one, then commit the
        // selection and place the new book.
        purgeAssignedBooks(player);
        CharacterSelectionManager.select(player.getServer(), player.getUuid(), newBookKey);
        ensureAssignedBook(player);
        if (toIllager) putOnIllagerBook(player);

        // The character just switched to is now the live one, and the one just left is now a saved copy;
        // both faces changed meaning for every client at once.
        parzival.cataclysm.character.build.power.morphing.MorphNetworking.broadcastCharacters(player.getServer());

        // And this player is now shown under the new character's name, in chat and in the tab list.
        parzival.cataclysm.character.build.power.morphing.MorphDisguise.refresh(player);
        return true;
    }

    /** A worn portable Illager book into the inventory (or dropped, if full): put away, never destroyed. */
    private static void putAwayIllagerBook(ServerPlayerEntity player) {
        findSpellBookSlot(player).ifPresent(slot -> {
            ItemStack book = slot.getStack();
            if (!IllagerBook.isBook(book)) return;
            runInternalBookMutation(() -> {
                slot.setStack(ItemStack.EMPTY);
                slot.markDirty();
            });
            if (!player.getInventory().insertStack(book)) player.dropItem(book, false);
        });
    }

    /**
     * Switched to the Illager on purpose (2026-12-07: "when switching rafiu I dont get a book"): the portable book goes
     * on, whatever became of the first one. One they carry is put on; with none on them, a new one. Only an explicit
     * switch does this: the passive assignment still hands out the first book once and never again
     * ({@link IllagerBook#ISSUED}), so a book taken off afterwards stays off until the next switch.
     */
    private static void putOnIllagerBook(ServerPlayerEntity player) {
        findSpellBookSlot(player).ifPresent(slot -> {
            ItemStack worn = slot.getStack();
            if (IllagerBook.isBook(worn)) return;
            ItemStack book = takeIllagerBook(player);
            if (book.isEmpty()) {
                Optional<Item> item = resolveSpellBookItem(IllagerCharacter.BOOK_KEY);
                if (item.isEmpty()) return;
                book = createAssignedBook(item.get(), IllagerCharacter.BOOK_KEY, player);
            }
            ItemStack wearing = book;
            ItemStack displaced = worn.copy();
            runInternalBookMutation(() -> {
                slot.setStack(wearing);
                slot.markDirty();
            });
            if (!displaced.isEmpty() && !player.getInventory().insertStack(displaced)) player.dropItem(displaced, false);
            player.addCommandTag(IllagerBook.ISSUED);
            syncPlayer(player);
        });
    }

    /** The first Illager book in {@code player}'s inventory, taken out of it; empty if they carry none. */
    private static ItemStack takeIllagerBook(ServerPlayerEntity player) {
        for (int i = 0; i < player.getInventory().size(); i++) {
            ItemStack stack = player.getInventory().getStack(i);
            if (!IllagerBook.isBook(stack)) continue;
            player.getInventory().setStack(i, ItemStack.EMPTY);
            player.getInventory().markDirty();
            return stack;
        }
        return ItemStack.EMPTY;
    }

    /**
     * Takes back an operator's borrowed character once they are not one any more: back to their own default, or,
     * with no character of their own, to none at all, the borrowed book taken off. Checked every
     * {@value #REDUNDANCY_CHECK_INTERVAL} ticks, so a {@code /deop} takes effect within a second.
     */
    private static void returnBorrowedCharacter(ServerPlayerEntity player) {
        String borrowed = CharacterSelectionManager.getActiveBookKey(player.getUuid())
                .map(CharacterSpellBookRegistry::displayName).orElse("that character");
        Optional<String> own = CharacterSpellBookRegistry.getDefaultBookKey(player.getUuid());
        if (own.isPresent()) {
            switchActiveCharacter(player, own.get());
        } else {
            putAwayIllagerBook(player);
            purgeAssignedBooks(player);
            CharacterSelectionManager.clear(player.getServer(), player.getUuid());
            parzival.cataclysm.character.build.power.morphing.MorphNetworking.broadcastCharacters(player.getServer());
            parzival.cataclysm.character.build.power.morphing.MorphDisguise.refresh(player);
        }
        player.sendMessage(net.minecraft.text.Text.literal("You are no longer an operator, so you are no longer playing "
                + borrowed + ".").formatted(net.minecraft.util.Formatting.GRAY), false);
    }

    /** Whether {@code player} is {@code bookKey}'s character: wears its book ({@link #characterOf}). */
    public static boolean hasEquippedAssignedBook(ServerPlayerEntity player, String bookKey) {
        return bookKey != null && characterOf(player).filter(bookKey::equalsIgnoreCase).isPresent();
    }

    /**
     * The character {@code entity} is: the one whose book they wear (2026-12-08: "All characters should follow the
     * book. The commands just apply the book."). The Illager's portable book, or a character's stamped book, whoever it
     * was stamped for; empty with none on, for anything that is not a player, and in a dream (nobody is their character
     * there: no powers, abilities or disabilities). {@code /character} only puts a book on ({@link #switchActiveCharacter},
     * kept on by {@link #ensureAssignedBook}); every power, perk, domain, style and colour reads this. Server side.
     * The selection ({@link CharacterSelectionManager}) is who a player is shown as: their name, face and look.
     */
    public static Optional<String> characterOf(@org.jetbrains.annotations.Nullable Entity entity) {
        if (!(entity instanceof ServerPlayerEntity player) || Dreamscape.isDreaming(player)) return Optional.empty();
        if (IllagerBook.isWearing(player)) return Optional.of(canonical(IllagerCharacter.BOOK_KEY));
        return findSpellBookSlot(player).flatMap(slot -> stampedCharacter(slot.getStack()));
    }

    /** The character a stamped book is, if it is that character's own book item; in the registry's spelling. */
    private static Optional<String> stampedCharacter(ItemStack stack) {
        if (stack.isEmpty() || IllagerBook.isBook(stack)) return Optional.empty();
        NbtCompound nbt = stack.getNbt();
        if (nbt == null || !nbt.getBoolean(ASSIGNED_TAG)) return Optional.empty();
        String key = nbt.getString(BOOK_KEY_TAG);
        if (key.isEmpty()) return Optional.empty();
        return resolveSpellBookItem(key).filter(item -> item == stack.getItem()).map(item -> canonical(key));
    }

    private static String canonical(String key) {
        return CharacterSpellBookRegistry.resolveAnyKey(key).orElse(key);
    }

    private static void queueAssignment(ServerPlayerEntity player) {
        CharacterSelectionManager.getActiveBookKey(player.getUuid())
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
        if (world.isClient() || !(player instanceof ServerPlayerEntity serverPlayer)) {
            return ActionResult.PASS;
        }

        // The book they wear decides who they are; a selection only keeps its book on.
        if (CharacterSelectionManager.getActiveBookKey(serverPlayer.getUuid()).isPresent()) ensureAssignedBook(serverPlayer);
        Optional<String> maybeBookKey = characterOf(serverPlayer);
        if (maybeBookKey.isEmpty()) {
            return ActionResult.PASS;
        }

        String bookKey = maybeBookKey.get();

        // Case-insensitive so BOOK_KEY constants may be capitalised for display
        // (e.g. "Grand") without breaking dispatch — a switch can't fold case labels.
        if (bookKey.equalsIgnoreCase(IllagerCharacter.BOOK_KEY)) IllagerCharacter.onUseEntity(serverPlayer, entity);
        else if (bookKey.equalsIgnoreCase(ParzivalCharacter.BOOK_KEY)) ParzivalCharacter.onUseEntity(serverPlayer, entity);
        else if (bookKey.equalsIgnoreCase(AceCharacter.BOOK_KEY)) AceCharacter.onUseEntity(serverPlayer, entity);
        else if (bookKey.equalsIgnoreCase(KatyaCharacter.BOOK_KEY)) KatyaCharacter.onUseEntity(serverPlayer, entity);
        else if (bookKey.equalsIgnoreCase(KjentaCharacter.BOOK_KEY)) KjentaCharacter.onUseEntity(serverPlayer, entity);
        else if (bookKey.equalsIgnoreCase(ValtrCharacter.BOOK_KEY)) ValtrCharacter.onUseEntity(serverPlayer, entity);
        else if (bookKey.equalsIgnoreCase(AxelCharacter.BOOK_KEY)) AxelCharacter.onUseEntity(serverPlayer, entity);
        else if (bookKey.equalsIgnoreCase(GrandCharacter.BOOK_KEY)) GrandCharacter.onUseEntity(serverPlayer, entity);
        else if (bookKey.equalsIgnoreCase(ScottCharacter.BOOK_KEY)) ScottCharacter.onUseEntity(serverPlayer, entity);

        return ActionResult.PASS;
    }

    private static void tickCharacterAbilities(ServerPlayerEntity player) {
        // The book they wear decides who they are (2026-12-08); a selection only keeps its book on.
        if (CharacterSelectionManager.getActiveBookKey(player.getUuid()).isPresent()) ensureAssignedBook(player);
        Optional<String> maybeBookKey = characterOf(player);
        if (maybeBookKey.isEmpty()) {
            return;
        }

        String bookKey = maybeBookKey.get();

        // Case-insensitive (see onUseEntity dispatch) so a capitalised BOOK_KEY works.
        if (bookKey.equalsIgnoreCase(ParzivalCharacter.BOOK_KEY)) ParzivalCharacter.tick(player);
        else if (bookKey.equalsIgnoreCase(IllagerCharacter.BOOK_KEY)) IllagerCharacter.tick(player);
        else if (bookKey.equalsIgnoreCase(AceCharacter.BOOK_KEY)) AceCharacter.tick(player);
        else if (bookKey.equalsIgnoreCase(KatyaCharacter.BOOK_KEY)) KatyaCharacter.tick(player);
        else if (bookKey.equalsIgnoreCase(KjentaCharacter.BOOK_KEY)) KjentaCharacter.tick(player);
        else if (bookKey.equalsIgnoreCase(ValtrCharacter.BOOK_KEY)) ValtrCharacter.tick(player);
        else if (bookKey.equalsIgnoreCase(AxelCharacter.BOOK_KEY)) AxelCharacter.tick(player);
        else if (bookKey.equalsIgnoreCase(GrandCharacter.BOOK_KEY)) GrandCharacter.tick(player);
        else if (bookKey.equalsIgnoreCase(ScottCharacter.BOOK_KEY)) ScottCharacter.tick(player);
    }

    private static boolean ensureAssignedBook(ServerPlayerEntity player) {
        // The book is in the dream's stash with everything else, and comes back with it.
        if (Dreamscape.isDreaming(player)) {
            return true;
        }

        Optional<String> maybeBookKey = CharacterSelectionManager.getActiveBookKey(player.getUuid());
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

        if (IllagerCharacter.BOOK_KEY.equalsIgnoreCase(bookKey)) {
            // Grant the initial item once. An empty slot after that is an intentional unequip,
            // including when the book is stored in a chest or handed to another player.
            if (!player.getCommandTags().contains(IllagerBook.ISSUED)) IllagerBook.update(player);
            if (IllagerBook.normalize(equipped)) slot.markDirty();
            if (player.getCommandTags().contains(IllagerBook.ISSUED)) return true;
            ItemStack initialBook = createAssignedBook(bookItem, bookKey, player);
            if (equipped.isEmpty()) runInternalBookMutation(() -> {
                slot.setStack(initialBook);
                slot.markDirty();
            });
            else if (!player.getInventory().insertStack(initialBook)) player.dropItem(initialBook, false);
            player.addCommandTag(IllagerBook.ISSUED);
            syncPlayer(player);
            return true;
        }
        // Wearing the portable Illager character takes precedence over an account's default.
        if (IllagerBook.isBook(equipped)) return true;

        if (isAssignedBookStack(player, equipped, bookItem, bookKey)) {
            removeOwnedAssignedBooksFromInventory(player, bookKey);
            return true;
        }

        if (isUnboundMatchingBook(equipped, bookItem)) {
            stampAssignedBook(equipped, bookKey, player);
            equipped.addEnchantment(Enchantments.BINDING_CURSE, 1);

            runInternalBookMutation(slot::markDirty);
            removeOwnedAssignedBooksFromInventory(player, bookKey);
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

        ItemStack assignedBook = createAssignedBook(bookItem, bookKey, player);

        runInternalBookMutation(() -> {
            slot.setStack(assignedBook);
            slot.markDirty();
        });

        removeOwnedAssignedBooksFromInventory(player, bookKey);
        syncPlayer(player);

        Cataclysm.LOGGER.info(
                "Assigned character spell book '{}' to {} / {}",
                bookKey,
                player.getGameProfile().getName(),
                player.getUuidAsString()
        );

        return true;
    }

    private static Optional<Item> resolveSpellBookItem(String bookKey) {
        // Registry keys may be capitalised for display; item ids are lower-case.
        String key = bookKey.toLowerCase(Locale.ROOT);

        Item cached = RESOLVED_BOOK_ITEMS.get(key);
        if (cached != null) {
            return Optional.of(cached);
        }

        Optional<Item> resolved = lookUpSpellBookItem(key);
        // Only successful lookups are cached. A miss means the item is not registered
        // *yet* — caching that would pin the failure for the rest of the run.
        resolved.ifPresent(item -> RESOLVED_BOOK_ITEMS.put(key, item));
        return resolved;
    }

    private static Optional<Item> lookUpSpellBookItem(String key) {
        Identifier[] candidates = new Identifier[] {
                // CataclysmSpellBooks registers each book as cataclysm:character/<key>_spell_book
                // (the id Spell Engine 0.15's SpellBooks.createAndRegister made, kept so existing
                // books still count). Keep it first.
                new Identifier(Cataclysm.MOD_ID, "character/" + key + "_spell_book"),
                new Identifier(Cataclysm.MOD_ID, key + "_spell_book"),
                new Identifier(Cataclysm.MOD_ID, key),
                new Identifier(Cataclysm.MOD_ID, "spell_book/" + key),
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

    /**
     * The stack currently in the player's spell book trinket slot, if any.
     *
     * <p>Exposed so a character's own code can edit its book: {@code ShapeshiftAbility.removeFromBook}
     * takes a spell an older build wrote into the book's container back out of it.</p>
     */
    public static Optional<ItemStack> getEquippedSpellBookStack(ServerPlayerEntity player) {
        return findSpellBookSlot(player).map(SpellBookSlotTarget::getStack);
    }

    /** Flags the spell book slot dirty so an NBT edit is synced to the client. */
    public static void markSpellBookSlotDirty(ServerPlayerEntity player) {
        findSpellBookSlot(player).ifPresent(SpellBookSlotTarget::markDirty);
    }

    private static Optional<SpellBookSlotTarget> findSpellBookSlot(ServerPlayerEntity player) {
        Optional<SpellBookSlotTarget> currentScreenSlot = findSpellBookSlotInScreenHandler(player.currentScreenHandler);
        if (currentScreenSlot.isPresent()) {
            return currentScreenSlot;
        }

        if (player.currentScreenHandler != player.playerScreenHandler) {
            Optional<SpellBookSlotTarget> playerScreenSlot = findSpellBookSlotInScreenHandler(player.playerScreenHandler);
            if (playerScreenSlot.isPresent()) {
                return playerScreenSlot;
            }
        }

        return findSpellBookSlotInTrinketComponent(player);
    }

    private static Optional<SpellBookSlotTarget> findSpellBookSlotInScreenHandler(ScreenHandler screenHandler) {
        if (screenHandler == null) {
            return Optional.empty();
        }

        for (Slot slot : screenHandler.slots) {
            if (slot.inventory instanceof TrinketInventory trinketInventory && isCharacterSpellBookSlot(trinketInventory)) {
                return Optional.of(SpellBookSlotTarget.fromScreenSlot(slot, trinketInventory));
            }
        }

        return Optional.empty();
    }

    private static Optional<SpellBookSlotTarget> findSpellBookSlotInTrinketComponent(ServerPlayerEntity player) {
        return TrinketsApi.getTrinketComponent(player).flatMap(component -> {
            Map<String, Map<String, TrinketInventory>> inventory = component.getInventory();

            TrinketInventory direct = getInventoryByKeys(inventory, SPELL_ENGINE_BOOK_GROUP, SPELL_ENGINE_BOOK_SLOT);
            if (direct != null && direct.size() > 0) {
                return Optional.of(SpellBookSlotTarget.fromInventory(direct));
            }

            TrinketInventory legacy = getInventoryByKeys(inventory, LEGACY_BOOK_GROUP, LEGACY_BOOK_SLOT);
            if (legacy != null && legacy.size() > 0) {
                return Optional.of(SpellBookSlotTarget.fromInventory(legacy));
            }

            for (Map<String, TrinketInventory> groupInventory : inventory.values()) {
                if (groupInventory == null) {
                    continue;
                }

                for (TrinketInventory trinketInventory : groupInventory.values()) {
                    if (trinketInventory != null && trinketInventory.size() > 0 && isCharacterSpellBookSlot(trinketInventory)) {
                        return Optional.of(SpellBookSlotTarget.fromInventory(trinketInventory));
                    }
                }
            }
            return Optional.empty();
        });
    }

    private static TrinketInventory getInventoryByKeys(Map<String, Map<String, TrinketInventory>> inventory, String groupKey, String slotKey) {
        Map<String, TrinketInventory> group = inventory.get(groupKey);
        if (group == null) {
            return null;
        }

        return group.get(slotKey);
    }

    private static boolean isCharacterSpellBookSlot(TrinketInventory inventory) {
        if (inventory == null || inventory.size() <= 0 || inventory.getSlotType() == null) {
            return false;
        }

        String group = normalizeSlotName(inventory.getSlotType().getGroup());
        String name = normalizeSlotName(inventory.getSlotType().getName());

        return (SPELL_ENGINE_BOOK_GROUP.equals(group) && SPELL_ENGINE_BOOK_SLOT.equals(name))
                || (LEGACY_BOOK_GROUP.equals(group) && LEGACY_BOOK_SLOT.equals(name));
    }

    private static String normalizeSlotName(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }

    private static ItemStack createAssignedBook(Item bookItem, String bookKey, ServerPlayerEntity player) {
        ItemStack stack = new ItemStack(bookItem);
        stampAssignedBook(stack, bookKey, player);
        if (!IllagerBook.isBook(stack)) stack.addEnchantment(Enchantments.BINDING_CURSE, 1);
        return stack;
    }

    private static void stampAssignedBook(ItemStack stack, String bookKey, ServerPlayerEntity player) {
        NbtCompound nbt = stack.getOrCreateNbt();
        nbt.putBoolean(ASSIGNED_TAG, true);
        nbt.putString(BOOK_KEY_TAG, bookKey);
        nbt.putUuid(OWNER_UUID_TAG, player.getUuid());
        nbt.putBoolean("Unbreakable", true);
        IllagerBook.normalize(stack);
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

    private static boolean isUnboundMatchingBook(ItemStack stack, Item bookItem) {
        if (stack.isEmpty() || stack.getItem() != bookItem) {
            return false;
        }

        NbtCompound nbt = stack.getNbt();
        return nbt == null || !nbt.getBoolean(ASSIGNED_TAG);
    }

    private static boolean isOwnedAssignedBook(PlayerEntity player, ItemStack stack, String expectedBookKey) {
        // Portable Illager books are never account-owned inventory that may be purged or locked.
        if (stack.isEmpty() || IllagerBook.isBook(stack)) {
            return false;
        }

        NbtCompound nbt = stack.getNbt();
        if (nbt == null || !nbt.getBoolean(ASSIGNED_TAG)) {
            return false;
        }

        // Case-insensitive: the stamped key is the registry's canonical spelling
        // (e.g. "Grand"), but callers pass a character's lower-case BOOK_KEY constant
        // (e.g. GodAbility.isOwner -> "grand"). A case-sensitive compare here silently
        // fails every passive gated by isOwner (god fall/magic protection, Axel's fire,
        // …) while the tick/dispatch paths — which use the active key — still work.
        if (expectedBookKey != null && !expectedBookKey.equalsIgnoreCase(nbt.getString(BOOK_KEY_TAG))) {
            return false;
        }

        return nbt.containsUuid(OWNER_UUID_TAG) && player.getUuid().equals(nbt.getUuid(OWNER_UUID_TAG));
    }

    private static void syncPlayer(ServerPlayerEntity player) {
        player.getInventory().markDirty();
        player.playerScreenHandler.sendContentUpdates();

        if (player.currentScreenHandler != player.playerScreenHandler) {
            player.currentScreenHandler.sendContentUpdates();
        }
    }

    private static void logAvailableTrinketSlots(ServerPlayerEntity player) {
        TrinketsApi.getTrinketComponent(player).ifPresent(component -> {
            Map<String, Map<String, TrinketInventory>> inventory = component.getInventory();

            for (Map.Entry<String, Map<String, TrinketInventory>> groupEntry : inventory.entrySet()) {
                if (groupEntry.getValue() == null) {
                    continue;
                }

                for (Map.Entry<String, TrinketInventory> slotEntry : groupEntry.getValue().entrySet()) {
                    TrinketInventory trinketInventory = slotEntry.getValue();
                    if (trinketInventory == null || trinketInventory.getSlotType() == null) {
                        continue;
                    }

                    Cataclysm.LOGGER.warn(
                            "Available Trinkets slot: groupKey='{}', slotKey='{}', slotTypeGroup='{}', slotTypeName='{}', size={}",
                            groupEntry.getKey(),
                            slotEntry.getKey(),
                            trinketInventory.getSlotType().getGroup(),
                            trinketInventory.getSlotType().getName(),
                            trinketInventory.size()
                    );
                }
            }
        });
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

            inventory.markDirty();
            inventory.markUpdate();
        }
    }
}
