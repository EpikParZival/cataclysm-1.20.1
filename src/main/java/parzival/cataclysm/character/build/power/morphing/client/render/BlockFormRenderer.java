package parzival.cataclysm.character.build.power.morphing.client.render;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.block.CampfireBlock;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.world.BlockRenderView;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandler;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry;
import net.minecraft.block.EnchantingTableBlock;
import net.minecraft.block.ShulkerBoxBlock;
import net.minecraft.block.entity.EnchantingTableBlockEntity;
import net.minecraft.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.client.texture.Sprite;
import net.minecraft.fluid.FluidState;
import net.minecraft.util.math.Direction;
import org.joml.Matrix4f;
import net.minecraft.block.BannerBlock;
import net.minecraft.block.BedBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.EnderChestBlock;
import net.minecraft.block.WallBannerBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.EnderChestBlockEntity;
import net.minecraft.block.entity.LidOpenable;
import net.minecraft.block.enums.StairShape;
import net.minecraft.block.enums.WallShape;
import net.minecraft.block.enums.WireConnection;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.block.BlockRenderManager;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.state.property.Property;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.EmptyBlockView;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.morphing.MorphHolder;
import parzival.cataclysm.character.build.power.morphing.MorphState;
import parzival.cataclysm.character.build.power.morphing.block.BlockFormShape;
import parzival.cataclysm.character.build.power.morphing.block.BlockFormShape.Part;
import parzival.cataclysm.character.build.power.morphing.block.BlockFormToggles;
import parzival.cataclysm.character.build.power.morphing.block.BlockMorphHandler;
import parzival.cataclysm.character.build.power.morphing.client.ClientMorphs;
import parzival.cataclysm.character.build.power.morphing.client.render.MorphRenderScopes;

/**
 * Draws a player who is wearing a block.
 *
 * <p>What the form is made of — the door's top half, the bed's other half, the tent's four pieces —
 * is {@link BlockFormShape#partsOf}, shared with the server, which sizes the box from it.</p>
 *
 * <h2>Lit like a placed block</h2>
 * <p>A form in the world is drawn the way a falling sand block is: through the block model renderer
 * with the world and a position, into the world's own block layers. So it gets what a placed block
 * gets and an entity does not: smooth lighting and corner shadows from the blocks around it, the
 * fixed shading that makes a block's sides darker than its top, and the biome's tint. Each part is
 * lit from where it actually is. Drawn as an entity, a stone form had an entity's even light and
 * its own shading, and stood out from the stone around it.</p>
 *
 * <h2>How one part is drawn</h2>
 * <p>A block's render type says how the world draws it, and a part follows it:</p>
 * <ul>
 *   <li><b>{@code MODEL}</b> — the baked model, plus the block entity's renderer if it has one: the
 *       bell itself, the enchanting table's book.</li>
 *   <li><b>{@code INVISIBLE}</b> with a block entity — the renderer alone. In 1.20.1 this is the
 *       default for <em>every</em> block entity block ({@code BlockWithEntity} returns it), so signs,
 *       heads, banners, decorated pots and the end portal are drawn entirely by their renderer.</li>
 *   <li><b>{@code ENTITYBLOCK_ANIMATED}</b> — chests, shulker boxes, conduits: their renderer, with
 *       the world set so it reads the facing ({@code renderBlockAsEntity} is the fallback for one
 *       that has none). A chest somebody is looking into is drawn from a block entity kept for that
 *       wearer, so its lid can lift.</li>
 * </ul>
 * <p>Three exceptions come first. <b>Vanilla-drawn beds</b> go to their renderer a half at a time,
 * with the world set, which is how it turns them. <b>Other beds</b> are never
 * handed that renderer: coffins and sleeping bags create a vanilla bed block entity, so its renderer
 * is vanilla's bed, and that is the black bed they used to come out as. And blocks <b>Enhanced Block
 * Entities</b> takes over report {@code MODEL} and hand vanilla a complete static fallback, so they
 * get the model alone.</p>
 *
 * <h2>One block entity per block state</h2>
 * <p>Made on first use and kept, with the client world set because several renderers read it. A
 * renderer or constructor that throws gets that block skipped from then on and logged once. The
 * renderer draws on its own copy of the matrix stack, so a throw cannot unbalance the caller's.</p>
 */
public final class BlockFormRenderer {

    private static final Map<BlockState, BlockEntity> BLOCK_ENTITIES = new HashMap<>();
    private static final Map<BlockState, double[]> CENTRES = new HashMap<>();
    private static final Set<Block> BROKEN = new HashSet<>();

    /** Each wearer's own block entity, where one per wearer is needed; see {@link #tickPersonal}. */
    private static final Map<Integer, BlockEntity> PERSONAL = new HashMap<>();
    /** Whether each wearer's lid was last told it was open, so it is only told when that changes. */
    private static final Map<Integer, Boolean> LID_WAS_OPEN = new HashMap<>();
    /** Where a wearer's own block entity says it is: far below the world, with nothing near it. */
    private static final BlockPos NOWHERE = new BlockPos(0, -10000, 0);

    private static final Random RANDOM = Random.create();

    @Nullable
    private static java.lang.reflect.Field ebeBlocks = findEbeBlocks();

    private BlockFormRenderer() {}

