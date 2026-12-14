package parzival.cataclysm.character.build.power.sorcery.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import parzival.cataclysm.character.build.power.sorcery.Sorcery;
import parzival.cataclysm.character.build.power.sorcery.SorcerySounds;
import parzival.cataclysm.character.build.style.PowerStyle;
import parzival.cataclysm.character.build.power.sorcery.client.SorceryClient.ClashSeen;
import parzival.cataclysm.client.fx.CataclysmScreenShakeClient;

/**
 * The crystal of a clash of five (2026-10-21: "a custom crystal formation, without terrain damage, or flying
 * blocks, that starts growing from within the great light, and it doesn't grow smoothly, it grows in hard
 * hits, like the crystal forms by shooting out its spikes; after the explosion it stays for like 2 seconds,
 * pulsing, and then implodes, and then explodes outwards, leaving lasting particles for like 10 seconds,
 * making it rain magic"). Nothing of it is a block or an entity: it is drawn with the rest of Sorcery
 * ({@link SorceryVisuals}), the same for everyone who sees it, grown from the clash's own number.
 *
 * <ul>
 *   <li><b>Growing</b>, while the clash swells: from a heart of crystal inside the light, in hard hits that
 *       come quicker as it swells, each shooting out a few spikes at once (overshooting, then settling),
 *       hexagonal shards in all their colours, later ones longer, some branching off those before; each hit
 *       a crack of crystal, a flash, lightning out to the new tips, a spray of crystal dust. The last, as it
 *       draws its breath, the biggest.</li>
 *   <li><b>Gone off</b> ({@code Sorcery.EVENT_OVERLOAD_BLAST}), it goes on <b>growing</b>, slowly, for three
 *       seconds, pulsing like a heart, lightning crawling between its tips (2026-10-21: "after the overload,
 *       still slowly grow out a bit").</li>
 *   <li>Then its <b>overlays close in</b>: shells of light in all its colours, coming in from far out to
 *       its heart, one after another, faster and faster until they are a blur, its heart beating faster
 *       with them; everyone near is drawn in (the server pulls them), streams of their own colours pulled
 *       off them into it.</li>
 *   <li>Then it <b>implodes</b>, drawn into its heart, brighter and brighter;</li>
 *   <li>and <b>bursts</b>: its shards flung out spinning and falling, a flash and rings, a fountain of
 *       stars shot high into the sky;</li>
 *   <li>and for ten seconds after, <b>magic rains</b> down from up there over all of the place, sparks of
 *       every colour that was in it drifting down, swaying, chiming now and then.</li>
 * </ul>
 *
 * <p><b>Shelved (2026-10-21):</b> all of that after it goes off is behind {@code Sorcery.FINALE}, off for now.
 * It stands where it grew for thirty seconds ({@code Sorcery.CRYSTAL_HOLD_TICKS}), beating for its first two,
 * then still, and is gone, fading in its last second. What is below is kept for when it comes back.</p>
 *
 * <p>Its sound from the blast to the burst is one piece, {@code SorcerySounds.FINALE}, cut at the burst; the
 * rain's is {@code SorcerySounds.FINALE_RAIN}. The timings are {@code Sorcery}'s, which pulls and throws.</p>
 */
final class SorceryCrystal {

    /** How many hard hits it grows in. */
    private static final int HITS = 14;
    /** After going off: how long it grows on, how long its overlays close in, how long it implodes for, how long the magic rains. */
    private static final int GROW_TICKS = Sorcery.FINALE_GROW_TICKS;
    private static final int CONVERGE_TICKS = Sorcery.FINALE_CONVERGE_TICKS;
    private static final int IMPLODE_TICKS = Sorcery.FINALE_IMPLODE_TICKS;
    private static final int RAIN_TICKS = 200;
    private static final int BEAT_TICKS = 20;
    /** With the finale off: how long it stands after going off, and the last of that it fades over. */
    private static final int HOLD_TICKS = Sorcery.CRYSTAL_HOLD_TICKS;
    private static final int FADE_TICKS = 20;
    /** How much bigger it has grown by the time its overlays close in. */
    private static final float GROWN = 0.3F;
    /** How far out the overlays come in from, and the farthest it draws streams off anyone from. */
    private static final float OVERLAY_REACH = 10.0F;
    private static final double STREAM_REACH = 28.0D;

    private static final float[] WHITE = {1.0F, 1.0F, 1.0F};
    private static final Vec3d UP = new Vec3d(0.0D, 1.0D, 0.0D);
    /** Where the light falls on its faces from: high, a little to one side. */
    private static final Vec3d LIGHT = new Vec3d(0.3D, 1.0D, 0.2D).normalize();
    private static final Random RANDOM = Random.createLocal();

    /**
     * One shard: which way it points from the heart (or from its parent, {@code parent} its index, -1 for the
     * heart, {@code from} how far along it), how long and how thick, its colour, the share of the swell it
     * shoots out at, its own seed, and whether it is one of the last, biggest hit's.
     */
    private record Spike(Vec3d direction, float length, float radius, int colour, float at, int parent, float from, int seed,
                         boolean last) {
    }

    private static final class Formation {
        final int clash;
        Vec3d point = Vec3d.ZERO;
        int[] colours = {0xFFFFFF};
        int[] accents = {0xFFFFFF};
        final List<Spike> spikes = new ArrayList<>();
        /** The shares of the swell its hits come at, and how many of them have been heard. */
        final float[] hits = new float[HITS];
        int heard;
        float swelled;
        int overloadTicks = 200;
        /** When it went off (client ticks), -1 while it is growing; when its clash was last seen. */
        int blastAt = -1;
        int seenAt;
        /** Its overlays closing in, and when the last came and its heart last beat. */
        final List<Overlay> overlays = new ArrayList<>();
        int lastOverlay = -1000;
        int lastBeat = -1000;
        /** Whether lightning goes out to its tips as it grows: if anyone in its clash crackles ({@code SorceryVisuals.electric}). */
        boolean electric = true;

        Formation(int clash) {
            this.clash = clash;
        }
    }

    /** A shard flung out when it burst: where, how fast, turning about which way how fast, how big, how long. */
    private static final class Shard {
        double x;
        double y;
        double z;
        double vx;
        double vy;
        double vz;
        Vec3d axis = UP;
        float angle;
        float spin;
        float size;
        float[] colour = WHITE;
        int age;
        int life;
        boolean landed;
    }

