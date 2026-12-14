package parzival.cataclysm.combat.kinetic;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.sorcery.Sorcery;
import parzival.cataclysm.character.build.power.telekinesis.LiftedBlockEntity;
import parzival.cataclysm.character.build.power.telekinesis.Telekinesis;
import parzival.cataclysm.combat.Combo;

/**
 * Kinetic damage (2026-10-22, with telekinesis: "if people land against or get thrown against a wall, not just
 * the elytra but with knockback for example, they take damage; a temporary dent in the wall if thrown hard
 * enough; thrown through a wall if thrown hard enough, and the blocks around it crooked"). Anything living
 * that is moving fast and is stopped dead by a wall (or a ceiling; or the ground, when it was thrown there)
 * is hurt by how fast it was going, whatever sent it: a hit's knockback, a combo's throw, a telekinetic hurl.
 *
 * <ul>
 *   <li><b>The hurt</b> ({@code cataclysm:kinetic}): from {@code minSpeed} (blocks a tick) on, {@code
 *       damagePerSpeed} for each block a tick past it, at most {@code maxDamage}; credited to whoever sent
 *       them flying (the last to knock them back, within {@code launchMemoryTicks}), whose chain it links
 *       ({@link Sorcery#MOVE_KINETIC_IMPACT}) and multiplies.</li>
 *   <li><b>A dent</b>, from {@code dentSpeed}: the blocks the body struck pushed into the wall, tilted, and
 *       round them a ragged patch (wider the harder: {@code dentRadiusMin} to {@code dentRadiusMax}) pushed in
 *       less the further out, each its own way, for {@code dentTicks} ({@link CrookedBlock}), then back. A wall
 *       with more behind it never gives: it is dented the deeper ({@code thickDentDepth}).</li>
 *   <li><b>Through</b>, from {@code breakSpeed}, where the wall is one block thick and nothing struck is harder
 *       than {@code breakHardness}: those blocks knocked out and flung on ahead as blocks of their own
 *       ({@code LiftedBlockEntity}: no drops), the body carrying on through, and a ragged edge round the hole
 *       left crooked for good until someone breaks those blocks and puts them back, a few knocked loose too.</li>
 * </ul>
 *
 * <p>Where it is noticed: {@code EntityKineticMixin}, round every move. The server sees its own mobs stopped;
 * a player moves on their own client, so their client tells the server ({@link #IMPACT}), which takes it only
 * from someone it knows was just sent flying. Launches are told by {@code LivingEntityKineticMixin} (knockback),
 * Sorcery's throws and telekinesis ({@link #launched}).</p>
 */
public final class Kinetics {

    public static final RegistryKey<DamageType> DAMAGE = RegistryKey.of(RegistryKeys.DAMAGE_TYPE, Cataclysm.id("kinetic"));
    /** C2S: your own body stopped dead by something: how fast it was going, and which way the face it hit looks. */
    public static final Identifier IMPACT = Cataclysm.id("kinetic_impact");

    /** Who was last sent flying, by whom, when, and whether it was telekinesis (which makes the ground hurt too). */
    private record Launch(@Nullable UUID by, int at, boolean thrown) {
    }

    private static final Map<UUID, Launch> LAUNCHES = new HashMap<>();
    /** When each body last struck something, so one collision is one hurt. */
    private static final Map<UUID, Integer> LAST_IMPACT = new HashMap<>();
    static int now;

    /** The client's side: whether an entity is your own player, and telling the server of its impacts. Set by the client. */
    public interface ClientImpacts {
        boolean isLocal(Entity entity);

        void impact(double speed, Vec3d normal);
    }

    @Nullable
    public static ClientImpacts clientImpacts;

    private Kinetics() {
    }

