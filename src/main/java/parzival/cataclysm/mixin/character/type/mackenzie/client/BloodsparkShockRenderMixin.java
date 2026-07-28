package parzival.cataclysm.mixin.character.type.mackenzie.client;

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
 * <p><b>We never push our own matrix.</b> {@code LivingEntityRenderer.render} opens with
 * exactly one {@code push()} (bytecode offset 2) and closes it with exactly one
 * {@code pop()} (offset 609), so translating just after that push means vanilla's own pop
 * reverts us. Nothing we do can unbalance the stack.</p>
 *
 * <p>This replaced a push-on-HEAD / pop-on-RETURN pair. That pair was balanced on the
 * normal path, but the pop rode on the method's single {@code return} at offset 625 — so
 * any other mod cancelling the render from a {@code cancellable} HEAD injection, or any
 * exception thrown mid-render, skipped it and leaked a matrix. The symptom is a
 * "Pose stack not empty" crash attributed to nobody, because the leak is only detected
 * frames later in {@code WorldRenderer}. Not worth the risk for a cosmetic jitter.</p>
 *
 * <p>Consequence: the nameplate and shadow, drawn by {@code super.render} after vanilla's
 * pop, no longer jitter with the body. Arguably better — the label stays legible.</p>
 */
@Environment(EnvType.CLIENT)
@Mixin(LivingEntityRenderer.class)
public abstract class BloodsparkShockRenderMixin {

    /** Metres of jitter. Small: a fast twitch, not a teleport. */
    private static final double CATACLYSM$SHAKE = 0.035D;

    private static final Random CATACLYSM$RANDOM = new Random();

    // ordinal = 0 pins this to vanilla's own opening push. Without it, a push added by
    // another mixin would give the injector two matches and it would fire on both,
    // doubling the offset.
    @Inject(method = "render(Lnet/minecraft/entity/LivingEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/util/math/MatrixStack;push()V",
                    ordinal = 0,
                    shift = At.Shift.AFTER))
    private void cataclysm$shockShake(LivingEntity entity, float yaw, float tickDelta, MatrixStack matrices,
                                      VertexConsumerProvider consumers, int light, CallbackInfo ci) {
        if (!BloodsparkShockTracker.isShocked(entity)) return;

        // Re-rolled per frame on purpose: a high-frequency buzz reads as electricity,
        // where a per-tick offset would just look like stuttering.
        matrices.translate(
                (CATACLYSM$RANDOM.nextDouble() - 0.5D) * 2.0D * CATACLYSM$SHAKE,
                (CATACLYSM$RANDOM.nextDouble() - 0.5D) * 2.0D * CATACLYSM$SHAKE * 0.5D,
                (CATACLYSM$RANDOM.nextDouble() - 0.5D) * 2.0D * CATACLYSM$SHAKE);
    }
}
