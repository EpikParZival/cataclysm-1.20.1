package parzival.cataclysm.character.build.power.sorcery.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.MovingSoundInstance;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.entity.Entity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.character.build.power.sorcery.Sorcery;
import parzival.cataclysm.character.build.power.sorcery.SorcerySounds;
import parzival.cataclysm.character.build.power.sorcery.client.SorceryClient.ClashSeen;
import parzival.cataclysm.character.build.power.sorcery.client.SorceryClient.Seen;

/**
 * Sorcery's sound on the client: what goes on for as long as something does, and what comes a moment
 * after something.
 *
 * <ul>
 *   <li><b>The score.</b> Near a clash, its cinematic bed ({@link SorcerySounds#CLASH_AMBIENCE}) fades in,
 *       full for whoever is in it, and the endless rise under it ({@link SorcerySounds#CLASH_RISER}) as loud
 *       as the clash is hard fought, loudest as one swells to go off; both louder and higher as its rings
 *       speed up, and for whoever is in it a drum coming in under them, quicker and harder with the rings
 *       (2026-10-21: "make the sounds more intense the faster it gets"). Both everywhere at once, not from a
 *       place, on the players' volume rather than music's: whoever has music turned off still hears it
 *       (asked for, 2026-10-20). Whatever music was playing stops while it does, so the two do not
 *       fight.</li>
 *   <li><b>The hum</b> of each clash's meeting point, from where it is.</li>
 *   <li><b>The chorus</b> of a bubble being mended, from whoever is mending it.</li>
 *   <li><b>The circles' hits</b>, heard by the striker alone, the instant they are judged.</li>
 *   <li><b>Later</b>: a firework's crackle a moment after it bursts, a frozen body shattering when it does.</li>
 * </ul>
 */
public final class SorceryAudio {

    private static Loop score;
    private static Loop riser;
    private static final Map<Integer, Loop> HUMS = new HashMap<>();
    private static final Map<Integer, Loop> CHORUSES = new HashMap<>();
    private static final List<Later> LATER = new ArrayList<>();
    /** Whether the music has been stopped for the clash going on. */
    private static boolean hushed;

    private record Later(Vec3d at, SoundEvent sound, float volume, float pitch, int when) {
    }

    private SorceryAudio() {
    }

    static void clear() {
        for (Loop loop : HUMS.values()) loop.stopNow();
        for (Loop loop : CHORUSES.values()) loop.stopNow();
        HUMS.clear();
        CHORUSES.clear();
        if (score != null) score.stopNow();
        if (riser != null) riser.stopNow();
        score = null;
        riser = null;
        LATER.clear();
        hushed = false;
        nextBeat = -1.0F;
    }

