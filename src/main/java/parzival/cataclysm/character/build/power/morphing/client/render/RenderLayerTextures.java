package parzival.cataclysm.character.build.power.morphing.client.render;

import java.util.Optional;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderPhase;
import net.minecraft.util.Identifier;

/**
 * Answers which texture a {@link RenderLayer} draws with, and whether that texture is an atlas.
 *
 * <p>Three private hops — {@code MultiPhase} holds its {@code MultiPhaseParameters}, which holds a
 * {@code TextureBase}, which holds the id — hence three accessors, gathered here so the rest of the
 * package asks one question instead of walking a chain. ETF reaches the same field and method by
 * making {@code MultiPhase} implement an interface of its own; this needs no mod to be present.</p>
 */
public final class RenderLayerTextures {

    private RenderLayerTextures() {
    }

    /**
     * @return the texture {@code layer} draws with, or empty for one that has none — a normal
     *         answer rather than a failure
     */
    public static Optional<Identifier> of(RenderLayer layer) {
        if (!(layer instanceof RenderLayer.MultiPhase multiPhase)) return Optional.empty();

        RenderLayer.MultiPhaseParameters phases = multiPhase.phases;
        RenderPhase.TextureBase texture = phases.texture;
        return texture.getId();
    }

    /**
     * Whether this layer draws from a stitched atlas — which in practice means an item or a block.
     *
     * <p>Used to keep the transformation band off held weapons, the back slot and anything else
     * drawn as an item. Their models are a mostly-transparent quad with the artwork living in the
     * texture's alpha, and the band replaces every UV with its own lookup — so the transparency is
     * discarded and the band paints the entire rectangle rather than the shape. A body model has no
     * such problem because its quads are opaque all over.</p>
     */
    public static boolean isAtlas(RenderLayer layer) {
        return of(layer).map(id -> id.getPath().contains("atlas/")).orElse(false);
    }

    /**
     * Whether this layer draws something that hangs off the back and is displaced by a cape.
     *
     * <p>The elytra and the cape itself are both moved outwards when a cape is present, exactly as
     * Arsenal's back-slot weapon is. Unlike that weapon they carry textures of their own, so they
     * need no context flag to be recognised.</p>
     */
    /**
     * Whether this layer draws a cape.
     *
     * <p>Separate from {@link #isBackMounted} even though a cape is back-mounted, because the two
     * answer different questions. Back-mounted asks "is this displaced when a cape appears", which is
     * about the <em>weapon</em>. This asks "is this the cape", which is about whether the cape itself
     * changed — and it changed whenever the two forms wear different ones, which has nothing to do
     * with what is slung behind it.</p>
     *
     * <p>Vanilla registers a downloaded cape under {@code capes/<hash>}, which is what this matches.
     * A cape supplied by a cosmetics mod carries that mod's own path and is not recognised here.</p>
     */
    /**
     * The entity shadow's own layer. It shares the body's vertex format, which is why it needs naming:
     * anything that wraps every entity-format layer wraps this one too, and clips or lights the ground.
     */
    public static boolean isShadow(RenderLayer layer) {
        return of(layer).map(id -> id.getPath().equals("textures/misc/shadow.png")).orElse(false);
    }

    public static boolean isCape(RenderLayer layer) {
        return of(layer).map(id -> id.getPath().startsWith("capes/")).orElse(false);
    }

    public static boolean isBackMounted(RenderLayer layer) {
        return of(layer).map(id -> {
            String path = id.getPath();
            return path.startsWith("capes/") || path.contains("elytra");
        }).orElse(false);
    }

    /**
     * Whether this layer draws a <b>body</b> — the one thing the transformation band belongs on.
     *
     * <h2>A whitelist, after a blacklist failed three times</h2>
     * <p>The band replaces every UV with its own lookup, which is what gives it a hard edge and
     * what makes it ruinous anywhere the artwork lives in the texture's alpha: the transparency is
     * discarded and the whole bounding quad is painted. Held items were excluded, then untextured
     * overlays, then armour — and a log of what the band was actually offered turned up
     * {@code essential:textures/cosmetics/...}, which carries the entity vertex format and a plain
     * texture and so passed every one of those tests.</p>
     *
     * <p>There is no finishing a list of things a modpack might hang off a player. There <em>is</em>
     * a short list of what a body texture looks like: an entity texture, or a downloaded player
     * skin. Anything else — cosmetics, capes, elytra, armour, held items — is something worn, and
     * loses its rim rather than being painted over. Losing a rim is a small, visible-to-nobody
     * cost; painting a white slab across a cosmetic is not.</p>
     *
     * <p>A modded renderer keeping its body texture somewhere other than {@code textures/entity/}
     * therefore gets no band. That is the failure this is chosen to have.</p>
     */
    public static boolean isBody(RenderLayer layer) {
        return of(layer).map(id -> {
            String path = id.getPath();
            return path.startsWith("textures/entity/") || path.startsWith("skins/");
        }).orElse(false);
    }

}
