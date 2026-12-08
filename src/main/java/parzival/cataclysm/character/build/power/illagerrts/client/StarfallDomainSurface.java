package parzival.cataclysm.character.build.power.illagerrts.client;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.List;
import net.minecraft.block.BlockRenderType;
import net.minecraft.client.gl.VertexBuffer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.chunk.WorldChunk;
import org.joml.Matrix4f;
import parzival.cataclysm.character.build.power.illagerrts.client.IllusionerCaptainVisuals.Geometry;

import static parzival.cataclysm.character.build.power.illagerrts.raid.IllusionerCaptain.OPEN;
import static parzival.cataclysm.character.build.power.illagerrts.raid.IllusionerCaptain.RELEASE;
import static parzival.cataclysm.character.build.power.illagerrts.raid.IllusionerCaptain.RADIUS;

/** A client-only shell on actual block faces. There is deliberately no outer wall or ceiling. */
final class StarfallDomainSurface {
    private static final double BIAS = 0.006, TAU = Math.PI * 2;
    // Cache the concentric survey order once for each ritual size. Regular casts keep their smaller mesh.
    private record Layout(double radius, int extent, int side, List<Offset> order) {
        Layout(double radius) { this(radius, (int)Math.ceil(radius)+1); }
        private Layout(double radius,int extent) { this(radius,extent,extent*2+1,orderedColumns(extent)); }
    }
    private static final Layout DOMAIN = new Layout(RADIUS);
    private static final Layout LAST_STAND = new Layout(parzival.cataclysm.character.build.power.illagerrts.raid.StarfallLastStand.RADIUS);
    private final Layout layout;
    private static final int BELOW = 10, ABOVE = 14;
    private static final Direction[] SIDES = { Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST };
    private static final Box UNIT = new Box(0, 0, 0, 1, 1, 1);
    private static final Vec3d UP = new Vec3d(0, 1, 0);

    private record Offset(int x, int z) {}
    private record Face(Vec3d a, Vec3d b, Vec3d c, Vec3d d, Direction side) {
        void bake(VertexConsumer out, Vec3d origin) {
            vertex(out, origin, a); vertex(out, origin, b); vertex(out, origin, c); vertex(out, origin, d);
        }
        private void vertex(VertexConsumer out, Vec3d origin, Vec3d p) {
            float x = (float) (p.x - origin.x), y = (float) (p.y - origin.y), z = (float) (p.z - origin.z);
            float u = side.getAxis() == Direction.Axis.X ? z : x;
            float v = side == Direction.UP ? z : -y;
            out.vertex(x, y, z).texture(u / 40f, v / 40f).next();
        }
    }

    private static final class Column {
        final Band band;
        final List<Face> faces = new ArrayList<>();
        double groundY = Double.NaN;
        Column(Band band) { this.band = band; }
    }

    // One static mesh per seven-block annulus. Only the changed band is uploaded after a terrain edit.
    private static final int BAND_WIDTH = 7;
    private static final BufferBuilder STAGING = new BufferBuilder(32768);
    private static final class Band {
        final List<Column> columns = new ArrayList<>();
        VertexBuffer mesh;
        boolean dirty;
        long lastUpload = Long.MIN_VALUE / 2;

        void upload(Vec3d origin, long tick) {
            dirty = false;
            lastUpload = tick;
            STAGING.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE);
            for (Column column : columns) for (Face face : column.faces) face.bake(STAGING, origin);
            var data = STAGING.endNullable();
            if (data == null) { close(); return; }
            if (mesh == null) mesh = new VertexBuffer(VertexBuffer.Usage.STATIC);
            mesh.bind();
            mesh.upload(data); // VertexBuffer takes ownership of the built buffer.
        }

