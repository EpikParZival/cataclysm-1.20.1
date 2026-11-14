package parzival.cataclysm.character.build.power.telekinesis.client;

import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.BlockRenderManager;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import parzival.cataclysm.character.build.power.telekinesis.LiftedBlockEntity;

/**
 * A block out of the world drawn: its block about its middle, turned as it tumbles ({@code LiftedBlockEntity}'s own
 * pitch and roll, upright again as it comes to rest), and held, swaying a little as it floats.
 *
 * <p>Lit as entities are: one light, where it is, shaded by which way each face looks (2026-10-23: "the shadows on
 * the blocks look a bit weird"). It was drawn with the terrain's shading of the place it was passing through, the
 * blocks round that spot darkening its faces as if it were set in among them, wrong for something flying and
 * turning.</p>
 */
public class LiftedBlockRenderer extends EntityRenderer<LiftedBlockEntity> {

    private final BlockRenderManager blocks;

    public LiftedBlockRenderer(EntityRendererFactory.Context context) {
        super(context);
        this.shadowRadius = 0.45F;
        this.shadowOpacity = 0.6F;
        this.blocks = context.getBlockRenderManager();
    }

    @Override
    public void render(LiftedBlockEntity entity, float yaw, float tickDelta, MatrixStack matrices, VertexConsumerProvider consumers, int light) {
        BlockState state = entity.blockState();
        if (state.isAir() || state.getRenderType() == BlockRenderType.INVISIBLE) return;
        float time = entity.age + tickDelta;
        int seed = entity.getId();
        matrices.push();
        matrices.translate(0.0F, 0.49F, 0.0F);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(MathHelper.lerp(tickDelta, entity.prevPitch, entity.pitch)));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(MathHelper.lerp(tickDelta, entity.prevRoll, entity.roll)));
        if (entity.floating()) {
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(MathHelper.sin(time * 0.11F + seed) * 5.0F));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(MathHelper.cos(time * 0.09F + seed) * 5.0F));
        }
        matrices.translate(-0.5F, -0.5F, -0.5F);
        blocks.renderBlockAsEntity(state, matrices, consumers, light, OverlayTexture.DEFAULT_UV);
        matrices.pop();
        super.render(entity, yaw, tickDelta, matrices, consumers, light);
    }

    @SuppressWarnings("deprecation")
    @Override
    public Identifier getTexture(LiftedBlockEntity entity) {
        return PlayerScreenHandler.BLOCK_ATLAS_TEXTURE;
    }
}
