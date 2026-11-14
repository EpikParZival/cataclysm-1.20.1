package parzival.cataclysm.mixin.character.build.power.sorcery;

import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.build.power.sorcery.client.SorceryClient;
import parzival.cataclysm.character.build.power.telekinesis.client.TelekinesisClient;

/**
 * Right-click on Sorcery's slot.
 *
 * <p>And left-click in a clash is a strike and nothing else; middle mouse holding a bolt charges it.</p>
 *
 * <p>Right-click that nothing used raises the shield. {@code doItemUse} tries each hand in turn (the
 * entity looked at, the block looked at, then the item held) and returns the moment one of them takes
 * the click. Its end is therefore reached only when nothing did: a door, food, a block to place, a bow
 * all go first, and an empty hand, a sword or a click at the air comes through to here.</p>
 */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientSorceryMixin {

    @Inject(method = "doItemUse", at = @At("TAIL"))
    private void cataclysm$unclaimedUse(CallbackInfo ci) {
        SorceryClient.unclaimedUse();
    }

    /**
     * In a clash, left-click strikes the sigils ({@code SorceryClashGame}) and nothing else: no attack, no
     * swing of the arm, no block broken (2026-10-21, asked for).
     */
    @Inject(method = "doAttack", at = @At("HEAD"), cancellable = true)
    private void cataclysm$strikeInstead(CallbackInfoReturnable<Boolean> cir) {
        if (SorceryClient.inClash()) cir.setReturnValue(false);
        // Someone else's bubble in the way: the swing lands on it.
        else if (SorceryClient.strikeBubble((MinecraftClient) (Object) this)) cir.setReturnValue(true);
    }

    @Inject(method = "handleBlockBreaking", at = @At("HEAD"), cancellable = true)
    private void cataclysm$noBreakingInClash(boolean breaking, CallbackInfo ci) {
        if (SorceryClient.inClash()) ci.cancel();
    }

    /** Holding a bolt, middle mouse charges it ({@code SorceryClient}); holding something by telekinesis, it slams it. No block is picked. */
    @Inject(method = "doItemPick", at = @At("HEAD"), cancellable = true)
    private void cataclysm$chargeInsteadOfPick(CallbackInfo ci) {
        if (SorceryClient.pickBlocked() || TelekinesisClient.pickBlocked()) ci.cancel();
    }
}