    /** A shell of light closing in on its heart: when it set out, how long it takes, its colour, which way its ring faces. */
    private record Overlay(int start, int length, int colour, Vec3d axis) {
    }

    /** Magic raining down where one burst: where, in which colours, since when. */
    private record Rain(Vec3d at, int[] colours, int start) {
    }

    private static final Map<Integer, Formation> FORMATIONS = new HashMap<>();
    private static final List<Shard> SHARDS = new ArrayList<>();
    private static final List<Rain> RAINS = new ArrayList<>();

    private SorceryCrystal() {
    }

    static void clear() {
        FORMATIONS.clear();
        SHARDS.clear();
        RAINS.clear();
    }

    static boolean busy() {
        return !FORMATIONS.isEmpty() || !SHARDS.isEmpty();
    }

    // -------------------------------------------------------------------------
    // Grown from the clash's number
    // -------------------------------------------------------------------------

    /**
     * Its shape, the same on every client: the hits' moments, quicker as the swell goes on, the last just
     * before its breath; at each, a spike or two at first and three later, longer and longer, from the
     * fifth hit on some of them branching off one before; the last hit six long ones.
     */
    private static Formation grow(int clash, int[] colours, int[] accents) {
        Formation formation = new Formation(clash);
        if (colours.length > 0) formation.colours = colours;
        if (accents.length > 0) formation.accents = accents;
        int seed = clash * 7919 + 17;
        for (int k = 0; k < HITS; k++) formation.hits[k] = 0.03F + 0.89F * (float) Math.pow(k / (float) (HITS - 1), 0.85D);
        for (int k = 0; k < HITS; k++) {
            boolean last = k == HITS - 1;
            int count = last ? 6 : k < 3 ? 1 + k % 2 : k < 8 ? 2 : 3;
            float grown = k / (float) (HITS - 1);
            for (int j = 0; j < count; j++) {
                int id = formation.spikes.size();
                int s = seed + id * 131;
                int colour = formation.colours[id % formation.colours.length];
                if (!last && k >= 4 && SorceryVisuals.noise(s, 1) < 0.4F) {
                    // A branch off one before: leaning away from it, shorter and thinner.
                    int parent = Math.min(id - 1, (int) (SorceryVisuals.noise(s, 2) * id));
                    while (parent > 0 && formation.spikes.get(parent).parent() >= 0) parent--;
                    Spike from = formation.spikes.get(parent);
                    Vec3d across = randomDirection(s + 5).crossProduct(from.direction());
                    if (across.lengthSquared() < 1.0E-4D) across = sideOf(from.direction());
                    double lean = Math.toRadians(35.0D + 20.0D * SorceryVisuals.noise(s, 3));
                    Vec3d direction = from.direction().multiply(Math.cos(lean)).add(across.normalize().multiply(Math.sin(lean))).normalize();
                    formation.spikes.add(new Spike(direction, from.length() * (0.35F + 0.25F * SorceryVisuals.noise(s, 4)),
                            from.radius() * 0.6F, colour, formation.hits[k], parent, 0.3F + 0.4F * SorceryVisuals.noise(s, 6), s, false));
                    continue;
                }
                // Out of the heart, any way round, though more up and out than down.
                Vec3d direction = randomDirection(s);
                direction = new Vec3d(direction.x, direction.y * 0.8D + 0.3D, direction.z).normalize();
                float length = last ? 4.5F + 2.0F * SorceryVisuals.noise(s, 7)
                        : (0.9F + 3.6F * grown) * (0.75F + 0.5F * SorceryVisuals.noise(s, 7));
                formation.spikes.add(new Spike(direction, length, 0.09F + 0.085F * length, colour, formation.hits[k], -1, 0.0F, s, last));
            }
        }
        return formation;
    }

    /** A way of length one from a seed. */
    private static Vec3d randomDirection(int seed) {
        double turn = SorceryVisuals.noise(seed, 11) * MathHelper.TAU;
        double y = SorceryVisuals.noise(seed, 12) * 2.0D - 1.0D;
        double r = Math.sqrt(Math.max(0.0D, 1.0D - y * y));
        return new Vec3d(Math.cos(turn) * r, y, Math.sin(turn) * r);
    }

    private static Vec3d sideOf(Vec3d line) {
        Vec3d side = line.crossProduct(UP);
        if (side.lengthSquared() < 1.0E-4D) side = line.crossProduct(new Vec3d(1.0D, 0.0D, 0.0D));
        return side.normalize();
    }

    /** Each of a clash's members' colours, main and accent, as this client knows them. */
    private static int[][] coloursOf(ClashSeen clash) {
        int[] main = new int[clash.members.length];
        int[] accent = new int[clash.members.length];
        for (int i = 0; i < main.length; i++) {
            SorceryClient.Seen seen = SorceryClient.SEEN.get(clash.members[i]);
            main[i] = seen != null ? seen.colour : 0xFFFFFF;
            accent[i] = seen != null ? seen.colour2 : 0xFFFFFF;
        }
        return new int[][] {main, accent};
    }

    // -------------------------------------------------------------------------
    // Told
    // -------------------------------------------------------------------------

    /**
     * {@code Sorcery.EVENT_OVERLOAD_BLAST}: clash {@code clash} has gone off at {@code at}. Its crystal starts
     * to pulse; one this client never saw grow (it came in sight just now) is there whole.
     */
    static void blast(int clash, Vec3d at, int[] palettes) {
        Formation formation = FORMATIONS.get(clash);
        if (formation == null) {
            int[] main = new int[Math.max(1, palettes.length / 2)];
            int[] accent = new int[main.length];
            for (int i = 0; i < main.length; i++) {
                main[i] = i * 2 < palettes.length ? palettes[i * 2] : 0xFFFFFF;
                accent[i] = i * 2 + 1 < palettes.length ? palettes[i * 2 + 1] : 0xFFFFFF;
            }
            formation = grow(clash, main, accent);
            formation.electric = SorceryVisuals.electricNow();
            FORMATIONS.put(clash, formation);
        }
        formation.point = at;
        formation.swelled = 1.0F;
        formation.heard = HITS;
        formation.blastAt = SorceryClient.ticks;
        // Its piece, from now to the burst.
        if (Sorcery.FINALE && MinecraftClient.getInstance().world != null) {
            play(MinecraftClient.getInstance().world, at, SorcerySounds.FINALE, 7.0F, 1.0F);
        }
    }

