package parzival.cataclysm.mixin.compat;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Makes Carry On render carried chests again when Enhanced Block Entities is installed.
 *
 * <h2>The bug</h2>
 * <p>Carry On picks the model for a carried block in {@code CarryRenderHelper.getRenderBlock}. It
 * prefers the <em>block</em> model and only falls back to the item model when the block can't supply
 * one:</p>
 * <pre>{@code
 * BakedModel model = blockRenderManager.getModel(state);
 * if (state.getRenderType() != BlockRenderType.MODEL || model.isBuiltin()
 *         || model.getQuads(state, null, Random.create()).isEmpty()) {
 *     model = itemRenderer.getModel(new ItemStack(state.getBlock()), world, player, 0);
 * }
 * }</pre>
 *
 * <p>Vanilla chests report {@code ENTITYBLOCK_ANIMATED}, so that first test fails and Carry On takes
 * the item model — {@code minecraft:item/chest}, a {@code builtin/entity} model that routes through
 * {@code BuiltinModelItemRenderer} to the chest block entity renderer. That is the normal path and
 * it works.</p>
 *
 * <p><b>EBE changes the answer.</b> Its {@code AbstractBlockStateMixin} rewrites
 * {@code getRenderType()} to {@code MODEL} for every block it enhances, and its
 * {@code DynamicBakedModel} is neither builtin nor quad-less. All three fallback tests now pass, so
 * Carry On keeps the block model and hands it to {@code ItemRenderer.renderItem} — which immediately
 * does:</p>
 * <pre>{@code model.getTransformation().getTransformation(renderMode).apply(leftHanded, matrices);}</pre>
 *
 * <p>{@code DynamicBakedModel.getTransformation()} returns {@code null}. EBE's models only ever feed
 * the block renderer, which never asks for a display transform, so null costs it nothing — but
 * {@code renderItem} dereferences it unconditionally and throws NPE.</p>
 *
 * <p>The NPE is invisible: {@code CarryRenderHelper.renderBakedModel} wraps the whole call in a bare
 * {@code catch (Exception ignored) {}}. So the block silently doesn't render, with nothing in the
 * log — which is why this reads as "chests just don't show up" rather than as a crash.</p>
 *
 * <h2>The fix</h2>
 * <p>Intercept at the one funnel both render paths share ({@code drawThirdPerson} and
 * {@code drawFirstPersonBlock} both reach {@code renderBakedModel}) and, when the model can't supply
 * a display transform, draw the item model instead — restoring exactly what Carry On does without
 * EBE. For a chest that is the {@code builtin/entity} model, and its chest-BER path is unaffected by
 * EBE: EBE's {@code BlockEntityRenderDispatcherMixin} only cancels the private static
 * {@code render(BlockEntityRenderer, BlockEntity, float, MatrixStack, VertexConsumerProvider)},
 * while {@code BuiltinModelItemRenderer} goes through {@code renderEntity(...)}, which invokes the
 * renderer directly. Chests already render correctly in the hand and in the inventory for the same
 * reason.</p>
 *
 * <p>Keyed on {@code getTransformation() == null} rather than on EBE or on chests specifically:
 * every block EBE enhances hits this (beds, shulker boxes, bells, signs, decorated pots), and any
 * other mod whose block models omit a display transform would too. The check costs one null test on
 * a path that only runs while somebody is carrying a block.</p>
 *
 * <p>{@code remap = false} because {@code renderBakedModel} is Carry On's own method name, not a
 * mapped Minecraft one. It is matched by name alone — Carry On declares it exactly once — so the
 * descriptor never has to be spelled out.</p>
 */
@Pseudo
@Mixin(targets = "tschipp.carryon.client.render.CarryRenderHelper")
public class CarryOnEnhancedBlockEntityModelMixin {

    @Inject(method = "renderBakedModel", at = @At("HEAD"), cancellable = true, remap = false)
    private static void cataclysm$fallBackWhenModelHasNoTransform(ItemStack stack,
                                                                 MatrixStack matrices,
                                                                 VertexConsumerProvider vertexConsumers,
                                                                 int light,
                                                                 BakedModel model,
                                                                 CallbackInfo ci) {
        if (model == null || model.getTransformation() != null) {
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        ItemRenderer itemRenderer = client.getItemRenderer();
        BakedModel itemModel = itemRenderer.getModel(stack, client.world, null, 0);

        // Same call Carry On would have made, with a model that can answer getTransformation().
        itemRenderer.renderItem(stack, ModelTransformationMode.NONE, false, matrices,
                vertexConsumers, light, OverlayTexture.DEFAULT_UV, itemModel);

        ci.cancel();
    }
}
