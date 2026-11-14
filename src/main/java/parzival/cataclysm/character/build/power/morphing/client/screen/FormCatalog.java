package parzival.cataclysm.character.build.power.morphing.client.screen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import parzival.cataclysm.character.build.power.morphing.client.MorphFavourites;
import parzival.cataclysm.character.build.power.morphing.client.MorphSkins;
import parzival.cataclysm.character.build.power.morphing.MorphPlayerRoster;
import java.util.Set;
import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.enums.BlockHalf;
import net.minecraft.block.enums.DoorHinge;
import parzival.cataclysm.character.build.power.morphing.block.BlockFormToggles;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.state.property.IntProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.state.property.Property;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.morphing.MorphState;
import parzival.cataclysm.character.build.power.morphing.MorphTargets;
import parzival.cataclysm.character.build.power.morphing.MorphVariants;

/**
 * Everything the form picker can offer, built once and kept.
 *
 * <h2>Built lazily, and thrown away with its world</h2>
 * <p>Mob entries hold a live {@link LivingEntity} to draw as the preview — the same "make one and
 * keep it" trick {@code ClientMorphs} uses for proxies, and it carries the same hazard: an entity
 * belonging to a {@link ClientWorld} that has been unloaded will light and shadow itself against a
 * world that no longer exists. So the catalogue records which world it was built for and rebuilds
 * when that changes, rather than trusting anyone to remember to clear it.</p>
 *
 * <h2>What is offered is not decided here</h2>
 * <p>Mobs go through {@link MorphTargets#isAllowed} — the same call {@code /morph mob} and the
 * server-side selection check use. There is deliberately no second copy of the rule: two lists of
 * the same facts drift, and in this pack they already did once, when Wett was added to the
 * spell-book registry and not to Pillager Plus's own table and silently got no protection. The one
 * cost is that a type gets instantiated twice on first build — once by the trait probe behind
 * {@code isAllowed}, once as the preview — which is a few milliseconds, one time, against a rule
 * that can no longer disagree with itself.</p>
 */
public final class FormCatalog {

    /**
     * One offerable form.
     *
     * @param form    what gets sent to the server if this is picked
     * @param name    what the player reads
     * @param search  {@code name + id}, pre-lowercased, so filtering is a substring test per
     *                keystroke rather than a translation lookup per entry per frame
     * @param preview the entity to draw, or null for a block entry
     * @param icon    the item to draw, or empty for a mob entry
     */
    public record Entry(MorphState form, Text name, String search, LivingEntity preview, ItemStack icon,
                        Identifier skin, String playerName, UUID playerId) {

        public static Entry mob(MorphState form, Text name, String search, LivingEntity preview) {
            return new Entry(form, name, search, preview, ItemStack.EMPTY, null, null, null);
        }

        public static Entry block(MorphState form, Text name, String search, ItemStack icon) {
            return new Entry(form, name, search, null, icon, null, null, null);
        }

        /**
         * A player, identified by <b>name</b> rather than by the form it will become.
         *
         * <p>{@link #form} is deliberately {@code NONE}: the client never decides which profile a
         * name belongs to, even for somebody standing in front of it. The name goes to the server
         * and the profile comes back from the server, which is the only version of this that a
         * typed-in name could ever work with anyway.</p>
         */
        /**
         * A player whose uuid is already known — anyone online, or anyone in the world's roster.
         *
         * <p>The uuid is what lets the face be fetched directly. Without one the only route is the
         * server's name lookup, and an entry that never asked for one waits on an answer nobody is
         * coming with — which is what left every listed player spinning forever.</p>
         */
        public static Entry player(String playerName, Identifier skin, UUID playerId) {
            return new Entry(MorphState.NONE, Text.literal(playerName),
                    playerName.toLowerCase(Locale.ROOT), null, ItemStack.EMPTY, skin,
                    playerName, playerId);
        }

        public boolean matches(String query) {
            return query.isEmpty() || search.contains(query);
        }
    }

