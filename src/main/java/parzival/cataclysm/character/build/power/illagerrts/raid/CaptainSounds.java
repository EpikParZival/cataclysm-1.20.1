package parzival.cataclysm.character.build.power.illagerrts.raid;

import net.minecraft.entity.LivingEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.character.build.power.illagerrts.IllagerSounds;

/**
 * The Illusioner Captain's beam and duel, heard (2026-12-08): readying his beam along with someone charging theirs at
 * him, answering it, and pressing his duel home. Sorcery's own sounds play round them as round any clash.
 */
public final class CaptainSounds {

    private CaptainSounds() {
    }

    /** He begins readying his beam. */
    public static void readies(LivingEntity captain) {
        at(captain, IllagerSounds.CAPTAIN_READY, 1.2F, 1.0F);
        at(captain, SoundEvents.ENTITY_ILLUSIONER_PREPARE_MIRROR, 0.8F, 1.3F);
    }

    /** Every few ticks while he readies it: Sorcery's charge tick, as a player's, at his charge. */
    public static void readying(LivingEntity captain, float charge) {
        at(captain, SoundEvents.BLOCK_BEACON_POWER_SELECT, 0.3F + 0.35F * charge, 0.55F + 0.8F * charge);
    }

    /** His beam out to meet theirs; Sorcery plays the two locking where they meet. */
    public static void answers(LivingEntity captain, Vec3d point) {
        at(captain, IllagerSounds.CAPTAIN_ANSWER, 1.6F, 1.0F);
        at(captain, SoundEvents.ENTITY_ILLUSIONER_CAST_SPELL, 1.0F, 0.8F);
    }

    /** A command's practice caster begins charging its beam at him. */
    public static void practiceCharges(LivingEntity practice) {
        at(practice, SoundEvents.BLOCK_BEACON_ACTIVATE, 0.8F, 1.6F);
    }

    /**
     * His duel, {@code age} ticks into {@code hold}: a low pulse at the point every eight-tenths of a second, a glass
     * note climbing over the last two seconds, faster and higher, and the sonic charge before he drives it home.
     */
    public static void duel(LivingEntity captain, ServerWorld world, Vec3d point, int age, int hold) {
        float t = Math.min(1.0F, age / (float) hold);
        if (age > 0 && age % 16 == 0) {
            world.playSound(null, point.x, point.y, point.z, SoundEvents.BLOCK_CONDUIT_AMBIENT, SoundCategory.HOSTILE, 0.8F, 1.25F + t * 0.45F);
        }
        int climb = hold - 40;
        if (age >= climb && age < hold && (age >= hold - 12 ? (age - (hold - 12)) % 4 == 0 : (age - climb) % 8 == 0)) {
            float swell = (age - climb) / 40.0F;
            world.playSound(null, point.x, point.y, point.z, IllagerSounds.WARD_NOTE, SoundCategory.HOSTILE,
                    0.7F + swell * 0.6F, 0.8F + swell * 0.9F);
        }
        if (age == hold - 32) at(captain, SoundEvents.ENTITY_WARDEN_SONIC_CHARGE, 0.7F, 1.3F);
    }

    private static void at(LivingEntity entity, SoundEvent sound, float volume, float pitch) {
        if (entity.isSilent()) return;
        entity.getWorld().playSound(null, entity.getX(), entity.getEyeY(), entity.getZ(), sound, SoundCategory.HOSTILE, volume, pitch);
    }
}
