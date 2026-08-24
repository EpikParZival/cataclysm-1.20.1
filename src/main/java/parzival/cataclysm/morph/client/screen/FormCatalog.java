package parzival.cataclysm.morph.client.screen;

import java.util.ArrayList;
import parzival.cataclysm.morph.client.MorphSkins;
import parzival.cataclysm.morph.MorphPlayerRoster;
import java.util.Set;
import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.block.Block;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.morph.MorphState;
import parzival.cataclysm.morph.MorphTargets;
import parzival.cataclysm.morph.MorphVariants;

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

    private static ClientWorld builtFor = null;

    private static final Map<String, LivingEntity> VARIANT_PREVIEWS = new HashMap<>();

    private FormCatalog() {}

    /** Both lists, rebuilt if this is a world we haven't catalogued yet. */
    public static void ensureBuilt(ClientWorld world) {
        if (world == null || world == builtFor) return;

        MOBS.clear();
        BLOCKS.clear();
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
    public static List<Entry> knownPlayers(List<MorphPlayerRoster.Entry> roster) {
        List<Entry> players = new ArrayList<>(onlinePlayers());

        Set<String> alreadyListed = new HashSet<>();
        players.forEach(entry -> alreadyListed.add(entry.name().getString().toLowerCase(Locale.ROOT)));

        UUID self = MinecraftClient.getInstance().player != null
                ? MinecraftClient.getInstance().player.getUuid()
                : null;

        List<Entry> offline = new ArrayList<>();
        for (MorphPlayerRoster.Entry known : roster) {
            if (self != null && self.equals(known.uuid())) continue;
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
     * Every block that has an item to draw as its icon.
     *
     * <p>The ones this leaves out — fire, water, wall torches, the placed-only halves of doors and
     * beds — have no inventory sprite, so they would sit in the grid as empty squares that look
     * broken rather than as choices. They stay reachable through {@code /morph block}, which is the
     * right place for a form nobody can see in a menu.</p>
     */
    private static void buildBlocks() {
        for (Block block : Registries.BLOCK) {
            if (block.getDefaultState().isAir()) continue;

            ItemStack icon = new ItemStack(block);
            if (icon.isEmpty() || block.asItem() == Items.AIR) continue;

            Identifier id = Registries.BLOCK.getId(block);
            Text name = block.getName();
            BLOCKS.add(Entry.block(MorphState.ofBlock(block.getDefaultState()), name, searchKey(name, id), icon));
        }

        BLOCKS.sort((a, b) -> a.name().getString().compareToIgnoreCase(b.name().getString()));
    }

    /** Name and id both, so "creeper" and "minecraft:creeper" and "cave_spider" all find something. */
    private static String searchKey(Text name, Identifier id) {
        return (name.getString() + " " + id).toLowerCase(Locale.ROOT);
    }
}
