package parzival.cataclysm.character.build.domain.overlay.vampire;

import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.world.World;
import parzival.cataclysm.config.CataclysmPowersConfig;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Scott loves the night, and the day does not love him back.
 *
 * <ul>
 *   <li><b>Night</b> — Strength I, Resistance I, Speed I.</li>
 *   <li><b>Day</b> — Slowness I, Weakness II.</li>
 *   <li><b>Neither</b> — in a dimension with no day and night of its own (the Nether, the End).</li>
 * </ul>
 *
 * <p>All hidden, like every character's standing effects. The clock decides, not the weather or the sky:
 * night runs from dusk (13000) to dawn (23000), so a storm at noon is still day and a cave at midnight is
 * still night. Bewitchment's sun burn is a separate thing and does look at the sky; the Photoderm Capsules
 * answer that one, and do nothing about this.</p>
 *
 * <p>Only effects that are ours — hidden, at our amplifier — are ever removed, so a potion or a beacon
 * survives the change of phase, and an effect already stronger than ours is left alone rather than being
 * re-applied under it every tick.</p>
 */
public final class Nyctophilia {

    private static final long DUSK = 13000L;
    private static final long DAWN = 23000L;

    private static final int DURATION_TICKS = 20 * 10;
    private static final int REFRESH_THRESHOLD_TICKS = 20 * 5;

    private enum Phase { DAY, NIGHT, NEITHER }

    private record Buff(StatusEffect effect, int amplifier) {
    }

    private static final Buff[] NIGHT = {
            new Buff(StatusEffects.STRENGTH, 0),
            new Buff(StatusEffects.RESISTANCE, 0),
            new Buff(StatusEffects.SPEED, 0),
    };

    private static final Buff[] DAY = {
            new Buff(StatusEffects.SLOWNESS, 0),
            new Buff(StatusEffects.WEAKNESS, 1),
    };

    /** The phase each player was last told about, so the change is announced once. */
    private static final Map<UUID, Phase> ANNOUNCED = new HashMap<>();

    private Nyctophilia() {
    }

    public static void applyTo(ServerPlayerEntity player) {
        if (!CataclysmPowersConfig.isEnabled(CataclysmPowersConfig.Keys.SCOTT_NYCTOPHILIA)) {
            removeOurs(player, NIGHT);
            removeOurs(player, DAY);
            ANNOUNCED.remove(player.getUuid());
            return;
        }

        Phase phase = phaseOf(player.getWorld());
        switch (phase) {
            case NIGHT -> {
                removeOurs(player, DAY);
                applyAll(player, NIGHT);
            }
            case DAY -> {
                removeOurs(player, NIGHT);
                applyAll(player, DAY);
            }
            case NEITHER -> {
                removeOurs(player, NIGHT);
                removeOurs(player, DAY);
            }
        }
        announce(player, phase);
    }

    private static Phase phaseOf(World world) {
        if (world.getDimension().hasFixedTime()) return Phase.NEITHER;
        long time = world.getTimeOfDay() % 24000L;
        return time >= DUSK && time < DAWN ? Phase.NIGHT : Phase.DAY;
    }

    private static void announce(ServerPlayerEntity player, Phase phase) {
        Phase previous = ANNOUNCED.put(player.getUuid(), phase);
        if (previous == null || previous == phase) return;  // first sight is not a change

        if (phase == Phase.NIGHT) {
            player.sendMessage(Text.literal("Night falls, and your blood wakes.").formatted(Formatting.DARK_RED), true);
        } else if (phase == Phase.DAY) {
            player.sendMessage(Text.literal("The sun rises. Your strength drains away.").formatted(Formatting.GOLD), true);
        }
    }

    private static void applyAll(ServerPlayerEntity player, Buff[] buffs) {
        for (Buff buff : buffs) {
            StatusEffectInstance current = player.getStatusEffect(buff.effect());
            if (current != null) {
                if (current.getAmplifier() > buff.amplifier()) continue;          // something stronger holds
                if (current.getDuration() > REFRESH_THRESHOLD_TICKS) continue;    // still running
            }
            player.addStatusEffect(new StatusEffectInstance(
                    buff.effect(), DURATION_TICKS, buff.amplifier(), true, false, false));
        }
    }

    private static void removeOurs(ServerPlayerEntity player, Buff[] buffs) {
        for (Buff buff : buffs) {
            StatusEffectInstance current = player.getStatusEffect(buff.effect());
            if (current != null
                    && current.getAmplifier() == buff.amplifier()
                    && current.isAmbient()
                    && !current.shouldShowParticles()
                    && !current.shouldShowIcon()) {
                player.removeStatusEffect(buff.effect());
            }
        }
    }

    /** Called when Scott's abilities stop ticking for this player: the hidden effects are left to lapse. */
    public static void forget(UUID player) {
        ANNOUNCED.remove(player);
    }
}
