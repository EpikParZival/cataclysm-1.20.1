package parzival.cataclysm.mixin.character.build.power;

import net.minecraft.client.font.TextRenderer;
import net.spell_engine.client.gui.HudKeyVisuals;
import net.spell_engine.client.gui.HudRenderHelper.SpellHotBarWidget.KeyBindingViewModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Makes a text key hint report the width it actually draws.
 *
 * <h2>The mismatch</h2>
 * <p>{@code drawKeybinding} builds a key cap out of three pieces:</p>
 * <pre>
 *   buttonLeading .draw(x - 2, y)                       // left edge, outside the text
 *   buttonCenter  .drawFlexibleWidth(x - 2, y, textWidth)
 *   buttonTrailing.draw(x + textWidth + 2, y)           // right edge, outside the text
 * </pre>
 * <p>…so the cap occupies {@code leading + 2 + textWidth + 2 + trailing}. But {@code width()}
 * answers with {@code textWidth} alone. The two edges are never counted.</p>
 *
 * <p>That only matters where the width is used to place something <em>next to</em> the cap, which
 * is the two-hint path — a spell showing both a modifier and a key. There the layout reserves less
 * room than it draws, so the two caps overlap by exactly the edge pieces. A single hint is
 * unaffected, because the else-branch draws it at a fixed point without consulting the width.</p>
 *
 * <p><b>Why not pad the label instead.</b> Adding spaces was the obvious fix and is a no-op: the
 * centre piece stretches to the text, so a wider label widens the cap and the reported width by the
 * same amount, leaving the shortfall exactly where it was. The deficit is the edges, and the edges
 * do not scale with the text — so the edges are what has to be added.</p>
 *
 * <p>Read from {@code HudKeyVisuals}' own components rather than hard-coded, so re-skinned button
 * art stays measured correctly. Sprite-backed hints already measure themselves and are left
 * alone.</p>
 */
@Mixin(KeyBindingViewModel.class)
public class SpellKeyHintWidthMixin {

    /** The {@code - 2} and {@code + 2} offsets either side of the text in {@code drawKeybinding}. */
    private static final int CATACLYSM$EDGE_INSET = -1;

    @Inject(method = "width", at = @At("RETURN"), cancellable = true)
    private void cataclysm$includeTheCapEdges(TextRenderer textRenderer,
                                              CallbackInfoReturnable<Integer> cir) {
        KeyBindingViewModel self = (KeyBindingViewModel) (Object) this;

        // A sprite hint draws exactly its own rect, so its width is already honest.
        if (self.drawable() != null) return;

        cir.setReturnValue(cir.getReturnValue()
                + HudKeyVisuals.buttonLeading.draw().width()
                + HudKeyVisuals.buttonTrailing.draw().width()
                + CATACLYSM$EDGE_INSET);
    }
}