    // -------------------------------------------------------------------------
    // Every tick
    // -------------------------------------------------------------------------

    static void tick(MinecraftClient client, List<float[]> lights) {
        ClientWorld world = client.world;
        if (world == null) return;
        int ticks = SorceryClient.ticks;
        for (ClashSeen clash : SorceryClient.CLASHES.values()) {
            if (clash.overload < 0) continue;
            Formation formation = FORMATIONS.get(clash.id);
            if (formation == null) {
                int[][] colours = coloursOf(clash);
                formation = grow(clash.id, colours[0], colours[1]);
                formation.electric = SorceryVisuals.electric(clash.members);
                // Come in sight halfway through: what it has already grown is simply there.
                float swelled = clash.overloaded(0.0F);
                while (formation.heard < HITS && formation.hits[formation.heard] <= swelled) formation.heard++;
                FORMATIONS.put(clash.id, formation);
            }
            if (formation.blastAt >= 0) continue;
            formation.point = clash.point;
            formation.swelled = clash.overloaded(0.0F);
            formation.overloadTicks = clash.overloadTicks;
            formation.seenAt = ticks;
        }

        for (Iterator<Formation> it = FORMATIONS.values().iterator(); it.hasNext(); ) {
            Formation formation = it.next();
            if (formation.blastAt < 0 && ticks - formation.seenAt > 3 && !SorceryClient.CLASHES.containsKey(formation.clash)) {
                // Its clash gone without going off: it goes at once, as if it had and the rest were over.
                formation.blastAt = Sorcery.FINALE ? ticks - GROW_TICKS - CONVERGE_TICKS : ticks - HOLD_TICKS + FADE_TICKS;
                formation.swelled = 1.0F;
                formation.heard = HITS;
            }
            while (formation.heard < HITS && formation.swelled >= formation.hits[formation.heard]) {
                hit(client, formation, formation.heard);
                formation.heard++;
            }
            SorceryVisuals.light(lights, formation.point, 15.0F);
            if (formation.blastAt < 0) continue;
            int since = ticks - formation.blastAt;
            if (!Sorcery.FINALE) {
                // It stands, beating a moment, then still; and goes.
                if (since < 2 * BEAT_TICKS && since % BEAT_TICKS == 0) beat(world, formation, since);
                if (since >= HOLD_TICKS) it.remove();
                continue;
            }
            int converging = since - GROW_TICKS;
            if (since < GROW_TICKS && since % BEAT_TICKS == 0) beat(world, formation, since);
            if (converging >= 0 && converging < CONVERGE_TICKS) converge(client, formation, converging / (float) CONVERGE_TICKS);
            if (converging == CONVERGE_TICKS) implodes(world, formation);
            if (converging >= CONVERGE_TICKS && converging < CONVERGE_TICKS + IMPLODE_TICKS) {
                // Drawn in: light pulled into its heart from all round, and still off everyone near.
                for (int i = 0; i < 14; i++) {
                    Vec3d from = formation.point.add(spread(1.0D).normalize().multiply(3.0D + RANDOM.nextDouble() * 5.0D));
                    int life = 3 + RANDOM.nextInt(3);
                    SorceryVisuals.bit(from, formation.point.subtract(from).multiply(1.0D / life), colourOf(formation, i), 0.0F, life,
                            1.0F + RANDOM.nextInt(2), 1.0F, 1.0F, -1);
                }
                streams(client, formation, 1.0F);
            }
            if (converging >= CONVERGE_TICKS + IMPLODE_TICKS) {
                burst(client, formation);
                it.remove();
            }
        }

        for (Iterator<Shard> it = SHARDS.iterator(); it.hasNext(); ) {
            Shard shard = it.next();
            if (++shard.age >= shard.life) {
                it.remove();
                continue;
            }
            if (shard.landed) continue;
            shard.vy -= 0.035D;
            shard.vx *= 0.97D;
            shard.vy *= 0.97D;
            shard.vz *= 0.97D;
            double x = shard.x + shard.vx;
            double y = shard.y + shard.vy;
            double z = shard.z + shard.vz;
            BlockPos pos = BlockPos.ofFloored(x, y, z);
            if (!world.getBlockState(pos).getCollisionShape(world, pos).isEmpty()) {
                // Landed: it lies where it fell a moment, glinting, and goes.
                shard.landed = true;
                shard.life = Math.min(shard.life, shard.age + 20);
                continue;
            }
            shard.x = x;
            shard.y = y;
            shard.z = z;
            shard.angle += shard.spin;
        }

        for (Iterator<Rain> it = RAINS.iterator(); it.hasNext(); ) {
            Rain rain = it.next();
            int since = ticks - rain.start();
            if (since > RAIN_TICKS) {
                it.remove();
                continue;
            }
            float left = 1.0F - since / (float) RAIN_TICKS;
            // From high up, where the fountain went (it takes the first second or so to get there), over a
            // wide place; heavier at first.
            int count = Math.round(16.0F * (float) Math.pow(left, 0.6D)) + (since > 15 && since < 50 ? 10 : 0);
            for (int i = 0; i < count; i++) {
                double angle = RANDOM.nextDouble() * MathHelper.TAU;
                double reach = 22.0D * Math.sqrt(RANDOM.nextDouble());
                Vec3d from = rain.at().add(Math.cos(angle) * reach, 12.0D + RANDOM.nextDouble() * 16.0D, Math.sin(angle) * reach);
                int[] colours = rain.colours();
                float[] colour = SorceryVisuals.floats(colours.length > 0 ? colours[RANDOM.nextInt(colours.length)] : 0xFFFFFF);
                SorceryVisuals.bit(from, new Vec3d(RANDOM.nextGaussian() * 0.015D, -0.08D - RANDOM.nextDouble() * 0.07D,
                                RANDOM.nextGaussian() * 0.015D), colour, 0.003F, 150 + RANDOM.nextInt(50), RANDOM.nextFloat() < 0.25F ? 2.0F : 1.0F,
                        0.7F, -1.0F, RANDOM.nextFloat() < 0.15F ? 40 + RANDOM.nextInt(80) : -1);
            }
            // Chiming now and then as it falls.
            if (since % 7 == 0 && RANDOM.nextFloat() < left + 0.2F) {
                double angle = RANDOM.nextDouble() * MathHelper.TAU;
                double reach = 10.0D * RANDOM.nextDouble();
                Vec3d at = rain.at().add(Math.cos(angle) * reach, 0.5D, Math.sin(angle) * reach);
                play(world, at, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 0.5F + 0.6F * left, 0.9F + RANDOM.nextFloat() * 0.9F);
            }
            SorceryVisuals.light(lights, rain.at().add(0.0D, 4.0D, 0.0D), 12.0F * left);
            if (since < 40) SorceryVisuals.light(lights, rain.at().add(0.0D, since * 0.6D, 0.0D), 15.0F);
        }
    }