    private static final List<Entry> MOBS = new ArrayList<>();
    private static final List<Entry> BLOCKS = new ArrayList<>();

    /** A block row's variants, for the rows that have more than one form. Keyed by identity. */
    private static final Map<Entry, List<Entry>> BLOCK_VARIANTS = new IdentityHashMap<>();

    private static ClientWorld builtFor = null;

    private static final Map<String, LivingEntity> VARIANT_PREVIEWS = new HashMap<>();

    private FormCatalog() {}

    /** Both lists, rebuilt if this is a world we haven't catalogued yet. */
    public static void ensureBuilt(ClientWorld world) {
        if (world == null || world == builtFor) return;

        MOBS.clear();
        BLOCKS.clear();
        BLOCK_VARIANTS.clear();
        buildMobs(world);
        buildBlocks();
        builtFor = world;

        Cataclysm.LOGGER.info("[Shapeshift] Form picker catalogued {} mobs and {} blocks",
                MOBS.size(), BLOCKS.size());
    }

    public static List<Entry> mobs() {
        return MOBS;
    }

    public static List<Entry> blocks() {
        return BLOCKS;
    }

    /**
     * The starred forms, rebuilt every time the tab is opened.
     *
     * <p>Never cached, unlike the mobs and the blocks: this list is the one the menu can change while
     * it is open, and a cached copy would show a star that was just taken off.</p>
     *
     * <p>Each one is matched back to the catalogue entry it came from, so a starred wolf is the same
     * row with the same preview as the wolf on the Mobs tab. A star that no longer resolves — a mob
     * from a mod that has since been removed — is skipped rather than drawn as a hole.</p>
     */
    public static List<Entry> favourites(ClientWorld world) {
        List<Entry> entries = new ArrayList<>();

        for (MorphFavourites.Favourite favourite : MorphFavourites.all()) {
            Entry entry = favourite.isPlayer()
                    ? Entry.player(favourite.player(), starredFace(favourite), favourite.id())
                    : catalogued(favourite.form(), world);

            if (entry != null) entries.add(entry);
        }

        return entries;
    }

    /**
     * A starred player's face, by the same route the roster uses.
     *
     * <p>A star without a uuid — somebody typed rather than picked from the list — has nothing to fetch
     * from, so it falls back to the default skin and stays legible rather than blank.</p>
     */
    private static Identifier starredFace(MorphFavourites.Favourite favourite) {
        if (favourite.id() == null) {
            return net.minecraft.client.util.DefaultSkinHelper.getTexture();
        }

        return MorphSkins.of(new com.mojang.authlib.GameProfile(favourite.id(), favourite.player()))
                .skin(favourite.id());
    }

    /**
     * The row this form would occupy on its own tab.
     *
     * <p>A variant is the one case that has no row of its own — it lives in a popup off the base mob —
     * so it is built here from the base entry and its own preview, and named the way the popup names
     * it. That is what lets a starred snowy wolf be a snowy wolf in the tab rather than a wolf.</p>
     */
    private static Entry catalogued(MorphState form, ClientWorld world) {
        if (form.kind() == MorphState.Kind.BLOCK) {
            for (Entry entry : BLOCKS) {
                if (entry.form().equals(form)) return entry;
                // A starred red wool or top slab is a variant of its row, and shows as itself.
                for (Entry variant : BLOCK_VARIANTS.getOrDefault(entry, List.of())) {
                    if (variant.form().equals(form)) return variant;
                }
            }
            return null;
        }

        if (form.kind() != MorphState.Kind.ENTITY) return null;

        Entry base = null;
        for (Entry entry : MOBS) {
            if (entry.form().entityType() == form.entityType()) {
                base = entry;
                break;
            }
        }

        if (base == null) return null;
        if (form.variant() == null) return base;

        MorphVariants.Variant variant = MorphVariants.byKey(form.entityType(), world, form.variant());
        if (variant == null) return null;

        Text name = Text.literal(variant.name() + " " + base.name().getString());
        return Entry.mob(form, name, name.getString().toLowerCase(Locale.ROOT),
                variantPreview(form.entityType(), variant, world));
    }

