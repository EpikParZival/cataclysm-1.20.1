package parzival.cataclysm.character.build.power;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.spell_engine.api.spell.event.SpellEvents;
import net.spell_engine.internals.casting.SpellCast;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.sorcery.Sorcery;

/**
 * Turns a Spell Engine cast into a character power's primary action.
 *
 * <h2>This is the security gate, not a convenience</h2>
 * <p>Spell Engine 1.10 does ask now whether the caster has the spell at all: it must be in one of the
 * caster's spell containers. But for a power that container is ours ({@code PowerSpellSource}), built from
 * the very slot and book this checks, so the check below is still the gate that means it: the book of a
 * character that owns this power, and the slot it sits on, selected. (Under 0.15 it was the only one:
 * the server performed any registered spell a hand-written packet named.)</p>
 *
 * <p>{@link PowerSlots#resolveSpell} answers both halves at once: the player has the assigned book
 * for a character that owns this power, <em>and</em> the slot they have selected is the one it sits
 * on. The second half is what stops a cast being replayed later from a different slot.</p>
 *
 * <p>Same conclusion {@code ScorchedEarth.onSpellCast} reached and documented; this generalises it
 * so the next power does not have to rediscover it.</p>
 */
public final class PowerSpellCasting {

    private PowerSpellCasting() {}

    public static void register() {
        SpellEvents.SPELL_CAST.register(PowerSpellCasting::onSpellCast);
    }

    private static void onSpellCast(SpellEvents.SpellCastEvent.Args args) {
        if (args.spell() == null) return;

        // RELEASE is the completed cast. An instant spell still reports it, so nothing here has to
        // care whether the spell has a charge time.
        if (args.action() != SpellCast.Action.RELEASE) return;

        PlayerEntity caster = args.caster();
        if (!(caster instanceof ServerPlayerEntity player)) return;

        args.spell().getKey().ifPresent(key -> {
            // Anyone else's spell, a weapon's own ability, goes off with a sorcerer's flourish.
            if (!Cataclysm.MOD_ID.equals(key.getValue().getNamespace())) {
                Sorcery.flair(player);
                return;
            }
            PowerSlots.resolveSpell(player, key.getValue()).ifPresent(power -> power.onPrimary(player));
        });
    }
}
