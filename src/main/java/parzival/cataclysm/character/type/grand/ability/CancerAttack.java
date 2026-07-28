package parzival.cataclysm.character.type.grand.ability;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageType;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.RaycastContext;
import parzival.cataclysm.index.CataclysmParticles;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Grand's curse: a "cancer attack" that flares up at random.
 *
 * <p>Every {@link #ROLL_INTERVAL_TICKS} there's a {@link #ATTACK_CHANCE} chance of
 * an attack. During one Grand suffers Slowness and Nausea, and <b>coughs up black
 * gunk</b> several times — it always <b>opens on a cough</b> (so the effects never land
 * silently), with more coughs the longer the attack lasts and randomised timing so
 * they come in a ragged fit rather than an even beat. Each cough sprays black
 * particles from his mouth, plays a stylised hack/spit, and costs him health that
 * ignores armour (the {@code cataclysm:cancer} damage type is tagged
 * {@code bypasses_armor}), so a lethal fit always reads as "succumbed to cancer".</p>
 *
 * <p>An attack belongs to a single life: {@link #register()} clears its per-player
 * state on respawn, so a fresh attack (with its effects) can roll normally afterwards
 * instead of a stale one lingering.</p>
 *
 * <p>Wither is applied <b>purely for its look</b> — the blackened HUD hearts and dark
 * swirl — never for its damage: {@link #register()} hooks {@code ALLOW_DAMAGE} and
 * cancels all Wither-type damage on a player mid-attack. Left lethal, Wither would
 * sometimes land the killing blow and the death would misread as "withered away";
 * neutered, the coughs are the only thing that can kill.</p>
 */
public final class CancerAttack {

    /** Registered in data/cataclysm/damage_type/cancer.json (tagged bypasses_armor). */
    public static final RegistryKey<DamageType> CANCER_DAMAGE =
            RegistryKey.of(RegistryKeys.DAMAGE_TYPE, new Identifier("cataclysm", "cancer"));

    private static final int ROLL_INTERVAL_TICKS = 20 * 10;   // roll once every 10 s
    private static final float ATTACK_CHANCE = 0.01F;         // 1%

    private static final int MIN_DURATION_TICKS = 20 * 3;     // 3 s
    private static final int MAX_DURATION_TICKS = 20 * 7;     // 7 s

    // Wither is cosmetic only (its damage is cancelled in register()), applied just
    // for the black-heart HUD + swirl. Nausea is strong (III–V); Slowness is crippling
    // (VII–IX — amplifier 6+ zeroes movement speed, so he can barely crawl).
    private static final int WITHER_MIN_AMPLIFIER = 0;        // Wither I
    private static final int WITHER_MAX_AMPLIFIER = 2;        // Wither III
    private static final int NAUSEA_MIN_AMPLIFIER = 3;        // Nausea IV
    private static final int NAUSEA_MAX_AMPLIFIER = 5;        // Nausea VI
    private static final int SLOWNESS_MIN_AMPLIFIER = 3;      // Slowness IV
    private static final int SLOWNESS_MAX_AMPLIFIER = 5;      // Slowness VI

    // The coughs are the whole threat now (Wither does no damage), so there are more
    // of them — a proper coughing fit rather than a couple of hacks.
    private static final int MIN_COUGHS = 2;
    private static final int MAX_COUGHS = 8;
    private static final float COUGH_DAMAGE = 2.2F;           // ~1.5 hearts, armour-ignoring

    // Each cough plays a stylised "hack/spit" (vanilla llama spit, pitched down) — a
    // gamey cough rather than a realistic one. Pitch is randomised per cough so a fit
    // doesn't sound like a copy-paste loop.
    private static final float COUGH_SOUND_VOLUME = 0.9F;
    private static final float COUGH_SOUND_PITCH_MIN = 0.35F;
    private static final float COUGH_SOUND_PITCH_MAX = 0.6F;

    // Puke tuning. The dust is our own particle (BlackSludgeParticle), which keeps
    // the launch velocity we hand it and then arcs down under its own gravity — so
    // here we just throw specks out of the mouth and let the particle do the physics.
    private static final int PUKE_SPECKS = 14;               // gunk specks per cough
    private static final double PUKE_THROW_SPEED = 0.55D;    // forward launch speed
    private static final double PUKE_LIFT = 0.14D;           // slight up so it arcs, not drools
    private static final double PUKE_SPREAD = 0.14D;         // random cone off the look dir

    // Anything caught in the cough's forward spray is blinded. Approximated as a cone
    // from the mouth (range + how tightly it must line up with the look direction),
    // with a line-of-sight check so it can't blind through walls.
    private static final double SPRAY_RANGE = 5.0D;          // how far the gunk reaches
    private static final double SPRAY_MIN_ALIGNMENT = 0.2D;  // forward cone, ~72° half-angle
    private static final int BLINDNESS_TICKS = 20 * 6;       // 6 s blind on anything hit

    /** Per-player active-attack state; entries are dropped when the attack ends. */
    private static final Map<UUID, State> ACTIVE = new HashMap<>();

    private static final class State {
        int endTick;                                          // player.age when the effects lapse
        final Deque<Integer> coughTicks = new ArrayDeque<>(); // player.age of each remaining cough
    }

    private CancerAttack() {
    }

    /**
     * Neuters the cosmetic Wither: while a player is mid cancer-attack, all
     * Wither-type damage on them is cancelled, so Wither can only ever show (black
     * hearts + swirl) and never kill. Call once at mod init (from GrandCharacter).
     */
    public static void register() {
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
                !(source.isOf(DamageTypes.WITHER) && ACTIVE.containsKey(entity.getUuid())));

        // A cancer attack belongs to one life. Death clears the player's status effects
        // but the attack State (keyed by UUID) would otherwise survive respawn — and
        // since it stores absolute player.age ticks, which reset to 0 on the new entity,
        // the stale endTick is unreachable: it blocks every new attack for minutes and
        // any leftover coughs fire with no effects. Drop it on respawn for a clean slate.
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) ->
                ACTIVE.remove(oldPlayer.getUuid()));
    }

    public static void applyTo(ServerPlayerEntity player) {
        int now = player.age;
        State state = ACTIVE.get(player.getUuid());

        if (state != null) {
            while (!state.coughTicks.isEmpty() && state.coughTicks.peekFirst() <= now) {
                state.coughTicks.pollFirst();
                cough(player);
            }
            if (now >= state.endTick) {
                ACTIVE.remove(player.getUuid());  // done (drops any straggler if ticking was interrupted)
            }
            return;  // never stack a second attack on top of a running one
        }

        if (now % ROLL_INTERVAL_TICKS == 0 && player.getRandom().nextFloat() < ATTACK_CHANCE) {
            startAttack(player, now);
        }
    }

    private static void startAttack(ServerPlayerEntity player, int now) {
        Random random = player.getRandom();
        int duration = MIN_DURATION_TICKS + random.nextInt(MAX_DURATION_TICKS - MIN_DURATION_TICKS + 1);
        int witherAmplifier = randomInclusive(random, WITHER_MIN_AMPLIFIER, WITHER_MAX_AMPLIFIER);
        int slownessAmplifier = randomInclusive(random, SLOWNESS_MIN_AMPLIFIER, SLOWNESS_MAX_AMPLIFIER);
        int nauseaAmplifier = randomInclusive(random, NAUSEA_MIN_AMPLIFIER, NAUSEA_MAX_AMPLIFIER);

        // All applied hidden (no swirl particles, no HUD icon — see applyEffect). The
        // tells are the cough itself, Nausea's screen warp and the black HUD hearts.
        applyEffect(player, StatusEffects.WITHER, duration, witherAmplifier);
        applyEffect(player, StatusEffects.SLOWNESS, duration, slownessAmplifier);
        applyEffect(player, StatusEffects.NAUSEA, duration, nauseaAmplifier);

        // Count still scales with duration (more coughs the longer it lasts).
        float lengthFraction = (float) (duration - MIN_DURATION_TICKS) / (MAX_DURATION_TICKS - MIN_DURATION_TICKS);
        int coughs = MIN_COUGHS + Math.round(lengthFraction * (MAX_COUGHS - MIN_COUGHS));
        coughs = Math.max(MIN_COUGHS, Math.min(MAX_COUGHS, coughs));

        State state = new State();
        state.endTick = now + duration;
        ACTIVE.put(player.getUuid(), state);

        // Always open on a cough the instant the fit hits, so the effects never land
        // silently. The remaining coughs have *random* timing: scatter them across the
        // window and sort, so some land far apart and others fall on the same/adjacent
        // tick and fire back-to-back — a ragged fit rather than an even metronome.
        cough(player);

        int span = Math.max(1, duration - 1);
        int[] offsets = new int[coughs - 1];
        for (int i = 0; i < offsets.length; i++) {
            offsets[i] = 1 + random.nextInt(span);
        }
        Arrays.sort(offsets);
        for (int offset : offsets) {
            state.coughTicks.add(now + offset);
        }
    }

    private static void cough(ServerPlayerEntity player) {
        spawnPukeArc(player);
        blindEntitiesInSpray(player);

        float pitch = COUGH_SOUND_PITCH_MIN
                + player.getRandom().nextFloat() * (COUGH_SOUND_PITCH_MAX - COUGH_SOUND_PITCH_MIN);
        player.getWorld().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ENTITY_LLAMA_SPIT, SoundCategory.PLAYERS, COUGH_SOUND_VOLUME, pitch);

        DamageSource source = new DamageSource(
                player.getWorld().getRegistryManager().get(RegistryKeys.DAMAGE_TYPE).entryOf(CANCER_DAMAGE));
        // Coughs can fall within a vanilla i-frame window; clear it so each one lands.
        player.timeUntilRegen = 0;
        player.damage(source, COUGH_DAMAGE);
    }

    /**
     * Sprays black gunk out of the mouth.
     *
     * <p>Each speck is our {@link CataclysmParticles#BLACK_SLUDGE} dust, spawned with
     * {@code count = 0} so the offset args are read as a real launch velocity: forward
     * along the look with a little lift, a random cone for spread, plus the player's
     * own motion so it leans with him. Unlike vanilla dust (which clamps launch speed)
     * our particle keeps that velocity, arcs down under its own gravity, and rests on
     * the ground for ~10 s — so it reads as puke sailing out and splattering.</p>
     */
    private static void spawnPukeArc(ServerPlayerEntity player) {
        if (!(player.getWorld() instanceof ServerWorld world)) {
            return;
        }

        Vec3d look = player.getRotationVec(1.0F);
        Vec3d mouth = player.getEyePos().add(0.0D, -0.15D, 0.0D).add(look.multiply(0.3D));
        Vec3d inherited = new Vec3d(
                player.getX() - player.prevX,
                player.getY() - player.prevY,
                player.getZ() - player.prevZ);
        Random random = player.getRandom();

        for (int i = 0; i < PUKE_SPECKS; i++) {
            Vec3d velocity = look.multiply(PUKE_THROW_SPEED)
                    .add(0.0D, PUKE_LIFT, 0.0D)
                    .add((random.nextDouble() - 0.5D) * PUKE_SPREAD,
                            (random.nextDouble() - 0.5D) * PUKE_SPREAD,
                            (random.nextDouble() - 0.5D) * PUKE_SPREAD)
                    .add(inherited);
            // count = 0 -> (dx,dy,dz) are the launch velocity, speed scales it.
            world.spawnParticles(CataclysmParticles.BLACK_SLUDGE,
                    mouth.x, mouth.y, mouth.z,
                    0, velocity.x, velocity.y, velocity.z, 1.0D);
        }
    }

    /**
     * Blinds anything caught in the cough. Particles are client-only, so the "hit" is
     * resolved here on the server: living entities inside a forward cone from the mouth
     * (within {@link #SPRAY_RANGE}, lined up with the look past {@link #SPRAY_MIN_ALIGNMENT})
     * that Grand has line of sight to get {@link StatusEffects#BLINDNESS} for 6 s. Later
     * coughs re-blind, so standing in his stream keeps you blind.
     */
    private static void blindEntitiesInSpray(ServerPlayerEntity player) {
        if (!(player.getWorld() instanceof ServerWorld world)) {
            return;
        }

        Vec3d look = player.getRotationVec(1.0F);
        Vec3d mouth = player.getEyePos().add(0.0D, -0.15D, 0.0D).add(look.multiply(0.3D));
        Box area = new Box(mouth, mouth).expand(SPRAY_RANGE);

        for (LivingEntity target : world.getEntitiesByClass(LivingEntity.class, area,
                e -> e != player && e.isAlive())) {
            Vec3d targetEyes = target.getEyePos();
            Vec3d toTarget = targetEyes.subtract(mouth);
            double distance = toTarget.length();
            if (distance < 1.0E-4D || distance > SPRAY_RANGE) {
                continue;
            }
            if (toTarget.normalize().dotProduct(look) < SPRAY_MIN_ALIGNMENT) {
                continue;  // outside the forward spray cone
            }

            // The gunk can't blind through walls — needs a clear path to the target.
            BlockHitResult los = world.raycast(new RaycastContext(
                    mouth, targetEyes, RaycastContext.ShapeType.COLLIDER,
                    RaycastContext.FluidHandling.NONE, player));
            if (los.getType() == HitResult.Type.BLOCK
                    && los.getPos().squaredDistanceTo(mouth) < distance * distance) {
                continue;
            }

            target.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, BLINDNESS_TICKS, 0));
        }
    }

    private static int randomInclusive(Random random, int min, int max) {
        return min + random.nextInt(max - min + 1);
    }

    private static void applyEffect(ServerPlayerEntity player, StatusEffect effect, int duration, int amplifier) {
        // ambient=true, showParticles=false, showIcon=false: no swirl particles and no
        // HUD icon. The gameplay effects (Nausea's warp, Slowness) and Wither's black
        // hearts still apply — those come from *having* the effect, not from the icon.
        player.addStatusEffect(new StatusEffectInstance(effect, duration, amplifier, true, false, false));
    }
}