    /**
     * Everybody currently on the server, newest answer each time.
     *
     * <p>Not cached with the other two: the player list changes while the menu is open, and a stale
     * one would offer somebody who has logged off. It is also short enough that rebuilding it per
     * keystroke costs nothing.</p>
     */
    public static List<Entry> onlinePlayers() {
        ClientPlayNetworkHandler network = MinecraftClient.getInstance().getNetworkHandler();
        if (network == null) return List.of();

        // Yourself is left out: it is offered by every other tab implicitly (stop morphing) and
        // wearing your own face is the one disguise that cannot fool anybody.
        UUID self = MinecraftClient.getInstance().player != null
                ? MinecraftClient.getInstance().player.getUuid()
                : null;

        List<Entry> players = new ArrayList<>();
        for (PlayerListEntry listed : network.getPlayerList()) {
            String name = listed.getProfile().getName();
            if (name == null || name.isEmpty()) continue;
            if (self != null && self.equals(listed.getProfile().getId())) continue;

            players.add(Entry.player(name, listed.getSkinTexture(), listed.getProfile().getId()));
        }

        players.sort((a, b) -> a.name().getString().compareToIgnoreCase(b.name().getString()));
        return players;
    }

    /**
     * Everyone the world has a player file for, with those currently online listed first.
     *
     * <p>The online list alone was the wrong roster for a disguise: the person worth imitating is
     * usually the one who is <em>not</em> standing next to you to be compared against. The rest
     * come from the server's scan of {@code playerdata/} and arrive with the menu.</p>
     *
     * <p>Online entries win where the two overlap, because those carry a skin the client has
     * already loaded from the tab list. An offline one has only a uuid, so its face is fetched the
     * same way a typed name's is — {@code MorphSkins} with {@code requireSecure} off, since a
     * profile that never came from the tab list has no signature to check.</p>
     */
    public static List<Entry> knownPlayers(List<MorphPlayerRoster.Entry> roster,
                                           List<parzival.cataclysm.character.CharacterFaces.Listing> characters) {
        // The characters first, in the order they are registered: the people of this world, ahead of the
        // accounts that happen to play them. Each carries a face of its own, so Grand and Katya are two
        // entries with two skins rather than one account listed twice.
        List<Entry> players = new ArrayList<>();
        Set<String> alreadyListed = new HashSet<>();
        Set<UUID> playedBy = new HashSet<>();

        UUID me = MinecraftClient.getInstance().player != null
                ? MinecraftClient.getInstance().player.getUuid()
                : null;

        for (parzival.cataclysm.character.CharacterFaces.Listing character : characters) {
            // Your account is offered as its characters, so it is not offered again under its own name —
            // including the ones you are not playing, which are other people however many of them you
            // happen to hold. The one you *are* is left out of the list before it is sent.
            playedBy.add(character.account());

            players.add(Entry.player(character.name(),
                    MorphSkins.of(new com.mojang.authlib.GameProfile(character.face(), character.name()))
                            .skin(character.face()),
                    character.face()));
            alreadyListed.add(character.name().toLowerCase(Locale.ROOT));
        }

        // An account that plays a character is already listed as that character. Listing it again under
        // its own name would offer the same person twice, which is the duplicate this avoids.
        for (Entry online : onlinePlayers()) {
            if (online.playerId() != null && playedBy.contains(online.playerId())) continue;
            if (!alreadyListed.add(online.name().getString().toLowerCase(Locale.ROOT))) continue;
            players.add(online);
        }

        List<Entry> offline = new ArrayList<>();
        for (MorphPlayerRoster.Entry known : roster) {
            if (me != null && me.equals(known.uuid())) continue;
            if (playedBy.contains(known.uuid())) continue;
            if (!alreadyListed.add(known.name().toLowerCase(Locale.ROOT))) continue;

            offline.add(Entry.player(known.name(),
                    MorphSkins.of(new com.mojang.authlib.GameProfile(known.uuid(), known.name()))
                            .skin(known.uuid()),
                    known.uuid()));
        }

        offline.sort((a, b) -> a.name().getString().compareToIgnoreCase(b.name().getString()));
        players.addAll(offline);
        return players;
    }

