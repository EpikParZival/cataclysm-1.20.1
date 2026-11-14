package parzival.cataclysm.character.build.power;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
import net.spell_engine.api.spell.Spell;
import net.spell_engine.api.spell.container.SpellContainer;
import net.spell_engine.api.spell.registry.SpellRegistry;
import net.spell_engine.internals.casting.SpellCaster;
import net.spell_engine.internals.container.SpellContainerSource;
import org.jetbrains.annotations.Nullable;

/**
 * The selected hotbar slot's power, on Spell Engine's spell bar (Spell Engine 1.10, 2026-10-21).
 *
 * <h2>Why a source and a hook</h2>
 * <p>Spell Engine 1.10 decides on the server what a player can cast. {@code SpellContainerSource.update}
 * gathers every spell container the player has (the held item, armour, trinkets, and every source a mod
 * adds), and only the <em>held</em> item, if its container resolves spells, turns them into castable ones;
 * the server declares those to the player's client, whose spell bar only shows them. And it casts nothing
 * that is not in one of those containers. A power belongs to a hotbar slot, not to whatever is in it, so
 * both halves need help:</p>
 *
 * <ul>
 *   <li>a source of our own ({@link #SOURCE}) holds the selected slot's spell, so the cast is allowed,
 *       and its change check (the slot, and what it casts) tells Spell Engine to work it all out again
 *       when the player scrolls to or off a power, or gains or loses one;</li>
 *   <li>{@code SpellContainerSourcePowerMixin} hands each fresh result to {@link #withPower}, which adds
 *       that spell to what can be cast whatever is held.</li>
 * </ul>
 *
 * <p>Both run on both sides: the server from {@link PowerSlots}, the client from its own copy of the
 * slots ({@link #clientSpell}), so the client's prediction agrees with what the server declares. Whether
 * the power is really the caster's is still checked when it fires ({@code PowerSpellCasting}).</p>
 *
 * <p>Every power's spell spends no durability and puts no cooldown on the held item (its JSON says so):
 * held in a power slot, that item is only passing through.</p>
 */
public final class PowerSpellSource {

    /** The name of our source among Spell Engine's. */
    public static final String SOURCE = "cataclysm_power_slot";

    /**
     * On the client, the spell its own copy of the slots says {@code player}'s selected slot casts; null
     * for nobody else, whose slots it does not know. Set by {@code ClientPowerSlots}.
     */
    public static Function<PlayerEntity, Identifier> clientSpell = player -> null;

    private PowerSpellSource() {
    }

    public static void register() {
        SpellContainerSource.addSource(new SpellContainerSource.Entry(SOURCE, PowerSpellSource::containers, PowerSpellSource::state));
    }

    /** The selected slot's spell, in a container of its own; nothing for a slot with no power. */
    private static List<SpellContainerSource.SourcedContainer> containers(PlayerEntity player, String name) {
        Identifier spell = spellOf(player);
        if (spell == null) return List.of();
        SpellContainer container = new SpellContainer(SpellContainer.ContentType.CONTAINED, "", "", "", 1, List.of(spell.toString()), 0);
        return List.of(new SpellContainerSource.SourcedContainer(name, null, container));
    }

    /** What our source depends on, for Spell Engine to notice it change: the slot, and what it casts. */
    private static Object state(PlayerEntity player) {
        return player.getInventory().selectedSlot + "|" + spellOf(player);
    }

    /** The spell {@code player}'s selected slot casts, or null. */
    @Nullable
    public static Identifier spellOf(PlayerEntity player) {
        if (player instanceof ServerPlayerEntity server) {
            return PowerSlots.resolve(server).map(CharacterPower::spellId).orElse(null);
        }
        return player.getWorld().isClient ? clientSpell.apply(player) : null;
    }

    /**
     * From {@code SpellContainerSourcePowerMixin}: what Spell Engine just worked out for {@code player},
     * with the selected slot's power first among what can be cast.
     */
    public static SpellContainerSource.Result withPower(PlayerEntity player, SpellContainerSource.Result result) {
        Identifier id = spellOf(player);
        if (id == null) return result;
        RegistryEntry<Spell> entry = spell(player.getWorld(), id).orElse(null);
        if (entry == null || entry.value().type != Spell.Type.ACTIVE || result.actives().contains(entry)) return result;

        List<RegistryEntry<Spell>> actives = new ArrayList<>(result.actives().size() + 1);
        actives.add(entry);
        actives.addAll(result.actives());
        SpellContainer held = result.activeContainer();
        List<String> ids = new ArrayList<>(held.spell_ids().size() + 1);
        ids.add(id.toString());
        ids.addAll(held.spell_ids());
        SpellContainer.ContentType access = held.access() == SpellContainer.ContentType.NONE ? SpellContainer.ContentType.CONTAINED : held.access();
        SpellContainer active = new SpellContainer(access, held.access_param(), held.pool(), held.slot(), held.max_spell_count(), ids,
                held.extra_tier_binding());
        return new SpellContainerSource.Result(active, actives, result.passives(), result.modifiers(), result.sources());
    }

    /** The spell {@code id}, from {@code world}'s spell registry. */
    public static Optional<RegistryEntry<Spell>> spell(World world, Identifier id) {
        return SpellRegistry.from(world).getEntry(RegistryKey.of(SpellRegistry.KEY, id)).map(entry -> entry);
    }

    /** Whether {@code player}'s spell {@code id} is cooling down. */
    public static boolean coolingDown(PlayerEntity player, Identifier id) {
        if (!(player instanceof SpellCaster.Player caster)) return false;
        return spell(player.getWorld(), id).map(entry -> caster.getCooldownManager().isCoolingDown(entry)).orElse(false);
    }

    /** {@code player}'s spell {@code id} cooling down for {@code ticks}, its icon on the bar sweeping as it does. */
    public static void cooldown(PlayerEntity player, Identifier id, int ticks) {
        if (!(player instanceof SpellCaster.Player caster)) return;
        spell(player.getWorld(), id).ifPresent(entry -> caster.getCooldownManager().set(entry, ticks));
    }
}
