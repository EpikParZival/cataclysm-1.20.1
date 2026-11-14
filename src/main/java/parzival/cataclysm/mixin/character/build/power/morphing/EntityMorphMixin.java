package parzival.cataclysm.mixin.character.build.power.morphing;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import parzival.cataclysm.character.build.power.morphing.block.BlockFormShape;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.build.power.morphing.MorphHolder;
import parzival.cataclysm.character.build.power.morphing.MorphState;

/**
 * Every morph hook on {@code Entity}.
 *
 * <p>One mixin per target class. The sections below were separate mixins ({@code EntityFormTouchMixin}, {@code EntityBlockFormBoxMixin}, {@code EntityFormCollisionMixin}, {@code EntityMorphSprintParticlesMixin}),
 * each still under the note that explained it, in the order they were applied before.</p>
 */
@Mixin(Entity.class)
public abstract class EntityMorphMixin {

    // ================================================================================================
    // EntityFormTouchMixin
    // ================================================================================================
    /*
     * Block forms touch what is inside them while the world checks the blocks an entity is in. See
     * {@link BlockFormShape}.
     *
     * <p>Common: as with a placed block, the side moving the entity is slowed by a cobweb, and the
     * server deals the hurt.</p>
     */

    @Inject(method = "checkBlockCollision", at = @At("HEAD"))
    private void cataclysm$touchForms(CallbackInfo ci) {
        BlockFormShape.touch((Entity) (Object) this);
    }

    // ================================================================================================
    // EntityBlockFormBoxMixin
    // ================================================================================================
    /*
     * A block form's box is its block's body, not a square on the wearer's feet.
     *
     * <p>An entity's box is always a square centred on its feet, sized by its dimensions. A bed is two
     * blocks long, off to one side of the block its wearer stands in, so its other half went through
     * walls; and a button is a sliver at one edge of its block space, so a button form was held a whole
     * half block off any wall it tried to press against. {@code calculateBoundingBox} is where the box
     * is made from the position, so this is where every block form gets {@link BlockFormShape#boxFor}
     * instead: the cells a bed covers, a button's worth at the button's edge, a full block's block.</p>
     *
     * <p>Common: collision is worked out on both sides, and the two have to agree.</p>
     */

    @Inject(method = "calculateBoundingBox", at = @At("HEAD"), cancellable = true)
    private void cataclysm$coverTheWholeForm(CallbackInfoReturnable<Box> cir) {
        if (!((Object) this instanceof PlayerEntity player) || !(player instanceof MorphHolder holder)) return;

        // Read during construction too, before the holder's own field is set.
        MorphState morph = holder.cataclysm$getMorph();
        if (morph == null || morph.kind() != MorphState.Kind.BLOCK) return;

        cir.setReturnValue(BlockFormShape.boxFor(player, morph.blockState()));
    }

    // ================================================================================================
    // EntityFormCollisionMixin
    // ================================================================================================
    /*
     * Block forms are solid to anything moving, as the blocks they are.
     *
     * <p>Where an entity's movement gathers what is in its way, every block form in it is added: a
     * set-down form as its blocks' collision shapes ({@link BlockFormShape#collisionAt}) — step through
     * an open door, onto half a slab, up a stair — a walking one as its box, and dust or a flower not at
     * all. This is the only place a block form is solid; see {@link BlockFormShape#entityCollisions} for
     * why it is not a solid entity as well.</p>
     *
     * <p>Common: every side moves its own entities, and they have to meet the same shapes.</p>
     */

    @WrapOperation(method = "adjustMovementForCollisions(Lnet/minecraft/util/math/Vec3d;)Lnet/minecraft/util/math/Vec3d;",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/World;getEntityCollisions(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/math/Box;)Ljava/util/List;"))
    private List<VoxelShape> cataclysm$blockShapesForForms(World world, Entity self, Box box,
                                                           Operation<List<VoxelShape>> original) {
        return BlockFormShape.entityCollisions(world, self, box, original.call(world, self, box));
    }

    // ================================================================================================
    // EntityMorphSprintParticlesMixin
    // ================================================================================================
    /*
     * A running animal does not kick up the block puffs a running player does.
     *
     * <p>Those puffs are drawn from the block underfoot and belong to a sprinting <em>person</em>: no mob in
     * the game makes them, so a cat leaving a trail of dirt clouds is the one part of a sprint that gives the
     * disguise away. Vanilla already asks permission before spawning them, so this is that question answered
     * rather than anything intercepted.</p>
     *
     * <p>The footstep sounds are left alone. Those are the form's own — see {@code MorphTraits} — and a mob
     * that moved in silence would read as a ghost rather than as an animal.</p>
     */

    @Inject(method = "shouldSpawnSprintingParticles", at = @At("HEAD"), cancellable = true)
    private void cataclysm$noDustFromPaws(CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof PlayerEntity && (Object) this instanceof MorphHolder holder
                && holder.cataclysm$getMorph().kind() == MorphState.Kind.ENTITY) {
            cir.setReturnValue(false);
        }
    }
}
