package parzival.cataclysm.character.build.power.illagerrts.raid;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.IllusionerEntity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.TypeFilter;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import static parzival.cataclysm.character.build.power.illagerrts.raid.IllusionerCaptain.*;

/** Per-cast server plan. Only the positions and aim points are needed on the client. */
public final class StarfallVolley {
    public record Bow(Vec3d position, Vec3d aim) {}
    public static final int ALL = (1 << BOWS) - 1;
    private static final double TAU = Math.PI * 2;
    private static final int MAX_TARGETS = 24, MAX_SIGHT_TESTS = 6;
    private final IllusionerEntity caster;
    private final ServerWorld world;
    private final Vec3d origin, practiceAim;
    private final double phase;
    private final Bow[] bows = new Bow[BOWS];
    private final LivingEntity[] victims = new LivingEntity[BOWS];
    private final List<LivingEntity> candidates = new ArrayList<>();

    private StarfallVolley(IllusionerEntity caster, Vec3d origin, Vec3d practiceAim) {
        this.practiceAim = practiceAim;
        this.caster = caster;
        this.origin = origin;
        world = (ServerWorld) caster.getWorld();
        phase = caster.getRandom().nextDouble() * TAU;
    }

    public static StarfallVolley create(IllusionerEntity caster, Vec3d origin) {
        return create(caster, origin, null, true);
    }

    static StarfallVolley create(IllusionerEntity caster, Vec3d origin, Vec3d practiceAim, boolean populate) {
        var plan = new StarfallVolley(caster, origin, practiceAim);
        if (!populate) return plan;
        plan.scanTargets();
        for (int i = 0; i < BOWS; i++) plan.place(i);
        return plan;
    }

    public Bow bow(int slot) { return bows[slot]; }
    boolean canFire(int slot) { return bows[slot] != null && (victims[slot] != null || practiceAim != null && clearShot(caster, bows[slot].position(), bows[slot].aim())); }

    private boolean eligible(LivingEntity target) {
        return target != null && origin.squaredDistanceTo(target.getPos()) <= RADIUS * RADIUS
                && StarfallTargets.volleyTargetAllowed(caster, target);
    }

    void scanTargets() {
        candidates.clear();
        if (eligible(caster.getTarget())) candidates.add(caster.getTarget());
        world.collectEntitiesByType(TypeFilter.instanceOf(LivingEntity.class),
                Box.of(origin, RADIUS * 2, RADIUS * 2, RADIUS * 2),
                target -> target != caster.getTarget() && eligible(target), candidates, MAX_TARGETS);
    }

    private static Vec3d aimAt(LivingEntity target) { return target.getBoundingBox().getCenter(); }

    public static boolean clearShot(IllusionerEntity caster, Vec3d from, Vec3d to) {
        var world = caster.getWorld();
        if (from.squaredDistanceTo(to) < 4 || !world.isRegionLoaded(
                BlockPos.ofFloored(Math.min(from.x,to.x), Math.min(from.y,to.y), Math.min(from.z,to.z)),
                BlockPos.ofFloored(Math.max(from.x,to.x), Math.max(from.y,to.y), Math.max(from.z,to.z)))) return false;
        return world.raycast(new RaycastContext(from, to, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, caster)).getType() == HitResult.Type.MISS;
    }

    private boolean room(Vec3d at) {
        Box box = Box.of(at, 3.6, 3.6, 3.6);
        return box.minY >= world.getBottomY() && box.maxY < world.getTopY()
                && world.getWorldBorder().contains(box)
                && world.isRegionLoaded(BlockPos.ofFloored(box.minX,box.minY,box.minZ), BlockPos.ofFloored(box.maxX,box.maxY,box.maxZ))
                && world.isSpaceEmpty(caster, box);
    }

    private int reservations(int slot, LivingEntity target) {
        int count = 0;
        for (int i = 0; i < BOWS; i++) if (i != slot && victims[i] == target) count++;
        return count;
    }