    /**
     * A hard hit: its spikes shooting out. A crack of crystal, heavier for the later ones; a flash and a ring;
     * lightning from the heart out to each new tip and crystal dust off it; the ground shaking.
     */
    private static void hit(MinecraftClient client, Formation formation, int k) {
        ClientWorld world = client.world;
        Vec3d point = formation.point;
        float grown = k / (float) (HITS - 1);
        boolean last = k == HITS - 1;
        play(world, point, SoundEvents.BLOCK_AMETHYST_CLUSTER_BREAK, 2.5F + 2.0F * grown, 0.5F + 0.35F * RANDOM.nextFloat());
        play(world, point, SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, 2.0F + grown, 0.6F + 0.6F * grown);
        play(world, point, SoundEvents.BLOCK_GLASS_BREAK, 1.5F + grown, 0.5F + 0.3F * RANDOM.nextFloat());
        if (k % 3 == 2 || last) {
            SoundEvent crack = SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT;
            play(world, point, formation.electric ? crack : PowerStyle.calm(crack), 2.0F, 0.8F + 0.3F * grown);
        }
        if (last) {
            play(world, point, SoundEvents.ENTITY_GENERIC_EXPLODE, 2.0F, 1.2F);
            play(world, point, SoundEvents.BLOCK_AMETHYST_BLOCK_BREAK, 4.0F, 0.5F);
        }
        SorceryVisuals.flash(point, 0xFFFFFF, 4, 2.0F + 2.0F * grown);
        Vec3d facing = client.player != null ? client.player.getEyePos().subtract(point) : UP;
        facing = facing.lengthSquared() > 1.0E-4D ? facing.normalize() : UP;
        int ticks = SorceryClient.ticks;
        SorceryVisuals.shock(point, facing, formation.colours[k % formation.colours.length], ticks, 1.2F + 2.0F * grown);
        for (int i = 0; i < formation.spikes.size(); i++) {
            Spike spike = formation.spikes.get(i);
            if (spike.at() != formation.hits[k]) continue;
            Vec3d tip = tipOf(formation, i, 1.0F, 1.0F);
            if (formation.electric) SorceryVisuals.strike(point, tip, spike.colour(), ticks - 4);
            float[] colour = SorceryVisuals.floats(spike.colour());
            float[] accent = SorceryVisuals.floats(formation.accents[i % formation.accents.length]);
            for (int d = 0; d < 8; d++) {
                SorceryVisuals.bit(tip, spike.direction().multiply(0.15D + RANDOM.nextDouble() * 0.2D).add(spread(0.25D)),
                        d % 3 == 0 ? accent : d % 3 == 1 ? colour : WHITE, 0.02F, 10 + RANDOM.nextInt(10), d % 4 == 0 ? 2.0F : 1.0F, 1.0F,
                        0.9F, -1);
            }
        }
        CataclysmScreenShakeClient.addShake(point, 0.6F + 0.9F * grown + (last ? 1.0F : 0.0F), 32.0F, last ? 10 : 5);
    }

    /** A beat of its pulse, gone off: two thumps, a ring, lightning from its heart to the tips. */
    private static void beat(ClientWorld world, Formation formation, int since) {
        Vec3d point = formation.point;
        play(world, point, SoundEvents.ENTITY_WARDEN_HEARTBEAT, 3.0F, 0.7F);
        play(world, point, SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, 3.0F, 0.5F);
        SorceryAudio.later(point, SoundEvents.ENTITY_WARDEN_HEARTBEAT, 2.2F, 0.75F, 5);
        SorceryAudio.later(point, SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, 2.2F, 0.6F, 5);
        int ticks = SorceryClient.ticks;
        SorceryVisuals.shock(point, UP, formation.colours[(since / BEAT_TICKS) % formation.colours.length], ticks, 3.0F);
        SorceryVisuals.wave(point, UP, formation.accents[(since / BEAT_TICKS) % formation.accents.length], ticks, 10.0F, 6.0F);
        for (int i = 0; i < formation.spikes.size(); i += 3) {
            Spike spike = formation.spikes.get(i);
            if (formation.electric) SorceryVisuals.strike(point, tipOf(formation, i, 1.0F, 1.0F), spike.colour(), ticks - 3);
        }
        CataclysmScreenShakeClient.addShake(point, 0.9F, 32.0F, 6);
    }

