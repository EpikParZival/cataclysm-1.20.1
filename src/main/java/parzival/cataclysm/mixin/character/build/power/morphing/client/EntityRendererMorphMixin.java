package parzival.cataclysm.mixin.character.build.power.morphing.client;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.morphing.client.ClientMorphs;
import parzival.cataclysm.character.build.power.morphing.client.MorphNameTransition;
import parzival.cataclysm.character.build.power.morphing.client.render.MorphRenderScopes;

/**
 * Every morph hook on {@code EntityRenderer}: the name above a form.
 *
 * <p>One mixin per target class. The sections below were separate mixins ({@code MorphLabelInGuiMixin}, {@code MorphNameplateMixin}, {@code MorphLabelHeightMixin}),
 * each still under the note that explained it, in the order they were applied before.</p>
 */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererMorphMixin {

    // ================================================================================================
    // MorphLabelInGuiMixin
    // ================================================================================================
    /*
     * Keeps a morph's name off the inventory portrait, and off the transformation band.
     *
     * <p>Vanilla draws no name over your own player in the inventory. A morph proxy is a real player
     * entity, and {@code PlayerEntity} always reports {@code shouldRenderName()} as true, so once the
     * portrait became a proxy a username appeared there — different from every other screen in the
     * game, which is what made it read as broken rather than as a feature.</p>
     *
     * <p>The band pass reaches this for a different reason and needs the same answer: it draws the body
     * a <b>second</b> time, so the label would be drawn twice — and the second copy goes through an
     * additive layer, which would put a blown-out white duplicate over the first.</p>
     *
     * <p>Both are scoped, so the disguise still wears its name in the world where it belongs.</p>
     */

    @Inject(method = "renderLabelIfPresent", at = @At("HEAD"), cancellable = true)
    private void cataclysm$noLabelInGui(Entity entity, net.minecraft.text.Text text,
                                        net.minecraft.client.util.math.MatrixStack matrices,
                                        net.minecraft.client.render.VertexConsumerProvider vertexConsumers,
                                        int light, CallbackInfo ci) {
        if (MorphRenderScopes.isDrawingIntoGui() || MorphRenderScopes.isDrawingBand()) {
            ci.cancel();
            return;
        }

        if (!(entity instanceof net.minecraft.entity.player.PlayerEntity player)) return;

        // A transformation into a mob or a block wipes the name away a character at a time. Once it is
        // gone the label must be cancelled rather than drawn empty: vanilla still paints the background
        // behind an empty string, leaving a small dark box over a body with no name in it.
        if (MorphNameTransition.isWipedAway(player)) {
            ci.cancel();
            return;
        }

        // A crossfade draws the body three times and each draw would draw its own label. The text
        // overlaps exactly so it looks unchanged, but the background is translucent and three stacked
        // copies are visibly darker than every other nameplate in the world.
        if (MorphRenderScopes.isFormOverridden() && !MorphRenderScopes.claimLabel()) {
            ci.cancel();
        }
    }

    // ================================================================================================
    // MorphNameplateMixin
    // ================================================================================================
    /*
     * Puts the borrowed name over a player morph.
     *
     * <p>Now that a player form is drawn as the wearer's own entity, vanilla labels it with the
     * wearer's own name — which undoes the disguise at a glance.</p>
     *
     * <p>This substitutes the <b>rendered</b> label only. The printed name — chat, death messages, the tab
     * list — is changed on the server instead ({@code MorphDisguise}), and this label has to agree with it:
     * a name over the head that does not match the one in chat is the disguise coming apart. What neither
     * changes is the <em>profile</em> name, which commands and selectors resolve by.</p>
     *
     * <p>Redirected on {@code EntityRenderer.render}'s single {@code getDisplayName} call — the one
     * whose result is handed straight to {@code renderLabelIfPresent} — rather than on
     * {@code renderLabelIfPresent} itself. The first attempt did the latter with
     * {@code @ModifyVariable} and crashed the game on load: captured trailing parameters have to match
     * the target's <em>entire</em> signature, and a partial list (or the wrong entity type) is a mixin
     * apply error rather than a compile error. This form takes the entity as the redirect's own
     * receiver, so there is no parameter list to get wrong.</p>
     */

    @Redirect(
            method = "render(Lnet/minecraft/entity/Entity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/entity/Entity;getDisplayName()Lnet/minecraft/text/Text;"))
    private Text cataclysm$borrowedName(Entity entity) {
        if (entity instanceof AbstractClientPlayerEntity player) {
            // A transformation wipes one name into the other left to right, matching the band's own
            // rule that behind the travelling edge the change has already happened. It answers null
            // outside a transformation, and whenever both forms carry the same name.
            Text transitioning = MorphNameTransition.labelFor(player);
            if (transitioning != null) return transitioning;

            GameProfile disguise = ClientMorphs.disguise(player);

            // Not wearing anybody else's face, so whoever they are shown as — which for somebody who
            // plays a character is that character, morphed or not. This label is drawn from this client's
            // own copy of the player, and that copy knows only the account behind it; the shown face for
            // everybody online is sent separately, and is what the tab list draws its names from too.
            if (disguise == null) {
                disguise = parzival.cataclysm.character.build.power.morphing.client.ClientDisguises.of(player.getUuid());
            }

            if (disguise != null && disguise.getName() != null) {
                return Text.literal(disguise.getName());
            }
        }

        return entity.getDisplayName();
    }

    // ================================================================================================
    // MorphLabelHeightMixin
    // ================================================================================================
    /*
     * Keeps a transforming player's label at one height instead of letting it follow the body.
     *
     * <p>A transformation swaps the entity's box on a single tick — that is deliberate, and it is what lets
     * both forms be drawn at once without either being wrong. Vanilla hangs the label off
     * {@code getNameLabelHeight}, which reads that live box, so the label teleports halfway through: down to
     * a zombie's shoulder on the way in, back up to head height on the way out. Everything else in the
     * effect is continuous, and the single discontinuity is what reads as broken.</p>
     *
     * <p>Redirected on the call inside {@code renderLabelIfPresent} rather than overriding
     * {@code getNameLabelHeight} on the entity, because that value is not only a label position — it is
     * read for the label's own occlusion checks and by anything else that asks how tall a thing is. Moving
     * the label is a rendering decision and it belongs at the one call site that positions the label.</p>
     */

    @Redirect(
            method = "renderLabelIfPresent",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/entity/Entity;getNameLabelHeight()F"))
    private float cataclysm$steadyLabelHeight(Entity entity) {
        float vanilla = entity.getNameLabelHeight();

        return entity instanceof PlayerEntity player
                ? MorphNameTransition.labelHeightFor(player, vanilla)
                : vanilla;
    }
}