    /**
     * What the popup off this row offers: a mob's variants, or a block row's colours, placements and
     * slab halves. Empty when there is nothing to choose between.
     *
     * <p>Both kinds come back as entries so the popup has one thing to draw and one thing to pick.
     * A mob's are built here from its variants, named the way they always were ("Snowy Wolf").</p>
     */
    public static List<Entry> variantsOf(Entry entry, ClientWorld world) {
        MorphState form = entry.form();
        if (form.kind() == MorphState.Kind.BLOCK) {
            return BLOCK_VARIANTS.getOrDefault(entry, List.of());
        }
        if (form.kind() != MorphState.Kind.ENTITY || form.variant() != null) return List.of();

        List<Entry> variants = new ArrayList<>();
        for (MorphVariants.Variant variant : MorphVariants.of(form.entityType(), world)) {
            Text name = Text.literal(variant.name() + " " + entry.name().getString());
            variants.add(Entry.mob(MorphState.ofEntity(form.entityType(), variant.key()), name,
                    name.getString().toLowerCase(Locale.ROOT),
                    variantPreview(form.entityType(), variant, world)));
        }
        return variants;
    }

    /** Whether {@code form} is one of this block row's variants, so the row can show it is chosen. */
    public static boolean isVariantOf(Entry entry, MorphState form) {
        for (Entry variant : BLOCK_VARIANTS.getOrDefault(entry, List.of())) {
            if (variant.form().equals(form)) return true;
        }
        return false;
    }

    /**
     * A preview entity already wearing one variant — a red sheep, a siamese cat.
     *
     * <p>Built on demand and cached, because a variant popup is opened by hovering and would
     * otherwise rebuild sixteen sheep every frame the mouse sits still. Keyed by mob <em>and</em>
     * variant, so the same cat type shared between two mobs cannot collide.</p>
     */
    public static LivingEntity variantPreview(EntityType<?> type, MorphVariants.Variant variant,
                                              ClientWorld world) {
        String key = EntityType.getId(type) + "#" + variant.key();

        LivingEntity cached = VARIANT_PREVIEWS.get(key);
        if (cached != null && cached.getWorld() == world) {
            return cached;
        }

        try {
            Entity created = type.create(world);
            if (!(created instanceof LivingEntity living)) return null;

            MorphVariants.apply(living, variant);
            VARIANT_PREVIEWS.put(key, living);
            return living;
        } catch (Throwable failed) {
            Cataclysm.LOGGER.warn("[Shapeshift] No preview for {} variant {}",
                    EntityType.getId(type), variant.key(), failed);
            return null;
        }
    }

    /** Drops every cached preview. Called on disconnect so entities don't outlive their world. */
    public static void clear() {
        MOBS.clear();
        BLOCKS.clear();
        BLOCK_VARIANTS.clear();
        VARIANT_PREVIEWS.clear();
        builtFor = null;
    }

    private static void buildMobs(ClientWorld world) {
        for (EntityType<?> type : Registries.ENTITY_TYPE) {
            if (!MorphTargets.isAllowed(type, world)) continue;

            LivingEntity preview;
            try {
                Entity created = type.create(world);
                if (!(created instanceof LivingEntity living)) continue;
                preview = living;
            } catch (Throwable failed) {
                // A modded constructor that assumes a proper spawn costs that mob its entry rather
                // than the whole menu — the same containment MorphTraits.probe uses.
                Cataclysm.LOGGER.warn("[Shapeshift] No preview for {}; leaving it out of the picker",
                        EntityType.getId(type), failed);
                continue;
            }

            Identifier id = Registries.ENTITY_TYPE.getId(type);
            Text name = type.getName();
            MOBS.add(Entry.mob(MorphState.ofEntity(type), name, searchKey(name, id), preview));
        }

        MOBS.sort((a, b) -> a.name().getString().compareToIgnoreCase(b.name().getString()));
    }

