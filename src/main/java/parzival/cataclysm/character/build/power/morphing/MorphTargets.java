package parzival.cataclysm.character.build.power.morphing;

import java.util.stream.Stream;
import net.minecraft.block.Block;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.entity.EntityType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
import parzival.cataclysm.Cataclysm;

/**
 * What is worth turning into.
 *
 * <p>The entity registry is full of things that are not mobs in any useful sense — display and
 * marker entities that render nothing, {@code interaction} hitboxes, area-effect clouds, evoker
 * fangs, primed TNT, the entity forms of blocks. They all appear in {@code /morph mob} because they
 * are entity types, and morphing into one gives you an invisible or nonsensical body.</p>
 *
 * <p><b>A data file, not a code list.</b> This is a judgement call about what is fun, and taste
 * changes — the same reasoning as {@code cataclysm:hurling_pass_through}. Editing
 * {@code data/cataclysm/tags/entity_types/morph_blacklisted.json} is enough; nothing here needs
 * recompiling, and a server can allow something back without a new jar.</p>
 *
 * <p>Deliberately <b>not</b> derived from "has no size": lightning bolts measure zero by zero and
 * are explicitly wanted. Their unusable hitbox is handled where it belongs, in
 * {@link MorphState#dimensions()}, rather than by banning them.</p>
 */
public final class MorphTargets {

    public static final TagKey<EntityType<?>> BLACKLISTED =
            TagKey.of(RegistryKeys.ENTITY_TYPE, Cataclysm.id("morph_blacklisted"));

    /** The block counterpart: {@code data/cataclysm/tags/blocks/morph_blacklisted.json}. */
    public static final TagKey<Block> BLACKLISTED_BLOCKS =
            TagKey.of(RegistryKeys.BLOCK, Cataclysm.id("morph_blacklisted"));

    private MorphTargets() {}

    /**
     * Whether this block is a thing worth being.
     *
     * <p>A block form is only a disguise if something draws it. Barrier, light, structure void and
     * the fluids all have a render type of {@code INVISIBLE} and nothing else to show, so wearing one
     * made the player invisible behind a solid hitbox. That is a cheat, not a costume. The same
     * render type is also the default for <em>every</em> block with a block entity, though: signs,
     * heads, banners, decorated pots and the end portal are all "invisible" and are drawn entirely by
     * their block entity renderer. So invisible is allowed when there is a block entity to draw it.</p>
     *
     * <p>That test cannot see a block entity whose renderer draws nothing on its own. The moving
     * piston is the vanilla one, and the tag is for it and for anything similar a mod adds.</p>
     *
     * <p>Common code on purpose: the server refuses with it, and the picker filters with it, so the
     * menu never offers a form the server would turn down.</p>
     */
    public static boolean isAllowed(BlockState state) {
        if (state.isAir() || state.isIn(BLACKLISTED_BLOCKS)) return false;
        return state.getRenderType() != BlockRenderType.INVISIBLE || state.hasBlockEntity();
    }

    /**
     * Whether this is a thing worth being.
     *
     * <p>Two gates. The first is derived and does nearly all the work: <b>it has to be alive.</b>
     * Arrows, boats, minecarts, lightning, llama spit, area-effect clouds, evoker fangs, TNT, the
     * display and marker entities — none of them are {@code LivingEntity}, so a single test removes
     * the whole category without naming one of them, and covers every modded projectile and prop for
     * free. The second is the tag, which stays for the handful of living things a server might still
     * not want.</p>
     */
    public static boolean isAllowed(EntityType<?> type, World world) {
        return !type.isIn(BLACKLISTED) && MorphTraits.isLiving(type, world);
    }

    /** Ids offered by {@code /morph mob}'s tab completion. */
    public static Stream<Identifier> allowedIds(World world) {
        return Registries.ENTITY_TYPE.stream()
                .filter(type -> isAllowed(type, world))
                .map(Registries.ENTITY_TYPE::getId);
    }
}
