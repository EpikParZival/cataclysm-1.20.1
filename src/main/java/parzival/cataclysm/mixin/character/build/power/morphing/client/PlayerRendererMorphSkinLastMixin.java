package parzival.cataclysm.mixin.character.build.power.morphing.client;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.build.power.morphing.client.ClientMorphs;
import parzival.cataclysm.character.build.power.morphing.client.MorphSkins;

/**
 * Has the last word on which skin a disguised player is drawn with.
 *
 * <h2>Why {@code getSkinTexture} was not enough</h2>
 * <p>{@code AbstractClientPlayerMorphSkinMixin} answers {@code getSkinTexture}, which is what
 * {@code PlayerEntityRenderer.getTexture} calls — so the borrowed face is correct when that method
 * returns. <b>Entity Texture Features then replaces it.</b> ETF injects at the <em>return</em> of
 * {@code getTexture} and hands back {@code etf_skin:<uuid>.png}: its own processed copy of that
 * player's skin, keyed by the <b>wearer's</b> uuid rather than the borrowed one. The disguise is
 * overwritten with the wearer's own face on the way out.</p>
 *
 * <p>It only shows for a player whose skin actually carries ETF features — two pixels marking the
 * eyes as emissive, in this pack's case. That is why it looked like a client-specific fault for so
 * long: a development client signed in as the launcher's own account has no such skin, ETF never
 * substitutes, and the disguise works perfectly there while failing for a real account.</p>
 *
 * <h2>Contesting the same seam, later</h2>
 * <p>Both mods inject at the return of the same method, so the one applied last wins. ETF declares
 * no priority and therefore takes the default of 1000; this sits above it deliberately. That is a
 * bet on ordering, which is normally worth avoiding — but there is no other seam here: the value is
 * decided at that return and nothing downstream reads anything else.</p>
 *
 * <p>Only ever <em>restores</em> the borrowed skin, and only while a player form is worn. A player
 * who is not disguised is left entirely to ETF, so its features work exactly as they would without
 * this pack installed.</p>
 */
@Mixin(value = PlayerEntityRenderer.class, priority = 1500)
public class PlayerRendererMorphSkinLastMixin {

    @Inject(method = "getTexture(Lnet/minecraft/client/network/AbstractClientPlayerEntity;)Lnet/minecraft/util/Identifier;",
            at = @At("RETURN"), cancellable = true)
    private void cataclysm$borrowedSkinWinsLast(AbstractClientPlayerEntity player,
                                                CallbackInfoReturnable<Identifier> cir) {
        GameProfile disguise = ClientMorphs.disguise(player);
        if (disguise == null) return;

        cir.setReturnValue(MorphSkins.skinOf(disguise));
    }
}
