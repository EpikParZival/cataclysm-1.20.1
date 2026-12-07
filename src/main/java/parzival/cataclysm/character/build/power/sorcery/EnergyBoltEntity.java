package parzival.cataclysm.character.build.power.sorcery;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.index.CataclysmEntities;

/**
 * Sorcery's blasts, both kinds: the bolt (X) and the stun blast (Z). Fast, glowing shots in their
 * caster's colours; both bow out of line as they fly and come back in to where they were aimed, never
 * into a wall on the way ({@link #bend}).
 *
 * <p>What they look like is all the client's ({@code SorceryVisuals}): the bolt a spinning cube with a
 * trail, shrinking as it flies until it is gone; the stun blast a spinning ring of pixels with lightning
 * across it.</p>
 *
 * <p>A bolt, charged, is bigger and bursts where it lands, hurting and throwing back whatever is close,
 * c th no damage to blocks; thrown with a swing it is faster, hits harder and throws what it hits back (its
 * momentum, 0 to 1). It does less the further it has gone; one that lands on nothing makes its caster wait
 * longer for the next ({@link Sorcery#missed}). A stun blast is small and hard to land, and paralyses what
 * it hits ({@link Sorcery#stun}). Either, meeting another blast or any other projectile in the air, goes off
 * with it like a firework; two stun blasts fired close together by two casters draw together as they pass
 * and become a clash ({@link Sorcery#collide}), and a stun blast thrown into a clash joins its caster to it
 * ({@link Sorcery#intoClash}). A bolt and a stun blast thrown together by one caster are a pair
 * ({@link #pair}): mirrored bows to the same point, where they go off as a firework that hurts
 * ({@link Sorcery#firework}). A parry turns either round, and so does a bubble; it becomes the defender's,
 * in their colours. Never saved.</p>
 */
public class EnergyBoltEntity extends ProjectileEntity {

    public static final int KIND_BOLT = 0;
    public static final int KIND_STUN = 1;