    static void tick(MinecraftClient client) {
        if (client.player == null || client.world == null) return;
        Vec3d ear = client.player.getEyePos();
        ClashSeen own = SorceryClient.ownClash(client);

        // The nearest clash, or your own, decides the score.
        float near = 0.0F;
        float struggle = 0.0F;
        float swelling = 0.0F;
        float pace = 0.0F;
        for (ClashSeen clash : SorceryClient.CLASHES.values()) {
            double distance = ear.distanceTo(clash.point);
            float level = clash == own ? 1.0F : 0.85F * (float) Math.pow(MathHelper.clamp(1.0D - distance / 64.0D, 0.0D, 1.0D), 1.5D);
            if (level > near) {
                near = level;
                struggle = clash.struggle;
                swelling = clash.overloaded(0.0F);
                pace = clash.overload < 0 && clash.members.length >= 2 ? SorceryClashGame.pace(clash, SorceryClient.ticks) : 0.0F;
            }
        }
        score = keep(client, score, SorcerySounds.CLASH_AMBIENCE, near * (0.85F + 0.15F * pace), 1.0F + 0.03F * swelling + 0.06F * pace);
        riser = keep(client, riser, SorcerySounds.CLASH_RISER,
                near * MathHelper.clamp(0.1F + 0.55F * struggle + 0.7F * swelling + 0.45F * pace, 0.0F, 1.0F),
                1.0F + 0.12F * swelling + 0.1F * pace);
        if (own != null && own.overload < 0 && own.members.length >= 2) {
            drum(SorceryClashGame.pace(own, SorceryClient.ticks));
        } else {
            nextBeat = -1.0F;
        }
        if (near > 0.3F && !hushed) {
            client.getMusicTracker().stop();
            hushed = true;
        } else if (near <= 0.01F) {
            hushed = false;
        }

        for (ClashSeen clash : SorceryClient.CLASHES.values()) {
            int id = clash.id;
            Loop hum = HUMS.get(id);
            if (hum == null || hum.isDone()) {
                hum = new Loop(SorcerySounds.BEAM_HUM, () -> {
                    ClashSeen still = SorceryClient.CLASHES.get(id);
                    return still == null ? null : still.point;
                });
                HUMS.put(id, hum);
                client.getSoundManager().play(hum);
            }
            hum.target = Math.min(1.0F, 0.7F + 0.3F * clash.struggle + 0.3F * clash.overloaded(0.0F));
            hum.targetPitch = 1.0F + 0.15F * clash.struggle + 0.4F * clash.overloaded(0.0F)
                    + (clash.overload < 0 ? 0.12F * SorceryClashGame.pace(clash, SorceryClient.ticks) : 0.0F);
        }
        HUMS.values().removeIf(Loop::isDone);

        for (Map.Entry<Integer, Seen> entry : SorceryClient.SEEN.entrySet()) {
            if ((entry.getValue().flags & Sorcery.MENDING) == 0) continue;
            int id = entry.getKey();
            Loop chorus = CHORUSES.get(id);
            if (chorus == null || chorus.isDone()) {
                chorus = new Loop(SorcerySounds.MEND, () -> {
                    Seen still = SorceryClient.SEEN.get(id);
                    Entity entity = client.world == null ? null : client.world.getEntityById(id);
                    return still == null || (still.flags & Sorcery.MENDING) == 0 || entity == null ? null
                            : entity.getBoundingBox().getCenter();
                });
                CHORUSES.put(id, chorus);
                client.getSoundManager().play(chorus);
            }
            chorus.target = 1.0F;
            chorus.targetPitch = 0.9F + 0.2F * Math.min(2.0F, entry.getValue().integrity);
        }
        CHORUSES.values().removeIf(Loop::isDone);

        for (Iterator<Later> it = LATER.iterator(); it.hasNext(); ) {
            Later later = it.next();
            if (SorceryClient.ticks < later.when()) continue;
            it.remove();
            client.world.playSound(later.at().x, later.at().y, later.at().z, later.sound(), SoundCategory.PLAYERS,
                    later.volume(), later.pitch(), false);
        }
    }

    /** When the drum's next beat is due, -1 for not playing; and how many it has played. */
    private static float nextBeat = -1.0F;
    private static int beats;

    /**
     * The drum under a clash you are in, once its rings have begun to speed up: a low thump, quicker and
     * louder as they do; past halfway a snare on the off beats, and near the fastest a hat on every one.
     */
    private static void drum(float pace) {
        if (pace < 0.15F) {
            nextBeat = -1.0F;
            return;
        }
        float now = SorceryClient.ticks;
        float every = MathHelper.lerp(pace, 14.0F, 6.0F);
        if (nextBeat < 0.0F || nextBeat < now - every) nextBeat = now;
        if (now < nextBeat) return;
        nextBeat += every;
        beats++;
        float loud = 0.25F + 0.45F * pace;
        personal(net.minecraft.sound.SoundEvents.BLOCK_NOTE_BLOCK_BASEDRUM.value(), loud, 0.55F + 0.1F * pace);
        if (pace > 0.45F && beats % 2 == 1) personal(net.minecraft.sound.SoundEvents.BLOCK_NOTE_BLOCK_SNARE.value(), loud * 0.7F, 0.9F);
        if (pace > 0.75F) personal(net.minecraft.sound.SoundEvents.BLOCK_NOTE_BLOCK_HAT.value(), loud * 0.5F, 1.4F + 0.1F * (beats % 4));
    }

