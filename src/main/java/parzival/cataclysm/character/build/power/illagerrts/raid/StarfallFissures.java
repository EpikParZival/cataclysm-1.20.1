package parzival.cataclysm.character.build.power.illagerrts.raid;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.IllusionerEntity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.TypeFilter;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import parzival.cataclysm.character.build.power.illagerrts.rts.RaidAftermath;

/** Sampled floor and ceiling of the fissure curtains, shared by rendering and damage. */
public final class StarfallFissures {
    public static final int WARN_TICKS = 24, BEAM_TICKS = 20;
    public static final double VENT_RADIUS = 0.96;
    private static final int MAX_PATHS = 3, MAX_VENTS = 49, HALF = MAX_VENTS / 2;
    private static final double MAX_HEIGHT = 10, EPS = 0.012, STEP = 0.70;
    private static final double QUANT = 256, MAX_DISTANCE = IllusionerCaptain.RADIUS - VENT_RADIUS - 1 / QUANT;
    private static final float DAMAGE = 10;

    public record Vent(Vec3d foot, float height) {
        public Vent {
            if (foot == null || !Double.isFinite(foot.x + foot.y + foot.z)
                    || !(height > 0 && height <= MAX_HEIGHT)) throw new IllegalArgumentException("Invalid Starfall vent");
        }
    }

    public record Path(int warning, List<Vent> vents, long breaksBefore) {
        public Path(int warning, List<Vent> vents) { this(warning,vents,0); }
        public Path {
            vents = List.copyOf(vents);
            if (vents.size() > MAX_VENTS) throw new IllegalArgumentException("Too many Starfall vents");
            if ((breaksBefore >>> vents.size()) != 0) throw new IllegalArgumentException("Invalid Starfall span");
        }
        public boolean connects(int i) {
            return i >= 0 && i + 1 < vents.size() && (breaksBefore & (1L << (i + 1))) == 0;
        }
        public int erupt() { return warning + WARN_TICKS; }
        public int ends() { return erupt() + BEAM_TICKS; }
        public double heightAt(Vent vent, double age) {
            if (age < erupt() || age >= ends()) return 0;
            return vent.height() * Math.min(1, Math.min((age - erupt() + 1) / 4.0, (ends() - age) / 3.0));
        }
    }

    private final List<Path> paths;
    private final List<Box> bounds = new ArrayList<>();
    private final List<Set<UUID>> struck = new ArrayList<>();
    private final List<LivingEntity> candidates = new ArrayList<>();

    public StarfallFissures(List<Path> paths) {
        this.paths = List.copyOf(paths);
        if (paths.size() > MAX_PATHS) throw new IllegalArgumentException("Too many Starfall fissures");
        for (Path path : paths) {
            Box all = null;
            for (Vent vent : path.vents()) {
                Vec3d p = vent.foot();
                Box box = new Box(p.x - VENT_RADIUS, p.y, p.z - VENT_RADIUS,
                        p.x + VENT_RADIUS, p.y + vent.height(), p.z + VENT_RADIUS);
                all = all == null ? box : all.union(box);
            }
            bounds.add(all);
            struck.add(new HashSet<>());
        }
    }

    public List<Path> paths() { return paths; }

    public static StarfallFissures create(IllusionerEntity caster, Vec3d origin, LivingEntity openingTarget) {
        var targets = new ArrayList<LivingEntity>();
        if (openingTarget != null && StarfallTargets.volleyTargetAllowed(caster, openingTarget) && caster.canSee(openingTarget))
            targets.add(openingTarget);
        int r = IllusionerCaptain.RADIUS;
        caster.getWorld().collectEntitiesByType(TypeFilter.instanceOf(LivingEntity.class), Box.of(origin, r*2,r*2,r*2),
                e -> e != openingTarget && e.squaredDistanceTo(origin) < (r - 2) * (r - 2)
                        && StarfallTargets.volleyTargetAllowed(caster,e), targets, 12);
        targets.removeIf(e -> !caster.canSee(e));
        var random = caster.getRandom();
        var result = new ArrayList<Path>(MAX_PATHS);
        double base = random.nextDouble() * Math.PI;
        for (int i = 0; i < MAX_PATHS; i++) {
            int warning = IllusionerCaptain.OPEN + 26 + i * 62;
            double angle = base + i * Math.PI / MAX_PATHS;
            if (i < targets.size()) {
                Vec3d offset = targets.get(i).getPos().subtract(origin);
                if (offset.horizontalLengthSquared() > 0.1) {
                    angle = Math.atan2(offset.z,offset.x) + (i == 0 ? 0 : (random.nextDouble() - .5) * .06);
                    if (i == 0) base = angle;
                }
            }
            Path path = trace(caster,origin,new Vec3d(Math.cos(angle),0,Math.sin(angle)),warning,random.nextLong());
            if (!path.vents().isEmpty()) result.add(path);
        }
        return new StarfallFissures(result);
    }