    /**
     * Every block that has an item to draw as its icon, one row each, in the creative search tab's
     * order.
     *
     * <h2>What is left out</h2>
     * <p>Blocks with no inventory sprite — fire, the placed-only halves of doors and beds — would sit
     * in the grid as empty squares that look broken rather than as choices. They stay reachable
     * through {@code /morph block}. Blocks that draw nothing are left out too — barrier, light,
     * structure void — through the same rule the server refuses them with, so the menu never offers
     * a form that would be turned down. Those three do have items, which is how they used to get in.</p>
     *
     * <h2>A row's popup is what you choose to be</h2>
     * <ul>
     *   <li><b>Stage.</b> See {@link #stateVariantsOf}: how many candles, pickles or eggs, a cake's
     *       bites, and how a block is set up (a door's hinge, a lever on the wall).</li>
     *   <li><b>Stage blocks.</b> The amethyst buds are separate blocks, not states, so they join the
     *       cluster's row; see {@link #stageGroupOf}.</li>
     * </ul>
     * <p>What a block <em>does</em> in place is not here: open and shut, lit and out, slab top and
     * bottom, stairs upside down, a crop's growth, snow's layers, dust's shape. Those are switched with sneak once the
     * form is set down ({@code BlockFormToggles}), the way you would use the real thing. A wall sign,
     * wall torch or wall banner has no item of its own, so it has no row either; it is the floor
     * block, switched onto the wall.</p>
     * <p>Colours are deliberately <em>not</em> grouped. They were for one round, and it fought the
     * rest: a colour row would have to hold every banner's two placements and every candle's
     * stages as well, and it swept up pairs that are not colours at all, like sand and red sand.</p>
     *
     * <h2>Order</h2>
     * <p>The creative search tab's, so stone sits with stone and wool with wool, as players already
     * know it. Anything creative does not list goes last, alphabetically.</p>
     */
    private static void buildBlocks() {
        Map<Item, Integer> creative = creativeOrder();

        List<Block> blocks = new ArrayList<>();
        for (Block block : Registries.BLOCK) {
            if (!MorphTargets.isAllowed(block.getDefaultState())) continue;

            Item item = iconItem(block);
            if (item == Items.AIR) continue;
            // A wall half is the floor block switched onto the wall; it has no row of its own.
            if (item instanceof BlockItem owner && owner.getBlock() != block) continue;

            blocks.add(block);
        }
        blocks.sort(Comparator.<Block>comparingInt(block -> creative.getOrDefault(iconItem(block), Integer.MAX_VALUE))
                .thenComparing(block -> block.getName().getString(), String.CASE_INSENSITIVE_ORDER));

        Set<Block> absorbed = new HashSet<>();
        for (Block block : blocks) {
            List<Block> group = stageGroupOf(block);
            absorbed.addAll(group.subList(1, group.size()));
        }

        for (Block block : blocks) {
            if (absorbed.contains(block)) continue;

            List<Entry> variants = new ArrayList<>();
            StringBuilder search = new StringBuilder();

            for (Block member : stageGroupOf(block)) {
                ItemStack icon = new ItemStack(iconItem(member));
                search.append(searchKey(member.getName(), Registries.BLOCK.getId(member))).append(' ');

                for (BlockState state : stateVariantsOf(member.getDefaultState())) {
                    Text name = nameOf(state);
                    variants.add(Entry.block(MorphState.ofBlock(state), name,
                            searchKey(name, Registries.BLOCK.getId(member)), icon));
                }
            }

            Entry first = variants.get(0);
            if (variants.size() == 1) {
                // Named as the block: a lone variant has nothing to be told apart from.
                BLOCKS.add(Entry.block(first.form(), block.getName(), first.search(), first.icon()));
                continue;
            }

            Entry row = Entry.block(first.form(), block.getName(), search.toString().trim(), first.icon());
            BLOCKS.add(row);
            BLOCK_VARIANTS.put(row, List.copyOf(variants));
        }
    }

