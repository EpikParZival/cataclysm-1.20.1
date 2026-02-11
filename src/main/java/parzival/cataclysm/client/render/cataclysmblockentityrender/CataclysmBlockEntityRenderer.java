package parzival.cataclysm.client.render.cataclysmblockentityrender;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.world.World;
import parzival.cataclysm.block.entity.cataclysmblockentity.CataclysmBlockEntity;

@Environment(EnvType.CLIENT)
public class CataclysmBlockEntityRenderer<T extends CataclysmBlockEntity> implements BlockEntityRenderer<T> {

    protected final EntityRenderDispatcher dispatcher;
    protected EndCrystalEntity crystal;

    public CataclysmBlockEntityRenderer(BlockEntityRendererFactory.Context ctx) {
        this.dispatcher = ctx.getEntityRenderDispatcher();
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
        }

        // desync per-block so they don't all do the same wiggle like a boyband
        long t = world.getTime() + be.getPos().asLong();
        crystal.endCrystalAge = (int) t;

        matrices.push();

        // center of block
        matrices.translate(0.5, 0.5, 0.5);

        // scale down to fit inside
        float scale = 0.35f;
        matrices.scale(scale, scale, scale);

        // slight vertical tweak
        matrices.translate(0.0, -0.89, 0.0);

        dispatcher.render(crystal, 0.0, 0.0, 0.0, 0.0f, tickDelta, matrices, vertexConsumers, light);

        matrices.pop();
    }
}