    private static final TrackedData<Float> CHARGE =
            DataTracker.registerData(EnergyBoltEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Integer> COLOUR =
            DataTracker.registerData(EnergyBoltEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> COLOUR_2 =
            DataTracker.registerData(EnergyBoltEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Float> MOMENTUM =
            DataTracker.registerData(EnergyBoltEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Integer> KIND =
            DataTracker.registerData(EnergyBoltEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> LIFE_TICKS =
            DataTracker.registerData(EnergyBoltEntity.class, TrackedDataHandlerRegistry.INTEGER);

    private static final EntityDimensions STUN_SIZE = EntityDimensions.fixed(0.15F, 0.15F);
    /** A pair's half waits this long at most at the meeting point for the other. */
    private static final int PAIR_WAIT_TICKS = 15;

    private float damage;
    private float burst;
    private float knockback;
    private int life;
    /** The server tick it was fired, for whether two stun blasts were fired close enough together to clash. */
    private int bornAt;
    /** Which of the chain's moves it is ({@code Sorcery.MOVE_}), -1 for the plain one of its kind. */
    private byte move = -1;
    /**
     * Its curve, server side ({@link #bend}): where it set out, the line to where it was aimed and how long
     * that is, which way and how far it bows out at the middle, how far it goes a tick and how far along the
     * line it has got. No start: straight on as it goes.
     */
    @Nullable
    private Vec3d curveFrom;
    private Vec3d curveLine = Vec3d.ZERO;
    private double curveLength;
    private Vec3d curveBow = Vec3d.ZERO;
    private double curveSpeed;
    private double curveAlong;
    /** The other half of a firework pair ({@link #pair}); and, got to the meeting point first, until when it waits there. */
    @Nullable
    private EnergyBoltEntity partner;
    private int waitUntil = -1;
    /** Whether it touched anything living, or its burst did; and whether a parry or a bubble sent it back. */
    private boolean struck;
    private boolean deflected;
    @Nullable private net.minecraft.entity.mob.IllusionerEntity aimedCaptain;
    @Nullable EnergyBoltEntity captainCounterTarget;
    boolean commandedCaptainCounter;

    public EnergyBoltEntity(EntityType<? extends EnergyBoltEntity> type, World world) {
        super(type, world);
    }

    /**
     * Fires one from {@code caster}'s eyes along their look, up to {@code spreadDegrees} off it.
     * {@code knockback} is how far, beyond what the damage does, it throws what it hits along its flight;
     * {@code lifeTicks} how long until it has faded.
     */
    static EnergyBoltEntity fire(LivingEntity caster, int kind, float charge, float momentum, Sorcery.Palette palette, float damage,
                                 float burst, float knockback, float speed, int lifeTicks, float spreadDegrees) {
        EnergyBoltEntity bolt = new EnergyBoltEntity(CataclysmEntities.ENERGY_BOLT, caster.getWorld());
        bolt.setOwner(caster);
        bolt.damage = damage;
        bolt.burst = burst;
        bolt.knockback = knockback;
        bolt.bornAt = Sorcery.now;
        bolt.dataTracker.set(KIND, kind);
        bolt.dataTracker.set(LIFE_TICKS, lifeTicks);
        bolt.dataTracker.set(CHARGE, charge);
        bolt.dataTracker.set(COLOUR, palette.primary());
        bolt.dataTracker.set(COLOUR_2, palette.secondary());
        bolt.dataTracker.set(MOMENTUM, momentum);
        bolt.calculateDimensions();
        Vec3d look = caster.getRotationVec(1.0F);
        if (spreadDegrees > 0.0F) {
            float spread = spreadDegrees * MathHelper.RADIANS_PER_DEGREE;
            look = look.rotateX((float) caster.getRandom().nextGaussian() * spread * 0.5F)
                    .rotateY((float) caster.getRandom().nextGaussian() * spread * 0.5F);
        }
        Vec3d start = caster.getEyePos().add(look.multiply(0.6D)).add(0.0D, -0.15D, 0.0D);
        bolt.setPosition(start);
        bolt.setVelocity(look.multiply(speed));
        if (Sorcery.config().boltCurve) bolt.bend(caster, start, look, speed, lifeTicks, momentum);
        // A little flight spread should not hide a clearly aimed challenge from the captain.
        if(kind==KIND_STUN && caster instanceof ServerPlayerEntity && bolt.aimedCaptain==null)
            bolt.aimed(caster,caster.getRotationVec(1),Math.min(96,speed*lifeTicks));
        ProjectileUtil.setRotationFromVelocity(bolt, 1.0F);
        caster.getWorld().spawnEntity(bolt);
        return bolt;
    }

    /**
     * A curve for a blast's flight (2026-10-21, asked for; the stun blast's too since, asked for, flatter): it
     * still arrives where it was aimed (the first block or body along the aim, or as far as it goes), bowing
     * out of line on the way by up to {@code boltCurveShare} of the distance ({@code boltCurveMax} at most,
     * less the harder it was swung), any way round. A bow that would take it into a wall before it gets there
     * is turned another way, then halved; if none is clear it goes straight, so it glides past walls and
     * never touches one. Two stun blasts that would clash find each other anyway ({@link #seek}).
     */
    private void bend(LivingEntity caster, Vec3d start, Vec3d look, float speed, int lifeTicks, float momentum) {
        Sorcery.Config config = Sorcery.config();
        World world = getWorld();
        double range = Math.min(96.0D, speed * (double) lifeTicks);
        Vec3d target = aimed(caster, look, range);
        Vec3d along = target.subtract(start);
        double length = along.length();
        if (length < 4.0D) return;
        Vec3d line = along.multiply(1.0D / length);
        Vec3d side = sideOf(line);
        Vec3d up = side.crossProduct(line).normalize();
        boolean stun = kind() == KIND_STUN;
        double share = stun ? config.stunCurveShare : config.boltCurveShare;
        double most = stun ? config.stunCurveMax : config.boltCurveMax;
        double size = Math.min(most, length * share) * (0.55D + 0.45D * this.random.nextDouble()) * (1.0D - 0.5D * momentum);
        double angle = this.random.nextDouble() * Math.PI * 2.0D;
        for (int attempt = 0; attempt < 8; attempt++) {
            double turned = angle + attempt * Math.PI * 0.5D + (attempt >= 4 ? Math.PI * 0.25D : 0.0D);
            Vec3d bow = side.multiply(Math.cos(turned)).add(up.multiply(Math.sin(turned))).multiply(attempt >= 4 ? size * 0.5D : size);
            if (clear(world, caster, start, line, length, bow, target)) {
                curve(start, target, bow, speed);
                return;
            }
        }
    }

    /** Where {@code caster} aims, along {@code look}: the first block or body, or as far as {@code range}. */
    private Vec3d aimed(LivingEntity caster, Vec3d look, double range) {
        Vec3d eye = caster.getEyePos();
        Vec3d far = eye.add(look.multiply(range));
        BlockHitResult block = getWorld().raycast(new RaycastContext(eye, far, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, caster));
        Vec3d target = block.getType() == HitResult.Type.MISS ? far : block.getPos();
        EntityHitResult body = ProjectileUtil.raycast(caster, eye, target, new Box(eye, target).expand(1.0D),
                entity -> !entity.isSpectator() && entity.canHit() && entity != caster && !(entity instanceof EnergyBoltEntity),
                range * range);
        if (body != null) {
            target = body.getEntity().getBoundingBox().getCenter();
            if(kind()==KIND_STUN && caster instanceof ServerPlayerEntity && body.getEntity() instanceof net.minecraft.entity.mob.IllusionerEntity illusioner
                    && IllusionerCounterClash.captain(illusioner))aimedCaptain=illusioner;
        }
        return target;
    }

    /** Level and square to {@code line}; for a line straight up or down, along x. */
    private static Vec3d sideOf(Vec3d line) {
        Vec3d side = line.crossProduct(new Vec3d(0.0D, 1.0D, 0.0D));
        if (side.lengthSquared() < 1.0E-4D) side = line.crossProduct(new Vec3d(1.0D, 0.0D, 0.0D));
        return side.normalize();
    }

    /** On a curve from {@code start} to {@code target}, bowed by {@code bow} at the middle, {@code speed} a tick. */
    private void curve(Vec3d start, Vec3d target, Vec3d bow, double speed) {
        Vec3d along = target.subtract(start);
        double length = Math.max(1.0E-3D, along.length());
        this.curveFrom = start;
        this.curveLine = along.multiply(1.0D / length);
        this.curveLength = length;
        this.curveBow = bow;
        this.curveSpeed = speed;
        this.curveAlong = 0.0D;
        setVelocity(curvePoint(Math.min(speed, length)).subtract(start));
    }

    /** Where the curve is {@code along} blocks down its line. */
    private Vec3d curvePoint(double along) {
        double bowed = Math.sin(Math.PI * MathHelper.clamp(along / this.curveLength, 0.0D, 1.0D));
        return this.curveFrom.add(this.curveLine.multiply(along)).add(this.curveBow.multiply(bowed));
    }

    /** Where the curve ends, or null for none. */
    @Nullable
    private Vec3d curveEnd() {
        return this.curveFrom == null ? null : this.curveFrom.add(this.curveLine.multiply(this.curveLength));
    }

    /** How far along its curve it is, 0 to 1; 1 for none. */
    private double progress() {
        return this.curveFrom == null ? 1.0D : MathHelper.clamp(this.curveAlong / Math.max(1.0E-3D, this.curveLength), 0.0D, 1.0D);
    }

    /** Whether a curve bowed by {@code bow} gets all the way to {@code target} without meeting a block first. */
    private boolean clear(World world, LivingEntity caster, Vec3d start, Vec3d line, double length, Vec3d bow, Vec3d target) {
        Vec3d last = start;
        for (int i = 1; i <= 12; i++) {
            double along = length * i / 12.0D;
            Vec3d next = start.add(line.multiply(along)).add(bow.multiply(Math.sin(Math.PI * i / 12.0D)));
            BlockHitResult hit = world.raycast(new RaycastContext(last, next, RaycastContext.ShapeType.COLLIDER,
                    RaycastContext.FluidHandling.NONE, caster));
            if (hit.getType() != HitResult.Type.MISS && hit.getPos().distanceTo(target) > 0.75D) return false;
            last = next;
        }
        return true;
    }

    /**
     * A bolt and a stun blast thrown together by {@code caster} (2026-10-21: "throw an energy blast and a
     * stun blast at the exact same time, in the air it's like a nice firework"): both set off again from where
     * they are on mirrored bows, one each side, to where the bolt was going (no further than
     * {@code fireworkRange}), the stun blast as fast as it must be to get there at the same moment. There
     * they meet and go off together ({@link Sorcery#firework}); first there, either waits a moment for the
     * other.
     */
    static void pair(EnergyBoltEntity bolt, EnergyBoltEntity stun, LivingEntity caster) {
        Sorcery.Config config = Sorcery.config();
        World world = bolt.getWorld();
        Vec3d eye = caster.getEyePos();
        Vec3d target = bolt.curveEnd();
        if (target == null) {
            Vec3d heading = bolt.getVelocity().lengthSquared() > 1.0E-6D ? bolt.getVelocity().normalize() : caster.getRotationVec(1.0F);
            target = bolt.aimed(caster, heading, config.fireworkRange);
        }
        Vec3d out = target.subtract(eye);
        if (out.length() > config.fireworkRange) target = eye.add(out.normalize().multiply(config.fireworkRange));
        bolt.partner = stun;
        stun.partner = bolt;
        Vec3d boltLine = target.subtract(bolt.getPos());
        Vec3d stunLine = target.subtract(stun.getPos());
        double boltLength = boltLine.length();
        if (boltLength < 1.5D || stunLine.length() < 1.5D) {
            // Right in front of them: off at once.
            Sorcery.firework(bolt, stun, bolt.getPos().lerp(stun.getPos(), 0.5D));
            return;
        }
        Vec3d line = boltLine.multiply(1.0D / boltLength);
        Vec3d side = sideOf(line);
        Vec3d up = side.crossProduct(line).normalize();
        double size = Math.min(config.fireworkBow, boltLength * 0.25D);
        Vec3d[] tries = {side.multiply(size), up.multiply(size), side.multiply(size * 0.5D), up.multiply(size * 0.5D), Vec3d.ZERO};
        Vec3d bow = Vec3d.ZERO;
        for (Vec3d each : tries) {
            if (bolt.clear(world, caster, bolt.getPos(), line, boltLength, each, target)
                    && stun.clear(world, caster, stun.getPos(), stunLine.normalize(), stunLine.length(), each.negate(), target)) {
                bow = each;
                break;
            }
        }
        double speed = bolt.curveFrom != null ? bolt.curveSpeed : bolt.getVelocity().length();
        speed = Math.max(0.3D, speed);
        double ticks = Math.max(1.0D, boltLength / speed);
        bolt.curve(bolt.getPos(), target, bow, speed);
        stun.curve(stun.getPos(), target, bow.negate(), MathHelper.clamp(stunLine.length() / ticks, 0.3D, 3.9D));
        // Long enough to get there and wait, and no shorter than they had.
        int needed = (int) Math.ceil(ticks) + PAIR_WAIT_TICKS + 4;
        for (EnergyBoltEntity half : new EnergyBoltEntity[] {bolt, stun}) {
            half.dataTracker.set(LIFE_TICKS, Math.max(half.lifeTicks(), half.life + needed));
            half.velocityModified = true;
        }
    }

    /** Whether it is half of a firework pair whose other half is still flying. */
    boolean paired() {
        return this.partner != null && !this.partner.isRemoved();
    }

    @Nullable
    EnergyBoltEntity partner() {
        return paired() ? this.partner : null;
    }

    /** No longer half of a pair: the other half was turned, or is gone. */
    private void unpair() {
        if (this.partner != null && this.partner.partner == this) this.partner.partner = null;
        this.partner = null;
        this.waitUntil = -1;
    }

    /** Which of the chain's moves it is: a bolt, a stun blast, or one thrown after steps on the air. */
    byte move() {
        return this.move >= 0 ? this.move : kind() == KIND_STUN ? Sorcery.MOVE_STUN : Sorcery.MOVE_BOLT;
    }

    void setMove(byte move) {
        this.move = move;
    }

    public int kind() {
        return this.dataTracker.get(KIND);
    }

    public float charge() {
        return this.dataTracker.get(CHARGE);
    }

    public int colour() {
        return this.dataTracker.get(COLOUR);
    }

    public int colour2() {
        return this.dataTracker.get(COLOUR_2);
    }

    /** How hard it was thrown, 0 (with the view still) to 1 (a full swing). */
    public float momentum() {
        return this.dataTracker.get(MOMENTUM);
    }

    /** How long it lasts in all, for how far it has faded: {@code age} of this. */
    public int lifeTicks() {
        return Math.max(1, this.dataTracker.get(LIFE_TICKS));
    }

    /** What it does to what it hits, and to a bubble it is turned off. */
    float damage() {
        return this.damage;
    }

    int bornAt() {
        return this.bornAt;
    }

    @Override
    protected void initDataTracker() {
        this.dataTracker.startTracking(CHARGE, 0.0F);
        this.dataTracker.startTracking(COLOUR, 0xB48CFF);
        this.dataTracker.startTracking(COLOUR_2, 0xE0C8FF);
        this.dataTracker.startTracking(MOMENTUM, 0.0F);
        this.dataTracker.startTracking(KIND, KIND_BOLT);
        this.dataTracker.startTracking(LIFE_TICKS, 50);
    }

    /** A stun blast is small, and harder to land for it. */
    @Override
    public EntityDimensions getDimensions(EntityPose pose) {
        return kind() == KIND_STUN ? STUN_SIZE : super.getDimensions(pose);
    }

    @Override
    public void onTrackedDataSet(TrackedData<?> data) {
        super.onTrackedDataSet(data);
        if (KIND.equals(data)) calculateDimensions();
    }

    @Override
    public void tick() {
        super.tick();
        if (++this.life > lifeTicks()) {
            if (getWorld() instanceof ServerWorld) {
                // Half of a pair goes off where it got to; a bolt that faded on nothing missed.
                if (paired()) {
                    Sorcery.firework(this, this.partner, getPos());
                    return;
                }
                if (!this.struck && !this.deflected && kind() == KIND_BOLT) Sorcery.missed(this);
            }
            discard();
            return;
        }
        if (!getWorld().isClient) {
            if (this.waitUntil >= 0) {
                // At the meeting point first: it waits there for the other half.
                setVelocity(Vec3d.ZERO);
                this.velocityModified = true;
                if (!paired() || this.life >= this.waitUntil) {
                    Sorcery.firework(this, partner(), getPos());
                    return;
                }
            } else if (this.curveFrom != null) {
                // On its curve: this tick's step is to the next point along it; past the end, straight on.
                double next = this.curveAlong + this.curveSpeed;
                Vec3d to = curvePoint(Math.min(next, this.curveLength));
                if (next >= this.curveLength) {
                    if (paired()) {
                        // Got to where the pair meets: it waits there.
                        setPosition(to);
                        setVelocity(Vec3d.ZERO);
                        this.velocityModified = true;
                        this.curveFrom = null;
                        this.waitUntil = this.life + PAIR_WAIT_TICKS;
                        if (this.partner.waitUntil >= 0) Sorcery.firework(this, this.partner, to.lerp(this.partner.getPos(), 0.5D));
                        return;
                    }
                    Vec3d step = to.subtract(getPos());
                    if (step.lengthSquared() < 1.0E-6D) step = this.curveLine;
                    to = getPos().add(step.normalize().multiply(this.curveSpeed));
                    this.curveFrom = null;
                }
                this.curveAlong = next;
                setVelocity(to.subtract(getPos()));
                this.velocityModified = true;
            }
            if(aimedCaptain!=null){
                var aimed=aimedCaptain;aimedCaptain=null;
                if(!paired() && getOwner() instanceof ServerPlayerEntity shooter)IllusionerCounterClash.answer(this,shooter,aimed);
            }
            if (kind() == KIND_STUN && !paired()) seek();
        }

        if (getWorld() instanceof ServerWorld world && (Sorcery.intoClash(this) || meetsAnother(world))) return;

        HitResult hit = ProjectileUtil.getCollision(this, this::canHit);
        if (hit.getType() != HitResult.Type.MISS && !getWorld().isClient) {
            onCollision(hit);
            if (isRemoved()) return;
        }

        Vec3d velocity = getVelocity();
        setPosition(getX() + velocity.x, getY() + velocity.y, getZ() + velocity.z);
        ProjectileUtil.setRotationFromVelocity(this, 1.0F);
    }

    public void aimStraight(Vec3d direction,double speed){
        curveFrom=null;setVelocity(direction.normalize().multiply(speed));velocityModified=true;
        ProjectileUtil.setRotationFromVelocity(this,1);
    }
    /** Not its own pair's other half, which it meets at the end and not on the way. */
    @Override
    protected boolean canHit(Entity entity) {
        return entity != this.partner && super.canHit(entity);
    }

    /**
     * A stun blast that could clash with another, near it: off its curve and straight at it, so two thrown
     * at each other meet in the air however they bowed (2026-10-21: curved, they would pass by).
     */
    private void seek() {
        Sorcery.Config config = Sorcery.config();
        double range = config.stunSeekRange;
        Entity owner = getOwner();
        for (EnergyBoltEntity other : getWorld().getEntitiesByClass(EnergyBoltEntity.class, getBoundingBox().expand(range),
                other -> other != this && !other.isRemoved() && other.kind() == KIND_STUN && !other.paired())) {
            if (owner == null || other.getOwner() == null || other.getOwner() == owner
                    || Math.abs(other.bornAt() - this.bornAt) > config.duelWindowTicks) {
                continue;
            }
            Vec3d gap = other.getPos().subtract(getPos());
            // Only one still coming: past each other, they let go.
            if (gap.lengthSquared() > range * range || gap.dotProduct(getVelocity().subtract(other.getVelocity())) <= 0.0D) continue;
            double speed = Math.max(0.3D, this.curveFrom != null ? this.curveSpeed : getVelocity().length());
            this.curveFrom = null;
            Vec3d to = other.getPos().add(other.getVelocity().multiply(0.5D)).subtract(getPos());
            if (to.lengthSquared() > 1.0E-6D) {
                setVelocity(to.normalize().multiply(speed));
                this.velocityModified = true;
            }
            return;
        }
    }

    /**
     * Another blast, or any other projectile in flight (an arrow, a fireball, a snowball), near enough this
     * tick, their closest approach over the tick counted so two fast ones cannot pass through each other
     * between ticks: both go off, or clash. Of two blasts the one with the lower id decides, so a pair is
     * only ever met once; other projectiles never look for us, so they are always met here. Arrows lying
     * stuck in the ground are not in flight. A firework pair's two halves meet each other only once they are
     * most of the way to where they meet, and nothing else of their caster's on the way.
     */
    private boolean meetsAnother(ServerWorld world) {
        for (ProjectileEntity other : world.getEntitiesByClass(ProjectileEntity.class,
                getBoundingBox().stretch(getVelocity()).expand(4.0D), other -> other != this && !other.isRemoved())) {
            boolean blast = other instanceof EnergyBoltEntity;
            boolean half = other == this.partner;
            if (blast && !half && other.getId() < getId()) continue;
            if (!blast && (other.getVelocity().lengthSquared() < 0.01D || other.getOwner() == getOwner())) continue;
            if (half && (progress() < 0.6D || this.partner.progress() < 0.6D)) continue;
            if (blast && !half && other.getOwner() != null && other.getOwner() == getOwner()
                    && (paired() || ((EnergyBoltEntity) other).paired())) {
                continue;
            }
            Vec3d gap = getPos().subtract(other.getPos());
            Vec3d closing = getVelocity().subtract(other.getVelocity());
            double speed = closing.lengthSquared();
            double t = speed < 1.0E-9D ? 0.0D : MathHelper.clamp(-gap.dotProduct(closing) / speed, 0.0D, 1.0D);
            double nearest = gap.add(closing.multiply(t)).length();
            double theirs = other instanceof EnergyBoltEntity bolt ? bolt.reach() : 0.25D + other.getWidth() * 0.5D;
            if (nearest <= reach() + theirs) {
                if (half) {
                    Sorcery.firework(this, this.partner, getPos().lerp(other.getPos(), 0.5D));
                } else if (other instanceof EnergyBoltEntity bolt) {
                    Sorcery.collide(this, bolt);
                } else {
                    Sorcery.collide(this, other);
                }
                return true;
            }
        }
        return false;
    }

    /** How near another blast must come to meet this one: a bolt's size, a little more for a big one. */
    private double reach() {
        return kind() == KIND_STUN ? 0.3D : 0.3D + 0.25D * charge();
    }

    @Override
    protected void onEntityHit(EntityHitResult hit) {
        Entity target = hit.getEntity();
        // Parried, or met a bubble: back the way it came, the defender's now.
        if (target instanceof ServerPlayerEntity player && Sorcery.parries(player, this)) {
            turnBack(player);
            return;
        }
        // Someone inside another's bubble, struck from outside: the bubble meets it instead.
        if (target instanceof LivingEntity living) {
            ServerPlayerEntity keeper = Sorcery.bubbleKeeping(living);
            if (keeper != null && getOwner() != keeper && Sorcery.parries(keeper, this)) {
                turnBack(keeper);
                return;
            }
        }
        // Half of a pair: the firework goes off on them.
        if (paired()) {
            Sorcery.firework(this, this.partner, hit.getPos());
            return;
        }

        // A block lifted out of the world: knocked on, and filled with power or hung in the air (telekinesis).
        if (target instanceof parzival.cataclysm.character.build.power.telekinesis.LiftedBlockEntity lifted) {
            this.struck = true;
            parzival.cataclysm.character.build.power.telekinesis.Telekinesis.boltStruck(lifted, this);
        }
        if (target instanceof LivingEntity living) {
            this.struck = true;
            Sorcery.Config config = Sorcery.config();
            if (kind() == KIND_STUN) {
                target.damage(Sorcery.damage(getWorld(), Sorcery.DAMAGE, this, getOwner()), this.damage);
                Vec3d flew = getVelocity().lengthSquared() > 1.0E-6D ? getVelocity().normalize() : Vec3d.ZERO;
                // A spun stun blast holds them longer.
                Sorcery.stun(living, getOwner(), flew, this.move == Sorcery.MOVE_SPUN_STUN ? config.spunStunTicks : config.stunTicks);
            } else {
                // Weaker the further it has flown, as it shrinks.
                float faded = MathHelper.clamp(this.life / (float) lifeTicks(), 0.0F, 1.0F);
                float dealt = this.damage * MathHelper.lerp(faded, 1.0F, config.fadedDamageShare);
                boolean hurt = target.damage(Sorcery.damage(getWorld(), Sorcery.DAMAGE, this, getOwner()), dealt);
                if (hurt && this.knockback > 0.0F) {
                    // Thrown hard: carried on along its flight, as an arrow with Punch carries what it hits.
                    Vec3d push = getVelocity().multiply(1.0D, 0.0D, 1.0D);
                    if (push.lengthSquared() > 1.0E-6D) {
                        push = push.normalize().multiply(this.knockback);
                        living.addVelocity(push.x, 0.1D + this.knockback * 0.15D, push.z);
                        living.velocityModified = true;
                    }
                }
            }
        }
        impact(hit.getPos());
    }

    private void turnBack(ServerPlayerEntity defender) {
        unpair();
        setVelocity(getVelocity().multiply(-1.0D));
        deflectedBy(defender, Sorcery.paletteOf(defender));
    }

    @Override
    protected void onBlockHit(BlockHitResult hit) {
        super.onBlockHit(hit);
        if (paired()) {
            Sorcery.firework(this, this.partner, hit.getPos());
            return;
        }
        impact(hit.getPos());
    }

    /**
     * Where it lands: for a charged bolt, a burst that hurts and throws back what is close. The flash and
     * the spray of bits are the client's, told by the event. A bolt that touched nothing living, and whose
     * burst caught nobody, missed.
     */
    private void impact(Vec3d at) {
        if (getWorld() instanceof ServerWorld world) {
            if (kind() == KIND_STUN) {
                world.playSound(null, at.x, at.y, at.z, SoundEvents.BLOCK_GLASS_BREAK, SoundCategory.PLAYERS, 0.5F, 1.9F);
                world.playSound(null, at.x, at.y, at.z, SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT, SoundCategory.PLAYERS, 0.3F, 2.0F);
            } else {
                float faded = MathHelper.clamp(this.life / (float) lifeTicks(), 0.0F, 1.0F);
                float burst = this.burst * (1.0F - faded * 0.6F);
                if (burst > 0.0F) {
                    for (Entity near : world.getOtherEntities(this, getBoundingBox().expand(burst),
                            entity -> entity instanceof LivingEntity && !entity.isSpectator())) {
                        double distance = near.getPos().distanceTo(at);
                        if (distance > burst) continue;
                        float share = 1.0F - (float) (distance / burst) * 0.6F;
                        near.damage(Sorcery.damage(world, Sorcery.DAMAGE, this, getOwner()), this.damage * 0.5F * share);
                        if (near != getOwner()) this.struck = true;
                        Vec3d away = near.getPos().subtract(at).normalize();
                        if (near instanceof LivingEntity living) {
                            living.takeKnockback(0.6D * share, -away.x, -away.z);
                        }
                    }
                    world.playSound(null, at.x, at.y, at.z, SoundEvents.ENTITY_GENERIC_EXPLODE, SoundCategory.PLAYERS,
                            0.5F + charge() * 0.4F, 1.6F);
                }
                world.playSound(null, at.x, at.y, at.z, SoundEvents.BLOCK_AMETHYST_BLOCK_BREAK, SoundCategory.PLAYERS,
                        0.8F + momentum() * 0.4F, 1.4F - charge() * 0.4F);
                if (momentum() > 0.5F) {
                    world.playSound(null, at.x, at.y, at.z, SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK, SoundCategory.PLAYERS,
                            momentum(), 1.2F);
                }
                if (!this.struck && !this.deflected) Sorcery.missed(this);
            }
            Sorcery.event(this, Sorcery.EVENT_IMPACT, at);
        }
        discard();
    }

    /** Whether it was turned back off a parry or a bubble: it breaks nobody's chain then ({@code Combo}). */
    public boolean deflected() {
        return deflected;
    }

    /** Turned back by a parry or a bubble: the defender's from now on, in their colours. */
    void deflectedBy(ServerPlayerEntity defender, Sorcery.Palette palette) {
        setOwner(defender);
        unpair();
        // Sent back: a counter, for the chain of whoever sent it; straight back, off its curve.
        this.move = Sorcery.MOVE_COUNTER;
        this.curveFrom = null;
        this.deflected = true;
        this.dataTracker.set(COLOUR, palette.primary());
        this.dataTracker.set(COLOUR_2, palette.secondary());
        this.life = 0;
        this.bornAt = Sorcery.now;
        ProjectileUtil.setRotationFromVelocity(this, 1.0F);
    }

    @Override
    public boolean shouldSave() {
        return false;
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
    }

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
    }
}
