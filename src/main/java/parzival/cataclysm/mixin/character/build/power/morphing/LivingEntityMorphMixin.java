package parzival.cataclysm.mixin.character.build.power.morphing;

import com.mojang.datafixers.util.Pair;
import parzival.cataclysm.character.build.power.morphing.MorphTraits;
import java.util.List;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.fluid.FluidState;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.build.power.morphing.MorphEquipmentSync;
import parzival.cataclysm.character.build.power.morphing.MorphInstincts;
import parzival.cataclysm.character.build.power.morphing.block.BlockFormShape;
import parzival.cataclysm.character.build.power.morphing.block.BlockMorphHandler;

/**
 * Every morph hook on {@code LivingEntity}.
 *
 * <p>One mixin per target class. The sections below were separate mixins ({@code LivingEntityBodyLockMixin}, {@code LivingEntityFormRoomMixin}, {@code LivingEntityBlockMorphPushMixin}, {@code LivingEntityMorphClimbMixin}, {@code LivingEntityMorphHurtSoundMixin}, {@code LivingEntityMorphLavaWalkMixin}, {@code LivingEntityMorphTargetMixin}, {@code LivingEntityMorphSlamMixin}, {@code LivingEntityEquipmentSyncMixin}),
 * each still under the note that explained it, in the order they were applied before.</p>
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMorphMixin {

    // ================================================================================================
    // LivingEntityBodyLockMixin
    // ================================================================================================
    /*
     * A block form that has been set down on the grid stops turning with its wearer's view.
     *
     * <p>A worn block faces the way its wearer's <em>body</em> faces, and a standing body still swings
     * round once the head has turned far enough. So after snapping into place, looking over your shoulder
     * would turn the chest you had just become — which a placed chest does not do. {@code turnHead} is
     * where the body is swung, so it is skipped while snapped; walking off the block's centre un-snaps
     * the form and the body turns freely again.</p>
     *
     * <p>Common, not client: every side that sees the player runs this same step on its own copy, so
     * holding it on all of them is what keeps the block still for everyone without sending anything.</p>
     */

    @Inject(method = "turnHead", at = @At("HEAD"), cancellable = true)
    private void cataclysm$holdStillOnceSetDown(float bodyRotation, float headRotation,
                                                CallbackInfoReturnable<Float> cir) {
        if ((Object) this instanceof PlayerEntity player
                && BlockMorphHandler.isBlockMorph(player)
                && BlockMorphHandler.isSnapped(player)) {
            cir.setReturnValue(headRotation);
        }
    }

    // ================================================================================================
    // LivingEntityFormRoomMixin
    // ================================================================================================
    /*
     * Nothing stays inside a block form: carried up onto one that rises under it, pushed out of one that
     * moves into it. See {@link BlockFormShape#makeRoom}.
     *
     * <p>Only on the side that moves this entity — a player's own client, the server for everything
     * else — since the move is that side's to make.</p>
     */

    @Inject(method = "tickMovement", at = @At("HEAD"))
    private void cataclysm$outOfForms(CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        // A player is moved by their own client; the server moving one would only be overruled.
        if (self instanceof net.minecraft.entity.player.PlayerEntity && !self.getWorld().isClient) return;
        if (self.isLogicalSideForUpdatingMovement() && !self.noClip) BlockFormShape.makeRoom(self);
    }

    // ================================================================================================
    // LivingEntityBlockMorphPushMixin
    // ================================================================================================
    /*
     * Stops a block morph being jostled around.
     *
     * <p>{@code isPushable} is what entity cramming consults ({@code EntityPredicates#canBePushedBy}),
     * and it is a different question from {@code isCollidable}: collision is "can you stand on me",
     * pushing is "can you nudge me". Without this a wandering pig could shove a block out of the corner
     * it was passing for scenery in, which is the one thing it needs not to do.</p>
     *
     * <p>Targets {@code LivingEntity} because that is the nearest class to {@code PlayerEntity} that
     * declares the override.</p>
     */

    @Inject(method = "isPushable", at = @At("HEAD"), cancellable = true)
    private void cataclysm$blockMorphCannotBePushed(CallbackInfoReturnable<Boolean> cir) {
        if (BlockMorphHandler.isBlockMorph((Entity) (Object) this)) {
            cir.setReturnValue(false);
        }
    }

    /**
     * Nor does a block shove anybody. Cramming pushes both ways, so walking through an open door form
     * or over a dust form pushed the walker back out of it like a crowd would. A block's only way of
     * keeping somebody out is its shape ({@code EntityFormCollisionMixin}).
     */
    @Inject(method = "tickCramming", at = @At("HEAD"), cancellable = true)
    private void cataclysm$blockMorphShovesNobody(CallbackInfo ci) {
        if (BlockMorphHandler.isBlockMorph((Entity) (Object) this)) {
            ci.cancel();
        }
    }

    // ================================================================================================
    // LivingEntityMorphClimbMixin
    // ================================================================================================
    /*
     * Lets a spider morph climb walls, the same way a real spider does.
     *
     * <p>{@code SpiderEntity} overrides exactly this method and answers it with "am I walking into
     * something", so the trait is that override rather than a new movement mode — hold forward against
     * a wall and you go up, let go and you slide.</p>
     *
     * <p><b>Common, not client-only.</b> Climbing is applied in {@code LivingEntity#travel}, which both
     * sides run: a server-only version would have the server holding the player on the wall while their
     * own client kept falling off it.</p>
     *
     * <p>One inherited side effect worth knowing: vanilla's {@code isPushable} is
     * {@code !isClimbing()}, so a climbing morph also can't be shoved. That is vanilla's rule for
     * anything on a ladder, and it suits a spider on a wall, so it is left alone.</p>
     */

    @Inject(method = "isClimbing", at = @At("HEAD"), cancellable = true)
    private void cataclysm$spiderMorphClimbsWalls(CallbackInfoReturnable<Boolean> cir) {
        if (!((Object) this instanceof PlayerEntity player)) {
            return;
        }

        if (player.horizontalCollision && MorphTraits.has(player, MorphTraits.Trait.WALL_CLIMB)) {
            cir.setReturnValue(true);
        }
    }

    // ================================================================================================
    // LivingEntityMorphHurtSoundMixin
    // ================================================================================================
    /*
     * A morphed player yelps in the voice of whatever they are wearing.
     *
     * <p>The player's own hurt sound is <b>replaced</b>, not layered under it: hearing a human grunt and
     * a zombie groan at the same moment is the single most obvious way to give the disguise away.</p>
     */

    @Inject(method = "playHurtSound", at = @At("HEAD"), cancellable = true)
    private void cataclysm$hurtInTheMorphsVoice(DamageSource source, CallbackInfo ci) {
        if (!((Object) this instanceof PlayerEntity player) || player.getWorld().isClient) {
            return;
        }

        SoundEvent sound = MorphTraits.hurtSoundFor(player, source);
        if (sound == null) {
            return;
        }

        player.getWorld().playSoundFromEntity(null, player, sound, SoundCategory.PLAYERS,
                MorphTraits.volumeFor(player), MorphTraits.pitchFor(player));
        ci.cancel();
    }

    // ================================================================================================
    // LivingEntityMorphLavaWalkMixin
    // ================================================================================================
    /*
     * A strider form stands on lava, because that is the whole of what a strider is.
     *
     * <p>Vanilla asks the entity itself whether it can stand on a fluid, and a strider answers yes for lava —
     * so the trait is read off the mob rather than listed here, and anything modded that walks on lava walks
     * on it as a morph too. See {@code MorphTraits.LAVA_WALK}.</p>
     *
     * <p>Lava only. Nothing in vanilla walks on water, and granting it on the strength of a modded mob's
     * answer would be a much larger promise than this makes.</p>
     */

    @Inject(method = "canWalkOnFluid", at = @At("HEAD"), cancellable = true)
    private void cataclysm$standOnLava(FluidState state, CallbackInfoReturnable<Boolean> cir) {
        if (!state.isIn(FluidTags.LAVA)) return;

        if ((Object) this instanceof PlayerEntity player
                && MorphTraits.has(player, MorphTraits.Trait.LAVA_WALK)) {
            cir.setReturnValue(true);
        }
    }

    // ================================================================================================
    // LivingEntityMorphTargetMixin
    // ================================================================================================
    /*
     * A mob does not hunt a costume.
     *
     * <p>Injected where vanilla decides whether a candidate is worth attacking at all, rather than at the
     * goals that do the looking, because there are dozens of those and every mod adds more. The same rule
     * settles a zombie's stare, an enderman's grudge and an iron golem's patrol in one place.</p>
     *
     * <p><b>This does not make you safe, and that is deliberate.</b> {@code TargetPredicate} only consults
     * {@code canTarget} for <em>attackable</em> predicates — the ones used to pick a victim out of a crowd.
     * Revenge uses a non-attackable predicate and never reaches here, so hitting a zombie as a chicken gets
     * you a zombie that has decided about you personally. A disguise is a disguise, not armour.</p>
     *
     * <p>See {@code MorphInstincts} for who counts as hidden, and {@code FleeEntityGoalMorphMixin} for the
     * other half — the mobs that run <em>from</em> a form rather than at it.</p>
     */

    @Inject(method = "canTarget(Lnet/minecraft/entity/LivingEntity;)Z", at = @At("HEAD"), cancellable = true)
    private void cataclysm$fooledByTheCostume(LivingEntity target, CallbackInfoReturnable<Boolean> cir) {
        if (MorphInstincts.hidden((LivingEntity) (Object) this, target)) {
            cir.setReturnValue(false);
        }
    }

    // ================================================================================================
    // LivingEntityMorphSlamMixin
    // ================================================================================================
    /*
     * An iron golem does not punch you, it launches you — and a ravager sends you further.
     *
     * <p>Copying the mob's damage number was only half of copying its attack. Both of vanilla's heavy
     * hitters do something to the target's position, and that arc is most of what the attack <em>is</em> to
     * anybody on the receiving end. See {@code MorphInstincts#strike} for the two of them; the numbers are
     * vanilla's own and nothing was tuned.</p>
     *
     * <p>At the return of {@code damage} rather than inside {@code PlayerEntity#attack}, because the launch
     * has to be conditional on the hit landing and this is the one place that says so. It costs a pair of
     * instance checks on a hit that nearly always has no morph behind it.</p>
     */

    @Inject(method = "damage", at = @At("RETURN"))
    private void cataclysm$launchOnASlam(DamageSource source, float amount,
                                         CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ()) return;

        LivingEntity target = (LivingEntity) (Object) this;
        if (target.getWorld().isClient) return;

        MorphInstincts.strike(source.getAttacker(), target);
    }

    // ================================================================================================
    // LivingEntityEquipmentSyncMixin
    // ================================================================================================
    /*
     * Tells the clients the truth about a disguised player's armour. See {@link MorphEquipmentSync}.
     *
     * <p>The packet is intercepted where it is built rather than where the gear is read, on purpose: the
     * read in {@code getEquipmentChanges} is also where vanilla applies the armour's attribute modifiers,
     * and the borrowed gear is meant to be what applies. Only the wire changes.</p>
     */

    @ModifyArg(method = "sendEquipmentChanges(Ljava/util/Map;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/network/packet/s2c/play/EntityEquipmentUpdateS2CPacket;"
                            + "<init>(ILjava/util/List;)V"),
            index = 1)
    private List<Pair<EquipmentSlot, ItemStack>> cataclysm$honestEquipment(
            List<Pair<EquipmentSlot, ItemStack>> equipment) {
        return MorphEquipmentSync.honest((LivingEntity) (Object) this, equipment);
    }

    /** After vanilla has had its say each tick, so a real-gear change under a disguise is still sent. */
    @Inject(method = "sendEquipmentChanges()V", at = @At("TAIL"))
    private void cataclysm$sendRealGearChanges(CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayerEntity player) {
            MorphEquipmentSync.tick(player);
        }
    }
}
