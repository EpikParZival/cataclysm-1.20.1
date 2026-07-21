package parzival.cataclysm.mixin.character.type.mackenzie.item;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.client.fx.BloodsparkShockTracker;

import java.util.Random;

/**
 * Makes anything caught in a Bloodspark arc judder on the spot, as if it were
 * actually being electrocuted.
 *
 * <p>Purely visual — the entity's real position is untouched, which matters because
 * the rod deliberately cancels knockback so victims stay put. Shaking the render
 * transform gives the twitching without desyncing anything or letting the shake
 * push someone off a ledge.</p>
 *
 * <p>The stack is pushed on HEAD and popped on RETURN <b>unconditionally</b>, so the
 * matrix is always balanced regardless of whether the entity is being shocked —
 * translating without a matching push would corrupt every entity drawn afterwards.</p>
 */
@Environment(EnvType.CLIENT)
@Mixin(LivingEntityRenderer.class)
public abstract class BloodsparkShockRenderMixin {

    /** Metres of jitter. Small: a fast twitch, not a teleport. */
    private static final double CATACLYSM$SHAKE = 0.035D;

    private static final Random CATACLYSM$RANDOM = new Random();

    @Inject(method = "render(Lnet/minecraft/entity/LivingEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At("HEAD"))
    private void cataclysm$shockShakeStart(LivingEntity entity, float yaw, float tickDelta, MatrixStack matrices,
                                           VertexConsumerProvider consumers, int light, CallbackInfo ci) {
        matrices.push();
        if (!BloodsparkShockTracker.isShocked(entity)) return;

        // Re-rolled per frame on purpose: a high-frequency buzz reads as electricity,
        // where a per-tick offset would just look like stuttering.
        matrices.translate(
                (CATACLYSM$RANDOM.nextDouble() - 0.5D) * 2.0D * CATACLYSM$SHAKE,
                (CATACLYSM$RANDOM.nextDouble() - 0.5D) * 2.0D * CATACLYSM$SHAKE * 0.5D,
                (CATACLYSM$RANDOM.nextDouble() - 0.5D) * 2.0D * CATACLYSM$SHAKE);
    }

    @Inject(method = "render(Lnet/minecraft/entity/LivingEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At("RETURN"))
    private void cataclysm$shockShakeEnd(LivingEntity entity, float yaw, float tickDelta, MatrixStack matrices,
                                         VertexConsumerProvider consumers, int light, CallbackInfo ci) {
        matrices.pop();
    }
}
