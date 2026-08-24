package parzival.cataclysm.morph.illusion;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.EvokerFangsEntity;
import net.minecraft.entity.projectile.DragonFireballEntity;
import net.minecraft.entity.projectile.FireballEntity;
import net.minecraft.entity.projectile.LlamaSpitEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import parzival.cataclysm.mixin.morph.ItemEntityAgeAccessor;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.block.BlockState;
import net.minecraft.entity.LivingEntity;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import parzival.cataclysm.morph.MorphManager;
import parzival.cataclysm.morph.MorphNetworking;
import parzival.cataclysm.network.CataclysmScreenShakePacket;

/**
 * The attacks a morph can fake.
 *
 * <h2>The whole point is that nothing happens</h2>
 * <p>Parzival is the god of <em>mischief</em>, and these are props. A creeper morph lights its fuse,
 * swells, flashes, hisses and goes off with a bang and a cloud — and hurts nobody, breaks nothing,
 * and leaves not a scratch on the floor. A ghast morph launches a real fireball that flies exactly
 * like a real fireball and then fizzles out against whatever it hits.</p>
 *
 * <p>The payload is the second the target spends deciding to run. That means the illusion has to be
 * <b>fully convincing right up to the moment of truth</b> — sound, particles, model swell, screen
 * shake, all of it — because an obviously fake explosion frightens nobody. Everything is spent on
 * the tell and nothing on the consequence.</p>
 *
 * <h2>Detonating still ends the morph</h2>
 * <p>Two reasons, and both are about protecting the joke. A creeper that explodes and leaves
 * Parzival standing in the smoke is the punchline. And a creeper that can detonate over and over
 * teaches everyone within a minute that it's harmless, which spends the trick permanently.</p>
 */
public final class MorphIllusions {

    /** Matches a real creeper's fuse, so the countdown everyone has learned to fear reads true. */
    public static final int FUSE_TICKS = 30;

    private static final float FAKE_BLAST_RADIUS = 6.0F;
    private static final float FAKE_BLAST_SHAKE = 0.35F;
    private static final int FAKE_BLAST_SHAKE_TICKS = 12;

    /** Vanilla's dropped-item lifetime. */
    private static final int ITEM_DESPAWN_TICKS = 6000;
    private static final int FAKE_EGG_LIFETIME_TICKS = 1200;

    /** Extra gap past the form's own edge, so a fireball never starts inside its caster. */
    private static final double MUZZLE_CLEARANCE = 0.75D;

    /** A horse's bound is almost entirely vertical; a camel's is almost entirely not. */
    private static final double HORSE_JUMP_UP = 0.70D;
    private static final double CAMEL_DASH_FORWARD = 1.05D;
    private static final double CAMEL_DASH_UP = 0.26D;

    private static final float SPIT_SPEED = 1.5F;
    private static final float SPIT_DIVERGENCE = 1.0F;

    private static final double HOP_UP = 0.42D;
    private static final double HOP_FORWARD = 0.22D;
    private static final double RAM_FORWARD = 0.85D;
    private static final double RAM_UP = 0.18D;

    private static final double STING_REACH = 2.5D;
    private static final double STING_SHOVE = 0.45D;

    /** How far an enderman morph will carry itself. Far enough to matter, short of a free elytra. */
    private static final double TELEPORT_RANGE = 20.0D;

    private static final int FANG_COUNT = 8;
    private static final double FANG_FIRST_STEP = 1.6D;
    private static final double FANG_SPACING = 1.0D;
    private static final int FANG_SEARCH_DEPTH = 3;

    /**
     * How far the mouth sits below the eyes, as a share of the form's height.
     *
     * <p>Proportional rather than a fixed drop: a face scales with its owner, so the gap between
     * eyes and mouth has to as well.</p>
     *
     * <p>The value is measured, not guessed. Pushing the ghast's body cuboid through the render
     * chain — pivot {@code y=17.6}, a 16³ box, {@code scale(-1,-1,1)} then the renderer's
     * {@code scale(4.5)} then {@code translate(0,-1.501,0)} — puts the drawn body between world Y
     * <b>-0.45 and 4.05</b>. (That negative bottom is also why a grounded ghast looks half-buried:
     * it is vanilla's own geometry, not something the morph does.) The mouth band on the texture
     * lands around <b>y ≈ 1.1</b>, against an eye height of 2.6 — a drop of roughly 0.35 of the
     * form's height, where a fifth of it was still leaving the fireball up around the eyes.</p>
     */
    private static final double MOUTH_DROP_RATIO = 0.35D;

