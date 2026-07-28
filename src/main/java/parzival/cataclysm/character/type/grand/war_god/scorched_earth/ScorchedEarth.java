package parzival.cataclysm.character.type.grand.war_god.scorched_earth;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.spell_engine.api.event.CombatEvents;
import net.spell_engine.api.spell.SpellContainer;
import net.spell_engine.internals.SpellContainerHelper;
import net.spell_engine.internals.casting.SpellCast;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.CharacterSpellBookAssigner;
import parzival.cataclysm.character.type.grand.GrandCharacter;
import parzival.cataclysm.config.CataclysmPowersConfig;

import java.util.ArrayList;
import java.util.List;

/**
 * Grand's ultimate: a five-second charge that releases an expanding blast wave.
 *
 * <h2>How it is triggered</h2>
 * <p>Entirely through Spell Engine. {@code data/cataclysm/spells/scorched_earth.json}
 * defines the five-second charge, and {@code data/minecraft/spell_assignments/} binds it to
 * diamond and netherite swords with {@code is_proxy: true} — meaning the sword grants
 * nothing by itself and only lets the spell be cast if it is already in the caster's
 * equipped spell book. Grand's book gets it from
 * {@code spell_pools/character/grand.json}.</p>
 *
 * <p>The blast cannot live in the spell JSON: Spell Engine's impact actions are a closed
 * enum ({@code DAMAGE, HEAL, STATUS_EFFECT, FIRE, SPAWN, TELEPORT}) with no custom type, so
 * terrain work is impossible there. We listen on {@link CombatEvents#SPELL_CAST} and act on
 * {@code RELEASE}.</p>
 *
 * <h2>Release hands off to the wave</h2>
 * <p>Release detonates immediately — an earlier two-second delay was removed, since the
 * charge VFX already carries the build-up and the pause only read as lag. The blast itself
 * lives in {@link ScorchedEarthWave}: a front expanding from 10 to 30 blocks over three
 * seconds, leaving a standing platform at the centre. This class only handles the trigger,
 * the gates and granting the spell.</p>
 *
 * <h2>Gates</h2>
 * <ul>
 *   <li>{@link CataclysmPowersConfig} — global kill switch, hot-reloadable.</li>
 *   <li>{@link ScorchedEarthCooldown} — persisted 48h wall-clock cooldown.</li>
 * </ul>
 *
 * <p>The cast event carries no cancellation, so a cast made while on cooldown still spends
 * its channel — we decline to queue anything and say so.</p>
 */
public final class ScorchedEarth {

    public static final Identifier SPELL_ID = Cataclysm.id("scorched_earth");

    /**
     * What this spell was called before the rename. Books bound while it was
     * {@code divine_cataclysm} still carry that id in their NBT; it is stripped on sight so
     * the book does not keep a dead entry.
     */
    private static final String LEGACY_SPELL_ID = "cataclysm:divine_cataclysm";

    private ScorchedEarth() {
    }

    public static void register() {
        CombatEvents.SPELL_CAST.register(ScorchedEarth::onSpellCast);
        ScorchedEarthWave.register();
    }

    /**
     * Makes sure Grand's equipped book actually carries the spell, writing it into the
     * stack's NBT container if it's missing — the same place the Spell Binding Table puts
     * bound spells.
     *
     * <p>This cannot be done with a {@code spell_assignments} data file.
     * {@code SpellRegistry.loadContainers} ends with
     * {@code containers.putAll(book_containers)}, so the programmatic container created by
     * {@code SpellBooks.createAndRegister} — pool set, spell list empty — overwrites any
     * data assignment for the same item on every reload. NBT on the individual stack is the
     * only route that survives.</p>
     *
     * <p>Called from {@code GrandCharacter.tick}, and it no-ops as soon as the spell is
     * present, so the cost after the first pass is one NBT read.</p>
     */
    public static void ensureGrantedOnBook(ServerPlayerEntity player) {
        if (!CataclysmPowersConfig.isEnabled(CataclysmPowersConfig.Keys.GRAND_SCORCHED_EARTH)) return;

        ItemStack book = CharacterSpellBookAssigner.getEquippedSpellBookStack(player).orElse(null);
        if (book == null || book.isEmpty()) return;

        SpellContainer container = SpellContainerHelper.containerFromItemStack(book);
        if (container == null) return;

        String id = SPELL_ID.toString();
        List<String> ids = container.spell_ids == null
                ? new ArrayList<>()
                : new ArrayList<>(container.spell_ids);

        // Drop the pre-rename id. It is written into the book's NBT, so it survives the
        // rename and would sit there forever pointing at a spell that no longer exists.
        boolean removedLegacy = ids.remove(LEGACY_SPELL_ID);

        if (ids.contains(id) && !removedLegacy) return;
        if (!ids.contains(id)) ids.add(id);

        SpellContainerHelper.addContainerToItemStack(
                new SpellContainer(container.content, container.is_proxy, container.pool,
                        Math.max(container.max_spell_count, ids.size()), ids),
                book);
        CharacterSpellBookAssigner.markSpellBookSlotDirty(player);

        Cataclysm.LOGGER.info("[ScorchedEarth] granted spell on {}'s book", player.getName().getString());
    }

