package parzival.cataclysm.mixin.morph;

import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.BlockRenderManager;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.morph.MorphHolder;
import parzival.cataclysm.morph.MorphState;
import parzival.cataclysm.morph.MorphTransition;
import parzival.cataclysm.morph.client.ClientMorphs;
import parzival.cataclysm.morph.client.render.MorphFormOverride;
import parzival.cataclysm.morph.client.render.MorphTransitionRenderer;

/**
 * Draws a morphed player as their chosen form instead of as themselves.
 *
 * <p>Injecting at the dispatcher rather than at {@code PlayerEntityRenderer} is deliberate: the
 * dispatcher is the single point every player render goes through, whichever renderer or feature
 * layers a mod has swapped in underneath. This pack has Fresh Animations, Entity Model Features and
 * 3D Skin Layers all reaching into player rendering, and none of them can bypass this.</p>
 *
 * <p>Blocks are drawn with {@code BlockRenderManager#renderBlockAsEntity} rather than through
 * {@code ItemRenderer}. That is not a style choice — Enhanced Block Entities is installed and its
 * {@code DynamicBakedModel.getTransformation()} returns null, which is exactly what silently broke
 * carried chests in Carry On (see {@code compat.CarryOnEnhancedBlockEntityModelMixin}).</p>
 */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMorphMixin {

    @Inject(
            method = "render(Lnet/minecraft/entity/Entity;DDDFFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private <E extends Entity> void cataclysm$renderMorphInstead(E entity, double x, double y, double z,
                                                                 float yaw, float tickDelta,
                                                                 MatrixStack matrices,
                                                                 VertexConsumerProvider vertexConsumers,
                                                                 int light, CallbackInfo ci) {
        if (!(entity instanceof PlayerEntity player) || !(entity instanceof MorphHolder holder)) {
            return;
        }

        // A transformation shows both forms at once, crossfading along the travelling rims. The
        // override being set means we are already inside one of those two draws, and that draw must
        // render its own form rather than starting a third.
        MorphTransition transition = holder.cataclysm$getTransition();
        if (transition.isRunning() && !MorphFormOverride.isActive()) {
            MorphTransitionRenderer.renderCrossfade((EntityRenderDispatcher) (Object) this, player,
                    transition, x, y, z, yaw, tickDelta, matrices, vertexConsumers, light);
            ci.cancel();
            return;
        }

        MorphState override = MorphFormOverride.get();
        MorphState state = override != null ? override : holder.cataclysm$getMorph();
        if (!state.isActive()) {
            // An unmorphed form is the player themselves, so vanilla draws them — which during a
            // crossfade means drawing them through the fading provider it was handed.
            return;
        }

        // A player form is drawn by vanilla, as the wearer's own entity with a borrowed skin
        // (see AbstractClientPlayerMorphSkinMixin). Swapping in a second player entity was the
        // original approach and it meant re-implementing, by hand and one at a time, every piece of
        // state a renderer reads: the pose, the limb swing, the cape trail, the swim lean, the
        // riding flag. Each was its own bug because a proxy is never ticked. Drawing the real
        // player has none of them, because there is nothing to copy — it is already correct.
        if (state.kind() == MorphState.Kind.PLAYER) {
            return;
        }

        if (state.kind() == MorphState.Kind.BLOCK) {
            cataclysm$renderBlockForm(state, player, x, y, z, matrices, vertexConsumers, light);
            ci.cancel();
            return;
        }

        Entity proxy = ClientMorphs.proxyFor(player, state);
        if (proxy == null) {
            return;
        }

        ClientMorphs.syncProxy(proxy, player, tickDelta);

        EntityRenderDispatcher self = (EntityRenderDispatcher) (Object) this;
        // Recursion guard is implicit: the proxy is never a MorphHolder with an active morph.
        self.render(proxy, x, y, z, yaw, tickDelta, matrices, vertexConsumers, light);
        ci.cancel();
    }

    /**
     * Draws the block centred on the player's feet, tinted for the biome they are standing in.
     *
     * <p>The half-block offsets are what stop it hanging off to one side: a block model is drawn
     * from its own origin corner, not its centre.</p>
     *
     * <p><b>Why this isn't just {@code renderBlockAsEntity}.</b> That method resolves the block's
     * tint with {@code getColor(state, null, null, 0)} — a null world and a null position, because
     * it is built for inventories and item frames where there is no biome to ask about. Grass and
     * leaves therefore came out in their flat fallback colour and sat visibly wrong in every biome
     * that isn't plains. Passing the player's own world and position instead is the whole fix; the
     * draw underneath is the same call {@code renderBlockAsEntity} makes.</p>
     */
    private void cataclysm$renderBlockForm(MorphState state, PlayerEntity player,
                                           double x, double y, double z,
                                           MatrixStack matrices, VertexConsumerProvider vertexConsumers,
                                           int light) {
        BlockState blockState = state.blockState();

        matrices.push();
        matrices.translate(x - 0.5D, y, z - 0.5D);

        MinecraftClient client = MinecraftClient.getInstance();
        BlockRenderManager blocks = client.getBlockRenderManager();

        if (blockState.getRenderType() == BlockRenderType.MODEL) {
            int tint = client.getBlockColors().getColor(blockState, player.getWorld(), player.getBlockPos(), 0);
            float red = (tint >> 16 & 0xFF) / 255.0F;
            float green = (tint >> 8 & 0xFF) / 255.0F;
            float blue = (tint & 0xFF) / 255.0F;

            blocks.getModelRenderer().render(
                    matrices.peek(),
                    vertexConsumers.getBuffer(RenderLayers.getEntityBlockLayer(blockState, false)),
                    blockState,
                    blocks.getModel(blockState),
                    red, green, blue,
                    light,
                    OverlayTexture.DEFAULT_UV);
        } else {
            // Chests, beds, signs — drawn by a block-entity renderer, which takes no tint anyway.
            blocks.renderBlockAsEntity(blockState, matrices, vertexConsumers, light,
                    OverlayTexture.DEFAULT_UV);
        }

        matrices.pop();
    }
}