    /**
     * Its overlays closing in, {@code t} of the way through: a new shell of light setting out from far off
     * every so often, sooner and sooner (and each one quicker), until they come every tick; its heart
     * beating faster and faster; streams of everyone near's colours pulled off them into it; the ground
     * shaking harder.
     */
    private static void converge(MinecraftClient client, Formation formation, float t) {
        ClientWorld world = client.world;
        int ticks = SorceryClient.ticks;
        Vec3d point = formation.point;
        int every = Math.max(1, Math.round(14.0F * (1.0F - t) * (1.0F - t)));
        if (ticks - formation.lastOverlay >= every) {
            formation.lastOverlay = ticks;
            int count = formation.overlays.size();
            int length = Math.max(3, Math.round(30.0F * (float) Math.pow(1.0F - t, 1.5D)));
            int colour = count % 3 == 2 ? formation.accents[count % formation.accents.length] : formation.colours[count % formation.colours.length];
            Vec3d axis = spread(1.0D);
            formation.overlays.add(new Overlay(ticks, length, colour, axis.lengthSquared() < 1.0E-4D ? UP : axis.normalize()));
            if (count % 2 == 0 || t > 0.6F) {
                play(world, point, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 1.2F + 1.5F * t, 0.5F + 1.4F * t + 0.1F * RANDOM.nextFloat());
            }
        }
        formation.overlays.removeIf(overlay -> ticks - overlay.start() > overlay.length() + 2);
        int beat = Math.max(3, Math.round(16.0F * (1.0F - t)));
        if (ticks - formation.lastBeat >= beat) {
            formation.lastBeat = ticks;
            play(world, point, SoundEvents.ENTITY_WARDEN_HEARTBEAT, 2.5F + t, 0.7F + 0.5F * t);
            SorceryVisuals.shock(point, UP, formation.colours[RANDOM.nextInt(formation.colours.length)], ticks, 2.0F + 2.0F * t);
            CataclysmScreenShakeClient.addShake(point, 0.4F + 0.9F * t, 40.0F, 3);
        }
        if (RANDOM.nextFloat() < 0.15F + 0.6F * t) {
            int i = RANDOM.nextInt(formation.spikes.size());
            if (formation.electric) SorceryVisuals.strike(point, tipOf(formation, i, 1.0F, 1.0F + GROWN), formation.spikes.get(i).colour(), ticks - 3);
        }
        streams(client, formation, t);
    }

    /**
     * Everyone near drawn in: streams of their own colour (as this client knows it, else white) pulled off
     * them into its heart, thicker as it quickens.
     */
    private static void streams(MinecraftClient client, Formation formation, float t) {
        ClientWorld world = client.world;
        Vec3d point = formation.point;
        for (net.minecraft.entity.player.PlayerEntity player : world.getPlayers()) {
            if (player.isSpectator()) continue;
            Vec3d body = player.getBoundingBox().getCenter();
            double distance = body.distanceTo(point);
            if (distance > STREAM_REACH || distance < 1.0D) continue;
            SorceryClient.Seen seen = SorceryClient.SEEN.get(player.getId());
            float[] main = SorceryVisuals.floats(seen != null ? seen.colour : 0xF0F0FF);
            float[] accent = SorceryVisuals.floats(seen != null ? seen.colour2 : 0xFFFFFF);
            int count = 1 + Math.round(5.0F * t);
            for (int i = 0; i < count; i++) {
                Vec3d from = body.add((RANDOM.nextDouble() - 0.5D) * player.getWidth(), (RANDOM.nextDouble() - 0.5D) * player.getHeight(),
                        (RANDOM.nextDouble() - 0.5D) * player.getWidth());
                int life = Math.max(4, (int) Math.round(distance / (0.35D + 1.1D * t)));
                Vec3d velocity = point.subtract(from).multiply(1.0D / life);
                SorceryVisuals.bit(from, velocity, i % 3 == 0 ? accent : main, 0.0F, life, i % 4 == 0 ? 2.0F : 1.0F, 1.0F, 1.0F, -1);
            }
        }
    }

    /** The pulse over: it implodes. */
    private static void implodes(ClientWorld world, Formation formation) {
        Vec3d point = formation.point;
        play(world, point, SoundEvents.BLOCK_BEACON_DEACTIVATE, 3.0F, 0.5F);
        play(world, point, SoundEvents.ENTITY_WARDEN_SONIC_CHARGE, 2.5F, 1.3F);
        play(world, point, SoundEvents.BLOCK_RESPAWN_ANCHOR_DEPLETE.value(), 2.0F, 0.6F);
        CataclysmScreenShakeClient.addShake(point, 1.2F, 32.0F, IMPLODE_TICKS);
    }