    /** How long a ghast winds up before it lets go, matching vanilla's shoot goal. */
    public static final int GHAST_CHARGE_TICKS = 20;

    /**
     * The sniffer's search, timed to vanilla's own animations rather than guessed.
     *
     * <p>Four phases, not three, and the split is dictated by which animations loop.
     * {@code SnifferAnimations} marks <b>{@code SEARCHING} as looping</b> and {@code SNIFFING},
     * {@code DIGGING} and {@code RISING} as playing once. That decides everything: the once-only
     * ones must be given their exact lengths or they visibly cut off, while the looping one can be
     * held for as long as suits. So the <em>lead-in</em> is where the time goes — casting about
     * before committing — rather than the dig starting a second after the key is pressed.</p>
     *
     * <p>Reading those lengths needed care. They are pushed to {@code Animation.Builder.create} as
     * either an {@code ldc} <em>or</em> an {@code fconst}, and a scan that only looks for
     * {@code ldc} silently reports the previous animation's last keyframe instead — which is how an
     * earlier pass came away believing a camel takes twenty-one seconds to sit down.</p>
     */
    /** Nose up, sniffing the air. Plays once, so it gets its exact length. */
    public static final int SNIFF_SEARCH_AT = 20;
    /** Casting about for a spot. <b>This animation loops</b>, so it is the phase to lengthen. */
    public static final int SNIFF_DIG_AT = SNIFF_SEARCH_AT + 40;
    /** Head down and scrabbling. */
    public static final int SNIFF_RISE_AT = SNIFF_DIG_AT + 100;
    /** Standing back up. Plays once, so it gets its exact length. */
    public static final int SNIFF_TICKS = SNIFF_RISE_AT + 60;

    /**
     * Where the snout sits, as a share of the form's own length.
     *
     * <p>Half a width lands exactly on the leading edge of the hitbox, which is where a sniffer's
     * nose is when its head is down — a sniffer is 1.9 across, so that is a little under a block
     * ahead of centre. An earlier version added a further 0.35 on top and put the hole out in front
     * of the animal instead of under it.</p>
     */
    private static final double NOSE_REACH = 0.5D;
    /** How often soil is thrown up while digging. */
    private static final int DIRT_INTERVAL = 4;
    private static final double SEED_POP_UP = 0.28D;

    /**
     * Who is mid-wind-up, on what, and how far in. Server-thread only.
     *
     * <p>One map for both because they are the same shape of thing: a telegraph that runs for a
     * fixed number of ticks and then resolves. The telegraph <em>is</em> the illusion — a creeper
     * that exploded instantly or a ghast that fired without the cry would frighten nobody.</p>
     */
    private static final Map<UUID, Charge> CHARGING = new HashMap<>();

    private record Charge(byte kind, int elapsed) {}