    /** The loop playing {@code sound}, started if it is wanted and not playing, told how loud it should be. */
    @Nullable
    private static Loop keep(MinecraftClient client, @Nullable Loop loop, SoundEvent sound, float target, float pitch) {
        if (target > 0.005F && (loop == null || loop.isDone())) {
            loop = new Loop(sound, null);
            client.getSoundManager().play(loop);
        }
        if (loop != null) {
            loop.target = MathHelper.clamp(target, 0.0F, 1.0F);
            loop.targetPitch = pitch;
        }
        return loop;
    }

    /** A circle struck, heard by the striker: 0 perfect, 1 good, 2 just in time, 3 missed. A run lifts the perfect ones. */
    static void hit(int result, int combo) {
        SoundEvent sound = result == 0 ? SorcerySounds.HIT_PERFECT : result == 1 ? SorcerySounds.HIT_GOOD
                : result == 2 ? SorcerySounds.HIT_OK : SorcerySounds.HIT_MISS;
        float pitch = result == 0 ? 1.0F + Math.min(combo, 20) * 0.012F : 1.0F;
        MinecraftClient.getInstance().getSoundManager().play(new PositionedSoundInstance(sound.getId(), SoundCategory.PLAYERS,
                result == 3 ? 0.8F : 1.0F, pitch, SoundInstance.createRandom(), false, 0, SoundInstance.AttenuationType.NONE,
                0.0D, 0.0D, 0.0D, true));
    }

    /** {@code sound} for this player alone, from everywhere, as the circles' hits are. */
    static void personal(SoundEvent sound, float volume, float pitch) {
        MinecraftClient.getInstance().getSoundManager().play(new PositionedSoundInstance(sound.getId(), SoundCategory.PLAYERS,
                volume, pitch, SoundInstance.createRandom(), false, 0, SoundInstance.AttenuationType.NONE, 0.0D, 0.0D, 0.0D, true));
    }

    /** {@code sound} at {@code at}, {@code delay} ticks from now. */
    static void later(Vec3d at, SoundEvent sound, float volume, float pitch, int delay) {
        LATER.add(new Later(at, sound, volume, pitch, SorceryClient.ticks + delay));
    }

    /**
     * A sound that goes on for as long as it is wanted, easing to how loud it is told to be and going when
     * it is told nothing; from {@code where} (following it), or from everywhere when that is null.
     */
    private static final class Loop extends MovingSoundInstance {
        float target;
        float targetPitch = 1.0F;
        @Nullable
        private final Supplier<Vec3d> where;

        Loop(SoundEvent sound, @Nullable Supplier<Vec3d> where) {
            super(sound, SoundCategory.PLAYERS, SoundInstance.createRandom());
            this.where = where;
            this.repeat = true;
            this.repeatDelay = 0;
            this.volume = 0.001F;
            this.pitch = 1.0F;
            if (where == null) {
                this.relative = true;
                this.attenuationType = AttenuationType.NONE;
                this.x = 0.0D;
                this.y = 0.0D;
                this.z = 0.0D;
            } else {
                this.attenuationType = AttenuationType.LINEAR;
                Vec3d at = where.get();
                if (at != null) {
                    this.x = at.x;
                    this.y = at.y;
                    this.z = at.z;
                }
            }
        }

        /** Started all but silent, it must be played anyway, or it never would be. */
        @Override
        public boolean shouldAlwaysPlay() {
            return true;
        }

        @Override
        public void tick() {
            if (where != null) {
                Vec3d at = where.get();
                if (at == null) {
                    target = 0.0F;
                } else {
                    x = at.x;
                    y = at.y;
                    z = at.z;
                }
            }
            volume += (target - volume) * (target > volume ? 0.06F : 0.035F);
            pitch += (targetPitch - pitch) * 0.1F;
            if (target <= 0.0F && volume < 0.004F) setDone();
        }

        void stopNow() {
            target = 0.0F;
            setDone();
        }
    }
}
