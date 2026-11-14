package parzival.cataclysm.mixin.character.build.power.morphing.client;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.morphing.client.render.MorphRenderScopes;

/**
 * Marks the stretch where an entity is being drawn into a GUI rather than into the world.
 *
 * <p>Needed because a morph proxy is a real {@code OtherClientPlayerEntity}, and a player always
 * answers {@code shouldRenderName()} with true — so the inventory's own portrait came out with a
 * name floating over it, which vanilla never does for your own player. Suppressing the label
 * outright would take it off the disguise in the world too, and that one is wanted: a morph that
 * introduces itself as somebody else is the point.</p>
 *
 * <p>The flag rather than a heuristic: {@code renderShadows} is also false in cases that have
 * nothing to do with GUIs, and guessing from it would suppress labels somewhere unexpected.</p>
 */
@Mixin(InventoryScreen.class)
public class GuiEntityDrawMorphMixin {

    @Inject(method = "drawEntity(Lnet/minecraft/client/gui/DrawContext;IIIFFLnet/minecraft/entity/LivingEntity;)V",
            at = @At("HEAD"))
    private static void cataclysm$enterGui(DrawContext context, int x, int y, int size,
                                           float mouseX, float mouseY, LivingEntity entity,
                                           CallbackInfo ci) {
        MorphRenderScopes.pushGui();
    }

    @Inject(method = "drawEntity(Lnet/minecraft/client/gui/DrawContext;IIIFFLnet/minecraft/entity/LivingEntity;)V",
            at = @At("RETURN"))
    private static void cataclysm$exitGui(DrawContext context, int x, int y, int size,
                                          float mouseX, float mouseY, LivingEntity entity,
                                          CallbackInfo ci) {
        MorphRenderScopes.popGui();
    }
}