    /**
     * Where each item sits in the creative inventory's search tab.
     *
     * <p>The tab is filled on demand, so it is filled here the way the creative screen fills it, with
     * the same feature set and operator setting. Doing that early is harmless: the creative screen
     * refills it itself if anything differs.</p>
     */
    private static Map<Item, Integer> creativeOrder() {
        Map<Item, Integer> order = new HashMap<>();
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null) return order;

        try {
            ItemGroups.updateDisplayContext(player.networkHandler.getEnabledFeatures(),
                    player.isCreativeLevelTwoOp() && client.options.getOperatorItemsTab().getValue(),
                    player.getWorld().getRegistryManager());
            int index = 0;
            for (ItemStack stack : ItemGroups.getSearchGroup().getSearchTabStacks()) {
                order.putIfAbsent(stack.getItem(), index++);
            }
        } catch (RuntimeException failed) {
            Cataclysm.LOGGER.warn("[Shapeshift] Could not read the creative order; blocks will be alphabetical",
                    failed);
        }
        return order;
    }

    /**
     * Blocks that are stages of one thing without being states of one block.
     *
     * <p>The amethyst buds grow into the cluster by replacing themselves with a different block, so
     * no property links them. Matched by vanilla's naming — {@code <x>_cluster} with
     * {@code small_<x>_bud}, {@code medium_<x>_bud}, {@code large_<x>_bud} in the same namespace — so
     * a mod that copies amethyst's pattern comes along. The cluster leads its row.</p>
     */
    private static List<Block> stageGroupOf(Block block) {
        Identifier id = Registries.BLOCK.getId(block);
        String path = id.getPath();
        if (!path.endsWith("_cluster")) return List.of(block);

        String material = path.substring(0, path.length() - "_cluster".length());
        List<Block> group = new ArrayList<>();
        group.add(block);
        for (String size : new String[] {"small", "medium", "large"}) {
            Identifier bud = new Identifier(id.getNamespace(), size + "_" + material + "_bud");
            if (Registries.BLOCK.containsId(bud)) {
                Block budBlock = Registries.BLOCK.get(bud);
                if (MorphTargets.isAllowed(budBlock.getDefaultState())) group.add(budBlock);
            }
        }
        return group;
    }

    /**
     * The item a block shows as: its own, or, for a block with none, the item of the same name.
     *
     * <p>The second is for blocks a mod places from somebody else's item without ever linking the
     * two — Supplementaries' gunpowder dust is put down with vanilla gunpowder, so it has no item of
     * its own and would otherwise be missing from the menu. Same namespace first, then vanilla's.
     * No vanilla block without an item shares its name with one, so this adds nothing wrong there.</p>
     */
    private static Item iconItem(Block block) {
        Item own = block.asItem();
        if (own != Items.AIR && !new ItemStack(own).isEmpty()) return own;

        Identifier id = Registries.BLOCK.getId(block);
        for (Identifier candidate : List.of(id, new Identifier("minecraft", id.getPath()))) {
            if (Registries.ITEM.containsId(candidate)) return Registries.ITEM.get(candidate);
        }
        return Items.AIR;
    }

    /** Number properties whose values show: growth, counts, layers, bites, hatching, charge. */
    private static final Set<String> VISIBLE_NUMBERS =
            Set.of("age", "candles", "pickles", "eggs", "layers", "bites", "hatch", "charges");

    /** Past this many, a block's stages stop being a popup and start being a wall. */
    private static final int MAX_STATE_VARIANTS = 32;

    /**
     * The forms one block can take in the picker: itself, and the other things it can be chosen as.
     *
     * <p>Every combination of the number properties in {@link #VISIBLE_NUMBERS}, with any two that
     * share a model counted once. That one rule is what makes it safe to be general: a cactus's age
     * is a hidden growth counter with one look, fire's age changes nothing — and each comes out as
     * exactly as many versions as can actually be seen. Dust's shapes used to be here too; they are
     * sneak's now, like a crop's growth and snow's layers.</p>
     */
    private static List<BlockState> stateVariantsOf(BlockState state) {
        // How it is set up (a door's hinge, a trapdoor at the top, a redstone torch on the wall),
        // then the stages of each. What sneak switches — opening it, lighting it, growing it — is
        // left to sneak; see BlockFormToggles.
        List<BlockState> combined = new ArrayList<>();
        for (BlockState setup : BlockFormToggles.setupsOf(state)) {
            List<BlockState> staged = new ArrayList<>();
            staged.add(setup);
            for (Property<?> property : setup.getProperties()) {
                if (!(property instanceof IntProperty) || !VISIBLE_NUMBERS.contains(property.getName())) continue;
                if (BlockFormToggles.isMainSwitch(setup, property)) continue;

                List<BlockState> next = new ArrayList<>();
                for (BlockState base : staged) {
                    next.add(base);
                    for (Object value : property.getValues()) {
                        BlockState other = with(base, property, value);
                        if (other != base) next.add(other);
                    }
                }
                staged = next;
            }
            combined.addAll(staged);
        }

        // Counted once per look — a block and its model together, so two different blocks drawn
        // only by their renderers (which share an empty model) are never mistaken for one. The
        // default state comes first, so it is the one kept.
        List<BlockState> distinct = new ArrayList<>();
        Map<Block, Set<BakedModel>> seen = new IdentityHashMap<>();
        var models = MinecraftClient.getInstance().getBlockRenderManager();
        for (BlockState candidate : combined) {
            Set<BakedModel> looks = seen.computeIfAbsent(candidate.getBlock(),
                    block -> java.util.Collections.newSetFromMap(new IdentityHashMap<>()));
            if (looks.add(models.getModel(candidate))) distinct.add(candidate);
            if (distinct.size() == MAX_STATE_VARIANTS) break;
        }
        return distinct;
    }

    @SuppressWarnings("unchecked")
    private static <T extends Comparable<T>> BlockState with(BlockState state, Property<T> property, Object value) {
        return state.with(property, (T) value);
    }

    /** What to call one variant: the block's name, and what makes this one different. */
    private static Text nameOf(BlockState state) {
        Text block = state.getBlock().getName();

        List<Text> details = new ArrayList<>();
        for (Property<?> property : state.getProperties()) {
            if (property instanceof IntProperty number && VISIBLE_NUMBERS.contains(property.getName())
                    && !BlockFormToggles.isMainSwitch(state, property)) {
                int value = state.get(number);
                // Growth reads better counted from one.
                details.add(Text.translatable("screen.cataclysm.form_picker.state." + property.getName(),
                        property.getName().equals("age") ? value + 1 : value));
            } else if (property == Properties.DOOR_HINGE && state.get(Properties.DOOR_HINGE) == DoorHinge.RIGHT) {
                details.add(Text.translatable("screen.cataclysm.form_picker.state.hinge_right"));
            } else if (property.getType() == BlockHalf.class && state.get(property) == BlockHalf.TOP) {
                details.add(Text.translatable("screen.cataclysm.form_picker.state.top"));
            }
        }
        if (details.isEmpty()) return block;

        net.minecraft.text.MutableText joined = Text.empty();
        for (int i = 0; i < details.size(); i++) {
            if (i > 0) joined.append(", ");
            joined.append(details.get(i));
        }
        return Text.translatable("screen.cataclysm.form_picker.with_detail", block, joined);
    }

    /** Name and id both, so "creeper" and "minecraft:creeper" and "cave_spider" all find something. */
    private static String searchKey(Text name, Identifier id) {
        return (name.getString() + " " + id).toLowerCase(Locale.ROOT);
    }
}
