package parzival.cataclysm.client.render.cataclysmblockentityrender.types;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
import parzival.cataclysm.block.entity.cataclysmblockentity.type.DefaultCataclysmBlockEntity;
import parzival.cataclysm.client.render.cataclysmblockentityrender.CataclysmBlockEntityRenderer;

@Environment(EnvType.CLIENT)
public class DefaultCataclysmBlockEntityRenderer extends CataclysmBlockEntityRenderer<DefaultCataclysmBlockEntity> {

    private static final Identifier VANILLA_CRYSTAL_TEXTURE =
            new Identifier("textures/entity/end_crystal/end_crystal.png");

    private static final Identifier DEFAULT_CATACLYSM_CRYSTAL_TEXTURE =
            new Identifier("cataclysm", "textures/entity/default_cataclysm_crystal.png");

    private static final RenderLayer VANILLA_CUTOUT_NO_CULL = RenderLayer.getEntityCutoutNoCull(VANILLA_CRYSTAL_TEXTURE);
    private static final RenderLayer CUSTOM_CUTOUT_NO_CULL  = RenderLayer.getEntityCutoutNoCull(DEFAULT_CATACLYSM_CRYSTAL_TEXTURE);

    private static final RenderLayer VANILLA_TRANSLUCENT = RenderLayer.getEntityTranslucent(VANILLA_CRYSTAL_TEXTURE);
    private static final RenderLayer CUSTOM_TRANSLUCENT  = RenderLayer.getEntityTranslucent(DEFAULT_CATACLYSM_CRYSTAL_TEXTURE);

    private static final String NO_BOB_TAG = "cataclysm_no_bob";

    public DefaultCataclysmBlockEntityRenderer(BlockEntityRendererFactory.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(DefaultCataclysmBlockEntity be, float tickDelta,
                       MatrixStack matrices, VertexConsumerProvider vertexConsumers,
                       int light, int overlay) {

        World world = be.getWorld();
        if (world == null) return;

        // --- identical setup to your base renderer ---
        if (crystal == null || crystal.getWorld() != world) {
            crystal = new EndCrystalEntity(world, 0.0, 0.0, 0.0);
            crystal.setShowBottom(false);
            crystal.setBeamTarget(null);

            // ✅ tag it so the mixin only affects OUR crystals
            crystal.setCustomName(Text.literal(NO_BOB_TAG));
            crystal.setCustomNameVisible(false);
        }

        long t = world.getTime() + be.getPos().asLong();
        crystal.endCrystalAge = (int) t;

        matrices.push();

        matrices.translate(0.5, 0.5, 0.5);

        float scale = 0.35f;
        matrices.scale(scale, scale, scale);

        matrices.translate(0.0, -2.0, 0.0);

        // --- ONLY DIFFERENCE: swap the RenderLayer buffers to use our texture ---
        VertexConsumerProvider wrapped = new VertexConsumerProvider() {
            @Override
            public VertexConsumer getBuffer(RenderLayer layer) {
                if (layer == VANILLA_CUTOUT_NO_CULL) return vertexConsumers.getBuffer(CUSTOM_CUTOUT_NO_CULL);
                if (layer == VANILLA_TRANSLUCENT) return vertexConsumers.getBuffer(CUSTOM_TRANSLUCENT);
                return vertexConsumers.getBuffer(layer);
            }
        };

        dispatcher.render(crystal, 0.0, 0.0, 0.0, 0.0f, tickDelta, matrices, wrapped, light);

        matrices.pop();
    }
}
