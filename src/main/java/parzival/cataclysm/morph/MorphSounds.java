package parzival.cataclysm.morph;

import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.sound.SoundEvent;

/**
 * What a morphed player sounds like — the thin surface the sound mixin calls.
 *
 * <p>Separate from {@link MorphTraits} only so the mixin depends on a two-method facade rather than
 * on the classifier's internals; the answers all come from the same cached {@link
 * MorphTraits.Profile}.</p>
 */
public final class MorphSounds {

    private MorphSounds() {}

    /**
     * The mob's hurt sound, or null if the player is not wearing a mob — in which case the caller
     * leaves vanilla alone and the player grunts as themselves.
     *
     * <p>The damage source is ignored: it is captured once at classification time from a generic
     * source, because a mob's hurt sound varies by source for only a handful of vanilla mobs and
     * probing per damage type would mean keeping a probe entity alive to ask again.</p>
     */
    public static SoundEvent hurtSoundFor(PlayerEntity player, DamageSource source) {
        return MorphTraits.profileOf(player).hurt();
    }

    public static float volumeFor(PlayerEntity player) {
        return MorphTraits.profileOf(player).volume();
    }

    public static float pitchFor(PlayerEntity player) {
        return player.getSoundPitch();
    }
}
