package parzival.cataclysm.mixin.character.build.power.morphing;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import parzival.cataclysm.character.build.power.morphing.MorphTransition;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.build.power.morphing.MorphDisguise;
import parzival.cataclysm.character.build.power.morphing.MorphEquipmentSync;
import parzival.cataclysm.character.build.power.morphing.MorphHolder;
import parzival.cataclysm.character.build.power.morphing.MorphLoadout;
import parzival.cataclysm.character.build.power.morphing.MorphState;
import parzival.cataclysm.character.build.power.morphing.MorphTraits;
import parzival.cataclysm.character.build.power.morphing.block.BlockFormClimbing;
import parzival.cataclysm.character.build.power.morphing.block.BlockFormShape;
import parzival.cataclysm.character.build.power.morphing.block.BlockMorphHandler;
import parzival.cataclysm.character.build.power.morphing.client.render.MorphRenderScopes;

/**
 * Every morph hook on {@code PlayerEntity}, and the form, transition and loadouts it holds.
 *
 * <p>One mixin per target class. The sections below were separate mixins ({@code PlayerEntityBlockFormBoxMixin}, {@code PlayerEntityBlockFormClimbMixin}, {@code PlayerEntityFormLedgeMixin}, {@code PlayerEntityMorphMixin}, {@code PlayerEntityDisguisedNameMixin}, {@code PlayerEntityMorphAttackMixin}, {@code PlayerEntityMorphMiningMixin}, {@code PlayerEntityMorphEquipmentMixin}),
 * each still under the note that explained it, in the order they were applied before.</p>
 */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntityMorphMixin implements MorphHolder {

    // ================================================================================================
    // PlayerEntityBlockFormBoxMixin
    // ================================================================================================
    /*
     * Turns a block form's box when its wearer turns.
     *
     * <p>The box is only remade when the position is set, and turning on the spot sets no position, so
     * a bed turned without stepping kept lying the old way. Once a tick is enough: the box turns in
     * quarter steps, and a quarter is a lot more than one tick of turning.</p>
     */

    @Inject(method = "tick", at = @At("TAIL"))
    private void cataclysm$turnTheBox(CallbackInfo ci) {
        PlayerEntity self = (PlayerEntity) (Object) this;
        if (!(self instanceof MorphHolder holder)) return;

        MorphState morph = holder.cataclysm$getMorph();
        if (morph == null || morph.kind() != MorphState.Kind.BLOCK) return;

        self.setPosition(self.getX(), self.getY(), self.getZ());
    }

    // ================================================================================================
    // PlayerEntityBlockFormClimbMixin
    // ================================================================================================
    /*
     * A block form on a wall moves along it instead of falling. See {@link BlockFormClimbing}.
     *
     * <p>Common, and only on the side that moves the player — their own client — which is what
     * {@code isLogicalSideForUpdatingMovement} answers; everyone else sees where that took them.</p>
     */

    @Inject(method = "travel", at = @At("HEAD"), cancellable = true)
    private void cataclysm$clingToWalls(Vec3d input, CallbackInfo ci) {
        PlayerEntity self = (PlayerEntity) (Object) this;
        if (!BlockMorphHandler.isBlockMorph(self) || !self.isLogicalSideForUpdatingMovement()) return;
        if (self.getAbilities().flying || self.isSpectator() || self.hasVehicle() || self.isTouchingWater()) return;

        if (BlockFormClimbing.travel(self, input)) ci.cancel();
    }

    // ================================================================================================
    // PlayerEntityFormLedgeMixin
    // ================================================================================================
    /*
     * Sneaking stops at the edge of a block form as it does at the edge of a block.
     *
     * <p>Sneak keeps a player from walking off a ledge by asking, for each step, whether there would
     * still be something under them — and it asks the world, which only knows blocks. On top of a block
     * form the answer was always "nothing", so every sneaking step was refused and a sneaking player on
     * a form could not move at all. The form is counted as something to stand on here, so sneaking
     * walks across it and leans out to its very edge.</p>
     */

    @WrapOperation(method = "adjustMovementForSneaking",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/World;isSpaceEmpty(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/math/Box;)Z"))
    private boolean cataclysm$formsAreGround(World world, Entity entity, Box box, Operation<Boolean> original) {
        return original.call(world, entity, box) && !BlockFormShape.formsIn(world, entity, box);
    }

    // ================================================================================================
    // PlayerEntityMorphMixin
    // ================================================================================================
    /*
     * Carries the morph on the player and makes it physically real.
     *
     * <p>This is <b>common, not client-only</b>, and that matters. The client computes its own
     * collision against its own idea of the player's size, so if only the server knew the new
     * dimensions the two would disagree the moment the box changed — the player would be shoved out
     * of walls, or fall through a gap the server says they don't fit through. Morph state is synced to
     * every client precisely so both sides can derive the same box from the same source here.</p>
     *
     * <p>The state is stored on the entity rather than looked up in a map because this hook runs on
     * both sides: the server can't reach a client cache and the client can't reach {@code MorphManager}.
     * A field read also keeps a very hot path cheap.</p>
     */

    @Unique
    private MorphState cataclysm$morph = MorphState.NONE;

    /**
     * Not persisted and not restored on relog, deliberately. A transformation is a second long; a
     * player who logs out inside one should arrive already transformed, not resume a dissolve that
     * started in a session that has ended.
     */
    @Unique
    private MorphTransition cataclysm$transition = MorphTransition.NONE;

    @Override
    public MorphState cataclysm$getMorph() {
        return cataclysm$morph == null ? MorphState.NONE : cataclysm$morph;
    }

    @Override
    public MorphTransition cataclysm$getTransition() {
        return cataclysm$transition == null ? MorphTransition.NONE : cataclysm$transition;
    }

    @Override
    public void cataclysm$setTransition(MorphTransition transition) {
        this.cataclysm$transition = transition == null ? MorphTransition.NONE : transition;
    }

    @Override
    public void cataclysm$setMorph(MorphState state) {
        this.cataclysm$morph = state == null ? MorphState.NONE : state;
    }

    /**
     * Borrowed kits, one per face this player has worn.
     *
     * <p>Kept rather than replaced because a transformation draws two forms at once and each needs its
     * own. Small and bounded by how many people one player imitates in a session, and cheap enough to
     * outlive a morph — which is the point, since the departing form still has to be dressed while it
     * dissolves.</p>
     */
    @Unique
    private final java.util.Map<java.util.UUID, MorphLoadout> cataclysm$loadouts = new java.util.HashMap<>();

    @Override
    public MorphLoadout cataclysm$getLoadoutFor(java.util.UUID imitated) {
        MorphLoadout loadout = imitated == null ? null : cataclysm$loadouts.get(imitated);
        return loadout == null ? MorphLoadout.NONE : loadout;
    }

    @Override
    public void cataclysm$putLoadout(java.util.UUID imitated, MorphLoadout loadout) {
        if (imitated == null) return;
        cataclysm$loadouts.put(imitated, loadout == null ? MorphLoadout.NONE : loadout);
    }

    /**
     * The form's own box, copied rather than scaled.
     *
     * <p>Briefly this was Pehkui multiplying a player's box by the form's proportions, which lands on the
     * same numbers by a longer route and rounds on the way. A copy is exact, it is what {@code F3+B} draws,
     * and it is what the server tests against — so a morph's box is the mob's box, and anybody looking at
     * a suspicious chicken sees a chicken's outline.</p>
     *
     * <p>A morph with no opinion on size (an unmorphed player, or a player form) returns null from
     * {@code dimensions()} and falls through to vanilla, which keeps the pose-specific boxes for sneaking,
     * swimming and elytra flight rather than pinning one fixed size.</p>
     */
    @Inject(method = "getDimensions", at = @At("RETURN"), cancellable = true)
    private void cataclysm$morphDimensions(EntityPose pose, CallbackInfoReturnable<EntityDimensions> cir) {
        // At the return rather than the head, because one end of a change is often "whatever a
        // player's box would be for this pose" and that is the number vanilla has just worked out.
        MorphTransition transition = cataclysm$getTransition();
        if (transition.isRunning()) {
            cir.setReturnValue(transition.blendedDimensions(cir.getReturnValue()));
            return;
        }

        EntityDimensions dimensions = cataclysm$getMorph().dimensions();
        if (dimensions != null) {
            cir.setReturnValue(dimensions);
        }
    }

    /**
     * The form's own eye height, read off an instance of the mob.
     *
     * <p>One number for the camera, the raycasts, the projectile origins and the server's reach check —
     * because three different answers is what the last attempt had, and it is why the view sat above the
     * heads of foxes and frogs. Vanilla's eye height per mob is where that mob is deemed to look from, so
     * it is the number this takes: what the mob would see, from where the mob would see it.</p>
     */
    /**
     * One eye height, the form's own, changing on the same tick the hitbox does.
     *
     * <p>An interpolated version of this was tried and taken straight back out. The eye height is not
     * only the camera — it is the raycast origin and the server's reach check — so easing it while the
     * <em>box</em> changed on a single tick put the camera a metre above a cat's head for most of a
     * transformation. Whatever smoothing the camera deserves has to happen to the camera alone, not to
     * the one number three systems read.</p>
     */
    @Inject(method = "getActiveEyeHeight", at = @At("RETURN"), cancellable = true)
    private void cataclysm$morphEyeHeight(EntityPose pose, EntityDimensions dimensions,
                                          CallbackInfoReturnable<Float> cir) {
        float own = cir.getReturnValueF();
        float eyeHeight = MorphTraits.eyeHeightFor((PlayerEntity) (Object) this, own);

        if (eyeHeight != own) {
            cir.setReturnValue(eyeHeight);
        }
    }

    // ================================================================================================
    // PlayerEntityDisguisedNameMixin
    // ================================================================================================
    /*
     * A player wearing somebody else's face is named as them wherever the game prints a player's name.
     *
     * <p>{@code getDisplayName} is what chat, death messages, join and leave messages, advancements and
     * {@code /list} all build from, and what Discord-MC-Chat forwards. One answer here covers every one of
     * them; the profile name stays the wearer's own. See {@link MorphDisguise} for what is deliberately left
     * alone.</p>
     *
     * <p>Server players only: the client never builds these messages, and its nameplate has its own
     * substitution with the wipe during a transformation ({@code MorphNameplateMixin}).</p>
     */

    @Inject(method = "getDisplayName", at = @At("HEAD"), cancellable = true)
    private void cataclysm$borrowedDisplayName(CallbackInfoReturnable<Text> cir) {
        if (!((Object) this instanceof ServerPlayerEntity player)) return;

        Text borrowed = MorphDisguise.displayName(player);
        if (borrowed != null) {
            cir.setReturnValue(borrowed);
        }
    }

    // ================================================================================================
    // PlayerEntityMorphAttackMixin
    // ================================================================================================
    /*
     * A form hits as itself, and a form with no hands hits with nothing else.
     *
     * <p>The strength of a shape is an attribute modifier — see {@code MorphTraits#updateStrength} — so a
     * zombie morph is already as strong as a zombie everywhere the attribute is read, weapon included. What
     * an attribute cannot express is the other half of the rule: a wolf is not holding the sword that is in
     * its wearer's inventory slot, so the sword must contribute nothing at all. That is a question about
     * <em>this swing</em> rather than about the body, and it can only be answered here.</p>
     *
     * <p>Two operations are wrapped because a weapon reaches the damage by two different roads. The
     * attribute carries what the item itself adds; {@code EnchantmentHelper.getAttackDamage} reads the
     * stack again for Sharpness and Bane of Arthropods. Cancelling one and not the other would leave a
     * chicken hitting for its own strength plus five points of Smite.</p>
     *
     * <p>Wrapped rather than redirected. Both sites are the kind of thing a combat mod also reaches for,
     * and two redirects on one instruction is a crash at load; wraps compose.</p>
     */

    @WrapOperation(
            method = "attack",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/entity/player/PlayerEntity;getAttributeValue(Lnet/minecraft/entity/attribute/EntityAttribute;)D"))
    private double cataclysm$hitAsTheForm(PlayerEntity self, EntityAttribute attribute,
                                          Operation<Double> original) {
        double vanilla = original.call(self, attribute);

        // The attribute is checked rather than assumed: this wrap catches every attribute read in the
        // method, and anything else vanilla or another mod asks for here must come back untouched.
        return attribute == EntityAttributes.GENERIC_ATTACK_DAMAGE
                ? MorphTraits.meleeDamage(self, vanilla)
                : vanilla;
    }

    @WrapOperation(
            method = "attack",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/entity/player/PlayerEntity;getMainHandStack()Lnet/minecraft/item/ItemStack;"))
    private ItemStack cataclysm$nothingInAPaw(PlayerEntity self, Operation<ItemStack> original) {
        return MorphTraits.usesWeapons(self) ? original.call(self) : ItemStack.EMPTY;
    }

    // ================================================================================================
    // PlayerEntityMorphMiningMixin
    // ================================================================================================
    /*
     * A paw does not mine.
     *
     * <p>The speed rather than the break, and that is deliberate: a block that simply refuses to come away
     * after a full crack animation reads as a bug, while one that never cracks at all reads as a wolf trying
     * to dig through stone. Vanilla asks this for every tick of mining, so zero here means the progress bar
     * never fills and no break packet is ever sent.</p>
     *
     * <p>Foliage is exempt — {@code cataclysm:morph_paws_may_break} — because an animal pushing through
     * grass and leaves is what animals do, and being unable to eat a wheat crop as a cow would be a strange
     * place to draw the line. It is a tag so the line can be moved without touching this.</p>
     *
     * <p>The server's own refusal lives in {@code MorphTraits}: this is the half that makes it look right,
     * not the half that enforces it.</p>
     */

    @Inject(method = "getBlockBreakingSpeed", at = @At("HEAD"), cancellable = true)
    private void cataclysm$pawsDoNotMine(BlockState state, CallbackInfoReturnable<Float> cir) {
        if (!MorphTraits.mayDisturb((PlayerEntity) (Object) this, state)) {
            cir.setReturnValue(0.0F);
        }
    }

    // ================================================================================================
    // PlayerEntityMorphEquipmentMixin
    // ================================================================================================
    /*
     * Dresses a player-form morph in the kit of the person it is imitating — and means it.
     *
     * <h2>Common, and that is the whole change</h2>
     * <p>This used to be registered client-side, which made the illusion structural: the server never ran
     * it, so nothing it returned could reach armour values, durability, enchantments or drops. It now runs
     * on <b>both sides</b>, so vanilla resolves the borrowed gear the same way it resolves anybody's —
     * {@code getArmor} adds up the borrowed pieces, {@code EnchantmentHelper} reads the borrowed
     * enchantments, and the attribute modifiers that come with them are applied on the equipment change.
     * Morphing into somebody in Protection IV netherite makes you as hard to kill as they are.</p>
     *
     * <p>That is a deliberate reversal of the earlier rule and it costs the safety that came with it. What
     * remains true: the <b>wearer's own inventory is never touched</b>. Their hotbar, armour slots and
     * off-hand still hold exactly what they held, so what drops on death is theirs, and the borrowed copy
     * takes any durability damage instead of the original — borrowed armour does not wear out, because
     * there is nothing real behind it to wear.</p>
     *
     * <h2>No render scoping any more</h2>
     * <p>The client half used to be gated on {@code MorphRenderScopes} so the answer only applied while a
     * body was being drawn — otherwise the disguise leaked into the wearer's own HUD and into Spell
     * Engine's idea of what was equipped. Those reads are now <em>correct</em> rather than leaks: the gear
     * genuinely is what is equipped, and everything asking deserves the same answer as the server's.</p>
     *
     * <h2>An empty slot is part of the disguise</h2>
     * <p>A borrowed loadout that names a slot with nothing in it means the person being imitated has
     * nothing there, so the wearer has nothing there. Falling back to their own item on empty would leak
     * their kit through the illusion in exactly the places somebody checking would look.</p>
     *
     * <h2>During a change, the kit in force is not the form that is applied</h2>
     * <p>A transformation does not swap the body until the old one has been fully consumed, which lands at
     * about 83% of the change. The borrowed kit changes hands much earlier — see {@code MorphTransition} —
     * and this reads that rather than the applied form, so armour, enchantments and trinkets all move on
     * one tick instead of the armour lagging to the end.</p>
     * <p>{@code MorphRenderScopes} is consulted before either, because a transformation draws two bodies at
     * once and each is wearing a different loadout. It is client-only state and reads
     * as null on the server, which is what makes this one class correct on both sides.</p>
     */

    /**
     * Armour only, and the off-hand is deliberately excluded.
     *
     * <h2>The off-hand cost somebody their items</h2>
     * <p>It was borrowed here briefly and it destroyed inventory. {@code getStackInHand} is
     * {@code getEquippedStack} underneath, and swapping hands is read-then-write:</p>
     *
     * <pre>
     * ItemStack held = player.getStackInHand(OFF_HAND);   // answered with the BORROWED stack
     * player.setStackInHand(OFF_HAND, mainHandStack);     // the real item is overwritten
     * player.setStackInHand(MAIN_HAND, held);             // and a copy of somebody else's appears
     * </pre>
     *
     * <p>So one press of F duplicated a borrowed item into the main hand and deleted whatever was
     * really in the off-hand, permanently, in survival. <b>Any slot that is written as well as read
     * cannot be lied to on the server.</b></p>
     *
     * <p>The off-hand is still borrowed for <em>appearance</em> — see the client-side mixin, which is
     * scoped to drawing — and that is where the earlier reasoning for dropping it entirely was right all
     * along.</p>
     *
     * <h2>Armour broke the same rule, one step removed</h2>
     * <p>Armour is still borrowed here, on the grounds that it is written through {@code equipStack},
     * which goes to the inventory. The write does, but three vanilla writers <em>decide</em> the write by
     * reading this first:</p>
     * <ul>
     *   <li>{@code Equipment.equipAndSwap} — right-clicking armour or an elytra. It emptied the borrowed
     *       chestplate into the hand and wrote the elytra over the real one: somebody else's chestplate
     *       copied in, the wearer's own deleted. Play-tested, on the live server.</li>
     *   <li>{@code canEquip} — a dispenser equips a player only if the slot reads empty, so imitating
     *       somebody with bare legs let a dispenser write over the wearer's own leggings.</li>
     *   <li>{@code StackReference.of(LivingEntity, EquipmentSlot)} — {@code /item modify} and
     *       {@code /item replace … from entity}.</li>
     * </ul>
     * <p>Each now reads what is really worn ({@code MorphEquipmentSync.underneath}); the borrowed answer
     * stays for everything that only asks. The rule, stated fully: <b>no write may be decided by a borrowed
     * read.</b> Trinkets and Artifacts equip through the real trinket inventory and were never exposed.</p>
     */
    private static final EquipmentSlot[] CATACLYSM$REAL = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    @Inject(method = "getEquippedStack", at = @At("HEAD"), cancellable = true)
    private void cataclysm$borrowedEquipment(EquipmentSlot slot, CallbackInfoReturnable<ItemStack> cir) {
        if (slot.getType() != EquipmentSlot.Type.ARMOR) return;
        MorphHolder holder = this;

        // The kit in force, not the form that is applied. Those are the same thing except during a
        // change, where the body does not swap until the old one has been fully consumed — 83% of the
        // way in for a player becoming a player. Reading the applied form here meant the borrowed
        // armour, its enchantments and its attribute modifiers all arrived at the very end, while the
        // borrowed trinkets had already changed hands at a quarter. Both halves of a kit now move on
        // the same tick, which is the whole point of calling it a handover.
        MorphState override = MorphRenderScopes.formOverride();
        MorphState state = override != null
                ? override
                : MorphTransition.kitInForce(holder.cataclysm$getTransition(), holder.cataclysm$getMorph());

        if (state.kind() != MorphState.Kind.PLAYER || state.profile() == null) return;

        MorphLoadout loadout = holder.cataclysm$getLoadoutFor(state.profile().getId());

        // Slots the disguise does not cover are left entirely alone. "Not borrowed" is not the same
        // as "borrowed as nothing" — reading them the same way blanked the main hand.
        if (!loadout.covers(slot)) return;

        cir.setReturnValue(loadout.get(slot));
    }

    /** A dispenser's "is this slot free?" — asked about what is really worn, because it writes next. */
    @Redirect(method = "canEquip",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/entity/player/PlayerEntity;getEquippedStack(Lnet/minecraft/entity/EquipmentSlot;)Lnet/minecraft/item/ItemStack;"))
    private ItemStack cataclysm$realSlotForEquip(PlayerEntity player, EquipmentSlot slot) {
        return MorphEquipmentSync.underneath(player, slot);
    }
}