    /**
     * Imploded all the way: it bursts. Every spike broken into shards flung out along it, spinning; a flash,
     * rings, a fountain of stars that falls into the rain; the crack of it, and its echo.
     */
    private static void burst(MinecraftClient client, Formation formation) {
        ClientWorld world = client.world;
        Vec3d point = formation.point;
        int ticks = SorceryClient.ticks;
        for (Spike spike : formation.spikes) {
            int count = 2 + Math.round(spike.length() * 1.3F);
            float[] colour = SorceryVisuals.floats(spike.colour());
            for (int i = 0; i < count; i++) {
                Shard shard = new Shard();
                Vec3d from = point.add(spread(0.6D));
                Vec3d velocity = spike.direction().multiply(0.45D + RANDOM.nextDouble() * 0.6D).add(spread(0.24D)).add(0.0D, 0.1D, 0.0D);
                shard.x = from.x;
                shard.y = from.y;
                shard.z = from.z;
                shard.vx = velocity.x;
                shard.vy = velocity.y;
                shard.vz = velocity.z;
                Vec3d axis = spread(1.0D);
                shard.axis = axis.lengthSquared() < 1.0E-4D ? UP : axis.normalize();
                shard.angle = RANDOM.nextFloat() * MathHelper.TAU;
                shard.spin = (0.2F + RANDOM.nextFloat() * 0.3F) * (RANDOM.nextBoolean() ? 1.0F : -1.0F);
                shard.size = (0.1F + spike.radius() * 0.5F) * (0.6F + 0.6F * RANDOM.nextFloat());
                shard.colour = colour;
                shard.life = 50 + RANDOM.nextInt(30);
                SHARDS.add(shard);
            }
        }
        int first = formation.colours[0];
        SorceryVisuals.flash(point, 0xFFFFFF, 14, 9.0F);
        SorceryVisuals.flash(point, first, 22, 13.0F);
        SorceryVisuals.wave(point, UP, first, ticks, 20.0F, 18.0F);
        Vec3d facing = client.player != null ? client.player.getEyePos().subtract(point) : UP;
        facing = facing.lengthSquared() > 1.0E-4D ? facing.normalize() : UP;
        SorceryVisuals.wave(point, facing, formation.accents[0], ticks + 1, 16.0F, 12.0F);
        SorceryVisuals.shock(point, facing, 0xFFFFFF, ticks, 4.0F);
        // A fountain of stars shot high into the sky, slowing up there, falling into the rain (2026-10-21:
        // "have it go pretty far up, so it's like raining magic").
        for (int i = 0; i < 420; i++) {
            Vec3d out = spread(1.0D);
            if (out.lengthSquared() < 1.0E-4D) continue;
            out = out.normalize();
            double up = 1.0D + RANDOM.nextDouble() * 0.7D;
            Vec3d velocity = new Vec3d(out.x * 0.45D, up, out.z * 0.45D);
            SorceryVisuals.bit(point, velocity, colourOf(formation, i), 0.03F, 90 + RANDOM.nextInt(30), 1.0F + RANDOM.nextInt(2), 1.0F, 0.985F,
                    RANDOM.nextFloat() < 0.3F ? 30 + RANDOM.nextInt(40) : -1);
        }
        // And low, out over the ground, the rest of it.
        for (int i = 0; i < 160; i++) {
            Vec3d out = spread(1.0D);
            if (out.lengthSquared() < 1.0E-4D) continue;
            out = out.normalize();
            out = new Vec3d(out.x, Math.abs(out.y) * 0.5D + 0.1D, out.z).normalize();
            SorceryVisuals.bit(point, out.multiply(0.6D + RANDOM.nextDouble() * 0.6D), colourOf(formation, i), 0.01F, 40 + RANDOM.nextInt(20),
                    1.0F, 1.0F, 0.93F, -1);
        }
        int[] all = new int[formation.colours.length + formation.accents.length];
        System.arraycopy(formation.colours, 0, all, 0, formation.colours.length);
        System.arraycopy(formation.accents, 0, all, formation.colours.length, formation.accents.length);
        RAINS.add(new Rain(point, all, ticks));
        play(world, point, SorcerySounds.FINALE_RAIN, 6.0F, 1.0F);
        play(world, point, SorcerySounds.OVERLOAD_BLAST, 6.0F, 1.1F);
        play(world, point, SoundEvents.BLOCK_AMETHYST_BLOCK_BREAK, 5.0F, 0.5F);
        play(world, point, SoundEvents.BLOCK_AMETHYST_CLUSTER_BREAK, 5.0F, 0.7F);
        play(world, point, SoundEvents.BLOCK_GLASS_BREAK, 4.0F, 0.6F);
        play(world, point, SoundEvents.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 5.0F, 0.6F);
        play(world, point, SoundEvents.ENTITY_GENERIC_EXPLODE, 3.0F, 0.8F);
        SorceryAudio.later(point, SoundEvents.ENTITY_FIREWORK_ROCKET_TWINKLE_FAR, 3.0F, 0.9F, 12);
        SorceryAudio.later(point, SoundEvents.ENTITY_FIREWORK_ROCKET_TWINKLE_FAR, 3.0F, 1.1F, 22);
        SorceryAudio.later(point, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 3.0F, 1.4F, 30);
        CataclysmScreenShakeClient.addShake(point, 2.2F, 48.0F, 18);
        if (client.player != null) {
            double distance = client.player.getEyePos().distanceTo(point);
            if (distance < 48.0D) SorceryClashGame.flash((float) (0.55D * (1.0D - distance / 48.0D)), 16.0F);
        }
    }

    private static float[] colourOf(Formation formation, int i) {
        int[] from = i % 3 == 0 ? formation.accents : formation.colours;
        return i % 5 == 0 ? WHITE : SorceryVisuals.floats(from[i % from.length]);
    }

    private static void play(ClientWorld world, Vec3d at, SoundEvent sound, float volume, float pitch) {
        world.playSound(at.x, at.y, at.z, sound, SoundCategory.PLAYERS, volume, pitch, false);
    }

    private static Vec3d spread(double size) {
        return new Vec3d((RANDOM.nextDouble() - 0.5D) * size, (RANDOM.nextDouble() - 0.5D) * size, (RANDOM.nextDouble() - 0.5D) * size);
    }

    // -------------------------------------------------------------------------
    // Drawn
    // -------------------------------------------------------------------------

    /** How far out a spike has shot, {@code age} ticks after its hit: out past its length at once, then settling back. */
    private static float shot(float age) {
        if (age <= 0.0F) return 0.0F;
        if (age < 1.5F) return 1.25F * age / 1.5F;
        return 1.0F + 0.25F * (float) Math.exp(-(age - 1.5F) * 0.8F);
    }

    /** How big the heart is: a little more for each hit so far, kicking out with each. */
    private static float heartOf(Formation formation, float swelled) {
        float size = 0.3F;
        for (int k = 0; k < HITS; k++) {
            float age = (swelled - formation.hits[k]) * formation.overloadTicks;
            if (age > 0.0F) size += 0.045F * Math.min(1.0F, shot(age));
        }
        return size;
    }

    /** Where spike {@code i}'s base is, its parent grown {@code grown}, all of it scaled {@code scale}. */
    private static Vec3d baseOf(Formation formation, Vec3d centre, int i, float swelled, float scale) {
        Spike spike = formation.spikes.get(i);
        if (spike.parent() < 0) return centre.add(spike.direction().multiply(heartOf(formation, swelled) * 0.4F * scale));
        Spike parent = formation.spikes.get(spike.parent());
        float out = shot((swelled - parent.at()) * formation.overloadTicks);
        return baseOf(formation, centre, spike.parent(), swelled, scale).add(parent.direction().multiply(parent.length() * spike.from() * out * scale));
    }

    /** Where spike {@code i}'s tip is, whole ({@code swelled} 1), scaled {@code scale}. */
    private static Vec3d tipOf(Formation formation, int i, float swelled, float scale) {
        Spike spike = formation.spikes.get(i);
        return baseOf(formation, formation.point, i, swelled, scale).add(spike.direction().multiply(spike.length() * scale));
    }

