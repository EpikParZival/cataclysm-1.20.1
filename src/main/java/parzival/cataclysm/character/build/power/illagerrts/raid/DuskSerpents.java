package parzival.cataclysm.character.build.power.illagerrts.raid;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.EvokerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

/** Three giant evocation fangs move underground with their caster. Dormant fangs need no entities. */
final class DuskSerpents {
    static final int RANGE = 24;
    private static final int REST = 72;
    private static final double STRIKE_RADIUS = 1.65;
    private final Hunter[] hunters = {new Hunter(), new Hunter(), new Hunter()};
    private final Map<UUID, Long> restUntil = new HashMap<>();
    private int turn;
    private int nextScan;

    private static final class Hunter {
        Vec3d trail;
        double distanceMoved;
        UUID prey;
        DuskSerpentTerrain.Anchor anchor;
        Vec3d bite;
        int started;
    }

    static boolean enabled(EvokerEntity caster) {
        return Duskbinder.isCaptain(caster)
                && (!Duskbinder.wardTotemEnabled(caster) || Duskbinder.wardShattered(caster));
    }

    private static boolean eligible(EvokerEntity caster, LivingEntity prey) {
        return prey != null && caster.squaredDistanceTo(prey) <= RANGE * RANGE
                && RaidCaptains.canAttack(caster, prey) && !DuskSerpentBurial.active(prey);
    }

    void tick(ServerWorld world, EvokerEntity caster, int age) {
        if (age >= nextScan) {
            nextScan = age + 8;
            choosePrey(world, caster);
        }
        for (int i = 0; i < hunters.length; ++i) {
            Hunter h = hunters[i];
            LivingEntity prey = h.prey != null && world.getEntity(h.prey) instanceof LivingEntity p ? p : null;
            if (h.anchor != null) {
                int elapsed = age - h.started;
                if (elapsed < DuskSerpentFx.BITE && !eligible(caster, prey)) {
                    DuskSerpentFx.retract(world, caster.getId(), i, h.anchor.point());
                    finish(world, h);
                } else if (elapsed == DuskSerpentFx.EMERGE - 4 || elapsed == DuskSerpentFx.RETRACT + 5) {
                    shedChips(world, h.anchor, 8);
                } else if (elapsed == DuskSerpentFx.BITE) {
                    strike(world, caster, h, i, prey);
                } else if (elapsed >= DuskSerpentFx.END) {
                    finish(world, h);
                }
                continue;
            }
            if (!eligible(caster, prey)) { prey = null; h.prey = null; }
            double angle = i * Math.PI * 2 / hunters.length + caster.getBodyYaw() * Math.PI / 180;
            Vec3d home = caster.getPos().add(2.4 * Math.cos(angle), 0, 2.4 * Math.sin(angle));
            // A dimension-local teleport carries the dormant spell with its caster.
            if (h.trail == null || h.trail.squaredDistanceTo(home) > 40 * 40) h.trail = home;
            Vec3d goal = prey != null ? prey.getPos() : home;
            Vec3d delta = goal.subtract(h.trail);
            if (delta.lengthSquared() > .025) {
                double stride = prey != null ? .73 : .46;
                Vec3d forward = delta.normalize();
                Vec3d across = new Vec3d(-forward.z, 0, forward.x);
                // Bend in broad alternating sweeps according to distance travelled. Taper
                // the sideways movement near the aim point so the jaw can line up its bite.
                double curve = .85 * Math.sin(h.distanceMoved * .62 + i * 2.1)
                        * Math.min(1, delta.length() / 3);
                Vec3d next = delta.lengthSquared() <= stride * stride ? goal :
                        h.trail.add(forward.add(across.multiply(curve)).normalize().multiply(stride));
                Vec3d motion = next.subtract(h.trail);
                h.distanceMoved += motion.length();
                h.trail = next;
                if ((age + i * 2) % 4 == 0) trail(world, caster, h.trail, motion);
            }
            if (prey != null && h.trail.squaredDistanceTo(goal) <= 6 * 6 && (age + i) % 4 == 0) {
                if (!start(world, caster, h, i, age, prey)) finish(world, h);
            }
        }
    }

    private void choosePrey(ServerWorld world, EvokerEntity caster) {
        long now = world.getTime();
        restUntil.values().removeIf(until -> until <= now);
        Set<UUID> reserved = new HashSet<>();
        for (Hunter h : hunters) if (h.prey != null) reserved.add(h.prey);
        var nearby = new ArrayList<>(world.getEntitiesByClass(LivingEntity.class, caster.getBoundingBox().expand(RANGE),
                p -> !reserved.contains(p.getUuid()) && !restUntil.containsKey(p.getUuid()) && eligible(caster, p)));
        nearby.sort(Comparator.<LivingEntity>comparingInt(p -> p instanceof PlayerEntity ? 0 : 1)
                .thenComparingDouble(caster::squaredDistanceTo));
        for (var prey : nearby) {
            int slot = freeSlot();
            if (slot < 0) break;
            hunters[slot].prey = prey.getUuid();
            turn = (slot + 1) % hunters.length;
        }
    }