    /** Trace both radii independently. Obstructions split the sheet; exposed ground beyond them is sampled too. */
    public static Path trace(IllusionerEntity caster, Vec3d origin, Vec3d direction, int warning, long seed) {
        var random = new Random(seed);
        double angle = Math.atan2(direction.z,direction.x), ux = Math.cos(angle), uz = Math.sin(angle);
        double phase = random.nextDouble() * 2 * Math.PI, baseHeight = 8.6 + random.nextDouble() * .8;
        Vec3d[] floor = new Vec3d[MAX_VENTS];
        double[] tops = new double[MAX_VENTS];
        boolean[] joined = new boolean[MAX_VENTS];
        for (int sign : new int[]{-1,1}) {
            double hint = floor[HALF] == null ? origin.y : floor[HALF].y;
            for (int j = sign < 0 ? 0 : 1; j <= HALF; j++) {
                int i = HALF + sign * j;
                double f = sign * j / (double)HALF, t = f * MAX_DISTANCE;
                double wobble = .30 * Math.sin(t*.62 + phase) * Math.sin(Math.PI * Math.abs(f));
                double x = origin.x + q(ux*t-uz*wobble), z = origin.z + q(uz*t+ux*wobble);
                Vec3d at = surface(caster,x,z,hint,origin.y);
                if (at == null) { hint = origin.y; continue; }
                at = new Vec3d(x,origin.y+q(at.y-origin.y),z);
                hint = at.y;
                double top = Math.min(at.y + baseHeight + .55 * Math.cos(t*.13+phase), ceiling(caster,at,at));
                if (top - at.y >= .8) { floor[i] = at; tops[i] = top; }
            }
        }
        for (int i = 1; i < MAX_VENTS; i++) {
            Vec3d a = floor[i-1], b = floor[i];
            if (a == null || b == null || Math.abs(a.y - b.y) > STEP) continue;
            Vec3d mid = floor(caster,(a.x+b.x)*.5,(a.y+b.y)*.5,(a.z+b.z)*.5,STEP);
            if (mid == null || !passage(caster,a,mid) || !passage(caster,mid,b)) continue;
            double top = ceiling(caster,a,b);
            if (top - Math.max(a.y,b.y) < .8) continue;
            tops[i-1] = Math.min(tops[i-1],top); tops[i] = Math.min(tops[i],top);
            joined[i] = true;
        }
        long breaks = 0;
        var vents = new ArrayList<Vent>();
        for (int i = 0; i < MAX_VENTS; i++) if (floor[i] != null) {
            if (!vents.isEmpty() && !joined[i]) breaks |= 1L << vents.size();
            vents.add(new Vent(floor[i],(float)(Math.floor((tops[i] - floor[i].y)*QUANT)/QUANT)));
        }
        return new Path(warning,vents,breaks);
    }

    private static double q(double offset) { return Math.rint(offset * QUANT) / QUANT; }

    private static Vec3d surface(IllusionerEntity caster,double x,double z,double hint,double base) {
        Vec3d p = floor(caster,x,hint,z,STEP);
        if (p == null) p = floor(caster,x,base,z,10);
        if (p == null) {
            p = floor(caster,x,base+10,z,20);
            if (p != null && p.y > base+STEP) {
                // A narrow wall is an interruption. Only acquire a raised surface wide enough to stand on.
                for (int i = 0; i < 4; i++) {
                    Vec3d support = floor(caster,x+(i==0 ? .8 : i==1 ? -.8 : 0),p.y,z+(i==2 ? .8 : i==3 ? -.8 : 0),STEP);
                    if (support == null || Math.abs(support.y-p.y)>STEP) return null;
                }
            }
        }
        return p;
    }

    private static Vec3d floor(IllusionerEntity caster, double x, double expectedY, double z, double down) {
        if (!caster.getWorld().isChunkLoaded(BlockPos.ofFloored(x,expectedY,z))) return null;
        var hit = caster.getWorld().raycast(new RaycastContext(new Vec3d(x,expectedY+STEP,z),
                new Vec3d(x,expectedY-down-EPS,z), RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE,caster));
        return hit.getType() == HitResult.Type.BLOCK && hit.getSide() == Direction.UP && !hit.isInsideBlock()
                ? hit.getPos().add(0,EPS,0) : null;
    }

    private static boolean passage(IllusionerEntity caster, Vec3d a, Vec3d b) {
        double height = Math.max(a.y,b.y) + 0.18;
        return clear(caster,new Vec3d(a.x,height,a.z),new Vec3d(b.x,height,b.z));
    }