    static void draw(MinecraftClient client, VertexConsumer buffer, Matrix4f matrix, Quaternionf rotation, Vec3d eye, float time,
                     float tickDelta) {
        for (Formation formation : FORMATIONS.values()) {
            float swelled;
            Vec3d centre;
            float bright = 1.0F;
            float scale = 1.0F;
            ClashSeen clash = SorceryClient.CLASHES.get(formation.clash);
            if (formation.blastAt < 0) {
                swelled = clash != null ? clash.overloaded(tickDelta) : formation.swelled;
                centre = clash != null ? clash.shown() : formation.point;
                // In its breath it flickers, about to go.
                float breath = MathHelper.clamp((swelled - 0.93F) / 0.07F, 0.0F, 1.0F);
                bright = 1.0F + breath * (0.4F + 0.6F * SorceryVisuals.noise(formation.clash, SorceryClient.ticks));
            } else {
                swelled = 1.0F + (time - formation.blastAt) / formation.overloadTicks;
                centre = formation.point;
                float since = time - formation.blastAt;
                float converging = since - GROW_TICKS;
                if (!Sorcery.FINALE) {
                    // Standing: two beats, then still, fading out at the end.
                    float cycle = (since % BEAT_TICKS) / BEAT_TICKS;
                    float thump = since < 2 * BEAT_TICKS
                            ? (float) (Math.exp(-Math.pow(cycle / 0.07D, 2.0D)) + 0.55D * Math.exp(-Math.pow((cycle - 0.25D) / 0.07D, 2.0D)))
                            : 0.0F;
                    float fade = MathHelper.clamp((HOLD_TICKS - since) / FADE_TICKS, 0.0F, 1.0F);
                    bright = (1.15F + 0.9F * thump) * fade;
                    scale = 1.0F + 0.05F * thump;
                } else if (since < GROW_TICKS) {
                    // Growing on, slowly, as it beats.
                    float cycle = (since % BEAT_TICKS) / BEAT_TICKS;
                    float thump = (float) (Math.exp(-Math.pow(cycle / 0.07D, 2.0D)) + 0.55D * Math.exp(-Math.pow((cycle - 0.25D) / 0.07D, 2.0D)));
                    float grown = since / GROW_TICKS;
                    bright = 1.2F + 0.9F * thump;
                    scale = 1.0F + GROWN * grown * grown * (3.0F - 2.0F * grown) + 0.05F * thump;
                } else if (converging < CONVERGE_TICKS) {
                    // Its overlays closing in: brighter and brighter, trembling harder.
                    float t = converging / CONVERGE_TICKS;
                    bright = 1.3F + 1.6F * t;
                    scale = 1.0F + GROWN + 0.04F * t * (SorceryVisuals.noise(formation.clash, (int) time) - 0.5F);
                    overlays(buffer, matrix, rotation, eye, formation, time, t);
                } else {
                    float in = MathHelper.clamp((converging - CONVERGE_TICKS) / IMPLODE_TICKS, 0.0F, 1.0F);
                    scale = (1.0F + GROWN) * (1.0F - (float) Math.pow(in, 2.5D));
                    bright = 3.0F + 2.5F * in;
                }
            }
            if (formation.spikes.isEmpty() || swelled < formation.hits[0]) continue;

            // The heart: a crystal of the first colour, a bipyramid, and a white glow inside it.
            float heart = heartOf(formation, Math.min(1.0F, swelled)) * scale;
            float[] first = SorceryVisuals.floats(formation.colours[0]);
            Vec3d tilt = new Vec3d(0.2D, 1.0D, 0.1D).normalize();
            spike(buffer, matrix, eye, centre, tilt, heart * 1.7F, heart, first, bright, formation.clash, time);
            spike(buffer, matrix, eye, centre, tilt.negate(), heart * 1.4F, heart, first, bright, formation.clash + 1, time);
            SorceryVisuals.glow(buffer, matrix, centre.subtract(eye), rotation, heart * 2.2F, WHITE, Math.min(1.0F, 0.45F * bright));

            for (int i = 0; i < formation.spikes.size(); i++) {
                Spike spike = formation.spikes.get(i);
                float age = (swelled - spike.at()) * formation.overloadTicks;
                float out = shot(age) * scale;
                if (out <= 0.01F) continue;
                Vec3d base = baseOf(formation, centre, i, swelled, scale);
                // Fresh out, it is white-hot.
                float fresh = MathHelper.clamp(1.0F - age / 6.0F, 0.0F, 1.0F);
                float[] colour = SorceryVisuals.mixed(SorceryVisuals.floats(spike.colour()), 0.6F * fresh);
                spike(buffer, matrix, eye, base, spike.direction(), spike.length() * out, spike.radius() * Math.min(1.0F, out) * scale,
                        colour, bright * (1.0F + fresh), spike.seed(), time);
            }
        }
        shards(buffer, matrix, eye, tickDelta);
    }

    /**
     * The overlays closing in: each a shell of light, a ring facing you and one about a way of its own,
     * coming from far out to the heart, faster at the end, brighter as it closes, in its colour.
     */
    private static void overlays(VertexConsumer buffer, Matrix4f matrix, Quaternionf rotation, Vec3d eye, Formation formation, float time,
                                 float t) {
        Vec3d centre = formation.point.subtract(eye);
        Vec3d facing = eye.subtract(formation.point);
        facing = facing.lengthSquared() > 1.0E-4D ? facing.normalize() : UP;
        for (Overlay overlay : formation.overlays) {
            float age = (time - overlay.start()) / overlay.length();
            if (age < 0.0F || age > 1.0F) continue;
            float radius = OVERLAY_REACH * (float) Math.pow(1.0F - age, 1.6D) + 0.3F;
            float alpha = (0.2F + 0.8F * age) * (0.6F + 0.4F * t);
            float[] colour = SorceryVisuals.floats(overlay.colour());
            SorceryVisuals.ring(buffer, matrix, centre, facing, radius, colour, alpha, time, overlay.start(), false, 0.0F);
            SorceryVisuals.ring(buffer, matrix, centre, overlay.axis(), radius * 0.92F, SorceryVisuals.mixed(colour, 0.3F), alpha * 0.7F,
                    time, overlay.start() + 7, false, 0.0F);
            SorceryVisuals.glow(buffer, matrix, centre, rotation, radius * 1.1F, colour, 0.06F * alpha);
        }
        SorceryVisuals.glow(buffer, matrix, centre, rotation, 2.0F + 3.0F * t, WHITE, 0.2F + 0.4F * t);
    }