    public static void register() {
        load();
        ServerTickEvents.END_SERVER_TICK.register(Kinetics::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            LAUNCHES.clear();
            LAST_IMPACT.clear();
        });
        ServerPlayNetworking.registerGlobalReceiver(IMPACT, (server, player, handler, buf, responseSender) -> {
            double speed = buf.readFloat();
            Vec3d normal = new Vec3d(buf.readFloat(), buf.readFloat(), buf.readFloat());
            server.execute(() -> fromClient(player, speed, normal));
        });
    }

    private static void tick(MinecraftServer server) {
        now = server.getTicks();
        if ((now & 63) == 0) {
            int memory = config.launchMemoryTicks;
            LAUNCHES.values().removeIf(launch -> now - launch.at() > memory + 20);
            LAST_IMPACT.values().removeIf(at -> now - at > 40);
        }
    }

    /**
     * {@code entity} sent flying (knocked back, thrown): remembered, so a wall it meets soon after hurts it,
     * credited to {@code by}. {@code thrown} for telekinesis, after which the ground hurts as walls do.
     */
    public static void launched(LivingEntity entity, @Nullable Entity by, boolean thrown) {
        if (entity.getWorld().isClient()) return;
        Launch was = LAUNCHES.get(entity.getUuid());
        // A knockback after a throw keeps the thrower's credit and the throw.
        if (!thrown && by == null && was != null && now - was.at() <= 2) return;
        LAUNCHES.put(entity.getUuid(), new Launch(by != null ? by.getUuid() : null, now, thrown || (was != null && was.thrown()
                && now - was.at() <= 2)));
    }

    /** Whether {@code entity} was sent flying lately. */
    public static boolean launchedLately(LivingEntity entity) {
        Launch launch = LAUNCHES.get(entity.getUuid());
        return launch != null && now - launch.at() <= config.launchMemoryTicks;
    }

    /**
     * From {@code EntityKineticMixin}, after every move: where it wanted to go and where it got. On the server,
     * a mob stopped dead; on the client, your own player (told to the server).
     */
    public static void moved(Entity entity, MovementType type, Vec3d movement, Vec3d from, Vec3d to) {
        if (type != MovementType.SELF && type != MovementType.PLAYER) return;
        if (!(entity instanceof LivingEntity living) || living.isFallFlying() || living.hasVehicle() || living.isSpectator()) return;
        if (!entity.horizontalCollision && !entity.verticalCollision) return;
        World world = entity.getWorld();
        boolean local = world.isClient() && clientImpacts != null && clientImpacts.isLocal(entity);
        if (world.isClient() ? !local : entity instanceof PlayerEntity) return;
        // Only something sent flying: a horse run into a wall is not hurt by it (your own client cannot tell; the server does).
        if (!local && !launchedLately(living)) return;
        Vec3d moved = to.subtract(from);
        double lostX = 0.0D;
        double lostZ = 0.0D;
        double lostY = 0.0D;
        if (entity.horizontalCollision) {
            lostX = Math.max(0.0D, Math.abs(movement.x) - Math.abs(moved.x));
            lostZ = Math.max(0.0D, Math.abs(movement.z) - Math.abs(moved.z));
        }
        if (entity.verticalCollision) {
            // A ceiling, always; the ground only for something thrown (a fall is a fall).
            // (Your own client cannot know whether you were thrown: it tells, and the server decides.)
            if (movement.y > 0.0D) lostY = Math.max(0.0D, movement.y - moved.y);
            // A plummeting flier strikes at the whole speed it fell at, not what was left of the tick's move once
            // the ground was reached (which could be next to nothing: 2026-12-13, a phantom that never crashed).
            else if (Sorcery.plummeting(living)) lostY = -movement.y;
            else if (world.isClient() || thrownLately(living)) lostY = Math.max(0.0D, moved.y - movement.y);
        }
        double speed = Math.sqrt(lostX * lostX + lostZ * lostZ + lostY * lostY);
        if (speed < config.minSpeed) return;
        Vec3d normal = new Vec3d(-Math.signum(movement.x) * lostX, movement.y > 0.0D ? -lostY : lostY, -Math.signum(movement.z) * lostZ);
        if (normal.lengthSquared() < 1.0E-8D) return;
        normal = normal.normalize();
        if (local) {
            clientImpacts.impact(speed, normal);
            return;
        }
        impact(living, speed, normal);
    }

    private static boolean thrownLately(LivingEntity entity) {
        Launch launch = LAUNCHES.get(entity.getUuid());
        return launch != null && launch.thrown() && now - launch.at() <= config.launchMemoryTicks;
    }

    /** {@link #IMPACT}: taken only from someone the server knows was sent flying lately, and no faster than anything can go. */
    private static void fromClient(ServerPlayerEntity player, double speed, Vec3d normal) {
        if (!player.isAlive() || player.isSpectator() || !launchedLately(player)) return;
        if (!Double.isFinite(speed) || normal.lengthSquared() < 0.25D || normal.lengthSquared() > 4.0D) return;
        // The ground hurts only someone thrown at it.
        if (normal.y > 0.5D && !thrownLately(player)) return;
        impact(player, Math.min(speed, config.maxClientSpeed), normal.normalize());
    }

    /**
     * {@code entity} stopped dead at {@code speed} (blocks a tick) by a face looking along {@code normal}: hurt,
     * the sound and the dust of it, the thrower's chain linked, and the wall dented or gone through.
     */
    public static void impact(LivingEntity entity, double speed, Vec3d normal) {
        if (!(entity.getWorld() instanceof ServerWorld world) || speed < config.minSpeed) return;
        Integer last = LAST_IMPACT.get(entity.getUuid());
        if (last != null && now - last < 6) return;
        LAST_IMPACT.put(entity.getUuid(), now);
        Launch launch = LAUNCHES.get(entity.getUuid());
        Entity by = launch != null && launch.by() != null && now - launch.at() <= config.launchMemoryTicks
                ? world.getEntity(launch.by()) : null;
        if (by == entity) by = null;

        // A flier a stun knocked out of the air, crashing (known before the stun is shattered, below).
        boolean crash = Sorcery.plummeting(entity);
        float hurt = (float) Math.min(config.maxDamage, (speed - config.minSpeed) * config.damagePerSpeed);
        Combo.Chain chain = by instanceof ServerPlayerEntity player ? Combo.chainOf(player) : null;
        if (chain != null) hurt *= Combo.multiplier(chain, Combo.most(chain));
        // Paralysed by a stun blast: shattered against it, as a hit shatters them, and as much harder.
        if (Sorcery.shatterAgainst(entity)) hurt *= Sorcery.shatterBonus();
        Vec3d at = entity.getBoundingBox().getCenter().subtract(normal.multiply(entity.getWidth() * 0.5D + 0.2D));
        boolean landed = hurt > 0.0F && entity.damage(source(world, by), hurt);

        BlockState struck = world.getBlockState(BlockPos.ofFloored(at.subtract(normal.multiply(0.2D))));
        if (!struck.isAir()) {
            world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, struck), at.x, at.y, at.z,
                    12 + (int) (speed * 10.0D), 0.35D, 0.35D, 0.35D, 0.15D);
        }
        world.spawnParticles(ParticleTypes.POOF, at.x, at.y, at.z, 4 + (int) (speed * 3.0D), 0.25D, 0.25D, 0.25D, 0.04D);
        float loud = (float) MathHelper.clamp(speed / 2.0D, 0.4D, 1.6D);
        world.playSound(null, at.x, at.y, at.z, KineticSounds.IMPACT, SoundCategory.PLAYERS, loud, 1.15F - 0.15F * loud);
        world.playSound(null, at.x, at.y, at.z, entity.getFallSounds().big(), SoundCategory.PLAYERS, 1.0F, 0.8F);

        if (landed && by instanceof ServerPlayerEntity player && chain != null) {
            if (Combo.link(chain, Sorcery.MOVE_KINETIC_IMPACT, entity)) Combo.told(player, chain, Combo.CHAIN_LINK, Sorcery.MOVE_KINETIC_IMPACT, hurt);
        }
        terrain(world, entity, normal, speed, by);
        if (crash) Sorcery.crashed(entity, by, speed, normal, at);
        // Filled with power by a bolt: it goes off.
        Telekinesis.impacted(entity);
    }

    /** The kinetic damage source: from whoever sent them, or from nothing. */
    public static DamageSource source(World world, @Nullable Entity by) {
        return new DamageSource(world.getRegistryManager().get(RegistryKeys.DAMAGE_TYPE).entryOf(DAMAGE), null, by);
    }

    // -------------------------------------------------------------------------
    // The wall
    // -------------------------------------------------------------------------

    /**
     * What {@code entity} did to what it struck at {@code speed}: the blocks it struck (at its feet and at its
     * head, on the side it struck) dented, or broken through with the ring round the hole crooked for good.
     */
    public static void terrain(ServerWorld world, Entity entity, Vec3d normal, double speed, @Nullable Entity by) {
        if (!config.terrain || speed < config.dentSpeed) return;
        Direction face = Direction.getFacing(normal.x, normal.y, normal.z);
        Box box = entity.getBoundingBox();
        Vec3d centre = box.getCenter();
        List<BlockPos> struck = new ArrayList<>();
        if (face.getAxis() == Direction.Axis.Y) {
            double y = face == Direction.UP ? box.minY - 0.3D : box.maxY + 0.3D;
            struck.add(BlockPos.ofFloored(centre.x, y, centre.z));
        } else {
            double reach = entity.getWidth() * 0.5D + 0.35D;
            for (double y = box.minY + 0.3D; y < box.maxY; y += 0.9D) {
                Vec3d point = new Vec3d(centre.x, y, centre.z).add(-face.getOffsetX() * reach, 0.0D, -face.getOffsetZ() * reach);
                BlockPos pos = BlockPos.ofFloored(point);
                if (!struck.contains(pos)) struck.add(pos);
            }
        }
        struck.removeIf(pos -> !CrookedBlock.crookable(world, pos));
        if (struck.isEmpty()) return;

        Vec3d into = new Vec3d(-face.getOffsetX(), -face.getOffsetY(), -face.getOffsetZ());
        Random random = world.random;
        // Through only where the wall is one block thick and nothing struck is too hard: a wall with more behind
        // it takes the blow and is dented the deeper (2026-10-23: "for a double block thick surface the surface
        // blocks shouldn't break but just be dented in more, which is realistic").
        boolean through = speed >= config.breakSpeed;
        boolean thick = false;
        for (BlockPos pos : struck) {
            if (world.getBlockState(pos).getHardness(world, pos) > config.breakHardness) through = false;
            if (solid(world, pos.offset(face.getOpposite()))) thick = true;
        }
        if (through && !thick) {
            breakThrough(world, entity, struck, face, into, speed, by, random);
            return;
        }
        double most = thick ? config.thickDentDepth : 0.35D;
        double depth = MathHelper.clamp((speed - config.dentSpeed) * 0.25D + 0.12D + (thick && speed >= config.breakSpeed ? 0.12D : 0.0D),
                0.12D, most);
        double radius = MathHelper.clamp(config.dentRadiusMin + (speed - config.dentSpeed) * 0.9D + (thick ? 0.6D : 0.0D),
                config.dentRadiusMin, config.dentRadiusMax);
        long until = world.getTime() + config.dentTicks;
        for (BlockPos pos : struck) {
            CrookedBlock.crook(world, pos, into.multiply(depth * (0.85D + 0.3D * random.nextDouble())), 4.0F + 4.0F * random.nextFloat(), until);
        }
        // Round them, in the wall's face: the nearer pushed in the further and tilted the more, each its own way;
        // ragged, not every block taken (2026-10-23: "make the block pattern a bit more random").
        Set<BlockPos> done = new HashSet<>(struck);
        for (BlockPos middle : struck) {
            int reach = MathHelper.ceil(radius);
            for (int a = -reach; a <= reach; a++) {
                for (int b = -reach; b <= reach; b++) {
                    BlockPos pos = across(middle, face, a, b);
                    if (done.contains(pos)) continue;
                    double distance = Math.sqrt(a * a + b * b) + (random.nextDouble() - 0.5D) * 0.7D;
                    if (distance > radius) continue;
                    double near = 1.0D - distance / radius;
                    if (random.nextDouble() > 0.3D + 0.7D * near || !CrookedBlock.crookable(world, pos) || solid(world, pos.offset(face))) continue;
                    done.add(pos);
                    Vec3d sideways = across(Vec3d.ZERO, face, random.nextDouble() - 0.5D, random.nextDouble() - 0.5D).multiply(0.05D * near);
                    CrookedBlock.crook(world, pos, into.multiply(depth * near * (0.35D + 0.65D * random.nextDouble())).add(sideways),
                            1.5F + 6.0F * (float) near * random.nextFloat(), until);
                }
            }
        }
    }

    /**
     * Gone through: the blocks struck knocked out and flung on ahead as blocks of their own (2026-10-23: "instead of
     * the blocks dropping, have them become those physics blocks"), the body carried on after them, and round the
     * hole a ragged edge left crooked for good, a few of its blocks knocked loose and flung on too.
     */
    private static void breakThrough(ServerWorld world, Entity entity, List<BlockPos> struck, Direction face, Vec3d into, double speed,
                                     @Nullable Entity by, Random random) {
        Config config = config();
        for (BlockPos pos : struck) knockOut(world, pos, into, speed * (0.45D + 0.25D * random.nextDouble()), by, entity, random);
        // On through it, the faster the more.
        entity.setVelocity(entity.getVelocity().add(into.multiply(speed * 0.6D)));
        entity.velocityModified = true;
        Vec3d centre = entity.getBoundingBox().getCenter();
        world.playSound(null, centre.x, centre.y, centre.z, SoundEvents.ENTITY_GENERIC_EXPLODE, SoundCategory.BLOCKS, 0.8F, 1.3F);
        double radius = MathHelper.clamp(config.holeRadiusMin + (speed - config.breakSpeed) * 0.8D, config.holeRadiusMin, config.holeRadiusMax);
        Set<BlockPos> done = new HashSet<>(struck);
        for (BlockPos hole : struck) {
            int reach = MathHelper.ceil(radius);
            for (int a = -reach; a <= reach; a++) {
                for (int b = -reach; b <= reach; b++) {
                    BlockPos pos = across(hole, face, a, b);
                    if (done.contains(pos)) continue;
                    double distance = Math.sqrt(a * a + b * b) + (random.nextDouble() - 0.5D) * 0.8D;
                    if (distance > radius) continue;
                    double near = 1.0D - distance / radius;
                    if (random.nextDouble() > 0.35D + 0.65D * near || !CrookedBlock.crookable(world, pos)) continue;
                    done.add(pos);
                    if (distance < 1.7D && random.nextFloat() < config.looseChance * (float) near * 3.0F
                            && world.getBlockState(pos).getHardness(world, pos) <= config.breakHardness) {
                        knockOut(world, pos, into, speed * 0.3D, by, entity, random);
                        continue;
                    }
                    Vec3d outward = Vec3d.ofCenter(pos).subtract(Vec3d.ofCenter(hole)).normalize();
                    Vec3d offset = into.multiply((0.06D + 0.14D * near) * (0.5D + random.nextDouble())).add(outward.multiply(0.07D * random.nextDouble()));
                    CrookedBlock.crook(world, pos, offset, 3.0F + 9.0F * (float) near * random.nextFloat(), -1L);
                }
            }
        }
    }

    /** The block at {@code pos} knocked out of the wall, with the crack of it, flying on along {@code into}. */
    private static void knockOut(ServerWorld world, BlockPos pos, Vec3d into, double speed, @Nullable Entity by, Entity breaker,
                                 Random random) {
        BlockState state = world.getBlockState(pos);
        if (state.isAir()) return;
        world.syncWorldEvent(2001, pos, Block.getRawIdFromState(state));
        world.removeBlock(pos, false);
        Vec3d spread = new Vec3d(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).multiply(0.12D);
        LiftedBlockEntity.debris(world, pos, state, into.multiply(speed).add(spread).add(0.0D, 0.12D, 0.0D), by, breaker);
    }

    /** {@code pos} moved {@code a} and {@code b} along the wall's own face (across {@code face}). */
    private static BlockPos across(BlockPos pos, Direction face, int a, int b) {
        return switch (face.getAxis()) {
            case X -> pos.add(0, a, b);
            case Y -> pos.add(a, 0, b);
            case Z -> pos.add(a, b, 0);
        };
    }

    private static Vec3d across(Vec3d at, Direction face, double a, double b) {
        return switch (face.getAxis()) {
            case X -> at.add(0.0D, a, b);
            case Y -> at.add(a, 0.0D, b);
            case Z -> at.add(a, b, 0.0D);
        };
    }

    /** A whole solid block there: wall, not air or a plant or a pane. */
    private static boolean solid(ServerWorld world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        return !state.isAir() && state.isFullCube(world, pos);
    }

    // -------------------------------------------------------------------------
    // Configuration: config/cataclysm/kinetics.json
    // -------------------------------------------------------------------------

    public static final class Config {
        /** 1 was the first; 2 (2026-10-23) dents wider and ragged, thick walls never through, debris. An older file is replaced. */
        public static final int VERSION = 2;
        public int version = VERSION;
        /** From how fast (blocks a tick) a body stopped dead is hurt, how much for each block a tick past that, and at most. */
        public double minSpeed = 0.6D;
        public double damagePerSpeed = 7.0D;
        public double maxDamage = 24.0D;
        /** How long after being sent flying a wall still hurts, and whose it is. */
        public int launchMemoryTicks = 40;
        /** The fastest a client may say its player struck something. */
        public double maxClientSpeed = 5.0D;
        /** Whether the walls take it at all; from how fast a dent, for how long; from how fast through, and through how hard. */
        public boolean terrain = true;
        public double dentSpeed = 1.1D;
        public int dentTicks = 160;
        public double breakSpeed = 2.1D;
        public float breakHardness = 3.0F;
        /** The hardest block that can be dented or left crooked (obsidian is 50). */
        public float crookHardness = 50.0F;
        /**
         * How far round a dent the wall gives (blocks, the least and the most, more the harder it was struck), and
         * round a hole broken through; how deep a wall with more behind it is dented at most (it never gives);
         * how likely a block at a hole's edge is knocked loose and flung on too.
         */
        public double dentRadiusMin = 1.3D;
        public double dentRadiusMax = 3.4D;
        public double holeRadiusMin = 1.6D;
        public double holeRadiusMax = 3.2D;
        public double thickDentDepth = 0.5D;
        public float looseChance = 0.1F;
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Config config = new Config();

    public static Config config() {
        return config;
    }

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("cataclysm").resolve("kinetics.json");
    }

    public static void load() {
        Path path = path();
        Config loaded = null;
        if (Files.exists(path)) {
            try (Reader reader = Files.newBufferedReader(path)) {
                loaded = GSON.fromJson(reader, Config.class);
            } catch (Exception e) {
                Cataclysm.LOGGER.warn("Couldn't read {}, using the defaults", path, e);
            }
        }
        config = loaded != null && loaded.version >= Config.VERSION ? loaded : new Config();
        config.version = Config.VERSION;
        try {
            Files.createDirectories(path.getParent());
            try (Writer writer = Files.newBufferedWriter(path)) {
                GSON.toJson(config, writer);
            }
        } catch (Exception e) {
            Cataclysm.LOGGER.warn("Couldn't write {}", path, e);
        }
    }
}
