package parzival.cataclysm.mixin.character.build.power.morphing;

import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.build.power.morphing.MorphDisguise;

/**
 * The tab list names a disguised player as the face they wear.
 *
 * <p>Vanilla sends no tab name of its own ({@code null}), and the client then prints the profile name —
 * the wearer's real one. Answering here puts the borrowed name into every tab packet the server builds,
 * including the one a player joining later receives. A change of face is pushed out by
 * {@link MorphDisguise#refresh}; the head beside the name is drawn by the client
 * ({@code PlayerListHudDisguiseMixin}).</p>
 */
@Mixin(ServerPlayerEntity.class)
public abstract class ServerPlayerEntityDisguisedListNameMixin {

    @Inject(method = "getPlayerListName", at = @At("HEAD"), cancellable = true)
    private void cataclysm$borrowedListName(CallbackInfoReturnable<Text> cir) {
        Text borrowed = MorphDisguise.playerListName((ServerPlayerEntity) (Object) this);
        if (borrowed != null) {
            cir.setReturnValue(borrowed);
        }
    }
}
