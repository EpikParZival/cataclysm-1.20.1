package parzival.cataclysm.mixin.character.build.power.morphing.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.build.power.telekinesis.client.TelekinesisFeel;
import parzival.cataclysm.character.build.power.morphing.MorphTraits;
import parzival.cataclysm.character.build.power.morphing.client.ClientMorphs;
import parzival.cataclysm.character.build.power.morphing.client.MorphSkins;

/**
 * Every morph hook on {@code AbstractClientPlayerEntity}: a borrowed skin, a held view; and, not a morph's, telekinesis
 * felt in the view.
 *
 * <p>One mixin per target class. The sections below were separate mixins ({@code AbstractClientPlayerMorphSkinMixin}, {@code MobFormFovMixin}),
 * each still under the note that explained it, in the order they were applied before.</p>
 */
@Mixin(AbstractClientPlayerEntity.class)
public abstract class AbstractClientPlayerMorphMixin {

    // ================================================================================================
    // AbstractClientPlayerMorphSkinMixin
    // ================================================================================================
    /*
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

    /**
     * The disguise's face, but only once there is one.
     *
     * <h2>Waiting beats guessing</h2>
     * <p>A skin that has not landed answers with the default face for whatever uuid it belongs to, and
     * that is what the flicker was: warming the fetch the instant a change begins still leaves a
     * measured 130 to 465 milliseconds of downloading, and every frame of it drew Steve. There is no
     * amount of earlier warming that makes a network round trip free.</p>
     *
     * <p>So while the fetch is in flight the wearer keeps <b>their own</b> face. For a transformation
     * that is exactly right — you have not become them yet — and for a settled disguise it is the least
     * wrong thing available, because looking like yourself for a moment is a smaller lie than looking
     * like a stranger who is not the person being imitated either.</p>
     */
    @Inject(method = "getSkinTexture", at = @At("HEAD"), cancellable = true)
    private void cataclysm$borrowedSkin(CallbackInfoReturnable<Identifier> cir) {
        GameProfile disguise = ClientMorphs.disguise((AbstractClientPlayerEntity) (Object) this);

        // isLoaded starts the fetch if nothing has yet, so waiting here never means waiting forever.
        if (disguise != null && MorphSkins.isLoaded(disguise)) {
            cir.setReturnValue(MorphSkins.skinOf(disguise));
        }
    }

    @Inject(method = "getCapeTexture", at = @At("HEAD"), cancellable = true)
    private void cataclysm$borrowedCape(CallbackInfoReturnable<Identifier> cir) {
        GameProfile disguise = ClientMorphs.disguise((AbstractClientPlayerEntity) (Object) this);

        // Held back with the skin, so the face and the rig it is drawn on never disagree: a slim
        // model arriving before its texture puts the wrong skin on the wrong arms for a moment.
        if (disguise != null && MorphSkins.isLoaded(disguise)) {
            // Null is a legitimate answer — plenty of accounts have no cape — and returning it is
            // what stops the wearer's own cape showing through the disguise.
            cir.setReturnValue(MorphSkins.of(disguise).cape());
        }
    }

    @Inject(method = "getElytraTexture", at = @At("HEAD"), cancellable = true)
    private void cataclysm$borrowedElytra(CallbackInfoReturnable<Identifier> cir) {
        GameProfile disguise = ClientMorphs.disguise((AbstractClientPlayerEntity) (Object) this);

        // Held back with the skin, so the face and the rig it is drawn on never disagree: a slim
        // model arriving before its texture puts the wrong skin on the wrong arms for a moment.
        if (disguise != null && MorphSkins.isLoaded(disguise)) {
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

        // Held back with the skin, so the face and the rig it is drawn on never disagree: a slim
        // model arriving before its texture puts the wrong skin on the wrong arms for a moment.
        if (disguise != null && MorphSkins.isLoaded(disguise)) {
            cir.setReturnValue(MorphSkins.of(disguise).model());
        }
    }

    // ================================================================================================
    // MobFormFovMixin
    // ================================================================================================
    /*
     * A mob form does not warp the lens.
     *
     * <p>Vanilla widens the field of view with the player's <b>movement-speed attribute</b>, which is how
     * a form's pace is granted — so a quick form stretched the view and a slow one pinched it, for no
     * reason a player could see. It reads as the whole world distorting when you change shape. Sprinting
     * does not widen it in a mob form either: the lens belongs to the player, and while you are a wolf
     * there isn't one.</p>
     *
     * <p>Pehkui's motion scale would have avoided the attribute entirely, and did for one build: it moves
     * the body without telling the game the player is fast. It also made walking jitter, because the
     * server checks movement against a speed the client had stopped using. So the pace stays an attribute
     * and the lens is corrected here instead — the narrower change of the two.</p>
     *
     * <h2>Why this modifies the speed rather than the answer</h2>
     * <p>It used to pin the returned multiplier, at {@code @At("RETURN")}, and in a plain development
     * client that worked. In a pack it did nothing at all, and the reason is worth keeping: <b>five mods
     * in this pack inject into this one method.</b> Most compose — Astrocraft multiplies the return,
     * PuzzlesLib and Platform fire events that change nothing unless somebody listens — but <b>Camera
     * Utils calls {@code setReturnValue} unconditionally</b> to apply its zoom factor, and the first
     * callback at a return point to do that ends the method then and there. Every callback queued behind
     * it, ours included, is never reached. Nothing in a log says so: the injection is present and valid,
     * it simply never runs.</p>
     *
     * <p>So the correction is made where nobody is arguing: the attribute read, near the top, before any
     * of them. The lens is told the player's own walking speed in place of the form's pace, and vanilla
     * computes 1.0 from it by itself. Everything downstream still composes — Camera Utils' zoom still
     * multiplies, the events still fire — because nothing has been cancelled and no answer has been
     * overruled. It is also the honest description of the bug: the field of view was never wrong, it was
     * reading a speed that was none of its business.</p>
     */

    @ModifyExpressionValue(
            method = "getFovMultiplier",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/network/AbstractClientPlayerEntity;"
                            + "getAttributeValue(Lnet/minecraft/entity/attribute/EntityAttribute;)D"))
    private double cataclysm$hideTheFormsPaceFromTheLens(double speed) {
        PlayerEntity self = (PlayerEntity) (Object) this;

        return MorphTraits.lensSpeed(self, speed, self.getAbilities().getWalkSpeed());
    }

    // ================================================================================================
    // Telekinesis
    // ================================================================================================
    /*
     * Telekinesis felt in the view ({@code TelekinesisFeel}, 2026-11-06): narrowed holding or held, punched out by a
     * hurl, stretched while flung. Not on this target's morph hooks, but one mixin per target class.
     *
     * <p>Put into the multiplier as it goes into vanilla's last step, which scales it by the "FOV effects" setting, so
     * that setting governs this as it does the game's own; and, for the reason above, not at a return.</p>
     */

    @ModifyArg(
            method = "getFovMultiplier",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/util/math/MathHelper;lerp(FFF)F"),
            index = 2)
    private float cataclysm$feltTelekinesis(float fov) {
        return fov * TelekinesisFeel.lens((AbstractClientPlayerEntity) (Object) this);
    }
}
