package parzival.cataclysm.character.power;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.spell_engine.api.event.CombatEvents;
import net.spell_engine.internals.casting.SpellCast;

/**
 * Turns a Spell Engine cast into a character power's primary action.
 *
 * <h2>This is the security gate, not a convenience</h2>
 * <p>It would be reasonable to assume that a player who casts {@code cataclysm:shapeshift} must
 * have had it — they had to see it on the bar to press the key. That assumption is false.
 * {@code SpellHelper.performSpell} calls {@code attemptCasting}, which checks three things: the
 * spell exists in the registry, it is not on cooldown, and any ammo it needs is present. <b>It
 * never asks whether the caster owns the spell.</b> So the server will happily perform any
 * registered spell a hand-written packet names, and the only thing standing between a stranger and
 * Parzival's powers is the check below.</p>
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
        CombatEvents.SPELL_CAST.register(PowerSpellCasting::onSpellCast);
    }

    private static void onSpellCast(CombatEvents.SpellCast.Args args) {
        if (args.spell() == null) return;

        // RELEASE is the completed cast. An instant spell still reports it, so nothing here has to
        // care whether the spell has a charge time.
        if (args.action() != SpellCast.Action.RELEASE) return;

        PlayerEntity caster = args.caster();
        if (!(caster instanceof ServerPlayerEntity player)) return;

        PowerSlots.resolveSpell(player, args.spell().id())
                .ifPresent(power -> power.onPrimary(player));
    }
}
