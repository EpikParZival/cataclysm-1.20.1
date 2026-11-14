package parzival.cataclysm.mixin.character.build.power.morphing;

import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.morphing.MorphHolder;
import parzival.cataclysm.character.build.power.morphing.MorphState;
import parzival.cataclysm.character.build.power.morphing.MorphTransition;
import parzival.cataclysm.character.build.power.morphing.client.ClientMorphs;
import parzival.cataclysm.character.build.power.morphing.client.render.BlockFormRenderer;
import parzival.cataclysm.character.build.power.morphing.client.render.MorphRenderScopes;
import parzival.cataclysm.character.build.power.morphing.client.render.MorphTransitionRenderer;

/**
 * Draws a morphed player as their chosen form instead of as themselves.
 *
 * <p>Injecting at the dispatcher rather than at {@code PlayerEntityRenderer} is deliberate: the
 * dispatcher is the single point every player render goes through, whichever renderer or feature
 * layers a mod has swapped in underneath. This pack has Fresh Animations, Entity Model Features and
 * 3D Skin Layers all reaching into player rendering, and none of them can bypass this.</p>
 *
 * <p>Blocks are drawn by {@link BlockFormRenderer}, never through {@code ItemRenderer}. That is not a
 * style choice — Enhanced Block Entities is installed and its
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
        if (transition.isRunning() && !MorphRenderScopes.isFormOverridden()) {
            MorphTransitionRenderer.renderCrossfade((EntityRenderDispatcher) (Object) this, player,
                    transition, x, y, z, yaw, tickDelta, matrices, vertexConsumers, light);
            ci.cancel();
            return;
        }

        MorphState override = MorphRenderScopes.formOverride();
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
            BlockFormRenderer.render(state.blockState(), player, x, y, z, tickDelta, matrices,
                    vertexConsumers, light);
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
}
