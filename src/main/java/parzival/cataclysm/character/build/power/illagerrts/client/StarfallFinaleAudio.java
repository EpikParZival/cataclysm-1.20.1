package parzival.cataclysm.character.build.power.illagerrts.client;

import java.util.function.IntSupplier;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.*;
import net.minecraft.sound.*;
import net.minecraft.util.math.*;
import parzival.cataclysm.character.build.power.illagerrts.raid.StarfallBeamRelease;
import static parzival.cataclysm.character.build.power.illagerrts.raid.StarfallLastStand.*;

/** One positional beam voice per caster, with sparse launch accents and a descending impact. */
final class StarfallFinaleAudio extends MovingSoundInstance {
    private final IntSupplier clock;
    private final Vec3d center;
    private int previous;
    private boolean heardWind;
    private static final int[] MELODY_TICKS = {2, 20, 38, 65, 75, 86, 108};
    private static final int[] SEMITONES = {-5, -2, 2, 5, 2, 7, 10};

    static void start(Vec3d center, IntSupplier clock) {
        MinecraftClient.getInstance().getSoundManager().play(new StarfallFinaleAudio(center, clock));
    }

    private StarfallFinaleAudio(Vec3d center, IntSupplier clock) {
        super(SoundEvents.BLOCK_BEACON_AMBIENT, SoundCategory.HOSTILE, SoundInstance.createRandom());
        this.center = center;
        this.clock = clock;
        previous = Math.max(-1, clock.getAsInt()-1);
        x = center.x; y = center.y; z = center.z;
        repeat = true;
        attenuationType = AttenuationType.NONE;
        volume = .001F;
        pitch = .58F;
    }

    @Override public boolean shouldAlwaysPlay() { return true; }

    private static float falloff(Vec3d source) {
        var client = MinecraftClient.getInstance();
        if (client.world == null || client.player == null) return 0;
        double distance = client.gameRenderer.getCamera().getPos().distanceTo(source);
        return (float)MathHelper.clamp(1.0 - distance / (2 * RADIUS + .52 * SKY_HEIGHT), 0.0, 1.0);
    }

    private static void cue(Vec3d at, SoundEvent s, float volume, float pitch) {
        cue(at,s,SoundCategory.HOSTILE,volume,pitch);
    }

    private static void cue(Vec3d at, SoundEvent s, SoundCategory category, float volume, float pitch) {
        float gain = volume * falloff(at);
        if (gain <= .012F) return;
        MinecraftClient.getInstance().getSoundManager().play(new PositionedSoundInstance(s.getId(),
                category, gain, pitch, SoundInstance.createRandom(), false, 0,
                AttenuationType.NONE, at.x, at.y, at.z, false));
    }

    static void shot(Vec3d portal, int slot) {
        cue(portal, SoundEvents.ENTITY_GUARDIAN_ATTACK, .20F, 1.46F + .065F * (slot % 7));
        cue(portal, SoundEvents.BLOCK_NOTE_BLOCK_PLING.value(), .18F, 1.8F - .10F * (slot % 5));
    }

    private boolean crossed(int cueAge, int age) {
        return previous < cueAge && age >= cueAge && age-cueAge < 3;
    }

    private void playScore(int age) {
        // Original minor arpeggio. These pitched vanilla instruments follow the Music slider.
        for (int i=0;i<MELODY_TICKS.length;i++) if (crossed(STACK+MELODY_TICKS[i],age)) {
            Vec3d glyph=center.add(0,9+i*5,0);
            float pitch=(float)Math.pow(2, SEMITONES[i]/12.0);
            cue(glyph, SoundEvents.BLOCK_NOTE_BLOCK_FLUTE.value(), SoundCategory.MUSIC, .50F,pitch);
            if(i%3==0)cue(glyph,SoundEvents.BLOCK_NOTE_BLOCK_BASS.value(),SoundCategory.MUSIC,.46F,pitch);
        }
        if(crossed(IMPACT,age)){
            cue(center,SoundEvents.BLOCK_NOTE_BLOCK_BASEDRUM.value(),SoundCategory.MUSIC,.75F,.65F);
            cue(center,SoundEvents.BLOCK_NOTE_BLOCK_CHIME.value(),SoundCategory.MUSIC,.49F,1.335F);
        }
        if(crossed(DEATH-17,age))
            cue(center,SoundEvents.BLOCK_NOTE_BLOCK_HARP.value(),SoundCategory.MUSIC,.45F,.749F);
    }

