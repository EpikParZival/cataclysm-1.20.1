package parzival.cataclysm.character.build.power.illagerrts.pillager_plus;

import net.minecraft.enchantment.Enchantments;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.block.ShulkerBoxBlock;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.world.PersistentState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Manages the Pillager Plus membership list.
 *
 * <p>Rafiu carries a writable book named {@value #BOOK_NAME}. Each tick this registry
 * deep-searches Rafiu's reachable storage — main inventory, ender chest, and any
 * shulker boxes nested inside either (recursively) — for that book, parses quoted
 * character names from its pages, resolves them through {@link PillagerPlusCharacters},
 * and writes the resulting UUID set to persistent world storage.</p>
 *
 * <p>The enchantment glint follows possession: the found book gains the glint, and any
 * Pillager Plus book NOT currently in Rafiu's reach has its glint stripped. So if Rafiu
 * loses the book, it goes dull; when he picks it back up, the glint returns.</p>
 *
 * <p>All Pillager Plus logic lives exclusively inside the
 * {@code parzival.cataclysm.character.build.power.illagerrts.pillager_plus} package.</p>
 */
public final class PillagerPlusRegistry {

    // -------------------------------------------------------------------------
    // Constants
    // -------------------------------------------------------------------------

    private static final Logger LOGGER = LoggerFactory.getLogger("cataclysm/pillager_plus");

    private static final String STATE_KEY = "cataclysm_pillager_plus";

    /**
     * Book names that failed to resolve on the last parse. Kept so a standing typo is
     * reported once rather than on every rescan.
     */
    private static Set<String> lastUnresolvedNames = Set.of();

    /** The exact custom name the writable book must have (case-insensitive). */
    static final String BOOK_NAME = "Pillager Plus";

    private static final String MEMBERS_NBT_KEY = "Members";

    /** NBT HideFlags bit that suppresses the enchantment tooltip line (1 = HIDE_ENCHANTMENTS). */
    private static final int HIDE_ENCHANTMENTS_FLAG = 1;

    /** Guard against infinite recursion if someone NBT-edits a shulker inside itself. */
    private static final int MAX_NESTING_DEPTH = 8;

    /**
     * How often {@link #tickFromBook} actually re-scans, in ticks.
     *
     * <p>The scan walks Rafiu's whole inventory and ender chest and deserializes every
     * stack out of any nested shulker box, so running it per-tick meant re-reading
     * dozens of ItemStacks from NBT twenty times a second. Membership is a slow-moving
     * list — a book edit taking up to a second to register is imperceptible.</p>
     */
    private static final int SCAN_INTERVAL_TICKS = 20;

    /**
     * Matches any text enclosed in straight or curly double-quotes.
     * Handles ASCII {@code "} and Unicode smart-quotes {@code \u201C}/{@code \u201D}.
     */
    private static final Pattern QUOTED_NAME_PATTERN =
            Pattern.compile("[\"\u201C\u201D]([^\"\u201C\u201D]+)[\"\u201C\u201D]");

    private PillagerPlusRegistry() {}

    // -------------------------------------------------------------------------
    // Public API
    // -------------------------------------------------------------------------

    /**
     * Returns {@code true} if {@code player} is a current Pillager Plus member.
     * Reads from the persistent-state cache, not from the book directly.
     */
    public static boolean hasPillagerPlus(ServerPlayerEntity player) {
        MinecraftServer server = player.getServer();
        if (server == null) return false;
        return getState(server).contains(player.getUuid());
    }

    /**
     * Per-tick entry point for Rafiu's player — rate-limited to one real scan every
     * {@link #SCAN_INTERVAL_TICKS} ticks.
     *
     * <p>Players tick with independent {@code age} values, so multiple Rafius (or a
     * future second caller) naturally land on different ticks rather than bunching
     * onto the same one.</p>
     *
     * @param rafiuPlayer the server player who owns the Pillager Plus book
     */
    public static void tickFromBook(ServerPlayerEntity rafiuPlayer) {
        if (rafiuPlayer.age % SCAN_INTERVAL_TICKS != 0) return;
        updateFromBook(rafiuPlayer);
    }

    /**
     * Deep-searches Rafiu's reachable storage for the Pillager Plus book and refreshes
     * membership immediately.
     *
     * <p>If found: applies the glint, re-parses pages, and updates persistent storage.
     * The glint is also stripped from any non-possessed copies so the glint tracks
     * whoever currently holds Rafiu's book.</p>
     *
     * <p>Callers on the tick path should use {@link #tickFromBook} instead; this one
     * runs the full scan unconditionally and is meant for one-off refreshes.</p>
     *
     * @param rafiuPlayer the server player who owns the Pillager Plus book
     */
    public static void updateFromBook(ServerPlayerEntity rafiuPlayer) {
        MinecraftServer server = rafiuPlayer.getServer();
        if (server == null) return;

        // Collect every Pillager Plus book reachable by Rafiu (inv + ender chest + nested shulkers)
        List<ItemStack> reachableBooks = new ArrayList<>();
        collectReachableBooks(rafiuPlayer, reachableBooks);

        if (reachableBooks.isEmpty()) {
            // No book in reach. Membership is revoked entirely — protection only exists
            // while Rafiu actually possesses a Pillager Plus book.
            getState(server).setMembers(Set.of());
            return;
        }

        // Use the first book found as the authoritative member list, and ensure all
        // reachable copies show the glint.
        ItemStack primary = reachableBooks.get(0);
        boolean glintApplied = false;
        for (ItemStack book : reachableBooks) {
            glintApplied |= ensureGlint(book);
        }

        Set<UUID> parsed = parseMembers(primary);

        getState(server).setMembers(parsed);

        // Only the glint mutates a stack, so it is the only thing the client needs
        // re-sent. sendContentUpdates() diffs the whole inventory, so firing it on
        // every scan was pure overhead — and a per-tick resend while a container was
        // open is a plausible source of the item flicker seen client-side.
        if (glintApplied) {
            syncInventory(rafiuPlayer);
        }
    }

    /**
     * Strips the Pillager Plus glint from a book stack that is NOT in Rafiu's reach.
     *
     * <p>Call this from wherever you can observe a Pillager Plus book held by another
     * player (e.g. a drop/pickup or tick hook for non-Rafiu players). It removes the
     * hidden enchantment and HideFlags bit so the book renders dull once it leaves
     * Rafiu's possession.</p>
     *
     * @return true if the stack was a Pillager Plus book and was modified
     */
    public static boolean stripGlintIfPillagerPlusBook(ItemStack stack) {
        if (!isPillagerPlusBook(stack)) return false;
        if (!stack.hasEnchantments()) return false;

        NbtCompound nbt = stack.getNbt();
        if (nbt == null) return false;

        nbt.remove("Enchantments");

        // Clear only our HideFlags bit; leave any other bits untouched.
        if (nbt.contains("HideFlags", NbtElement.INT_TYPE)) {
            int flags = nbt.getInt("HideFlags") & ~HIDE_ENCHANTMENTS_FLAG;
            if (flags == 0) {
                nbt.remove("HideFlags");
            } else {
                nbt.putInt("HideFlags", flags);
            }
        }
        return true;
    }

    // -------------------------------------------------------------------------
    // Book discovery (deep search)
    // -------------------------------------------------------------------------

    /**
     * Collects every Pillager Plus book reachable by the player into {@code out}:
     * main inventory (incl. off-hand/armour), the ender chest, and any shulker boxes
     * nested inside either container (recursively).
     */
    private static void collectReachableBooks(ServerPlayerEntity player, List<ItemStack> out) {
        // Main inventory
        for (int i = 0; i < player.getInventory().size(); i++) {
            scanStack(player.getInventory().getStack(i), out, 0);
        }
        // Ender chest
        var ender = player.getEnderChestInventory();
        for (int i = 0; i < ender.size(); i++) {
            scanStack(ender.getStack(i), out, 0);
        }
    }

    /**
     * Inspects one stack: if it's the book, add it; if it's a shulker box, recurse
     * into its contents up to {@link #MAX_NESTING_DEPTH}.
     */
    private static void scanStack(ItemStack stack, List<ItemStack> out, int depth) {
        if (stack.isEmpty()) return;

        if (isPillagerPlusBook(stack)) {
            out.add(stack);
            return;
        }

        if (depth < MAX_NESTING_DEPTH && isShulkerBox(stack)) {
            for (ItemStack inner : readShulkerContents(stack)) {
                scanStack(inner, out, depth + 1);
            }
        }
    }

    /**
     * Reads the item stacks stored inside a shulker box item's BlockEntityTag.
     * Returns an empty list if the shulker is empty or has no item data.
     */
    private static List<ItemStack> readShulkerContents(ItemStack shulker) {
        List<ItemStack> contents = new ArrayList<>();
        NbtCompound nbt = shulker.getNbt();
        if (nbt == null || !nbt.contains("BlockEntityTag", NbtElement.COMPOUND_TYPE)) {
            return contents;
        }

        NbtCompound blockEntity = nbt.getCompound("BlockEntityTag");
        if (!blockEntity.contains("Items", NbtElement.LIST_TYPE)) {
            return contents;
        }

        NbtList items = blockEntity.getList("Items", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < items.size(); i++) {
            contents.add(ItemStack.fromNbt(items.getCompound(i)));
        }
        return contents;
    }

    private static boolean isShulkerBox(ItemStack stack) {
        return stack.getItem() instanceof BlockItem blockItem
                && blockItem.getBlock() instanceof ShulkerBoxBlock;
    }

    /**
     * A stack qualifies as the Pillager Plus book when it is a Book and Quill
     * ({@link Items#WRITABLE_BOOK}) renamed to {@value #BOOK_NAME} (case-insensitive).
     */
    private static boolean isPillagerPlusBook(ItemStack stack) {
        if (stack.isEmpty() || !stack.isOf(Items.WRITABLE_BOOK)) return false;
        return stack.hasCustomName()
                && BOOK_NAME.equalsIgnoreCase(stack.getName().getString());
    }

    // -------------------------------------------------------------------------
    // Enchantment glint
    // -------------------------------------------------------------------------

    /**
     * Adds a hidden Luck of the Sea enchantment + HideFlags bit, producing a glint
     * with no visible enchantment tooltip. Cosmetic only.
     *
     * @return true if the stack was actually modified — false when the glint was
     *         already fully applied, which is the steady state on every rescan
     */
    private static boolean ensureGlint(ItemStack book) {
        boolean changed = false;

        if (!book.hasEnchantments()) {
            book.addEnchantment(Enchantments.LUCK_OF_THE_SEA, 1);
            changed = true;
        }

        NbtCompound nbt = book.getOrCreateNbt();
        int flags = nbt.getInt("HideFlags");
        if ((flags & HIDE_ENCHANTMENTS_FLAG) == 0) {
            nbt.putInt("HideFlags", flags | HIDE_ENCHANTMENTS_FLAG);
            changed = true;
        }

        return changed;
    }

    // -------------------------------------------------------------------------
    // Book parsing
    // -------------------------------------------------------------------------

    private static Set<UUID> parseMembers(ItemStack book) {
        Set<UUID> members = new HashSet<>();
        Set<String> unresolved = new HashSet<>();
        NbtCompound nbt = book.getNbt();

        if (nbt != null && nbt.contains("pages", NbtElement.LIST_TYPE)) {
            NbtList pages = nbt.getList("pages", NbtElement.STRING_TYPE);
            for (int i = 0; i < pages.size(); i++) {
                extractFromPage(members, unresolved, pages.getString(i));
            }
        }

        reportUnresolved(unresolved);
        return members;
    }

    private static void extractFromPage(Set<UUID> members, Set<String> unresolved, String pageText) {
        if (pageText == null || pageText.isBlank()) return;

        Matcher matcher = QUOTED_NAME_PATTERN.matcher(pageText);
        while (matcher.find()) {
            String name = matcher.group(1).trim();
            var resolved = PillagerPlusCharacters.getUuid(name);
            if (resolved.isPresent()) {
                members.add(resolved.get());
            } else {
                unresolved.add(name);
            }
        }
    }

    /**
     * Surfaces names written in the book that don't match any known character. This is
     * worth a warning rather than a debug line: a typo means that person silently gets
     * no protection at all, with nothing in-game to indicate why.
     *
     * <p>Only reported when the set changes, so a standing typo is logged once instead
     * of on every rescan.</p>
     */
    private static void reportUnresolved(Set<String> unresolved) {
        if (unresolved.equals(lastUnresolvedNames)) return;
        lastUnresolvedNames = Set.copyOf(unresolved);

        if (!unresolved.isEmpty()) {
            LOGGER.warn("[PillagerPlus] Book names not in the character registry: {}. Known: {}",
                    unresolved, PillagerPlusCharacters.knownNames());
        }
    }

    // -------------------------------------------------------------------------
    // Inventory sync
    // -------------------------------------------------------------------------

    private static void syncInventory(ServerPlayerEntity player) {
        player.getInventory().markDirty();
        player.playerScreenHandler.sendContentUpdates();
        if (player.currentScreenHandler != player.playerScreenHandler) {
            player.currentScreenHandler.sendContentUpdates();
        }
    }

    // -------------------------------------------------------------------------
    // Persistent state
    // -------------------------------------------------------------------------

    private static PillagerPlusState getState(MinecraftServer server) {
        return server.getOverworld()
                .getPersistentStateManager()
                .getOrCreate(PillagerPlusState::fromNbt, PillagerPlusState::new, STATE_KEY);
    }

    public static final class PillagerPlusState extends PersistentState {

        private final Set<UUID> members = new HashSet<>();

        public static PillagerPlusState fromNbt(NbtCompound nbt) {
            PillagerPlusState state = new PillagerPlusState();
            NbtList list = nbt.getList(MEMBERS_NBT_KEY, NbtElement.STRING_TYPE);
            for (int i = 0; i < list.size(); i++) {
                try {
                    state.members.add(UUID.fromString(list.getString(i)));
                } catch (IllegalArgumentException ignored) {
                    // Corrupt entry — skip
                }
            }
            return state;
        }

        @Override
        public NbtCompound writeNbt(NbtCompound nbt) {
            NbtList list = new NbtList();
            for (UUID member : members) {
                list.add(NbtString.of(member.toString()));
            }
            nbt.put(MEMBERS_NBT_KEY, list);
            return nbt;
        }

        public boolean contains(UUID uuid) {
            return members.contains(uuid);
        }

        /**
         * Replaces the member set, marking dirty only on actual change.
         */
        public void setMembers(Set<UUID> incoming) {
            if (members.equals(incoming)) return;
            members.clear();
            members.addAll(incoming);
            markDirty();
            // Rare (only on an actual change) and operationally useful, so it is not
            // gated behind a debug flag.
            LOGGER.info("[PillagerPlus] Membership changed: {}", members);
        }
    }
}