    /**
     * One hexagonal crystal from {@code base} along {@code direction}, {@code length} long and {@code radius}
     * across: a prism two thirds of the way and a point after, its faces lit by where they face (the light's
     * way, and brighter edge on to the view), a glowing root, bright edges, a white heart up its middle and a
     * glint at its tip now and then.
     */
    private static void spike(VertexConsumer buffer, Matrix4f matrix, Vec3d eye, Vec3d base, Vec3d direction, float length,
                              float radius, float[] colour, float bright, int seed, float time) {
        if (length < 0.02F || radius < 0.005F) return;
        Vec3d u = sideOf(direction);
        Vec3d v = direction.crossProduct(u).normalize();
        double turn = SorceryVisuals.noise(seed, 21) * MathHelper.TAU;
        Vec3d shoulder = base.add(direction.multiply(length * 0.68D));
        Vec3d tip = base.add(direction.multiply(length));
        Vec3d[] low = new Vec3d[6];
        Vec3d[] high = new Vec3d[6];
        for (int k = 0; k < 6; k++) {
            double angle = turn + k * Math.PI / 3.0D;
            Vec3d round = u.multiply(Math.cos(angle)).add(v.multiply(Math.sin(angle)));
            low[k] = base.add(round.multiply(radius));
            high[k] = shoulder.add(round.multiply(radius * 0.9D));
        }
        VertexConsumer into = SorceryVisuals.pick(buffer, colour);
        float[] root = SorceryVisuals.mixed(colour, 0.45F);
        float[] edge = SorceryVisuals.mixed(colour, 0.65F);
        for (int k = 0; k < 6; k++) {
            int n = (k + 1) % 6;
            double angle = turn + (k + 0.5D) * Math.PI / 3.0D;
            Vec3d normal = u.multiply(Math.cos(angle)).add(v.multiply(Math.sin(angle)));
            Vec3d middle = low[k].add(high[n]).multiply(0.5D);
            float alpha = faceAlpha(normal, middle, eye) * bright;
            SorceryVisuals.facing(into, matrix, low[k].subtract(eye), low[n].subtract(eye), high[n].subtract(eye), high[k].subtract(eye),
                    normal, root, Math.min(1.0F, alpha * 1.3F), colour, alpha);
            Vec3d slope = normal.add(direction.multiply(0.6D)).normalize();
            Vec3d point = high[k].add(high[n]).add(tip).multiply(1.0D / 3.0D);
            float tipAlpha = faceAlpha(slope, point, eye) * bright;
            SorceryVisuals.facing(into, matrix, high[k].subtract(eye), high[n].subtract(eye), tip.subtract(eye), tip.subtract(eye),
                    slope, colour, tipAlpha, edge, tipAlpha);
            float width = 0.02F + radius * 0.08F;
            SorceryVisuals.strip(into, matrix, low[k], high[k], eye, width, edge, Math.min(1.0F, 0.45F * bright));
            SorceryVisuals.strip(into, matrix, high[k], tip, eye, width, edge, Math.min(1.0F, 0.5F * bright));
        }
        SorceryVisuals.softTaper(into, matrix, base, base.add(direction.multiply(length * 0.85D)), eye, radius * 1.1F, radius * 0.15F,
                SorceryVisuals.mixed(colour, 0.8F), Math.min(1.0F, 0.55F * bright), 0.0F);
        float glint = SorceryVisuals.sparkle(seed, time, 1.0F / 18.0F, 0.35F);
        if (glint > 0.05F) {
            Quaternionf facing = new Quaternionf();
            MinecraftClient client = MinecraftClient.getInstance();
            facing.set(client.gameRenderer.getCamera().getRotation());
            SorceryVisuals.glow(buffer, matrix, tip.subtract(eye), facing, 0.15F + radius * 1.5F, WHITE, 0.8F * glint);
        }
    }

    /** How strongly a face shows: lit by where it faces, and more edge on to the view, as glass does. */
    private static float faceAlpha(Vec3d normal, Vec3d at, Vec3d eye) {
        Vec3d toEye = eye.subtract(at);
        double facing = toEye.lengthSquared() < 1.0E-6D ? 1.0D : Math.abs(normal.dotProduct(toEye.normalize()));
        float lit = 0.55F + 0.45F * (float) normal.dotProduct(LIGHT);
        float rim = 1.0F - (float) facing;
        return 0.14F + 0.2F * lit + 0.32F * rim * rim;
    }

    /** The shards flung out: small spinning bipyramids of crystal, fading as they go. */
    private static void shards(VertexConsumer buffer, Matrix4f matrix, Vec3d eye, float tickDelta) {
        for (Shard shard : SHARDS) {
            float left = 1.0F - (shard.age + tickDelta) / shard.life;
            if (left <= 0.0F) continue;
            float fade = Math.min(1.0F, left * 3.0F);
            double t = shard.landed ? 0.0D : tickDelta;
            Vec3d centre = new Vec3d(shard.x + shard.vx * t, shard.y + shard.vy * t, shard.z + shard.vz * t);
            Quaternionf turn = new Quaternionf().rotateAxis(shard.angle + shard.spin * (float) t, (float) shard.axis.x, (float) shard.axis.y,
                    (float) shard.axis.z);
            Vec3d a = rotated(turn, 0.0D, shard.size * 1.8D, 0.0D);
            Vec3d b = rotated(turn, shard.size, 0.0D, 0.0D);
            Vec3d c = rotated(turn, 0.0D, 0.0D, shard.size);
            Vec3d[] ring = {b, c, b.negate(), c.negate()};
            VertexConsumer into = SorceryVisuals.pick(buffer, shard.colour);
            float[] edge = SorceryVisuals.mixed(shard.colour, 0.5F);
            for (int k = 0; k < 4; k++) {
                Vec3d p = ring[k];
                Vec3d q = ring[(k + 1) % 4];
                for (int end = -1; end <= 1; end += 2) {
                    Vec3d apex = a.multiply(end);
                    Vec3d normal = p.add(q).add(apex);
                    float alpha = faceAlpha(normal.normalize(), centre.add(normal.multiply(1.0D / 3.0D)), eye) * 1.6F * fade;
                    SorceryVisuals.facing(into, matrix, centre.add(p).subtract(eye), centre.add(q).subtract(eye),
                            centre.add(apex).subtract(eye), centre.add(apex).subtract(eye), normal, shard.colour, alpha, edge, alpha);
                }
            }
        }
    }

    private static Vec3d rotated(Quaternionf turn, double x, double y, double z) {
        Vector3f v = new Vector3f((float) x, (float) y, (float) z).rotate(turn);
        return new Vec3d(v.x, v.y, v.z);
    }
}
