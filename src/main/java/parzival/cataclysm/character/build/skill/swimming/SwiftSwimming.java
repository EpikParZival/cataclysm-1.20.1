package parzival.cataclysm.character.build.skill.swimming;

import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Grand cuts through water — the WarGod swims far faster than normal.
 *
 * <p>Implemented with vanilla <b>Dolphin's Grace</b>, which is the game's own
 * swim-speed boost (roughly a tripling — about 200% faster). It's chosen over
 * server-side velocity manipulation for a reason: player movement is
 * client-authoritative, and repeatedly multiplying velocity on the server fights
 * the client's own water physics — it either rubber-bands or, because swimming
 * drag is under 1, runs away. Dolphin's Grace is simulated on the client from the
 * synced status effect, so the extra speed is smooth and stable.</p>
 *
 * <p>Applied only while in water, hidden from the HUD, and refreshed each tick like
 * the mod's other renewed abilities.</p>
 */
public final class SwiftSwimming {

    private static final int DURATION_TICKS = 20 * 3;
    /** Reapply once the remaining duration drops below this. */
    private static final int REFRESH_THRESHOLD_TICKS = 20;

    private SwiftSwimming() {
    }

    public static void applyTo(ServerPlayerEntity player) {
        if (!player.isTouchingWater()) {
            return;  // Dolphin's Grace only matters in water; let it lapse on land
        }

        StatusEffectInstance current = player.getStatusEffect(StatusEffects.DOLPHINS_GRACE);
        boolean needsRefresh = current == null || current.getDuration() <= REFRESH_THRESHOLD_TICKS;
        if (!needsRefresh) return;

        // ambient=true (no particles), showParticles=false, showIcon=false: hidden.
        player.addStatusEffect(new StatusEffectInstance(
                StatusEffects.DOLPHINS_GRACE, DURATION_TICKS, 0, true, false, false));
    }
}