    private MorphIllusions() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(MorphIllusions::tick);
    }

    // -------------------------------------------------------------------------
    // Creeper: fuse, swell, bang, nothing
    // -------------------------------------------------------------------------

    public static void startFuse(ServerPlayerEntity player) {
        if (CHARGING.containsKey(player.getUuid())) {
            return;
        }

        CHARGING.put(player.getUuid(), new Charge(MorphNetworking.ILLUSION_FUSE, 0));
        MorphNetworking.broadcastIllusion(player, MorphNetworking.ILLUSION_FUSE, true);

        player.getWorld().playSoundFromEntity(null, player, SoundEvents.ENTITY_CREEPER_PRIMED,
                SoundCategory.HOSTILE, 1.0F, 0.5F);
    }

    /**
     * Starts a ghast's wind-up: the shooting face and the cry, a beat before the fireball.
     *
     * <p>Vanilla telegraphs this and so does the illusion — the warning is what makes somebody dive
     * for cover, which is the entire return on a fireball that does nothing.</p>
     */
    public static void startGhastCharge(ServerPlayerEntity player) {
        if (CHARGING.containsKey(player.getUuid())) {
            return;
        }

        CHARGING.put(player.getUuid(), new Charge(MorphNetworking.ILLUSION_SHOOTING, 0));
        MorphNetworking.broadcastIllusion(player, MorphNetworking.ILLUSION_SHOOTING, true);

        player.getWorld().playSoundFromEntity(null, player, SoundEvents.ENTITY_GHAST_WARN,
                SoundCategory.HOSTILE, 3.0F, 1.0F);
    }

    /** Drops any wind-up without resolving it — used when the morph ends for another reason. */
    public static void cancelCharge(ServerPlayerEntity player) {
        Charge charge = CHARGING.remove(player.getUuid());
        if (charge != null) {
            MorphNetworking.broadcastIllusion(player, charge.kind(), false);
        }
    }

    /** How long each telegraph runs before it resolves. */
    private static int durationOf(byte kind) {
        if (kind == MorphNetworking.ILLUSION_FUSE) return FUSE_TICKS;
        if (kind == MorphNetworking.ILLUSION_SHOOTING) return GHAST_CHARGE_TICKS;
        return SNIFF_TICKS;
    }

    private static void tick(MinecraftServer server) {
        if (CHARGING.isEmpty()) return;

        List<ServerPlayerEntity> fuses = new ArrayList<>();
        List<ServerPlayerEntity> shots = new ArrayList<>();
        List<ServerPlayerEntity> digs = new ArrayList<>();

        CHARGING.replaceAll((uuid, charge) -> new Charge(charge.kind(), charge.elapsed() + 1));

        // The sniffer has beats part-way through, not just at the end: it starts scrabbling when the
        // digging animation begins, and the seed comes up as it finishes — before the rise, so the
        // sniffer stands up with something rather than producing it out of nowhere afterwards.
        CHARGING.forEach((uuid, charge) -> {
            if (charge.kind() != MorphNetworking.ILLUSION_SNIFFING) return;

            ServerPlayerEntity digger = server.getPlayerManager().getPlayer(uuid);
            if (digger == null) return;

            if (charge.elapsed() == SNIFF_DIG_AT) {
                digger.getWorld().playSoundFromEntity(null, digger, SoundEvents.ENTITY_SNIFFER_DIGGING,
                        SoundCategory.NEUTRAL, 1.0F, 1.0F);
            } else if (charge.elapsed() == SNIFF_RISE_AT) {
                unearthSeed(digger);
            } else if (charge.elapsed() > SNIFF_DIG_AT && charge.elapsed() < SNIFF_RISE_AT
                    && charge.elapsed() % DIRT_INTERVAL == 0) {
                // Soil thrown up for the whole eight seconds, so it reads as work rather than a
                // pause with an item at the end.
                scatterDirt(digger);
            }
        });

        CHARGING.entrySet().removeIf(entry -> {
            Charge charge = entry.getValue();
            if (charge.elapsed() < durationOf(charge.kind())) {
                return false;
            }

            ServerPlayerEntity player = server.getPlayerManager().getPlayer(entry.getKey());
            if (player != null) {
                if (charge.kind() == MorphNetworking.ILLUSION_FUSE) fuses.add(player);
                else if (charge.kind() == MorphNetworking.ILLUSION_SHOOTING) shots.add(player);
                else digs.add(player);
            }
            return true;
        });

        // Resolved outside the iteration: these can route back through cancelCharge — pop() clears
        // the morph — and would otherwise mutate the map we are walking.
        fuses.forEach(MorphIllusions::pop);
        shots.forEach(MorphIllusions::releaseFireball);
        digs.forEach(MorphIllusions::finishSniffing);
    }

    private static void pop(ServerPlayerEntity player) {
        ServerWorld world = (ServerWorld) player.getWorld();
        double x = player.getX();
        double y = player.getBodyY(0.5D);
        double z = player.getZ();

        MorphManager.clear(player);

        world.playSound(null, x, y, z, SoundEvents.ENTITY_GENERIC_EXPLODE,
                SoundCategory.HOSTILE, 4.0F, (1.0F + (world.getRandom().nextFloat() - 0.5F) * 0.2F));
        world.spawnParticles(ParticleTypes.EXPLOSION_EMITTER, x, y, z, 1, 0.0D, 0.0D, 0.0D, 0.0D);

        // The shake is what sells it — an explosion you only hear is easy to second-guess.
        CataclysmScreenShakePacket.send(world, BlockPos.ofFloored(x, y, z),
                FAKE_BLAST_RADIUS, FAKE_BLAST_SHAKE, FAKE_BLAST_SHAKE_TICKS);
    }

    // -------------------------------------------------------------------------
    // Ghast: a real fireball with nothing in it
    // -------------------------------------------------------------------------

    /**
     * Lets go of the fireball at the end of the wind-up.
     *
     * <p><b>Where it comes from matters.</b> A ghast is four blocks across, so anything spawned a
     * block and a half ahead starts <em>inside</em> its own body and fizzles on the spot. The launch
     * point is therefore cleared from the form's own half-width, which generalises to any bulky
     * form rather than being a number tuned for ghasts.</p>
     *
     * <p>It also drops below eye level, because a ghast's mouth is below its eyes and firing from
     * the camera height reads as shooting out of its forehead.</p>
     */
    private static void releaseFireball(ServerPlayerEntity player) {
        ServerWorld world = (ServerWorld) player.getWorld();
        Vec3d look = player.getRotationVec(1.0F);

        MorphNetworking.broadcastIllusion(player, MorphNetworking.ILLUSION_SHOOTING, false);

        // Explosion power zero as well as the cancelled impact: belt and braces, so this stays inert
        // even if something else ever drives the vanilla collision path.
        FireballEntity fireball = new FireballEntity(world, player, look.x, look.y, look.z, 0);
        ((IllusionProjectile) fireball).cataclysm$setIllusion(true);

        double clearance = player.getWidth() * 0.5D + MUZZLE_CLEARANCE;
        double mouthY = player.getEyeY() - player.getHeight() * MOUTH_DROP_RATIO;

        fireball.setPosition(
                player.getX() + look.x * clearance,
                mouthY + look.y * clearance,
                player.getZ() + look.z * clearance);

        world.spawnEntity(fireball);
        world.playSoundFromEntity(null, player, SoundEvents.ENTITY_GHAST_SHOOT,
                SoundCategory.HOSTILE, 3.0F, 1.0F);
    }

    // -------------------------------------------------------------------------
    // Chicken: an egg you can't have
    // -------------------------------------------------------------------------

    /**
     * Lays an egg that looks entirely real and is worth nothing.
     *
     * <p>It cannot be picked up and it is gone in a minute. Both are the same joke as everything
     * else here — the prize is watching somebody sprint across a field for it.</p>
     *
     * <p>The lifetime is done by <em>ageing the item on creation</em> rather than by tracking it:
     * vanilla despawns dropped items at 6000 ticks, so an egg born {@value #FAKE_EGG_LIFETIME_TICKS}
     * ticks from that limit expires on its own, and keeps doing so across chunk unloads and restarts
     * with nothing left running.</p>
     */
    public static void layEgg(ServerPlayerEntity player) {
        ServerWorld world = (ServerWorld) player.getWorld();

        ItemEntity egg = new ItemEntity(world,
                player.getX(), player.getBodyY(0.5D), player.getZ(),
                new ItemStack(Items.EGG));

        egg.setPickupDelayInfinite();
        ((ItemEntityAgeAccessor) egg).cataclysm$setItemAge(ITEM_DESPAWN_TICKS - FAKE_EGG_LIFETIME_TICKS);
        // Drops at the feet rather than being thrown, so it reads as laid rather than tossed.
        egg.setVelocity(0.0D, -0.05D, 0.0D);

        world.spawnEntity(egg);
        world.playSoundFromEntity(null, player, SoundEvents.ENTITY_CHICKEN_EGG,
                SoundCategory.NEUTRAL, 1.0F, 0.9F + world.getRandom().nextFloat() * 0.2F);
    }

    // -------------------------------------------------------------------------
    // Mounts: the leap
    // -------------------------------------------------------------------------

    /**
     * A horse's bound: <b>up</b>, with whatever run-up it already had carried through.
     *
     * <p>Real rather than an illusion — a jump moves nobody but its owner and hurts nothing, so
     * there is nothing to fake. Grounded only, or the key is a flight button.</p>
     */
    public static void horseJump(ServerPlayerEntity player) {
        if (!player.isOnGround()) {
            return;
        }

        Vec3d velocity = player.getVelocity();
        player.setVelocity(velocity.x, HORSE_JUMP_UP, velocity.z);
        player.velocityModified = true;

        player.getWorld().playSoundFromEntity(null, player, SoundEvents.ENTITY_HORSE_JUMP,
                SoundCategory.NEUTRAL, 0.6F, 1.0F);
    }

    /**
     * A camel's dash: <b>forward</b>, long and low, with only enough lift to clear the ground.
     *
     * <p>Deliberately not the horse's jump with a nudge on the end, which is what one shared "leap"
     * produced. A camel lunges — the distance is the point and the height is incidental — where a
     * horse's bound is the other way round. Same key, two different animals.</p>
     */
    public static void camelDash(ServerPlayerEntity player) {
        if (!player.isOnGround()) {
            return;
        }

        Vec3d look = player.getRotationVec(1.0F);
        double horizontal = Math.sqrt(look.x * look.x + look.z * look.z);
        if (horizontal < 1.0E-4D) {
            return;
        }

        Vec3d velocity = player.getVelocity();
        player.setVelocity(
                velocity.x + look.x / horizontal * CAMEL_DASH_FORWARD,
                CAMEL_DASH_UP,
                velocity.z + look.z / horizontal * CAMEL_DASH_FORWARD);
        player.velocityModified = true;

        player.getWorld().playSoundFromEntity(null, player, SoundEvents.ENTITY_CAMEL_DASH,
                SoundCategory.NEUTRAL, 1.0F, 1.0F);
    }

    // -------------------------------------------------------------------------
    // Llama: spit that lands with no sting
    // -------------------------------------------------------------------------

    /**
     * Spits, as a llama does, and it doesn't hurt.
     *
     * <p>A real {@code LlamaSpitEntity} so the arc and the sound are vanilla's own; only the sting
     * is removed, replaced by a small shove — see {@code LlamaSpitIllusionMixin}. Getting spat on and
     * knocked back a step by something that did no damage is the whole joke.</p>
     */
    public static void spit(ServerPlayerEntity player) {
        ServerWorld world = (ServerWorld) player.getWorld();
        Vec3d look = player.getRotationVec(1.0F);

        LlamaSpitEntity spit = new LlamaSpitEntity(EntityType.LLAMA_SPIT, world);
        ((IllusionProjectile) spit).cataclysm$setIllusion(true);
        spit.setOwner(player);

        double clearance = player.getWidth() * 0.5D + MUZZLE_CLEARANCE;
        spit.setPosition(
                player.getX() + look.x * clearance,
                player.getEyeY() - player.getHeight() * MOUTH_DROP_RATIO + look.y * clearance,
                player.getZ() + look.z * clearance);
        spit.setVelocity(look.x, look.y, look.z, SPIT_SPEED, SPIT_DIVERGENCE);

        world.spawnEntity(spit);
        world.playSoundFromEntity(null, player, SoundEvents.ENTITY_LLAMA_SPIT,
                SoundCategory.NEUTRAL, 1.0F, 1.0F);
    }

    // -------------------------------------------------------------------------
    // The rest of the bestiary
    // -------------------------------------------------------------------------

    /** A rabbit's short springy hop — the same shape as a horse's bound, a third the size. */
    public static void hop(ServerPlayerEntity player) {
        if (!player.isOnGround()) return;

        Vec3d look = player.getRotationVec(1.0F);
        Vec3d velocity = player.getVelocity();
        player.setVelocity(velocity.x + look.x * HOP_FORWARD, HOP_UP, velocity.z + look.z * HOP_FORWARD);
        player.velocityModified = true;

        player.getWorld().playSoundFromEntity(null, player, SoundEvents.ENTITY_RABBIT_JUMP,
                SoundCategory.NEUTRAL, 0.8F, 1.0F);
    }

    /** A goat's charge: flatter and meaner than a camel's dash, and it does not knock anyone over. */
    public static void ram(ServerPlayerEntity player) {
        if (!player.isOnGround()) return;

        Vec3d look = player.getRotationVec(1.0F);
        double horizontal = Math.sqrt(look.x * look.x + look.z * look.z);
        if (horizontal < 1.0E-4D) return;

        Vec3d velocity = player.getVelocity();
        player.setVelocity(
                velocity.x + look.x / horizontal * RAM_FORWARD,
                RAM_UP,
                velocity.z + look.z / horizontal * RAM_FORWARD);
        player.velocityModified = true;

        player.getWorld().playSoundFromEntity(null, player, SoundEvents.ENTITY_GOAT_RAM_IMPACT,
                SoundCategory.NEUTRAL, 1.0F, 1.0F);
    }

    /**
     * Starts a sniffer working: nose down, then digging, then up with something.
     *
     * <p>A sniffer never finds anything instantly — the whole point of the animal is the *search*,
     * and vanilla spends several seconds on it. Popping a seed out the moment the key is pressed
     * threw away the only interesting part, so this joins the fuse and the ghast's wind-up as a
     * telegraph that runs and then resolves. The client walks the proxy through the real animation
     * states while it does; see {@code ClientMorphs}.</p>
     */
    public static void startSniffing(ServerPlayerEntity player) {
        if (CHARGING.containsKey(player.getUuid())) {
            return;
        }

        CHARGING.put(player.getUuid(), new Charge(MorphNetworking.ILLUSION_SNIFFING, 0));
        MorphNetworking.broadcastIllusion(player, MorphNetworking.ILLUSION_SNIFFING, true);

        player.getWorld().playSoundFromEntity(null, player, SoundEvents.ENTITY_SNIFFER_SEARCHING,
                SoundCategory.NEUTRAL, 1.0F, 1.0F);
    }

    /**
     * Turns up a seed, at the nose.
     *
     * <p>Where it appears matters as much as when. Spawning it at the entity position put it under
     * the sniffer's <em>belly</em> — the animal is nearly two blocks long and its head is at the
     * front, so anything produced at its centre comes out of the wrong end. The spawn is pushed
     * forward past the form's own half-width, the same derivation the ghast's muzzle uses, and left
     * at foot height because that is where a nose goes when it digs.</p>
     *
     * <p>The seed itself is as fake as everything else: born old so vanilla despawns it in a minute,
     * and never pickable. A sniffer morph that produced real torchflower seeds would be a farm.</p>
     */
    /**
     * Where the sniffer's nose is: ahead of its <b>head</b>, at ground level.
     *
     * <p>Two wrong references before this one, and it is worth writing down which and why.</p>
     *
     * <ul>
     *   <li><b>The look vector</b> collapses when the player looks down — and anyone watching their
     *       own sniffer dig looks down — taking the horizontal component to zero and dropping the
     *       seed back under the belly.</li>
     *   <li><b>Body yaw</b> is horizontal and survives that, but it is the wrong end of the animal.
     *       A player's body yaw lags their head, and the morph is drawn either with a head that
     *       turns independently or, for headless forms, with its body pointed along the
     *       <em>head</em> yaw — so in both cases the visible snout follows head yaw, not body yaw.</li>
     * </ul>
     *
     * <p>Head yaw is the one value that matches what is drawn, in both cases, and it is horizontal
     * by construction. Pitch is deliberately ignored: a nose digging a hole is on the ground however
     * the player happens to be looking.</p>
     */
    private static Vec3d nosePos(ServerPlayerEntity player) {
        Vec3d forward = Vec3d.fromPolar(0.0F, player.headYaw);
        double reach = player.getWidth() * NOSE_REACH;

        return new Vec3d(
                player.getX() + forward.x * reach,
                player.getY() + 0.1D,
                player.getZ() + forward.z * reach);
    }

    /** Soil thrown up while the sniffer works, taken from whatever it is actually digging in. */
    private static void scatterDirt(ServerPlayerEntity player) {
        ServerWorld world = (ServerWorld) player.getWorld();
        Vec3d nose = nosePos(player);

        BlockPos below = BlockPos.ofFloored(nose.x, player.getY() - 0.2D, nose.z);
        BlockState dug = world.getBlockState(below);
        if (dug.isAir()) {
            return;
        }

        world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, dug),
                nose.x, nose.y, nose.z, 5, 0.18D, 0.02D, 0.18D, 0.12D);
    }

    private static void unearthSeed(ServerPlayerEntity player) {
        ServerWorld world = (ServerWorld) player.getWorld();
        Vec3d nose = nosePos(player);

        ItemEntity seed = new ItemEntity(world, nose.x, nose.y, nose.z,
                new ItemStack(world.getRandom().nextBoolean()
                        ? Items.TORCHFLOWER_SEEDS
                        : Items.PITCHER_POD));

        seed.setPickupDelayInfinite();
        ((ItemEntityAgeAccessor) seed).cataclysm$setItemAge(ITEM_DESPAWN_TICKS - FAKE_EGG_LIFETIME_TICKS);
        // Thrown clear of the hole rather than dribbled out of it.
        seed.setVelocity(
                (world.getRandom().nextDouble() - 0.5D) * 0.08D,
                SEED_POP_UP,
                (world.getRandom().nextDouble() - 0.5D) * 0.08D);

        world.spawnEntity(seed);
        scatterDirt(player);
    }

    /** End of the whole search — the sniffer has finished standing back up. */
    private static void finishSniffing(ServerPlayerEntity player) {
        MorphNetworking.broadcastIllusion(player, MorphNetworking.ILLUSION_SNIFFING, false);
    }

    /**
     * An enderman's teleport, and this one is <b>real</b>.
     *
     * <p>The odd one out: everything else a morph does is theatre, but a teleport that goes nowhere
     * is just a noise, and endermen are the one mob whose whole character is going somewhere. It is
     * bounded instead — {@value #TELEPORT_RANGE} blocks, and only to a spot you can see and that you
     * fit in. Aiming at nothing carries you the full distance along your line of sight.</p>
     *
     * <p>Uses {@code requestTeleport} rather than moving the entity, per changelog #13: a player's
     * position is client-owned, and the server relocating them without saying so leaves the two ends
     * fighting. Both ends get the particles, because an enderman is as much about the place it left
     * as the place it arrived.</p>
     */
    public static void teleport(ServerPlayerEntity player) {
        ServerWorld world = (ServerWorld) player.getWorld();

        HitResult sighted = player.raycast(TELEPORT_RANGE, 1.0F, false);
        Vec3d destination = sighted instanceof BlockHitResult block && sighted.getType() == HitResult.Type.BLOCK
                // Onto the face that was actually looked at, so aiming at a wall puts you beside it
                // and aiming at the ground puts you on top of it.
                ? Vec3d.ofBottomCenter(block.getBlockPos().offset(block.getSide()))
                : sighted.getPos();

        Box landing = player.getDimensions(player.getPose()).getBoxAt(destination);
        if (!world.isSpaceEmpty(player, landing)) {
            world.playSoundFromEntity(null, player, SoundEvents.BLOCK_BEACON_DEACTIVATE,
                    SoundCategory.HOSTILE, 0.4F, 1.8F);
            return;
        }

        spillEnderParticles(world, player, player.getPos());
        player.networkHandler.requestTeleport(destination.x, destination.y, destination.z,
                player.getYaw(), player.getPitch());
        player.onLanding();
        spillEnderParticles(world, player, destination);

        world.playSoundFromEntity(null, player, SoundEvents.ENTITY_ENDERMAN_TELEPORT,
                SoundCategory.HOSTILE, 1.0F, 1.0F);
    }

    private static void spillEnderParticles(ServerWorld world, ServerPlayerEntity player, Vec3d at) {
        world.spawnParticles(ParticleTypes.PORTAL,
                at.x, at.y + player.getHeight() * 0.5D, at.z,
                48, player.getWidth() * 0.5D, player.getHeight() * 0.4D, player.getWidth() * 0.5D, 0.3D);
    }

    /**
     * The dragon's breath: a real fireball, defused.
     *
     * <p>Launched from the head rather than the middle, which for a dragon is a long way forward —
     * the same nose-and-muzzle problem the sniffer and the ghast both had, and the same fix.</p>
     */
    public static void dragonBreath(ServerPlayerEntity player) {
        ServerWorld world = (ServerWorld) player.getWorld();
        Vec3d look = player.getRotationVec(1.0F);

        DragonFireballEntity breath = new DragonFireballEntity(world, player, look.x, look.y, look.z);
        ((IllusionProjectile) breath).cataclysm$setIllusion(true);

        double clearance = player.getWidth() * 0.5D + MUZZLE_CLEARANCE;
        breath.setPosition(
                player.getX() + look.x * clearance,
                player.getEyeY() - player.getHeight() * MOUTH_DROP_RATIO + look.y * clearance,
                player.getZ() + look.z * clearance);

        world.spawnEntity(breath);
        world.playSoundFromEntity(null, player, SoundEvents.ENTITY_ENDER_DRAGON_SHOOT,
                SoundCategory.HOSTILE, 4.0F, 1.0F);
    }

    /** A squid's ink. Blinds nobody; it just looks like the water is ruined. */
    public static void inkCloud(ServerPlayerEntity player) {
        ServerWorld world = (ServerWorld) player.getWorld();

        world.spawnParticles(ParticleTypes.SQUID_INK,
                player.getX(), player.getBodyY(0.5D), player.getZ(),
                40, player.getWidth() * 0.6D, player.getHeight() * 0.4D, player.getWidth() * 0.6D, 0.08D);
        world.playSoundFromEntity(null, player, SoundEvents.ENTITY_SQUID_SQUIRT,
                SoundCategory.NEUTRAL, 1.0F, 1.0F);
    }

    /** A panda's sneeze. */
    public static void sneeze(ServerPlayerEntity player) {
        ServerWorld world = (ServerWorld) player.getWorld();
        Vec3d look = player.getRotationVec(1.0F);

        world.spawnParticles(ParticleTypes.SNEEZE,
                player.getX() + look.x, player.getEyeY() - 0.2D, player.getZ() + look.z,
                12, 0.1D, 0.1D, 0.1D, 0.05D);
        world.playSoundFromEntity(null, player, SoundEvents.ENTITY_PANDA_SNEEZE,
                SoundCategory.NEUTRAL, 1.0F, 1.0F);
    }

    /**
     * A bee's sting: a shove to whoever is in front, and the bee keeps its life.
     *
     * <p>A real sting kills the bee, which would make this a one-use morph and a bad joke. Nobody is
     * hurt and nobody dies — the target simply finds themselves a step further back.</p>
     */
    public static void sting(ServerPlayerEntity player) {
        ServerWorld world = (ServerWorld) player.getWorld();
        Vec3d look = player.getRotationVec(1.0F);
        Vec3d reach = player.getEyePos().add(look.multiply(STING_REACH));

        Box box = new Box(player.getEyePos(), reach).expand(0.6D);
        for (LivingEntity victim : world.getEntitiesByClass(LivingEntity.class, box,
                candidate -> candidate != player && candidate.isAlive())) {
            victim.addVelocity(look.x * STING_SHOVE, STING_SHOVE * 0.6D, look.z * STING_SHOVE);
            victim.velocityModified = true;
        }

        world.playSoundFromEntity(null, player, SoundEvents.ENTITY_BEE_STING,
                SoundCategory.NEUTRAL, 1.0F, 1.0F);
    }

    /**
     * The floor: whatever noise this mob makes.
     *
     * <p>So that no form has a key that does nothing. A bat squeaks, a villager grunts, a wither
     * skeleton rattles — it is not much, but it is always <em>something</em>, and for most of the
     * bestiary being able to make the right noise on demand is the whole point of wearing it.</p>
     */
    public static void speak(ServerPlayerEntity player, SoundEvent voice, float volume) {
        if (voice == null) {
            return;
        }

        player.getWorld().playSoundFromEntity(null, player, voice,
                SoundCategory.NEUTRAL, volume, player.getSoundPitch());
    }

    // -------------------------------------------------------------------------
    // Evoker: fangs with no bite
    // -------------------------------------------------------------------------

    /**
     * Runs a line of fangs out in front, exactly as an evoker does, and they do nothing.
     *
     * <p>The staggered warm-up is what makes it read: they erupt in sequence, so the line visibly
     * races toward whoever is standing in it. See {@code FangsIllusionMixin} for the part where the
     * bite turns out to be a shove.</p>
     */
    public static void conjureFangs(ServerPlayerEntity player) {
        ServerWorld world = (ServerWorld) player.getWorld();

        Vec3d look = player.getRotationVec(1.0F);
        double horizontal = Math.sqrt(look.x * look.x + look.z * look.z);
        if (horizontal < 1.0E-4D) {
            return;
        }

        double stepX = look.x / horizontal;
        double stepZ = look.z / horizontal;
        float yaw = (float) Math.atan2(stepZ, stepX);

        for (int i = 0; i < FANG_COUNT; i++) {
            double distance = FANG_FIRST_STEP + i * FANG_SPACING;
            conjureFang(world, player,
                    player.getX() + stepX * distance,
                    player.getZ() + stepZ * distance,
                    player.getY(), yaw, i);
        }

        world.playSoundFromEntity(null, player, SoundEvents.ENTITY_EVOKER_PREPARE_ATTACK,
                SoundCategory.HOSTILE, 1.0F, 1.0F);
    }

    /**
     * Plants one fang on whatever solid ground is under {@code (x, z)}.
     *
     * <p>Follows vanilla's own search — walk down from the caster's feet looking for a surface, and
     * give up rather than hang a fang in mid-air — so a line running off a ledge stops at the edge
     * instead of marching into the sky.</p>
     */
    private static void conjureFang(ServerWorld world, ServerPlayerEntity owner,
                                    double x, double z, double startY, float yaw, int warmup) {
        BlockPos pos = BlockPos.ofFloored(x, startY + 1.0D, z);
        double surface = 0.0D;
        boolean grounded = false;

        while (pos.getY() >= MathHelper.floor(startY) - FANG_SEARCH_DEPTH) {
            BlockPos below = pos.down();
            if (world.getBlockState(below).isSideSolidFullSquare(world, below, Direction.UP)) {
                if (!world.isAir(pos)) {
                    VoxelShape shape = world.getBlockState(pos).getCollisionShape(world, pos);
                    if (!shape.isEmpty()) {
                        surface = shape.getMax(Direction.Axis.Y);
                    }
                }
                grounded = true;
                break;
            }
            pos = pos.down();
        }

        if (!grounded) {
            return;
        }

        EvokerFangsEntity fang = new EvokerFangsEntity(world, x, pos.getY() + surface, z,
                yaw, warmup, owner);
        ((IllusionProjectile) fang).cataclysm$setIllusion(true);
        world.spawnEntity(fang);
    }
}