    private LivingEntity choose(int slot, Vec3d at) {
        // First spread the volley, then prefer shorter flight paths within each group.
        candidates.sort(Comparator.comparingInt((LivingEntity e) -> reservations(slot, e))
                .thenComparingDouble(e -> e.squaredDistanceTo(at)));
        int trials = 0;
        for (LivingEntity candidate : candidates) {
            if (!eligible(candidate)) continue;
            if (clearShot(caster, at, aimAt(candidate))) return candidate;
            if (++trials >= MAX_SIGHT_TESTS) break;
        }
        return null;
    }

    private void place(int slot) {
        bows[slot] = null;
        victims[slot] = null;
        if (candidates.isEmpty() && practiceAim == null) return;
        var random = caster.getRandom();
        for (int attempt = 0; attempt < 8; attempt++) {
            // Alternating sectors separate consecutive shots. Narrower, lower trials fit some interiors.
            double sector = (slot * 7) % BOWS + (random.nextDouble() - 0.5) * 0.62;
            double angle = phase + TAU * sector / BOWS;
            double min = attempt < 5 ? 10 : 4;
            double radius = min + random.nextDouble() * (attempt < 5 ? RADIUS - 3 - min : 8);
            Vec3d at = origin.add(Math.cos(angle) * radius, (attempt < 5 ? 4.2 : 2.3)
                    + random.nextDouble() * (attempt < 5 ? 5.3 : 1.8), Math.sin(angle) * radius);
            if (!room(at)) continue;
            LivingEntity target = choose(slot, at);
            if (target != null || practiceAim != null && clearShot(caster, at, practiceAim)) {
                victims[slot] = target;
                bows[slot] = new Bow(at, target != null ? aimAt(target) : practiceAim);
                return;
            }
        }
    }

    /** A bow may be repositioned until it appears. Once drawn it turns or holds fire in place. */
    int update(int slot, boolean appearing, boolean releasing) {
        Bow old = bows[slot];
        LivingEntity target = victims[slot];
        if (old == null || !room(old.position())) {
            if (appearing) place(slot);
            else { bows[slot] = null; victims[slot] = null; }
        } else {
            if (!eligible(target) || !clearShot(caster, old.position(), aimAt(target)))
                target = choose(slot, old.position());
            victims[slot] = target;
            if (target != null) {
                Vec3d aim = aimAt(target);
                if (aim.squaredDistanceTo(old.aim()) > (releasing ? 0 : 0.0225)) bows[slot] = new Bow(old.position(), aim);
            } else if (practiceAim != null && clearShot(caster, old.position(), practiceAim))
                bows[slot] = new Bow(old.position(), practiceAim);
            else if (appearing) place(slot);
        }
        return java.util.Objects.equals(old, bows[slot]) ? 0 : 1 << slot;
    }

    public static final class Updates {
        private final int mask;
        private final Bow[] values;
        private Updates(int mask, Bow[] values) { this.mask = mask; this.values = values; }
        public void applyTo(Bow[] target) {
            for (int i = 0; i < BOWS; i++) if ((mask & (1 << i)) != 0) target[i] = values[i];
        }
    }

    public static Updates readUpdates(PacketByteBuf buf) {
        int mask = buf.readVarInt();
        if ((mask & ~ALL) != 0) throw new IllegalArgumentException("Invalid Starfall bow mask");
        Bow[] values = mask == 0 ? null : new Bow[BOWS];
        for (int i = 0; i < BOWS; i++) if ((mask & (1 << i)) != 0 && buf.readBoolean()) {
            values[i] = new Bow(readVec(buf), readVec(buf));
        }
        return new Updates(mask, values);
    }

    void writeUpdates(PacketByteBuf buf, int mask) {
        buf.writeVarInt(mask);
        for (int i = 0; i < BOWS; i++) if ((mask & (1 << i)) != 0) {
            var bow = bows[i];
            buf.writeBoolean(bow != null);
            if (bow != null) { writeVec(buf, bow.position()); writeVec(buf, bow.aim()); }
        }
    }

    private static Vec3d readVec(PacketByteBuf buf) { return new Vec3d(buf.readDouble(),buf.readDouble(),buf.readDouble()); }
    private static void writeVec(PacketByteBuf buf, Vec3d p) { buf.writeDouble(p.x); buf.writeDouble(p.y); buf.writeDouble(p.z); }
}