    public static void register() {
        // Block entities hold the world they were given; a stale one would outlive its world.
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            BLOCK_ENTITIES.clear();
            CENTRES.clear();
            PERSONAL.clear();
            LID_WAS_OPEN.clear();
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            tickTurns(client);
            tickParticles(client);
            tickPersonal(client);
        });
        WorldRenderEvents.BEFORE_DEBUG_RENDER.register(BlockFormRenderer::drawOutline);
        WorldRenderEvents.AFTER_ENTITIES.register(BlockFormRenderer::drawBeams);
    }

    /**
     * Each set-down beacon form's beam, drawn with the world rather than with the form.
     *
     * <p>A placed beacon's beam is drawn whenever the beacon is in range, even with the block itself
     * off screen, and from inside it. A form's had been drawn as part of the form, which is only
     * drawn while its box is in view, and never at all for its own wearer in first person — so the
     * wearer, standing on their pyramid looking up, saw no beam, and nobody saw one without the block
     * in view. The client worked the beam out all along (a check for a dark beacon never fired); it
     * just never drew it where anyone was looking. Drawn here from the wearer's beacon
     * ({@link #tickPersonal}), the way vanilla's renderer draws a placed one.</p>
     */
    private static void drawBeams(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        VertexConsumerProvider consumers = context.consumers();
        if (client.world == null || consumers == null || PERSONAL.isEmpty()) return;

        float tickDelta = context.tickDelta();
        Vec3d camera = context.camera().getPos();
        MatrixStack matrices = context.matrixStack();
        long time = client.world.getTime();
        for (PlayerEntity player : client.world.getPlayers()) {
            if (!(PERSONAL.get(player.getId()) instanceof net.minecraft.block.entity.BeaconBlockEntity beacon)) continue;
            if (!BlockMorphHandler.isSnapped(player)) continue;
            List<net.minecraft.block.entity.BeaconBlockEntity.BeamSegment> segments = beacon.getBeamSegments();
            if (segments.isEmpty()) continue;

            Vec3d feet = player.getLerpedPos(tickDelta);
            matrices.push();
            // The corner of its block space, as a placed beacon's renderer is handed it.
            matrices.translate(feet.x - 0.5D - camera.x, feet.y - camera.y, feet.z - 0.5D - camera.z);
            int from = 0;
            for (int i = 0; i < segments.size(); i++) {
                var segment = segments.get(i);
                int height = i == segments.size() - 1
                        ? net.minecraft.client.render.block.entity.BeaconBlockEntityRenderer.MAX_BEAM_HEIGHT
                        : segment.getHeight();
                net.minecraft.client.render.block.entity.BeaconBlockEntityRenderer.renderBeam(matrices, consumers,
                        net.minecraft.client.render.block.entity.BeaconBlockEntityRenderer.BEAM_TEXTURE, tickDelta,
                        1.0F, time, from, height, segment.getColor(), 0.2F, 0.25F);
                from += segment.getHeight();
            }
            matrices.pop();
        }
    }

    /**
     * The black outline a placed block shows when you look at it, around a block form you look at:
     * every part's outline shape, turned and placed as the form is drawn. A block form is an entity,
     * so the world draws no outline for it, and looking straight at one showed nothing — which, next
     * to the real blocks that all light up when looked at, gave it away.
     */
    private static void drawOutline(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.options.hudHidden || !(client.crosshairTarget instanceof EntityHitResult hit)) return;
        if (!(hit.getEntity() instanceof PlayerEntity player) || player == client.getCameraEntity()) return;
        BlockState worn = wornBy(player);
        VertexConsumerProvider consumers = context.consumers();
        if (worn == null || consumers == null) return;

        float tickDelta = context.tickDelta();
        Pose pose = poseOf(player, worn, tickDelta);
        Vec3d camera = context.camera().getPos();
        Vec3d feet = player.getLerpedPos(tickDelta);

        MatrixStack matrices = context.matrixStack();
        matrices.push();
        matrices.translate(feet.x - camera.x, feet.y - camera.y, feet.z - camera.z);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(pose.turn()));
        matrices.translate(-0.5D, 0.0D, -0.5D);

        VertexConsumer lines = consumers.getBuffer(RenderLayer.getLines());
        MatrixStack.Entry entry = matrices.peek();
        for (Part part : partsOf(pose.shown())) {
            VoxelShape shape;
            try {
                shape = part.state().getOutlineShape(EmptyBlockView.INSTANCE, BlockPos.ORIGIN);
            } catch (RuntimeException failed) {
                shape = VoxelShapes.fullCube();
            }
            float dx = part.dx(), dy = part.dy(), dz = part.dz();
            // Vanilla's own outline: black at 40%, each edge a line with its direction as the normal.
            shape.forEachEdge((x1, y1, z1, x2, y2, z2) -> {
                float nx = (float) (x2 - x1), ny = (float) (y2 - y1), nz = (float) (z2 - z1);
                float length = MathHelper.sqrt(nx * nx + ny * ny + nz * nz);
                nx /= length;
                ny /= length;
                nz /= length;
                lines.vertex(entry.getPositionMatrix(), (float) x1 + dx, (float) y1 + dy, (float) z1 + dz)
                        .color(0.0F, 0.0F, 0.0F, 0.4F).normal(entry.getNormalMatrix(), nx, ny, nz).next();
                lines.vertex(entry.getPositionMatrix(), (float) x2 + dx, (float) y2 + dy, (float) z2 + dz)
                        .color(0.0F, 0.0F, 0.0F, 0.4F).normal(entry.getNormalMatrix(), nx, ny, nz).next();
            });
        }
        matrices.pop();
    }

    /** Draws {@code state} centred on the player's feet, at the entity render offset {@code x, y, z}. */
    public static void render(BlockState state, PlayerEntity player, double x, double y, double z,
                              float tickDelta, MatrixStack matrices, VertexConsumerProvider consumers,
                              int light) {
        World world = player.getWorld();
        Pose pose = poseOf(player, state, tickDelta);
        Vec3d feet = player.getLerpedPos(tickDelta);
        BlockEntity personal = personalOf(player, tickDelta);
        boolean inGui = MorphRenderScopes.isDrawingIntoGui();
        boolean square = pose.turn() == 0.0F;

        matrices.push();
        matrices.translate(x, y, z);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(pose.turn()));
        // Drawn in its own block space, the way it sits when placed: a button touches the side of
        // its block, so it touches the wall it is snapped against. It is the camera that moves onto
        // the button instead — see cameraOffset.
        matrices.translate(-0.5D, 0.0D, -0.5D);

        int quarter = BlockFormShape.quarterOf(pose.turn());
        List<Part> parts = partsOf(pose.shown());
        long primed = inGui ? -1L : ClientMorphs.primedFor(player.getId(), world);
        for (int i = 0; i < parts.size(); i++) {
            Part part = parts.get(i);
            // Where this part really is, to be lit from there: its middle, turned with the form.
            Vec3d middle = new Vec3d(part.dx(), part.dy() + 0.5D, part.dz())
                    .rotateY((float) Math.toRadians(pose.turn()));
            BlockPos litFrom = BlockPos.ofFloored(feet.add(middle));

            matrices.push();
            matrices.translate(part.dx(), part.dy(), part.dz());
            if (inGui) {
                // The inventory's portrait: lit like an icon, not by wherever the wearer is standing.
                drawInGui(part.state(), world, player.getBlockPos(), matrices, consumers);
            } else if (primed >= 0L && part.state().getBlock() instanceof net.minecraft.block.TntBlock) {
                drawPrimed(part.state(), primed + tickDelta, matrices, consumers, light);
            } else {
                drawInWorld(part.state(), world, litFrom, quarter, i == 0 ? personal : null, tickDelta, matrices, consumers);
                if (!part.state().getFluidState().isEmpty()) {
                    drawFluid(part.state().getFluidState(), world, litFrom, square, matrices, consumers);
                }
            }
            matrices.pop();
        }

        if (!inGui && square && BlockMorphHandler.isSnapped(player)) {
            drawGroundShadow(world, player.getBlockPos(), parts, matrices, consumers);
        }

        matrices.pop();
    }

    /** Primed TNT's own fuse, in ticks: four seconds. */
    private static final float FUSE_TICKS = 80.0F;

    /**
     * A lit TNT form, drawn as primed TNT is: flashing white every quarter second, and swelling over
     * its last half second.
     *
     * @param burnt ticks since it was lit
     */
    private static void drawPrimed(BlockState state, float burnt, MatrixStack matrices,
                                   VertexConsumerProvider consumers, int light) {
        float left = Math.max(0.0F, FUSE_TICKS - burnt);
        matrices.push();
        if (left < 10.0F) {
            float swell = MathHelper.clamp(1.0F - left / 10.0F, 0.0F, 1.0F);
            swell *= swell;
            swell *= swell;
            float scale = 1.0F + swell * 0.3F;
            matrices.translate(0.5D, 0.5D, 0.5D);
            matrices.scale(scale, scale, scale);
            matrices.translate(-0.5D, -0.5D, -0.5D);
        }
        net.minecraft.client.render.entity.TntMinecartEntityRenderer.renderFlashingBlock(
                MinecraftClient.getInstance().getBlockRenderManager(), state, matrices, consumers, light,
                (int) left / 5 % 2 == 0);
        matrices.pop();
    }

    /**
     * Water in a waterlogged form, as the world draws it in a waterlogged block: the fluid's own
     * texture and biome colour, eight ninths full, lit from where it is. Without it a waterlogged form
     * looked exactly like a dry one, so waterlogging one seemed to do nothing. A side against water in
     * the world is left out, as the world leaves out the side between two waters.
     */
    private static void drawFluid(FluidState fluid, World world, BlockPos litFrom, boolean square,
                                  MatrixStack matrices, VertexConsumerProvider consumers) {
        FluidRenderHandler handler = FluidRenderHandlerRegistry.INSTANCE.get(fluid.getFluid());
        if (handler == null) return;
        Sprite[] sprites = handler.getFluidSprites(world, litFrom, fluid);
        if (sprites == null || sprites.length == 0 || sprites[0] == null) return;

        Sprite sprite = sprites[0];
        int colour = handler.getFluidColor(world, litFrom, fluid);
        float r = (colour >> 16 & 0xFF) / 255.0F;
        float g = (colour >> 8 & 0xFF) / 255.0F;
        float b = (colour & 0xFF) / 255.0F;
        float top = Math.min(fluid.getHeight(), 8.0F / 9.0F);
        int light = WorldRenderer.getLightmapCoordinates(world, litFrom);

        VertexConsumer buffer = consumers.getBuffer(RenderLayer.getTranslucentMovingBlock());
        MatrixStack.Entry entry = matrices.peek();
        float u0 = sprite.getMinU(), u1 = sprite.getMaxU(), v0 = sprite.getMinV(), v1 = sprite.getMaxV();
        float vTop = v0 + (v1 - v0) * (1.0F - top);

        if (!square || !sameFluid(world, litFrom.up(), fluid)) {
            fluidQuad(buffer, entry, r, g, b, light, 0, 1, 0,
                    0, top, 0, u0, v0, 0, top, 1, u0, v1, 1, top, 1, u1, v1, 1, top, 0, u1, v0);
        }
        if (!square || !sameFluid(world, litFrom.north(), fluid)) {
            fluidQuad(buffer, entry, r, g, b, light, 0, 0, -1,
                    0, top, 0, u1, vTop, 1, top, 0, u0, vTop, 1, 0, 0, u0, v1, 0, 0, 0, u1, v1);
        }
        if (!square || !sameFluid(world, litFrom.south(), fluid)) {
            fluidQuad(buffer, entry, r, g, b, light, 0, 0, 1,
                    1, top, 1, u1, vTop, 0, top, 1, u0, vTop, 0, 0, 1, u0, v1, 1, 0, 1, u1, v1);
        }
        if (!square || !sameFluid(world, litFrom.west(), fluid)) {
            fluidQuad(buffer, entry, r, g, b, light, -1, 0, 0,
                    0, top, 1, u1, vTop, 0, top, 0, u0, vTop, 0, 0, 0, u0, v1, 0, 0, 1, u1, v1);
        }
        if (!square || !sameFluid(world, litFrom.east(), fluid)) {
            fluidQuad(buffer, entry, r, g, b, light, 1, 0, 0,
                    1, top, 0, u1, vTop, 1, top, 1, u0, vTop, 1, 0, 1, u0, v1, 1, 0, 0, u1, v1);
        }
    }

    private static boolean sameFluid(World world, BlockPos pos, FluidState fluid) {
        return world.getFluidState(pos).getFluid().matchesType(fluid.getFluid());
    }

    /** One face of fluid, four corners wound counter-clockwise as seen from outside it. */
    private static void fluidQuad(VertexConsumer buffer, MatrixStack.Entry entry, float r, float g, float b,
                                  int light, float nx, float ny, float nz,
                                  float x1, float y1, float z1, float u1, float v1,
                                  float x2, float y2, float z2, float u2, float v2,
                                  float x3, float y3, float z3, float u3, float v3,
                                  float x4, float y4, float z4, float u4, float v4) {
        buffer.vertex(entry.getPositionMatrix(), x1, y1, z1).color(r, g, b, 1.0F).texture(u1, v1).light(light)
                .normal(entry.getNormalMatrix(), nx, ny, nz).next();
        buffer.vertex(entry.getPositionMatrix(), x2, y2, z2).color(r, g, b, 1.0F).texture(u2, v2).light(light)
                .normal(entry.getNormalMatrix(), nx, ny, nz).next();
        buffer.vertex(entry.getPositionMatrix(), x3, y3, z3).color(r, g, b, 1.0F).texture(u3, v3).light(light)
                .normal(entry.getNormalMatrix(), nx, ny, nz).next();
        buffer.vertex(entry.getPositionMatrix(), x4, y4, z4).color(r, g, b, 1.0F).texture(u4, v4).light(light)
                .normal(entry.getNormalMatrix(), nx, ny, nz).next();
    }

    /**
     * The shading a placed block leaves on the ground around it.
     *
     * <p>A solid block darkens the corners of the ground beside it — vanilla's smooth lighting counts
     * each block around a corner of a face as blocking some of its light — and that soft edge at the
     * foot of every block is most of what makes blocks look like they sit on the ground. The world
     * works it out from the blocks in it, and a form is not one of them, so a set-down stone form
     * stood on the grass with none. This lays the same shading over the ground beside it: each
     * corner of a neighbouring patch of ground darkened as vanilla's own sum darkens it, and blended
     * across the patch as the world blends it.</p>
     *
     * <p>Only for set-down forms, which line up with the ground, and only their solid, full-block
     * parts at foot level; only on ground whose top is a full face; and only with smooth lighting on,
     * as the world's own is.</p>
     */
    private static void drawGroundShadow(World world, BlockPos origin, List<Part> parts, MatrixStack matrices,
                                          VertexConsumerProvider consumers) {
        if (!MinecraftClient.isAmbientOcclusionEnabled()) return;

        Set<Long> solid = new HashSet<>();
        for (Part part : parts) {
            if (part.dy() != 0) continue;
            try {
                if (!part.state().isOpaqueFullCube(EmptyBlockView.INSTANCE, BlockPos.ORIGIN)) continue;
            } catch (RuntimeException failed) {
                continue;
            }
            solid.add(BlockPos.asLong(part.dx(), 0, part.dz()));
        }
        if (solid.isEmpty()) return;

        VertexConsumer buffer = consumers.getBuffer(RenderLayer.getDebugQuads());
        Matrix4f matrix = matrices.peek().getPositionMatrix();
        Set<Long> shaded = new HashSet<>();
        for (long cell : solid) {
            int cx = BlockPos.unpackLongX(cell);
            int cz = BlockPos.unpackLongZ(cell);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    int nx = cx + dx;
                    int nz = cz + dz;
                    long neighbour = BlockPos.asLong(nx, 0, nz);
                    if (solid.contains(neighbour) || !shaded.add(neighbour)) continue;

                    BlockPos air = origin.add(nx, 0, nz);
                    if (world.getBlockState(air).isOpaqueFullCube(world, air)) continue;
                    BlockPos ground = air.down();
                    if (!world.getBlockState(ground).isSideSolidFullSquare(world, ground, Direction.UP)) continue;

                    float y = 0.002F;
                    shadowVertex(buffer, matrix, solid, nx, y, nz);
                    shadowVertex(buffer, matrix, solid, nx, y, nz + 1);
                    shadowVertex(buffer, matrix, solid, nx + 1, y, nz + 1);
                    shadowVertex(buffer, matrix, solid, nx + 1, y, nz);
                }
            }
        }
    }

    /**
     * One corner of shaded ground, as dark as vanilla's smooth lighting makes it: of the four block
     * spaces that meet above that corner, each solid one blocks 80% of its share of light, and where
     * both sides are solid the diagonal counts as solid too.
     */
    private static void shadowVertex(VertexConsumer buffer, Matrix4f matrix, Set<Long> solid, int x, float y, int z) {
        // The four block spaces round the corner (x, z) are those whose minimum corner is x-1..x, z-1..z.
        int count = 0;
        boolean a = solid.contains(BlockPos.asLong(x - 1, 0, z - 1));
        boolean b = solid.contains(BlockPos.asLong(x, 0, z - 1));
        boolean c = solid.contains(BlockPos.asLong(x - 1, 0, z));
        boolean d = solid.contains(BlockPos.asLong(x, 0, z));
        for (boolean each : new boolean[] {a, b, c, d}) if (each) count++;
        // Two solid across a corner from each other block the diagonal between them as well.
        if (count == 2 && ((a && d) || (b && c))) count = 3;
        float brightness = (count * 0.2F + (4 - count)) / 4.0F;
        buffer.vertex(matrix, x, y, z).color(0.0F, 0.0F, 0.0F, 1.0F - brightness).next();
    }

    /**
     * How a worn block is turned this frame: the state to draw, and the extra turn to draw it at.
     *
     * <h2>Set down</h2>
     * <p>The worn state already faces the way it was set down; the server turned it then
     * ({@link BlockFormShape#orient}). It is drawn as it is, joined up to the blocks around it, and
     * square to the world — a block with nothing to face is never turned, as a placed stone is never
     * turned, so its texture and its lighting line up with the blocks beside it.</p>
     *
     * <h2>Walking</h2>
     * <p>The unturned state, turned with the wearer's head ({@link BlockFormShape#freeTurn}), so the
     * front of the block is where they look: smoothly for a one-block form, and in quarter steps for
     * a wider one, whose box can only turn that way. The head, not the body: a body lags the head
     * and swings round late, and a block that faced the body faced the wrong way half the time.</p>
     */
    public record Pose(BlockState shown, float turn) {}

    public static Pose poseOf(PlayerEntity player, BlockState state, float tickDelta) {
        if (BlockMorphHandler.isSnapped(player)) {
            return new Pose(connectedTo(player.getWorld(), player.getBlockPos(), state), 0.0F);
        }
        BlockFormShape.Stance stance = BlockFormShape.stanceOf(player, state);
        if (BlockFormToggles.isWallVariant(state)) return new Pose(stance.shown(), 0.0F);
        if (!BlockFormShape.isWide(stance.shown())) {
            float head = MathHelper.lerpAngleDegrees(tickDelta, player.prevHeadYaw, player.headYaw);
            return new Pose(stance.shown(), BlockFormShape.freeTurn(stance.shown(), head));
        }

        float[] turn = TURNS.get(player.getId());
        float drawn = turn == null ? stance.quarter() * 90.0F : MathHelper.lerpAngleDegrees(tickDelta, turn[0], turn[1]);
        return new Pose(stance.shown(), drawn);
    }

    /**
     * Each wide walking form's drawn turn, easing round to the quarter its box is turned to.
     *
     * <p>A bed or a tent covers more than one block of ground, and its box can only turn in quarters,
     * so it is drawn facing whole quarters too and swings round to the next one over a few ticks
     * when the wearer looks far enough round, rather than jumping. (A one-block form turns smoothly
     * with the head instead; a quarter-stepping one was tried, and a block that only faced four ways
     * looked stiff for the sake of a box nobody sees.) Tracked for every form, set down or not, so
     * walking off the grid starts from the quarter the wearer is already facing.</p>
     */
    private static final Map<Integer, float[]> TURNS = new HashMap<>();

    private static void tickTurns(MinecraftClient client) {
        if (client.world == null) {
            TURNS.clear();
            return;
        }
        Set<Integer> seen = new HashSet<>();
        for (PlayerEntity player : client.world.getPlayers()) {
            BlockState worn = wornBy(player);
            if (worn == null) continue;
            seen.add(player.getId());
            float target = BlockFormShape.quarterOf(BlockFormShape.freeTurn(worn, player.getYaw())) * 90.0F;
            float[] turn = TURNS.computeIfAbsent(player.getId(), id -> new float[] {target, target});
            turn[0] = turn[1];
            float left = MathHelper.wrapDegrees(target - turn[1]);
            turn[1] = Math.abs(left) < 0.5F ? target : turn[1] + left * 0.45F;
        }
        TURNS.keySet().retainAll(seen);
    }

    /**
     * {@code state} joined up to the blocks around it, the way a placed fence, wall, pane or stair
     * would be — so a wall form set down next to a wall meets it. (The real wall meets it back from
     * the server's side, in {@code BlockFormAnchors}.)
     *
     * <p>Vanilla's own neighbour update does the work ({@code Block.postProcessState}), but only its
     * connections are kept: the rest of what it decides is about a block that really is there, and
     * would undo a chosen dust shape, or turn a door half or an unsupported wall torch to air.</p>
     */
    private static BlockState connectedTo(World world, BlockPos at, BlockState state) {
        BlockState wired = wiredTo(world, at, state);
        if (wired != null) return wired;

        BlockState processed;
        try {
            processed = Block.postProcessState(state, world, at);
        } catch (RuntimeException failed) {
            return state;
        }
        if (!processed.isOf(state.getBlock())) return state;

        BlockState result = state;
        for (Property<?> property : state.getProperties()) {
            if (isConnection(property)) result = with(result, property, processed.get(property));
        }
        return result;
    }

    /**
     * A dust form joined up to the dust and redstone around it, the way placed dust is: one
     * neighbour makes a line through, two make a corner or a line, and so on. Null when it is not
     * dust, or when there is nothing beside it to join — then the shape chosen with sneak stands.
     *
     * <p>Worked out from a dot, because vanilla keeps a dot a dot when nothing is there, and that is
     * the only way to tell "nothing to join" from "joined on all four sides".</p>
     */
    @Nullable
    private static BlockState wiredTo(World world, BlockPos at, BlockState state) {
        List<Property<WireConnection>> sides = wireSidesOf(state);
        if (sides.size() != 4) return null;

        BlockState dot = state;
        for (Property<WireConnection> side : sides) dot = dot.with(side, WireConnection.NONE);

        BlockState processed;
        try {
            processed = Block.postProcessState(dot, world, at);
        } catch (RuntimeException failed) {
            return null;
        }
        if (!processed.isOf(state.getBlock())) return null;

        boolean joined = false;
        for (Property<WireConnection> side : sides) joined |= processed.get(side) != WireConnection.NONE;
        if (!joined) return null;

        BlockState result = state;
        for (Property<WireConnection> side : sides) result = result.with(side, processed.get(side));
        return result;
    }

    @SuppressWarnings("unchecked")
    private static List<Property<WireConnection>> wireSidesOf(BlockState state) {
        List<Property<WireConnection>> sides = new java.util.ArrayList<>(4);
        for (Property<?> property : state.getProperties()) {
            if (property.getType() == WireConnection.class && SIDES.contains(property.getName())) {
                sides.add((Property<WireConnection>) property);
            }
        }
        return sides;
    }

    private static final Set<String> SIDES = Set.of("north", "east", "south", "west", "up");

    /** A fence's, pane's or wall's sides and post, or a stair's corner shape. */
    private static boolean isConnection(Property<?> property) {
        return (SIDES.contains(property.getName())
                        && (property.getType() == Boolean.class || property.getType() == WallShape.class))
                || property.getType() == StairShape.class;
    }

    @SuppressWarnings("unchecked")
    private static <T extends Comparable<T>> BlockState with(BlockState state, Property<T> property, Object value) {
        return state.with(property, (T) value);
    }

    @Nullable
    private static BlockState wornBy(PlayerEntity player) {
        if (!(player instanceof MorphHolder holder)) return null;
        MorphState morph = holder.cataclysm$getMorph();
        return morph != null && morph.kind() == MorphState.Kind.BLOCK ? morph.blockState() : null;
    }

    /**
     * How much light this entity gives off as a block form — the worn block's own, so a torch is
     * a torch's 14 and a lit candle its candles' worth. Zero for anything else. Read by the
     * dynamic-lights hook ({@code LambDynLightsBlockFormMixin}).
     */
    public static int luminanceOf(net.minecraft.entity.Entity entity) {
        if (!(entity instanceof PlayerEntity player)) return 0;
        BlockState worn = wornBy(player);
        return worn == null ? 0 : worn.getLuminance();
    }

    /**
     * The block's own particles and sounds — a torch's flame and smoke, a campfire's smoke and
     * crackle, a candle's flame — from its own {@code randomDisplayTick}, at about the rate the world
     * calls it for a placed block: about one tick in forty-eight. Not for your own form in first
     * person, where a campfire would smoke in your face.
     */
    private static void tickParticles(MinecraftClient client) {
        if (client.world == null || client.isPaused()) return;

        for (PlayerEntity player : client.world.getPlayers()) {
            BlockState worn = wornBy(player);
            if (worn == null) continue;
            if (player == client.player && client.options.getPerspective().isFirstPerson()) continue;

            // A campfire's smoke is its block entity's, every tick, not a random display tick.
            if (worn.getBlock() instanceof CampfireBlock && worn.contains(CampfireBlock.LIT) && worn.get(CampfireBlock.LIT)
                    && client.world.random.nextFloat() < 0.11F) {
                boolean signal = worn.contains(CampfireBlock.SIGNAL_FIRE) && worn.get(CampfireBlock.SIGNAL_FIRE);
                for (int i = client.world.random.nextInt(2) + 2; i > 0; i--) {
                    CampfireBlock.spawnSmokeParticle(client.world, player.getBlockPos(), signal, false);
                }
            }

            if (client.world.random.nextInt(PARTICLE_ODDS) != 0) continue;
            BlockState shown = poseOf(player, worn, 1.0F).shown();
            try {
                shown.getBlock().randomDisplayTick(shown, client.world, player.getBlockPos(), client.world.random);
            } catch (RuntimeException failed) {
                // A block whose effects assume the block is really there; it just has none as a form.
            }
        }
    }

    private static final int PARTICLE_ODDS = 48;

    /** Whether this block, worn, needs a block entity of its wearer's own. */
    private static boolean hasPersonal(BlockState state) {
        Block block = state.getBlock();
        return block instanceof ChestBlock || block instanceof EnderChestBlock || block instanceof ShulkerBoxBlock
                || block instanceof EnchantingTableBlock || block instanceof net.minecraft.block.BeaconBlock
                || block instanceof net.minecraft.block.BellBlock;
    }

    /** A bell form has just been rung: it swings, as a placed one does when struck. */
    public static void ring(int entityId) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || !(PERSONAL.get(entityId) instanceof net.minecraft.block.entity.BellBlockEntity bell)) return;
        Direction side = client.world.getEntityById(entityId) instanceof PlayerEntity player
                ? player.getHorizontalFacing()
                : Direction.NORTH;
        // The event a placed bell's ring sends to every client: start swinging, struck from that side.
        bell.onSyncedBlockEvent(1, side.getId());
    }

    /**
     * Keeps a block entity of each wearer's own where the block has something that moves for one
     * placed block and not another: a chest's, ender chest's or shulker box's lid, which opens while
     * somebody is looking inside ({@code BlockFormUse}), and an enchanting table's book, which opens
     * and turns toward whoever comes near. Each is stepped with the world's own code where that code
     * is safe to run away from a real block, and placed far below the world, where a shulker box
     * opening has nothing to push.
     */
    private static void tickPersonal(MinecraftClient client) {
        if (client.world == null) {
            PERSONAL.clear();
            LID_WAS_OPEN.clear();
            return;
        }

        Map<Integer, BlockEntity> kept = new HashMap<>();
        for (PlayerEntity player : client.world.getPlayers()) {
            BlockState worn = wornBy(player);
            if (worn == null || !hasPersonal(worn)) continue;
            BlockState shown = poseOf(player, worn, 1.0F).shown();

            BlockEntity own = PERSONAL.get(player.getId());
            if (own == null || own.getCachedState().getBlock() != shown.getBlock()) {
                own = ((BlockEntityProvider) shown.getBlock()).createBlockEntity(NOWHERE, shown);
                if (own == null) continue;
                own.setWorld(client.world);
                LID_WAS_OPEN.remove(player.getId());
            }
            own.setCachedState(shown);

            boolean open = ClientMorphs.isLidOpen(player.getId());
            if (!Boolean.valueOf(open).equals(LID_WAS_OPEN.put(player.getId(), open))) {
                own.onSyncedBlockEvent(1, open ? 1 : 0);
            }
            if (own instanceof ChestBlockEntity chest) {
                ChestBlockEntity.clientTick(client.world, NOWHERE, shown, chest);
            } else if (own instanceof EnderChestBlockEntity enderChest) {
                EnderChestBlockEntity.clientTick(client.world, NOWHERE, shown, enderChest);
            } else if (own instanceof ShulkerBoxBlockEntity box) {
                ShulkerBoxBlockEntity.tick(client.world, NOWHERE, shown, box);
            } else if (own instanceof EnchantingTableBlockEntity table) {
                turnBook(table, client.world, player, poseOf(player, worn, 1.0F).turn());
            } else if (own instanceof net.minecraft.block.entity.BellBlockEntity bell) {
                net.minecraft.block.entity.BellBlockEntity.clientTick(client.world, NOWHERE, shown, bell);
            } else if (own instanceof net.minecraft.block.entity.BeaconBlockEntity beacon) {
                if (BlockMorphHandler.isSnapped(player)) {
                    // Its beam, read from the pyramid under it and the sky over it, as the world reads
                    // a placed one's — set down only, where a real one could have been built.
                    BlockPos at = BlockPos.ofFloored(player.getX(), player.getY() + 0.5D, player.getZ());
                    net.minecraft.block.entity.BeaconBlockEntity.tick(client.world, at, shown, beacon);
                } else if (!beacon.getBeamSegments().isEmpty()) {
                    // Walked off its pyramid: a fresh one, with no beam until it is set down again.
                    own = ((BlockEntityProvider) shown.getBlock()).createBlockEntity(NOWHERE, shown);
                    if (own == null) continue;
                    own.setWorld(client.world);
                }
            }
            kept.put(player.getId(), own);
        }
        PERSONAL.clear();
        PERSONAL.putAll(kept);
        LID_WAS_OPEN.keySet().retainAll(kept.keySet());
    }

    /**
     * The enchanting table's book, as vanilla turns it: open and toward the nearest player within
     * three blocks, idly closing and drifting round when there is nobody. Vanilla's own tick would
     * find the wearer, who is always nearest, so this is its tick with the wearer left out.
     *
     * @param turn how far the form is drawn turned, in degrees
     */
    private static void turnBook(EnchantingTableBlockEntity table, World world, PlayerEntity wearer, float turn) {
        net.minecraft.util.math.random.Random random = world.random;
        BlockPos at = wearer.getBlockPos();
        double cx = at.getX() + 0.5D, cy = at.getY() + 0.5D, cz = at.getZ() + 0.5D;

        table.pageTurningSpeed = table.nextPageTurningSpeed;
        table.lastBookRotation = table.bookRotation;

        PlayerEntity nearest = null;
        double closest = 9.0D;
        for (PlayerEntity other : world.getPlayers()) {
            if (other == wearer || other.isSpectator()) continue;
            double distance = other.squaredDistanceTo(cx, cy, cz);
            if (distance < closest) {
                closest = distance;
                nearest = other;
            }
        }

        if (nearest != null) {
            // Toward them in the world: the form is drawn turned, and the book with it, so the turn
            // is added back here for the book to come out facing them all the same.
            table.targetBookRotation = (float) MathHelper.atan2(nearest.getZ() - cz, nearest.getX() - cx)
                    + turn * MathHelper.RADIANS_PER_DEGREE;
            table.nextPageTurningSpeed += 0.1F;
            if (table.nextPageTurningSpeed < 0.5F || random.nextInt(40) == 0) {
                float before = table.flipRandom;
                do {
                    table.flipRandom += (float) (random.nextInt(4) - random.nextInt(4));
                } while (before == table.flipRandom);
            }
        } else {
            table.targetBookRotation += 0.02F;
            table.nextPageTurningSpeed -= 0.1F;
        }

        table.bookRotation = MathHelper.wrapDegrees(table.bookRotation * MathHelper.DEGREES_PER_RADIAN)
                * MathHelper.RADIANS_PER_DEGREE;
        table.targetBookRotation = MathHelper.wrapDegrees(table.targetBookRotation * MathHelper.DEGREES_PER_RADIAN)
                * MathHelper.RADIANS_PER_DEGREE;
        float swing = MathHelper.wrapDegrees((table.targetBookRotation - table.bookRotation) * MathHelper.DEGREES_PER_RADIAN)
                * MathHelper.RADIANS_PER_DEGREE;
        table.bookRotation += swing * 0.4F;
        table.nextPageTurningSpeed = MathHelper.clamp(table.nextPageTurningSpeed, 0.0F, 1.0F);
        table.ticks++;
        table.pageAngle = table.nextPageAngle;
        float flip = MathHelper.clamp((table.flipRandom - table.nextPageAngle) * 0.4F, -0.2F, 0.2F);
        table.flipTurn += (flip - table.flipTurn) * 0.9F;
        table.nextPageAngle += table.flipTurn;
    }

    /**
     * This wearer's own block entity, when it has something to show: a lid anywhere but shut, or the
     * enchanting table's book, always. Null otherwise, and the shared one is drawn.
     */
    @Nullable
    private static BlockEntity personalOf(PlayerEntity player, float tickDelta) {
        BlockEntity own = PERSONAL.get(player.getId());
        // A beacon's renderer draws only its beam, which is drawn with the world instead (drawBeams).
        if (own instanceof net.minecraft.block.entity.BeaconBlockEntity) return null;
        if (own instanceof LidOpenable lid) return lid.getAnimationProgress(tickDelta) > 0.0F ? own : null;
        if (own instanceof ShulkerBoxBlockEntity box) return box.getAnimationProgress(tickDelta) > 0.0F ? own : null;
        return own;
    }

    /**
     * How far across the ground the camera moves to sit over the block actually drawn.
     *
     * <p>The wearer's box is the whole block space, but a button, a wall sign or a door only fills
     * one edge of it, and the view hung over empty air beside it. This is the centre of the drawn
     * parts' outlines, measured from the middle of the block space and turned the same way the form
     * is, so the camera follows the button round as the block turns. Height is left alone: a block
     * form's eyes are already where they should be.</p>
     */
    public static Vec3d cameraOffset(PlayerEntity player, BlockState state, float tickDelta) {
        Pose pose = poseOf(player, state, tickDelta);
        double[] centre = centreOf(pose.shown());
        Vec3d offset = new Vec3d(centre[0] - 0.5D, 0.0D, centre[1] - 0.5D)
                .rotateY((float) Math.toRadians(pose.turn()));
        // Not all the way: a button's middle is a sixteenth off the wall it hangs on, and a camera
        // that close sees through the wall. Kept this far in from the edge of its block space.
        return new Vec3d(MathHelper.clamp(offset.x, -CAMERA_REACH, CAMERA_REACH), 0.0D,
                MathHelper.clamp(offset.z, -CAMERA_REACH, CAMERA_REACH));
    }

    /** How far the camera may move off the middle of the block space: 0.3 short of its edge. */
    private static final double CAMERA_REACH = 0.2D;

    /**
     * The middle of everything the form is drawn from, across the ground: the centre of the union of
     * its parts' outline shapes, in the block's own space. A full block's is (0.5, 0.5).
     */
    private static double[] centreOf(BlockState state) {
        double[] cached = CENTRES.get(state);
        if (cached != null) return cached;

        double minX = Double.MAX_VALUE, minZ = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        for (Part part : BlockFormShape.partsOf(state)) {
            VoxelShape shape;
            try {
                shape = part.state().getOutlineShape(EmptyBlockView.INSTANCE, BlockPos.ORIGIN);
            } catch (RuntimeException failed) {
                shape = VoxelShapes.fullCube();
            }
            Box box = shape.isEmpty() ? new Box(0, 0, 0, 1, 1, 1) : shape.getBoundingBox();
            minX = Math.min(minX, box.minX + part.dx());
            maxX = Math.max(maxX, box.maxX + part.dx());
            minZ = Math.min(minZ, box.minZ + part.dz());
            maxZ = Math.max(maxZ, box.maxZ + part.dz());
        }

        double[] centre = {(minX + maxX) / 2.0D, (minZ + maxZ) / 2.0D};
        CENTRES.put(state, centre);
        return centre;
    }

    /**
     * Draws a block form as a small 3D picture in a GUI cell, the way the inventory draws a block.
     *
     * <p>For the picker's variant popup, where an item icon cannot tell a top slab from a bottom one
     * or a wall sign from a standing one. Scaled down to fit when the form is taller than a block.</p>
     */
    public static void renderInGui(DrawContext context, BlockState state, int x, int y, int size) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || client.player == null) return;

        List<Part> parts = partsOf(state);
        int minX = 0, minY = 0, minZ = 0, maxX = 1, maxY = 1, maxZ = 1;
        for (Part part : parts) {
            minX = Math.min(minX, part.dx()); maxX = Math.max(maxX, part.dx() + 1);
            minY = Math.min(minY, part.dy()); maxY = Math.max(maxY, part.dy() + 1);
            minZ = Math.min(minZ, part.dz()); maxZ = Math.max(maxZ, part.dz() + 1);
            // A banner is drawn by its renderer and is two blocks of cloth and pole: standing ones
            // rise from the block, wall ones hang below it.
            Block block = part.state().getBlock();
            if (block instanceof WallBannerBlock) minY = Math.min(minY, part.dy() - 1);
            else if (block instanceof BannerBlock) maxY = Math.max(maxY, part.dy() + 2);
        }
        float extent = Math.max(maxX - minX, Math.max(maxY - minY, maxZ - minZ));

        MatrixStack matrices = context.getMatrices();
        matrices.push();
        matrices.translate(x + size / 2.0F, y + size / 2.0F, 100.0F);
        // Ten pixels a block: the size the inventory draws a block item at in its sixteen-pixel slot,
        // so a variant sits at the size of the row icon it came from.
        float scale = 10.0F / extent;
        matrices.scale(scale, -scale, scale);
        // The inventory's own block angle.
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(30.0F));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(225.0F));
        // Across the ground, centred on the outline like the worn form; up and down, on the space
        // the parts take, so a tall form still fits its cell.
        double[] centre = centreOf(state);
        matrices.translate(-(float) centre[0], -(minY + maxY) / 2.0F, -(float) centre[1]);

        // Lit the way the item's own icon is. A block that shows as a flat sprite in the inventory
        // (coral fans, signs, banners, torches) is thin, and under the inventory's side lighting its
        // faces turn away from the light and come out nearly black.
        boolean flat = !sideLit(client, state);
        if (flat) DiffuseLighting.disableGuiDepthLighting();

        VertexConsumerProvider consumers = context.getVertexConsumers();
        for (Part part : parts) {
            matrices.push();
            matrices.translate(part.dx(), part.dy(), part.dz());
            drawInGui(part.state(), client.world, client.player.getBlockPos(), matrices, consumers);
            matrices.pop();
        }
        context.draw();

        if (flat) DiffuseLighting.enableGuiDepthLighting();
        matrices.pop();
    }

    /** Whether this block's item is drawn with the inventory's 3D side lighting. */
    private static boolean sideLit(MinecraftClient client, BlockState state) {
        Item item = state.getBlock().asItem();
        if (item == Items.AIR) return true;
        BakedModel model = client.getItemRenderer().getModels().getModel(item);
        return model == null || model.isSideLit();
    }

    private static List<Part> partsOf(BlockState state) {
        return BlockFormShape.partsOf(state);
    }

    /**
     * One part in the world, lit from {@code litFrom}.
     *
     * <p>Beds, chests and shulker boxes are drawn by their own renderers with the world set, one
     * half at a time for a bed, which is how those renderers read the block's facing. Drawn without
     * a world (the inventory's way, through the item renderer) they always face south, so a bed
     * lay across its own box and a set-down chest ignored which way it was put.</p>
     */
    private static void drawInWorld(BlockState state, World world, BlockPos litFrom, int quarter,
                                    @Nullable BlockEntity personal, float tickDelta,
                                    MatrixStack matrices, VertexConsumerProvider consumers) {
        MinecraftClient client = MinecraftClient.getInstance();
        BlockRenderManager blocks = client.getBlockRenderManager();
        int light = WorldRenderer.getLightmapCoordinates(world, litFrom);
        // A turned model asks for the light on its own north side, which is some other side of the
        // world now; the turned view answers from the side it really faces.
        BlockRenderView lighting = quarter == 0 ? world : new TurnedRenderView(world, litFrom, quarter);

        if (drawnByBedRenderer(state)) {
            drawBlockEntity(state, world, tickDelta, matrices, consumers, light);
        } else if (state.getBlock() instanceof BedBlock || bakedByEnhancedBlockEntities(state)) {
            // A model bed's block entity is a vanilla bed, whose renderer is the black bed. And EBE's
            // model is already complete; its renderer as well would draw the block twice.
            drawModelInWorld(blocks, state, lighting, litFrom, matrices, consumers);
        } else {
            switch (state.getRenderType()) {
                case MODEL -> {
                    drawModelInWorld(blocks, state, lighting, litFrom, matrices, consumers);
                    if (personal != null) drawBlockEntity(personal, state, tickDelta, matrices, consumers, light);
                    else drawBlockEntity(state, world, tickDelta, matrices, consumers, light);
                }
                case INVISIBLE -> drawBlockEntity(state, world, tickDelta, matrices, consumers, light);
                case ENTITYBLOCK_ANIMATED -> {
                    boolean drawn = personal != null
                            ? drawBlockEntity(personal, state, tickDelta, matrices, consumers, light)
                            : drawBlockEntity(state, world, tickDelta, matrices, consumers, light);
                    if (!drawn) blocks.renderBlockAsEntity(state, matrices, consumers, light, OverlayTexture.DEFAULT_UV);
                }
            }
        }
    }

    /** One part in a GUI cell: the same choices, at full brightness, with the item's flat colour. */
    private static void drawInGui(BlockState state, World world, BlockPos tintAt, MatrixStack matrices,
                                  VertexConsumerProvider consumers) {
        MinecraftClient client = MinecraftClient.getInstance();
        BlockRenderManager blocks = client.getBlockRenderManager();
        int light = LightmapTextureManager.MAX_LIGHT_COORDINATE;

        if (drawnByBedRenderer(state)) {
            drawBlockEntity(state, world, 0.0F, matrices, consumers, light);
        } else if (state.getBlock() instanceof BedBlock || bakedByEnhancedBlockEntities(state)) {
            drawModelInGui(client, blocks, state, world, tintAt, matrices, consumers, light);
        } else {
            switch (state.getRenderType()) {
                case MODEL -> {
                    drawModelInGui(client, blocks, state, world, tintAt, matrices, consumers, light);
                    drawBlockEntity(state, world, 0.0F, matrices, consumers, light);
                }
                case INVISIBLE -> drawBlockEntity(state, world, 0.0F, matrices, consumers, light);
                case ENTITYBLOCK_ANIMATED -> blocks.renderBlockAsEntity(state, matrices, consumers, light,
                        OverlayTexture.DEFAULT_UV);
            }
        }
    }

    /** A vanilla bed, drawn in the world by its block entity renderer rather than a model. */
    private static boolean drawnByBedRenderer(BlockState state) {
        return state.getBlock() instanceof BedBlock
                && state.getRenderType() == BlockRenderType.ENTITYBLOCK_ANIMATED
                && !bakedByEnhancedBlockEntities(state);
    }

    /**
     * The baked model as the world draws a block that is not in a chunk — falling sand, a piston's
     * moving block: the world's block layers, lit and shaded and tinted from {@code litFrom}.
     */
    private static void drawModelInWorld(BlockRenderManager blocks, BlockState state, BlockRenderView world,
                                         BlockPos litFrom, MatrixStack matrices, VertexConsumerProvider consumers) {
        blocks.getModelRenderer().render(world, blocks.getModel(state), state, litFrom, matrices,
                consumers.getBuffer(RenderLayers.getMovingBlockLayer(state)), false, RANDOM,
                state.getRenderingSeed(litFrom), OverlayTexture.DEFAULT_UV);
    }

    /**
     * The baked model for a GUI cell, tinted for where the viewer is standing.
     *
     * <p>Not {@code renderBlockAsEntity}: that resolves the tint with a null world and position,
     * because it is built for inventories, so grass and leaves came out in their flat fallback colour
     * in every biome but plains. The draw underneath is the same call it makes.</p>
     */
    private static void drawModelInGui(MinecraftClient client, BlockRenderManager blocks, BlockState state,
                                       World world, BlockPos tintAt, MatrixStack matrices,
                                       VertexConsumerProvider consumers, int light) {
        int tint = client.getBlockColors().getColor(state, world, tintAt, 0);
        blocks.getModelRenderer().render(
                matrices.peek(),
                consumers.getBuffer(RenderLayers.getEntityBlockLayer(state, false)),
                state,
                blocks.getModel(state),
                (tint >> 16 & 0xFF) / 255.0F,
                (tint >> 8 & 0xFF) / 255.0F,
                (tint & 0xFF) / 255.0F,
                light,
                OverlayTexture.DEFAULT_UV);
    }

    /** @return whether there was a renderer to draw it with */
    private static boolean drawBlockEntity(BlockState state, @Nullable World world, float tickDelta,
                                           MatrixStack matrices, VertexConsumerProvider consumers, int light) {
        BlockEntity blockEntity = blockEntityFor(state, world);
        return blockEntity != null && drawBlockEntity(blockEntity, state, tickDelta, matrices, consumers, light);
    }

    private static boolean drawBlockEntity(BlockEntity blockEntity, BlockState state, float tickDelta,
                                           MatrixStack matrices, VertexConsumerProvider consumers, int light) {
        BlockEntityRenderer<BlockEntity> renderer =
                MinecraftClient.getInstance().getBlockEntityRenderDispatcher().get(blockEntity);
        if (renderer == null) return false;

        MatrixStack own = new MatrixStack();
        own.peek().getPositionMatrix().set(matrices.peek().getPositionMatrix());
        own.peek().getNormalMatrix().set(matrices.peek().getNormalMatrix());
        try {
            renderer.render(blockEntity, tickDelta, own, consumers, light, OverlayTexture.DEFAULT_UV);
            return true;
        } catch (Throwable failed) {
            broken(state, "its renderer threw", failed);
            return false;
        }
    }

    @Nullable
    private static BlockEntity blockEntityFor(BlockState state, @Nullable World world) {
        if (!(state.getBlock() instanceof BlockEntityProvider provider)) return null;
        if (BROKEN.contains(state.getBlock())) return null;

        BlockEntity blockEntity = BLOCK_ENTITIES.get(state);
        if (blockEntity == null) {
            try {
                blockEntity = provider.createBlockEntity(BlockPos.ORIGIN, state);
            } catch (Throwable failed) {
                broken(state, "its block entity could not be made", failed);
                return null;
            }
            if (blockEntity == null) {
                BROKEN.add(state.getBlock());
                return null;
            }
            BLOCK_ENTITIES.put(state, blockEntity);
        }

        if (blockEntity.getWorld() != world) {
            blockEntity.setWorld(world);
        }
        return blockEntity;
    }

    /**
     * Whether Enhanced Block Entities draws this block as a baked model instead of through its
     * renderer. It keeps the set public, and it is read on each call rather than copied, because EBE
     * rebuilds it when its config changes.
     */
    private static boolean bakedByEnhancedBlockEntities(BlockState state) {
        if (ebeBlocks == null) return false;
        try {
            return ebeBlocks.get(null) instanceof Set<?> blocks && blocks.contains(state.getBlock());
        } catch (IllegalAccessException | RuntimeException e) {
            ebeBlocks = null;
            return false;
        }
    }

    @Nullable
    private static java.lang.reflect.Field findEbeBlocks() {
        if (!FabricLoader.getInstance().isModLoaded("enhancedblockentities")) return null;
        try {
            return Class.forName("foundationgames.enhancedblockentities.EnhancedBlockEntityRegistry")
                    .getField("BLOCKS");
        } catch (ReflectiveOperationException e) {
            Cataclysm.LOGGER.warn("[Morph] Enhanced Block Entities is loaded but its block list was not "
                    + "found; its blocks may be drawn twice as block forms", e);
            return null;
        }
    }

    private static void broken(BlockState state, String why, Throwable failed) {
        if (BROKEN.add(state.getBlock())) {
            Cataclysm.LOGGER.warn("[Morph] Block form {} will be drawn without its block entity: {}",
                    state.getBlock(), why, failed);
        }
    }
}
