package parzival.cataclysm.mixin.morph.client;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import parzival.cataclysm.morph.client.ClientMorphs;
import parzival.cataclysm.morph.client.MorphNameTransition;

/**
 * Puts the borrowed name over a player morph.
 *
 * <p>Now that a player form is drawn as the wearer's own entity, vanilla labels it with the
 * wearer's own name — which undoes the disguise at a glance.</p>
 *
 * <p>Only the <b>rendered</b> label is substituted. Changing {@code getDisplayName} itself would
 * follow them into chat, death messages, the tab list and every command that resolves a name, and a
 * disguise has no business rewriting the record of who did what.</p>
 *
 * <p>Redirected on {@code EntityRenderer.render}'s single {@code getDisplayName} call — the one
 * whose result is handed straight to {@code renderLabelIfPresent} — rather than on
 * {@code renderLabelIfPresent} itself. The first attempt did the latter with
 * {@code @ModifyVariable} and crashed the game on load: captured trailing parameters have to match
 * the target's <em>entire</em> signature, and a partial list (or the wrong entity type) is a mixin
 * apply error rather than a compile error. This form takes the entity as the redirect's own
 * receiver, so there is no parameter list to get wrong.</p>
 */
@Mixin(EntityRenderer.class)
public class MorphNameplateMixin {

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
            if (disguise != null && disguise.getName() != null) {
                return Text.literal(disguise.getName());
            }
        }

        return entity.getDisplayName();
    }
}
