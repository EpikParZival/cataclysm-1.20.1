package parzival.cataclysm.client.render.cataclysmblockentityrender;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
import parzival.cataclysm.block.entity.cataclysmblockentity.CataclysmBlockEntity;

@Environment(EnvType.CLIENT)
public class CataclysmBlockEntityRenderer<T extends CataclysmBlockEntity> implements BlockEntityRenderer<T> {

    private static final Identifier VANILLA_CRYSTAL_TEXTURE =
            new Identifier("textures/entity/end_crystal/end_crystal.png");

    protected final EntityRenderDispatcher dispatcher;
    protected EndCrystalEntity crystal;

    public CataclysmBlockEntityRenderer(BlockEntityRendererFactory.Context ctx) {
        this.dispatcher = ctx.getEntityRenderDispatcher();
    }

    protected Identifier getCrystalTexture(T be) {
        return VANILLA_CRYSTAL_TEXTURE;
    }

    protected float getCrystalScale(T be) {
        return 0.35f;
    }

    protected double getCrystalYOffset(T be) {
        return 0.0;
    }

    protected int getCrystalPackedLight(T be, int light) {
        return light;
    }

    protected String getNoBobTag(T be) {
        return null;
    }

    @Override
    public void render(T be, float tickDelta,
                       MatrixStack matrices, VertexConsumerProvider vertexConsumers,
                       int light, int overlay) {

        World world = be.getWorld();
        if (world == null) return;

        if (crystal == null || crystal.getWorld() != world) {
            crystal = new EndCrystalEntity(world, 0.0, 0.0, 0.0);
            crystal.setShowBottom(false);
            crystal.setBeamTarget(null);

            String tag = getNoBobTag(be);
            if (tag != null && !tag.isEmpty()) {
                crystal.setCustomName(Text.literal(tag));
                crystal.setCustomNameVisible(false);
            }
        }

        // desync per-block so they don't all do the same wiggle like a boyband
        long t = world.getTime() + be.getPos().asLong();
        crystal.endCrystalAge = (int) t;

        Identifier tex = getCrystalTexture(be);

        // shader-toggle-proof: force everything into OUR layer
        RenderLayer forcedLayer = RenderLayer.getEntityTranslucent(tex);
        VertexConsumerProvider forcedProvider = layer -> vertexConsumers.getBuffer(forcedLayer);

        matrices.push();

        // center of block
        matrices.translate(0.5, 0.5, 0.5);

        float scale = getCrystalScale(be);
        matrices.scale(scale, scale, scale);

        matrices.translate(0.0, getCrystalYOffset(be), 0.0);

        dispatcher.render(crystal, 0.0, 0.0, 0.0, 0.0f, tickDelta, matrices, forcedProvider, getCrystalPackedLight(be, light));

        matrices.pop();
    }
}
