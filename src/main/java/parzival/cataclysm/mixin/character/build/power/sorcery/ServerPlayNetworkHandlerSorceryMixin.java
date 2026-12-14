package parzival.cataclysm.mixin.character.build.power.sorcery;

import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.sorcery.SorceryEffects;

/**
 * A player paralysed by a stun blast in the air hangs there ({@code Sorcery.heldStill}, 2026-12-12), up to three
 * seconds for a spun one, after however long a launcher had them going up. That is not flying: a server that does not
 * allow flight would kick them after four seconds off the ground, so while they are paralysed each move they send is
 * not counted as floating, as levitating is not.
 */
@Mixin(ServerPlayNetworkHandler.class)
public abstract class ServerPlayNetworkHandlerSorceryMixin {

    @Shadow public ServerPlayerEntity player;
    @Shadow private boolean floating;

    @Inject(method = "onPlayerMove", at = @At("RETURN"))
    private void cataclysm$paralysedIsNotFlying(PlayerMoveC2SPacket packet, CallbackInfo ci) {
        if (player.hasStatusEffect(SorceryEffects.STUNNED)) floating = false;
    }
}