    private static void onSpellCast(CombatEvents.SpellCast.Args args) {
        if (args.spell() == null || !SPELL_ID.equals(args.spell().id())) return;

        // Logged before the action filter so a cast that never reports RELEASE is visible
        // rather than looking identical to "nothing happened".
        Cataclysm.LOGGER.info("[ScorchedEarth] cast event: action={} progress={} caster={}",
                args.action(), args.progress(), args.caster().getName().getString());

        if (args.action() != SpellCast.Action.RELEASE) return;

        PlayerEntity caster = args.caster();
        if (!(caster instanceof ServerPlayerEntity player)) {
            Cataclysm.LOGGER.info("[ScorchedEarth] blocked: caster is not a ServerPlayerEntity ({})",
                    caster.getClass().getSimpleName());
            return;
        }
        if (!(player.getWorld() instanceof ServerWorld world)) return;

        if (!CataclysmPowersConfig.isEnabled(CataclysmPowersConfig.Keys.GRAND_SCORCHED_EARTH)) {
            player.sendMessage(Text.literal("That power is disabled.").formatted(Formatting.GRAY), true);
            return;
        }

        // Grand only. Enforced here rather than trusting the spell data: a spell_assignment
        // grants its listed spells to whoever holds the item outright — is_proxy unions the
        // item's own spell_ids with the equipped book's, it does not gate on the book.
        //
        // This gate needs the book stamped by CharacterSpellBookAssigner (assigned flag,
        // book key, owner UUID) — a raw book taken from the creative menu will not pass.
        if (!CharacterSpellBookAssigner.hasEquippedAssignedBook(player, GrandCharacter.BOOK_KEY)) {
            Cataclysm.LOGGER.info("[ScorchedEarth] blocked: {} has no assigned Grand book equipped",
                    player.getName().getString());
            player.sendMessage(Text.literal("Scorched Earth: Grand's book must be equipped and assigned to you.")
                    .formatted(Formatting.GRAY), true);
            return;
        }

        // And only with the blade in hand, which is the other half of the fantasy.
        if (!isChannellingSword(player.getMainHandStack())) {
            Cataclysm.LOGGER.info("[ScorchedEarth] blocked: no diamond/netherite sword (holding {})",
                    player.getMainHandStack());
            player.sendMessage(Text.literal("Scorched Earth needs a diamond or netherite sword.")
                    .formatted(Formatting.GRAY), true);
            return;
        }

        long remaining = ScorchedEarthCooldown.remainingMillis(player.getUuid());
        if (remaining > 0L) {
            // Logged as well as shown: this gate reads exactly like "the power is broken"
            // from in-game, because the actionbar message is easy to miss and Spell Engine
            // plays the spell's own release sound regardless.
            Cataclysm.LOGGER.info("[ScorchedEarth] blocked: on cooldown, {} remaining",
                    ScorchedEarthCooldown.formatRemaining(remaining));
            player.sendMessage(Text.literal("Scorched Earth — ready in "
                            + ScorchedEarthCooldown.formatRemaining(remaining))
                    .formatted(Formatting.DARK_RED), true);
            return;
        }

        // The wave plays its own detonation audio as it starts, so there's no cue here.
        ScorchedEarthWave.start(world, player, player.getPos());
        ScorchedEarthCooldown.markUsed(player.getUuid());
        Cataclysm.LOGGER.info("[ScorchedEarth] wave started at {} in {}",
                player.getPos(), world.getRegistryKey().getValue());
    }

    /** The blades Grand can channel through. */
    private static boolean isChannellingSword(ItemStack stack) {
        return stack.isOf(Items.DIAMOND_SWORD) || stack.isOf(Items.NETHERITE_SWORD);
    }


}