    @Override public void tick() {
        int age = clock.getAsInt();
        if (age < 0 || age > DEATH + 2) { setDone(); return; }
        float draw = MathHelper.clamp((float)(age - STACK) / (IMPACT - STACK), 0F, 1F);
        float release = MathHelper.clamp((float)(age - IMPACT) / (DEATH - IMPACT), 0F, 1F);
        double light = (StarfallBeamRelease.partBrightness(age,0) + StarfallBeamRelease.partBrightness(age,1)
                + StarfallBeamRelease.partBrightness(age,2)) / 3.0;
        float beamVoice = (float) Math.sqrt(StarfallBeamRelease.radiusScale(age) * light);
        Vec3d at = center.add(0, 1.3 + draw * .40 * SKY_HEIGHT * (1 - release), 0);
        x = at.x; y = at.y; z = at.z;
        pitch = age < IMPACT ? .52F + .30F * Math.min(1F, (float)age/BARRAGE) + 1.02F*draw*draw : .78F - .28F*release;
        volume = (.10F + .19F*Math.min(1F,age/36F) + .27F*draw*draw) * beamVoice * falloff(at);
        if (age == previous) return;
        playScore(age);
        if (crossed(2,age)) {
            cue(center, SoundEvents.ENTITY_ILLUSIONER_PREPARE_MIRROR, .70F, .64F);
            cue(center, SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, .56F, .62F);
        }
        if (crossed(30,age)) cue(center, SoundEvents.BLOCK_CONDUIT_ACTIVATE, .66F, .82F);
        if (crossed(BARRAGE,age)) cue(center.add(0,12,0), SoundEvents.BLOCK_END_PORTAL_FRAME_FILL, .56F, 1.42F);
        if (crossed(STACK,age)) cue(center.add(0,13,0), SoundEvents.BLOCK_BEACON_ACTIVATE, .72F, .65F);
        // Each layer has a distinct interval. The last three notes sound high above the listener.
        for (int i=0; i<11; i++) {
            if (crossed(STACK + 2 + i*9,age)) {
                Vec3d glyph = center.add(0, 12 + i*(SKY_HEIGHT-12)/10.0, 0);
                cue(glyph, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, .72F, .66F + .112F * i);
            }
        }
        if (crossed(IMPACT-46,age)) cue(center.add(0,36,0), SoundEvents.BLOCK_RESPAWN_ANCHOR_CHARGE, .83F, .88F);
        if (crossed(IMPACT-24,age)) cue(center.add(0,66,0), SoundEvents.ENTITY_WARDEN_SONIC_CHARGE, .73F, 1.33F);
        if (crossed(IMPACT-11,age)) cue(center.add(0,38,0), SoundEvents.ENTITY_BLAZE_SHOOT, .56F, .67F);
        if (crossed(IMPACT,age)) {
            cue(center.add(0,5,0), SoundEvents.ENTITY_GENERIC_EXPLODE, .88F, .77F);
            cue(center, SoundEvents.ENTITY_WARDEN_SONIC_BOOM, .83F, .72F);
        }
        var listener = MinecraftClient.getInstance().gameRenderer.getCamera().getPos();
        double radial = Math.hypot(listener.x-center.x, listener.z-center.z);
        int arrival = IMPACT + (int)(WIND_TICKS*Math.min(1,radial/RADIUS));
        if (!heardWind && radial<RADIUS+16 && Math.abs(listener.y-center.y)<18 && crossed(arrival,age)) {
            heardWind = true;
            double angle = Math.atan2(listener.z-center.z,listener.x-center.x);
            Vec3d front = center.add(Math.cos(angle)*Math.min(RADIUS,radial),1,Math.sin(angle)*Math.min(RADIUS,radial));
            cue(front,SoundEvents.ITEM_TRIDENT_RIPTIDE_2,.38F,1.70F);
            cue(front,SoundEvents.ENTITY_PHANTOM_FLAP,.56F,.61F);
        }
        if (crossed(IMPACT+17,age)) cue(center.add(0,27,0), SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, .35F, .64F);
        if (crossed(DEATH-39,age)) cue(center.add(0,40,0), SoundEvents.BLOCK_BEACON_DEACTIVATE, .57F, 1.13F);
        if (crossed(DEATH-13,age)) cue(center.add(0,5,0), SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, .70F, .65F);
        previous = age;
    }
}
