package parzival.cataclysm.character.build.power.illagerrts.client;

import java.util.function.IntSupplier;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.MovingSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.character.build.power.illagerrts.raid.IllusionerCaptain;

/** Positional vanilla beacon resonance using the pitch and volume envelopes of the sorcery beam hum. */
final class StarfallDomainAudio extends MovingSoundInstance {
    private final IntSupplier castAge;

    static void start(Vec3d origin, IntSupplier castAge) {
        MinecraftClient.getInstance().getSoundManager().play(new StarfallDomainAudio(origin, castAge));
    }

    private StarfallDomainAudio(Vec3d origin, IntSupplier castAge) {
        super(SoundEvents.BLOCK_BEACON_AMBIENT, SoundCategory.HOSTILE, SoundInstance.createRandom());
        this.castAge = castAge;
        x = origin.x;
        y = origin.y + 2;
        z = origin.z;
        attenuationType = AttenuationType.LINEAR;
        repeat = true;
        repeatDelay = 0;
        volume = 0.01F;
        pitch = 0.58F;
    }

    @Override public boolean shouldAlwaysPlay() { return true; }

    @Override public void tick() {
        int age = castAge.getAsInt();
        if (age >= IllusionerCaptain.RELEASE) {
            volume *= 0.45F;
            if (volume < 0.006F) setDone();
            return;
        }
        float targetVolume;
        float targetPitch;
        if (age < IllusionerCaptain.OPEN) {
            float charge = MathHelper.clamp((float) age / IllusionerCaptain.OPEN, 0, 1);
            targetVolume = 0.07F + 0.31F * charge * charge;
            targetPitch = 0.53F + 0.54F * charge;
        } else if (age < IllusionerCaptain.CHARGE) {
            float swell = Math.max(0, 1F - (age - IllusionerCaptain.OPEN) / 24F);
            targetVolume = 0.30F + 0.22F * swell;
            targetPitch = 0.79F + 0.28F * swell;
        } else {
            float draw = (float) (age - IllusionerCaptain.CHARGE) / (IllusionerCaptain.RELEASE - IllusionerCaptain.CHARGE);
            targetVolume = 0.35F + 0.45F * draw;
            targetPitch = 0.79F + 0.90F * draw * draw;
        }
        volume += (targetVolume - volume) * 0.15F;
        pitch += (targetPitch - pitch) * 0.14F;
    }
}