    /** A ceiling over either side or the middle of a strip limits both endpoints, including its top edge. */
    private static double ceiling(IllusionerEntity caster, Vec3d a, Vec3d b) {
        double low = Math.min(a.y,b.y), high = Math.max(a.y,b.y);
        double limit = Math.min(high+MAX_HEIGHT,caster.getWorld().getTopY()-EPS);
        Box volume = new Box(Math.min(a.x,b.x)-VENT_RADIUS,low,Math.min(a.z,b.z)-VENT_RADIUS,
                Math.max(a.x,b.x)+VENT_RADIUS,limit,Math.max(a.z,b.z)+VENT_RADIUS);
        var world = caster.getWorld();
        if (limit <= low || !world.getWorldBorder().contains(volume)
                || !world.isRegionLoaded(BlockPos.ofFloored(volume.minX,volume.minY,volume.minZ),
                        BlockPos.ofFloored(volume.maxX,volume.maxY,volume.maxZ))) return Double.NEGATIVE_INFINITY;
        for (var shape : world.getBlockCollisions(caster,volume)) for (Box box : shape.getBoundingBoxes()) {
            if (box.maxY <= high || (box.minY < low && box.maxY <= low+STEP)) continue;
            double t = nearest(a,b,box,0,1);
            if (distance2(a.x+(b.x-a.x)*t,a.z+(b.z-a.z)*t,box) < VENT_RADIUS*VENT_RADIUS)
                limit = Math.min(limit,box.minY-EPS);
        }
        return limit;
    }

    public void tick(IllusionerEntity caster, int age) {
        if (!(caster.getWorld() instanceof ServerWorld world) || !caster.isAlive() || RaidAftermath.active(caster)) return;
        for (int i = 0; i < paths.size(); i++) {
            Path path = paths.get(i);
            if (path.vents().isEmpty() || age < path.warning() || age >= path.ends()) continue;
            StarfallFissureSounds.tick(world,path,bounds.get(i),age);
            if (age < path.erupt()) continue;
            var hit = struck.get(i);
            candidates.clear();
            world.collectEntitiesByType(TypeFilter.instanceOf(LivingEntity.class), bounds.get(i),
                    e -> !hit.contains(e.getUuid()) && StarfallTargets.canHit(caster,e)
                            && touches(caster,path,e.getBoundingBox(),age), candidates, 64);
            for (LivingEntity victim : candidates) {
                if (victim.damage(caster.getDamageSources().indirectMagic(caster,caster),DAMAGE)) hit.add(victim.getUuid());
            }
        }
    }

    private static boolean touches(IllusionerEntity caster, Path path, Box box, int age) {
        var vents = path.vents();
        for (int i = 0; i < vents.size(); i++) {
            // Adjacent segments already include their circular end caps. Draw a disc only for an isolated node.
            if (!path.connects(i) && path.connects(i-1)) continue;
            Vent a = vents.get(i), b = path.connects(i) ? vents.get(i+1) : a;
            if (touchesSegment(caster,box,a.foot(),b.foot(),path.heightAt(a,age),path.heightAt(b,age))) return true;
        }
        return false;
    }

    private static boolean touchesSegment(IllusionerEntity caster, Box box, Vec3d a, Vec3d b, double ha, double hb) {
        if (Math.max(a.x,b.x)+VENT_RADIUS <= box.minX || Math.min(a.x,b.x)-VENT_RADIUS >= box.maxX
                || Math.max(a.z,b.z)+VENT_RADIUS <= box.minZ || Math.min(a.z,b.z)-VENT_RADIUS >= box.maxZ
                || Math.min(a.y,b.y)>=box.maxY || Math.max(a.y+ha,b.y+hb)<=box.minY) return false;
        // Restrict the horizontal capsule to points whose interpolated floor and top meet the entity vertically.
        double lo = 0, hi = 1, dy = b.y-a.y, dh = b.y+hb-(a.y+ha);
        if (dy>0) hi=Math.min(hi,(box.maxY-a.y)/dy); else if (dy<0) lo=Math.max(lo,(box.maxY-a.y)/dy);
        if (dh>0) lo=Math.max(lo,(box.minY-a.y-ha)/dh); else if (dh<0) hi=Math.min(hi,(box.minY-a.y-ha)/dh);
        if (lo>hi) return false;
        double t = nearest(a,b,box,lo,hi);
        // At the exact endpoint of a clipped interval the two volumes may only touch vertically.
        t += ((lo+hi)*.5-t)*1.e-7;
        double px=a.x+(b.x-a.x)*t, pz=a.z+(b.z-a.z)*t, floor=a.y+dy*t;
        if (distance2(px,pz,box)>=VENT_RADIUS*VENT_RADIUS) return false;
        double top = Math.min(box.maxY,a.y+ha+dh*t), bottom = Math.max(box.minY,floor);
        if (top<=bottom) return false;
        double x = MathHelper.clamp(px,box.minX,box.maxX), z = MathHelper.clamp(pz,box.minZ,box.maxZ);
        Vec3d contact = new Vec3d(x,(bottom+top)*.5,z);
        // Recheck local cover for blocks placed after the warning; the far side of the line has its own floor source.
        return clear(caster,new Vec3d(px,floor,pz),contact) && clear(caster,new Vec3d(x,floor,z),contact);
    }

