package parzival.cataclysm.mixin.morph.client;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.morph.client.ClientMorphs;
import parzival.cataclysm.morph.client.MorphSkins;

/**
 * A player morph, done by lending the wearer somebody else's appearance rather than drawing a
 * second player.
 *
 * <h2>Why this replaced the proxy</h2>
 * <p>The first implementation built an {@code OtherClientPlayerEntity} for the target and drew that
 * instead of the wearer. It worked, and then it produced a bug for every single piece of state a
 * renderer reads off an entity — because <b>a proxy is never ticked</b>, so everything vanilla
 * derives during a tick sat at zero. In order: the legs did not swing, the cape stood straight out
 * sideways, crouching did nothing, swimming stayed upright, and sitting in a boat stood up. Each
 * was fixed by hand-copying one more field, and each fix revealed the next.</p>
 *
 * <p>None of that work was necessary. A player morph is drawn by {@code PlayerEntityRenderer}
 * reading a player entity, and the wearer <em>is</em> one — the only genuine difference is which
 * skin it wears. So vanilla now draws the real player, with its real pose, its real limb swing, its
 * real cape and its real vehicle, and only these four questions are answered differently. There is
 * nothing left to keep in sync, which is why there is nothing left to forget.</p>
 *
 * <p>Mob forms still need a proxy, because a zombie model has to read a zombie. That is the price
 * of a different body; a player form was never paying it for a reason.</p>
 */
@Mixin(AbstractClientPlayerEntity.class)
public abstract class AbstractClientPlayerMorphSkinMixin {

    @Inject(method = "getSkinTexture", at = @At("HEAD"), cancellable = true)
    private void cataclysm$borrowedSkin(CallbackInfoReturnable<Identifier> cir) {
        GameProfile disguise = ClientMorphs.disguise((AbstractClientPlayerEntity) (Object) this);
        if (disguise != null) {
            cir.setReturnValue(MorphSkins.skinOf(disguise));
        }
    }

    @Inject(method = "getCapeTexture", at = @At("HEAD"), cancellable = true)
    private void cataclysm$borrowedCape(CallbackInfoReturnable<Identifier> cir) {
        GameProfile disguise = ClientMorphs.disguise((AbstractClientPlayerEntity) (Object) this);
        if (disguise != null) {
            // Null is a legitimate answer — plenty of accounts have no cape — and returning it is
            // what stops the wearer's own cape showing through the disguise.
            cir.setReturnValue(MorphSkins.of(disguise).cape());
        }
    }

    @Inject(method = "getElytraTexture", at = @At("HEAD"), cancellable = true)
    private void cataclysm$borrowedElytra(CallbackInfoReturnable<Identifier> cir) {
        GameProfile disguise = ClientMorphs.disguise((AbstractClientPlayerEntity) (Object) this);
        if (disguise != null) {
            cir.setReturnValue(MorphSkins.of(disguise).elytra());
        }
    }

    /**
     * Slim or classic arms. Easy to overlook and immediately obvious when wrong: a slim skin drawn
     * on classic arms has a stripe of missing texture down each arm.
     */
    @Inject(method = "getModel", at = @At("HEAD"), cancellable = true)
    private void cataclysm$borrowedModel(CallbackInfoReturnable<String> cir) {
        GameProfile disguise = ClientMorphs.disguise((AbstractClientPlayerEntity) (Object) this);
        if (disguise != null) {
            cir.setReturnValue(MorphSkins.of(disguise).model());
        }
    }
}