        void close() {
            if (mesh != null) { mesh.close(); mesh = null; }
        }
    }

    private static List<Offset> orderedColumns(int extent) {
        var offsets = new ArrayList<Offset>();
        for (int x = -extent; x <= extent; x++) for (int z = -extent; z <= extent; z++)
            if (x*x + z*z <= extent*extent) offsets.add(new Offset(x, z));
        offsets.sort(Comparator.comparingInt(o -> o.x*o.x + o.z*o.z));
        return List.copyOf(offsets);
    }

    private final Vec3d origin;
    private final BlockPos center;
    private final Box bounds;
    private final Column[] columns;
    private final Band[] bands;
    private final BitSet edits;
    private final BlockPos.Mutable pos = new BlockPos.Mutable(), neighbor = new BlockPos.Mutable();
    private final Matrix4f translated = new Matrix4f();
    private int cursor;
    private long tick;

    StarfallDomainSurface(Vec3d origin) { this(origin, false); }

    StarfallDomainSurface(Vec3d origin, boolean finale) {
        layout = finale ? LAST_STAND : DOMAIN;
        columns = new Column[layout.side * layout.side];
        bands = new Band[(int)layout.radius / BAND_WIDTH + 1];
        edits = new BitSet(columns.length);
        this.origin = origin;
        center = BlockPos.ofFloored(origin);
        bounds = new Box(origin.x - layout.extent, center.getY() - BELOW - 1, origin.z - layout.extent,
                origin.x + layout.extent, center.getY() + ABOVE + 3, origin.z + layout.extent);
        for (int i = 0; i < bands.length; i++) bands[i] = new Band();
    }

    boolean visible(Frustum frustum) { return frustum == null || frustum.isVisible(bounds); }

    private int index(int dx, int dz) { return (dz + layout.extent) * layout.side + dx + layout.extent; }

    /** After the initial survey, untouched terrain costs no block queries or mesh uploads. */
    void tick(ClientWorld world, int simultaneous) {
        tick++;
        int budget = Math.max(1, 144 / Math.max(1, simultaneous));
        while (budget > 0 && cursor < layout.order.size()) {
            Offset at = layout.order.get(cursor++);
            scan(world, at.x, at.z);
            budget--;
        }
        int editsLeft = Math.min(budget, Math.max(1, 48 / Math.max(1, simultaneous)));
        for (int slot = edits.nextSetBit(0); slot >= 0 && editsLeft > 0; slot = edits.nextSetBit(slot + 1)) {
            edits.clear(slot);
            scan(world, slot % layout.side - layout.extent, slot / layout.side - layout.extent);
            editsLeft--;
        }
    }

    void blockChanged(BlockPos change) {
        int dy = change.getY() - center.getY();
        if (dy < -BELOW - 1 || dy > ABOVE + 1) return;
        int x = change.getX() - center.getX(), z = change.getZ() - center.getZ();
        if (Math.abs(x) > layout.extent + 1 || Math.abs(z) > layout.extent + 1) return;
        mark(x, z);
        mark(x - 1, z); mark(x + 1, z); mark(x, z - 1); mark(x, z + 1);
    }

    void chunkChanged(int chunkX, int chunkZ) {
        int x0 = chunkX * 16 - center.getX(), z0 = chunkZ * 16 - center.getZ();
        // Adjacent faces may have become visible at a chunk edge.
        for (int dz = Math.max(-layout.extent, z0-1); dz <= Math.min(layout.extent, z0+16); dz++)
            for (int dx = Math.max(-layout.extent, x0-1); dx <= Math.min(layout.extent, x0+16); dx++) mark(dx, dz);
    }

    private void mark(int dx, int dz) {
        if (Math.abs(dx) <= layout.extent && Math.abs(dz) <= layout.extent) {
            int slot = index(dx, dz);
            if (columns[slot] != null) edits.set(slot); // Unvisited columns will read the current state anyway.
        }
    }

    private void scan(ClientWorld world, int dx, int dz) {
        int x = center.getX() + dx, z = center.getZ() + dz, slot = index(dx, dz);
        Column column = columns[slot];
        if (column == null) {
            double distance = Math.hypot(x + 0.5 - origin.x, z + 0.5 - origin.z);
            if (distance > layout.radius) return;
            Band band = bands[(int) distance / BAND_WIDTH];
            columns[slot] = column = new Column(band);
            band.columns.add(column);
        }
        if (!column.faces.isEmpty()) column.band.dirty = true;
        column.faces.clear();
        column.groundY = Double.NaN;
        if (!world.isChunkLoaded(x >> 4, z >> 4)) return;
        WorldChunk chunk = world.getChunk(x >> 4, z >> 4);
        int bottom = Math.max(world.getBottomY(), center.getY() - BELOW);
        int top = Math.min(world.getTopY() - 1, center.getY() + ABOVE);
        for (int y = bottom; y <= top; y++) {
            pos.set(x, y, z);
            var state = chunk.getBlockState(pos);
            if (state.isAir() || state.getRenderType() == BlockRenderType.INVISIBLE) continue;
            if (state.getCollisionShape(world, pos).isEmpty()) continue;
            // Wall and fence collision can extend above the rendered masonry. Coat the visible shape.
            var shape = state.getOutlineShape(world, pos);
            if (shape == VoxelShapes.fullCube()) addBox(world, chunk, column, x, y, z, UNIT);
            else for (Box box : shape.getBoundingBoxes()) addBox(world, chunk, column, x, y, z, box);
        }
    }

    private void addBox(ClientWorld world, WorldChunk chunk, Column column, int x, int y, int z, Box box) {
        // Filter by face size, not block thickness, so doors and connected stone walls keep their broad sides.
        double width = box.getXLength(), depth = box.getZLength(), height = box.getYLength();
        for (Direction side : SIDES) {
            if (side == Direction.UP ? width < 0.25 || depth < 0.25
                    : height < 0.20 || (side.getAxis() == Direction.Axis.X ? depth : width) < 0.25) continue;
            boolean boundary = switch (side) {
                case UP -> box.maxY >= 1;
                case EAST -> box.maxX >= 1;
                case WEST -> box.minX <= 0;
                case SOUTH -> box.maxZ >= 1;
                case NORTH -> box.minZ <= 0;
                default -> false;
            };
            if (boundary) {
                neighbor.set(x + side.getOffsetX(), y + side.getOffsetY(), z + side.getOffsetZ());
                var next = (neighbor.getX() >> 4) == (x >> 4) && (neighbor.getZ() >> 4) == (z >> 4)
                        ? chunk.getBlockState(neighbor) : world.getBlockState(neighbor);
                if (next.isSideSolidFullSquare(world, neighbor, side.getOpposite())) continue;
            }
            double x0 = x + box.minX, x1 = x + box.maxX, z0 = z + box.minZ, z1 = z + box.maxZ;
            double y0 = y + box.minY, y1 = y + box.maxY;
            if (side == Direction.UP && (Double.isNaN(column.groundY) ||
                    Math.abs(y1 - origin.y) < Math.abs(column.groundY - origin.y))) column.groundY = y1;
            // Exterior winding lets GPU backface culling reject hidden orientations.
            Face face = switch (side) {
                case UP -> face(x0,y1+BIAS,z0, 0,0,z1-z0, x1-x0,0,0, side);
                case EAST -> face(x1+BIAS,y0,z0, 0,y1-y0,0, 0,0,z1-z0, side);
                case WEST -> face(x0-BIAS,y0,z0, 0,0,z1-z0, 0,y1-y0,0, side);
                case NORTH -> face(x0,y0,z0-BIAS, 0,y1-y0,0, x1-x0,0,0, side);
                case SOUTH -> face(x0,y0,z1+BIAS, x1-x0,0,0, 0,y1-y0,0, side);
                default -> throw new IllegalStateException();
            };
            column.faces.add(face);
            column.band.dirty = true;
        }
    }

    private static Face face(double x, double y, double z, double ux, double uy, double uz,
                             double vx, double vy, double vz, Direction normal) {
        Vec3d a = new Vec3d(x, y, z);
        return new Face(a, a.add(ux,uy,uz), a.add(ux+vx,uy+vy,uz+vz), a.add(vx,vy,vz), normal);
    }

    static double wave(double age) {
        if (age < OPEN || age >= RELEASE) return 0;
        return (RADIUS + 0.3) * MathHelper.clamp((age - OPEN) / 30.0, 0, 1);
    }

    /**
     * The radius of the domain's outer line ({@link #drawCircles}) while its edge has spread {@code wave} blocks out,
     * or 0 before it is drawn. The floor is cut exactly on it (2026-12-08: "is it posible to have it cut out exactly on
     * the outer line?").
     */
    static double rim(double wave) {
        return wave < 0.8 ? 0 : Math.max(0.35, wave - 0.8);
    }

    void drawPortal(Matrix4f view, Matrix4f projection, Vec3d eye, float radius, double dx, double dz) {
        float edge = (float) rim(radius);
        if (edge < .05) return;
        translated.set(view).translate((float) (origin.x - eye.x), (float) (origin.y - eye.y), (float) (origin.z - eye.z));
        StarfallDomainMaterial.radius(edge, (float)dx, (float)dz);
        double far = radius + Math.hypot(dx,dz);
        for (int i = 0; i < bands.length && i * BAND_WIDTH <= far; i++) {
            Band band = bands[i];
            // Coalesce terrain changes and initial sampling. A stationary, complete cast never reuploads.
            if (band.dirty && tick - band.lastUpload >= 4) band.upload(origin, tick);
            if (band.mesh != null) {
                band.mesh.bind();
                band.mesh.draw(translated, projection, StarfallDomainMaterial.shader());
            }
        }
    }

    void close() {
        for (Band band : bands) band.close();
    }

    double height(double x, double z) {
        int dx = MathHelper.floor(x) - center.getX(), dz = MathHelper.floor(z) - center.getZ();
        if (Math.abs(dx) > layout.extent || Math.abs(dz) > layout.extent) return origin.y;
        Column c = columns[index(dx, dz)];
        return c != null && !Double.isNaN(c.groundY) ? c.groundY : origin.y;
    }

    /** Return a real exposed UP face under the sample, including partial slabs and stairs. */
    Vec3d soulFoot(ClientWorld world,double x,double z) {
        int dx=MathHelper.floor(x)-center.getX(),dz=MathHelper.floor(z)-center.getZ();
        if(Math.abs(dx)>layout.extent || Math.abs(dz)>layout.extent)return null;
        Column column=columns[index(dx,dz)];
        if(column==null||Double.isNaN(column.groundY))return null;
        for(Face face:column.faces){
            if(face.side!=Direction.UP || Math.abs(face.a.y-BIAS-column.groundY)>.012
                    || x<face.a.x||x>face.c.x||z<face.a.z||z>face.c.z)continue;
            double y=face.a.y+.085;
            // Keep the full ascent clear. Skip enclosed ceilings and do not let stale/unloaded
            // mesh entries or the hole beside a partial block produce a wisp suspended in air.
            if(!world.isChunkLoaded(MathHelper.floor(x)>>4,MathHelper.floor(z)>>4)
                    ||!world.isSpaceEmpty(null,new Box(x-.14,y,z-.14,x+.14,y+3.0,z+.14)))return null;
            return new Vec3d(x,y,z);
        }
        return null;
    }

    Vec3d rim(double angle, double radius, double lift, double dx, double dz) {
        double x = origin.x + dx + Math.cos(angle) * radius, z = origin.z + dz + Math.sin(angle) * radius;
        return new Vec3d(x, height(x, z) + lift, z);
    }

    private static final int CIRCLE = 128;
    private static final double[] RIM_X = new double[CIRCLE + 1], RIM_Z = new double[CIRCLE + 1];
    static {
        for (int i = 0; i <= CIRCLE; i++) {
            double theta = (i % CIRCLE) * TAU / CIRCLE;
            RIM_X[i] = Math.cos(theta);
            RIM_Z[i] = Math.sin(theta);
        }
    }

    void drawCircles(Geometry g, double age, double wave, double dx, double dz, float opacity) {
        double radius = rim(wave);
        if (radius <= 0) return;
        float alpha = opacity * (float) MathHelper.clamp((age - OPEN) / 12, 0, 1);
        boolean distant = g.eye().squaredDistanceTo(origin) > 48 * 48;
        int stride = distant ? 2 : 1;
        // Full cyan rim, fine inner orbit and a raised violet orbit. Keep each closed band at
        // least 64-sided. Moving highlights travel along the rings instead of rotating the ground mesh.
        for (int band = 0; band < 3; band++) {
            double r = band == 0 ? radius : band == 1 ? radius - 1.28 : radius + .46;
            if (r <= .15) continue;
            double lift = band == 2 ? .80 + .12 * Math.sin(age * .055) : .11;
            double width = band == 0 ? .076 : band == 1 ? .033 : .043;
            int rgb = band == 0 ? 0x9DEBFF : band == 1 ? 0x9E9BFF : 0x927AFF;
            double cx = origin.x + dx, cz = origin.z + dz;
            double x = cx + r, z = cz, y = height(x,z) + lift;
            int shift = (int)(age * (band == 1 ? -.78 : .58));
            for (int i = stride; i <= CIRCLE; i += stride) {
                double nx = cx + RIM_X[i] * r, nz = cz + RIM_Z[i] * r, ny = height(nx,nz) + lift;
                if (Math.abs(ny - y) < 1.4) {
                    int pulse = (i + shift) & 31;
                    float a = alpha * (band == 0 ? .86F : band == 1 ? .61F : .46F);
                    if (pulse < 8) a += alpha * (8 - pulse) * .017F;
                    double sx = width * .5 * (RIM_X[i-stride] + RIM_X[i]), sz = width * .5 * (RIM_Z[i-stride] + RIM_Z[i]);
                    if (!distant && band == 0) g.strip(x,y,z,nx,ny,nz,sx*2.35,0,sz*2.35,0x345DFF,a*.28F);
                    g.strip(x,y,z,nx,ny,nz,sx,0,sz,rgb,a);
                }
                x=nx; y=ny; z=nz;
            }
        }
        float strength = alpha * (float) MathHelper.clamp((wave - layout.radius * 0.60) / 6, 0, 1);
        if (strength <= 0) return;
        for (int i = 0; i < 8; i++) {
            double bearing = TAU * i / 8;
            Vec3d tangent = new Vec3d(-Math.sin(bearing), 0, Math.cos(bearing));
            Vec3d at = rim(bearing, radius - 0.35, 1.47 + Math.sin(age * 0.067 + i) * 0.12, dx, dz);
            if (g.visible(at, 1.65, 92)) seal(g, at, tangent, age, i, strength, g.eye().squaredDistanceTo(at) > 36 * 36);
        }
    }

    private static void seal(Geometry g, Vec3d at, Vec3d right, double age, int slot, float alpha, boolean distant) {
        double rotation = (age * .020 + slot * .57) * ((slot & 1) == 0 ? 1 : -1);
        int stride = distant ? 4 : 2;
        // A complete outer circle around three moving circular arcs. The previous pair of central
        // triangles dominated the small seal and made it read as a six-pointed polygon.
        for (int ring = 0; ring < (distant ? 2 : 3); ring++) {
            double r = ring == 0 ? 1.13 : ring == 1 ? .88 : .43;
            int shift = (int)(rotation * CIRCLE / TAU) * (ring == 1 ? 1 : -1);
            double w = ring == 0 ? .034 : .024;
            double outer = r + w, inner = r - w;
            int color = ring == 1 ? 0x9388FF : 0x9AEAFF, opacity = (int)(alpha * 255);
            // Shared angular samples form a continuous annulus without allocating per-segment vectors.
            for (int i = stride; i <= CIRCLE; i += stride) {
                if (ring != 0 && ((i + shift) & 63) >= (ring == 1 ? 49 : 37)) continue;
                int a = i - stride;
                double ax = right.x * RIM_X[a], ay = RIM_Z[a], az = right.z * RIM_X[a];
                double bx = right.x * RIM_X[i], by = RIM_Z[i], bz = right.z * RIM_X[i];
                // In pixels (2026-12-08), along the middle of the ring.
                g.line(at.x + ax * r, at.y + ay * r, at.z + az * r, at.x + bx * r, at.y + by * r, at.z + bz * r,
                        outer - inner, color, opacity);
            }
        }
        Vec3d mote = diskPoint(at, right, rotation, .64);
        stroke(g, mote.add(0,-.076,0), mote.add(0,.076,0), right, .054, 0xC7F9FF, alpha);
    }

    private static Vec3d diskPoint(Vec3d center, Vec3d right, double angle, double r) {
        return center.add(right.multiply(Math.cos(angle) * r)).add(0, Math.sin(angle) * r, 0);
    }

    private static void stroke(Geometry g, Vec3d a, Vec3d b, Vec3d right, double w, int rgb, float alpha) {
        Vec3d delta = b.subtract(a);
        Vec3d normal = right.multiply(-delta.y).add(0, delta.dotProduct(right), 0).normalize().multiply(w);
        g.strip(a, b, normal, rgb, alpha);
    }
}
