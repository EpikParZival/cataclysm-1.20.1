package parzival.cataclysm.mixin.character.build.power.morphing.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.gui.hud.PlayerListHud;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import parzival.cataclysm.character.build.power.morphing.client.ClientDisguises;
import parzival.cataclysm.character.build.power.morphing.client.MorphSkins;

/**
 * Draws the borrowed head beside a disguised player's name in the tab list.
 *
 * <p>Only the tab list's own read of the entry's skin is answered differently. The entry itself is left
 * alone: it is also where the player's <em>entity</em> takes its skin from, and during a transformation that
 * entity is drawn as both forms at once — changing the entry would put the borrowed face on the form being
 * left as well.</p>
 *
 * <p>Wrapped rather than redirected, so another mod decorating the same call (Essential adds its own
 * marks to the list) still runs.</p>
 */
@Mixin(PlayerListHud.class)
public abstract class PlayerListHudDisguiseMixin {

    @WrapOperation(method = "render",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/network/PlayerListEntry;getSkinTexture()Lnet/minecraft/util/Identifier;"))
    private Identifier cataclysm$borrowedHead(PlayerListEntry entry, Operation<Identifier> original) {
        GameProfile face = ClientDisguises.of(entry.getProfile().getId());
        // Still downloading answers with a default skin rather than the real one; a moment of Steve gives
        // nobody away.
        return face != null ? MorphSkins.skinOf(face) : original.call(entry);
    }
}
