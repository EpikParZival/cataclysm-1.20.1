package parzival.cataclysm.mixin.character.build.power;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;
import net.spell_engine.client.gui.HudRenderHelper.SpellHotBarWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import parzival.cataclysm.character.build.power.PowerSlots;
import parzival.cataclysm.character.build.power.client.ClientPowerSlots;
import parzival.cataclysm.character.build.power.client.PowerIconColour;

/**
 * Draws a character's power icons in that character's colour.
 *
 * <p>The icon files are greyscale so one file serves every character who shares a power. Here the
 * greyscale file is swapped for a copy coloured through the character's ramp (see
 * {@link PowerIconColour}), built once and drawn as it is. The first version multiplied the colour
 * in through the shader instead, which turned every shadow in a lime icon olive.</p>
 *
 * <p>Every texture draw in the widget passes through here: the bar's frame pieces, every icon, ours
 * or a held weapon's. So the texture is checked, not the call's position, and only this player's
 * own power icons are swapped. Matching by texture also means a Spell Engine update that reorders
 * its draws cannot move the colour onto the frame. The shader colour is left alone, so Spell
 * Engine's fade of the bar still applies to the coloured icon.</p>
 */
@Mixin(SpellHotBarWidget.class)
public class SpellHotbarPowerTintMixin {

    @WrapOperation(
            method = "render",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/DrawContext;drawTexture(Lnet/minecraft/util/Identifier;IIFFIIII)V"))
    private static void cataclysm$drawInTheCharactersColour(DrawContext context, Identifier texture,
                                                            int x, int y, float u, float v,
                                                            int width, int height,
                                                            int textureWidth, int textureHeight,
                                                            Operation<Void> original) {
        int rgb = ClientPowerSlots.tintFor(texture);
        Identifier drawn = rgb == PowerSlots.NO_COLOUR ? texture : PowerIconColour.forIcon(texture, rgb);
        original.call(context, drawn, x, y, u, v, width, height, textureWidth, textureHeight);
    }
}