    private int freeSlot() {
        for (int j = 0; j < hunters.length; ++j) {
            int i = (turn + j) % hunters.length;
            if (hunters[i].prey == null && hunters[i].anchor == null) return i;
        }
        return -1;
    }

    boolean command(ServerWorld world, EvokerEntity caster, int age, LivingEntity target) {
        if (!eligible(caster, target)) return false;
        int slot = freeSlot();
        for (int i = 0; i < hunters.length; ++i) {
            if (target.getUuid().equals(hunters[i].prey)) {
                if (hunters[i].anchor != null) return false;
                slot = i;
                break;
            }
        }
        if (slot < 0 || !start(world, caster, hunters[slot], slot, age, target)) return false;
        turn = (slot + 1) % hunters.length;
        return true;
    }

    private boolean start(ServerWorld world, EvokerEntity caster, Hunter h, int slot, int age, LivingEntity target) {
        var anchor = DuskSerpentTerrain.find(world, target, slot);
        if (anchor == null) return false;
        h.prey = target.getUuid();
        h.anchor = anchor;
        h.trail = anchor.point();
        h.started = age;
        h.bite = ankles(target);
        DuskSerpentFx.start(world, caster.getId(), slot, anchor.point(), anchor.face(), target.getId(), h.bite);
        shedChips(world, anchor, 5);
        DuskbinderSounds.jawOpens(world,anchor.point());
        return true;
    }

    private static void shedChips(ServerWorld world, DuskSerpentTerrain.Anchor anchor, int count) {
        Vec3d normal = Vec3d.of(anchor.face().getVector());
        BlockPos material = BlockPos.ofFloored(anchor.point().subtract(normal.multiply(.06)));
        if (!world.isChunkLoaded(material)) return;
        var state = world.getBlockState(material);
        if (state.isAir()) return;
        Vec3d p = anchor.point().add(normal.multiply(.12));
        world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, state), p.x, p.y, p.z, count,
                .28 - .23 * Math.abs(normal.x), .28 - .23 * Math.abs(normal.y), .28 - .23 * Math.abs(normal.z), .055);
    }

    private static Vec3d ankles(LivingEntity prey) {
        return prey.getPos().add(0, Math.min(.55, prey.getHeight() * .28), 0);
    }

    private static void strike(ServerWorld world, EvokerEntity caster, Hunter h, int slot, LivingEntity target) {
        DuskbinderSounds.chomp(world,h.bite);
        if (!eligible(caster, target) || ankles(target).squaredDistanceTo(h.bite) > STRIKE_RADIUS * STRIKE_RADIUS) return;
        Vec3d mouth = h.anchor.point().add(Vec3d.of(h.anchor.face().getVector()).multiply(.12));
        if (world.raycast(new RaycastContext(mouth, ankles(target), RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, caster)).getType() != HitResult.Type.MISS) return;
        // Measure the point before damage listeners, death or teleportation move the victim.
        Vec3d point = contactPoint(mouth, target);
        Vec3d offset = point.subtract(target.getPos());
        if (!target.damage(world.getDamageSources().indirectMagic(caster, caster), 6f)) return;
        boolean buried = target.isAlive() && DuskSerpentBurial.begin(world, caster, target);
        DuskSerpentFx.contact(world, caster.getId(), slot, h.anchor.point(), point, offset, buried);
    }

    /** Where the incoming jaw first touches the ankle/calf volume, on any approach direction. */
    static Vec3d contactPoint(Vec3d mouth, LivingEntity target) {
        Box body = target.getBoundingBox();
        double h = body.maxY - body.minY;
        double ankleHeight = Math.min(.55, h * .28);
        Vec3d center = new Vec3d((body.minX + body.maxX) * .5, body.minY + ankleHeight,
                (body.minZ + body.maxZ) * .5);
        var lower = new Box(body.minX, body.minY + ankleHeight * .4, body.minZ,
                body.maxX, body.minY + h / 3, body.maxZ);
        return lower.contains(mouth) ? mouth : lower.raycast(mouth, center).orElse(center);
    }

    private void finish(ServerWorld world, Hunter h) {
        if (h.prey != null) restUntil.put(h.prey, world.getTime() + REST);
        h.prey = null;
        h.anchor = null;
        h.bite = null;
    }

    private static void trail(ServerWorld world, EvokerEntity caster, Vec3d pos, Vec3d motion) {
        if (!world.isChunkLoaded(BlockPos.ofFloored(pos))) return;
        var hit = world.raycast(new RaycastContext(pos.add(0, 1.25, 0), pos.add(0, -3.25, 0),
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, caster));
        if (hit.getType() != HitResult.Type.BLOCK) return;
        Vec3d p = hit.getPos();
        Vec3d flank = new Vec3d(-motion.z, 0, motion.x).normalize().multiply(.22);
        var chips = new BlockStateParticleEffect(ParticleTypes.BLOCK, world.getBlockState(hit.getBlockPos()));
        for (int side = -1; side <= 1; side += 2) {
            Vec3d ridge = p.add(flank.multiply(side));
            world.spawnParticles(chips, ridge.x, p.y + .055, ridge.z, 2, .085, .06, .085, .048);
        }
    }

}