    private static double distance2(double x, double z, Box box) {
        double dx=x-MathHelper.clamp(x,box.minX,box.maxX), dz=z-MathHelper.clamp(z,box.minZ,box.maxZ);
        return dx*dx+dz*dz;
    }

    /** Exact closest parameter between the horizontal segment and an axis-aligned rectangle, including crossings. */
    private static double nearest(Vec3d a, Vec3d b, Box box, double lo, double hi) {
        double dx=b.x-a.x,dz=b.z-a.z, length=dx*dx+dz*dz;
        if (length<1.e-12) return lo;
        double enter=lo,leave=hi;
        if (dx!=0) {
            double t0=(box.minX-a.x)/dx,t1=(box.maxX-a.x)/dx;
            enter=Math.max(enter,Math.min(t0,t1)); leave=Math.min(leave,Math.max(t0,t1));
        } else if(a.x<box.minX||a.x>box.maxX) enter=Double.POSITIVE_INFINITY;
        if (dz!=0) {
            double t0=(box.minZ-a.z)/dz,t1=(box.maxZ-a.z)/dz;
            enter=Math.max(enter,Math.min(t0,t1)); leave=Math.min(leave,Math.max(t0,t1));
        } else if(a.z<box.minZ||a.z>box.maxZ) enter=Double.POSITIVE_INFINITY;
        if (enter<=leave) return (enter+leave)*.5;
        double t=lo,best=distance2(a.x+dx*lo,a.z+dz*lo,box), atHi=distance2(a.x+dx*hi,a.z+dz*hi,box);
        if (atHi<best) { best=atHi; t=hi; }
        for (int corner=0; corner<4; corner++) {
            double x=(corner&1)==0?box.minX:box.maxX, z=(corner&2)==0?box.minZ:box.maxZ;
            double tc=MathHelper.clamp(((x-a.x)*dx+(z-a.z)*dz)/length,lo,hi);
            double d=distance2(a.x+dx*tc,a.z+dz*tc,box);
            if (d<best) { best=d; t=tc; }
        }
        return t;
    }

    private static boolean clear(IllusionerEntity caster, Vec3d a, Vec3d b) {
        var world = caster.getWorld();
        if (!world.isRegionLoaded(BlockPos.ofFloored(Math.min(a.x,b.x),Math.min(a.y,b.y),Math.min(a.z,b.z)),
                BlockPos.ofFloored(Math.max(a.x,b.x),Math.max(a.y,b.y),Math.max(a.z,b.z)))) return false;
        return world.raycast(new RaycastContext(a,b,RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE,caster)).getType() == HitResult.Type.MISS;
    }

    /** Presence flag is false for ordinary bow deltas. One geometry snapshot per viewer per cast. */
    public void writeSnapshot(PacketByteBuf buf, Vec3d origin, boolean include) {
        buf.writeBoolean(include);
        if (!include) return;
        buf.writeByte(paths.size());
        for (Path path : paths) {
            buf.writeVarInt(path.warning());
            buf.writeByte(path.vents().size());
            buf.writeVarLong(path.breaksBefore());
            for (Vent vent : path.vents()) {
                Vec3d p = vent.foot().subtract(origin);
                buf.writeShort((int)Math.round(p.x*QUANT)); buf.writeShort((int)Math.round(p.y*QUANT));
                buf.writeShort((int)Math.round(p.z*QUANT)); buf.writeShort((int)Math.round(vent.height()*QUANT));
            }
        }
    }

    public static List<Path> readSnapshot(PacketByteBuf buf, Vec3d origin) {
        if (!buf.readBoolean()) return null;
        int count = buf.readUnsignedByte();
        if (count > MAX_PATHS) throw new IllegalArgumentException("Too many Starfall fissures");
        var paths = new ArrayList<Path>(count);
        for (int i = 0; i < count; i++) {
            int warning = buf.readVarInt(), n = buf.readUnsignedByte();
            if (n > MAX_VENTS) throw new IllegalArgumentException("Too many Starfall vents");
            long breaks = buf.readVarLong();
            var vents = new ArrayList<Vent>(n);
            for (int j = 0; j < n; j++) vents.add(new Vent(origin.add(buf.readShort()/QUANT,buf.readShort()/QUANT,buf.readShort()/QUANT),
                    (float)(buf.readUnsignedShort()/QUANT)));
            paths.add(new Path(warning,vents,breaks));
        }
        return List.copyOf(paths);
    }
}
