package parzival.cataclysm.mixin.character.build.power.morphing;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.TargetPredicate;
import net.minecraft.entity.ai.goal.FleeEntityGoal;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import parzival.cataclysm.character.build.power.morphing.MorphInstincts;

/**
 * A creeper runs from a cat, and it does not much matter whose cat.
 *
 * <p>Every mob that is frightened of a particular animal says so the same way: one {@link FleeEntityGoal}
 * built with that animal's class, which sweeps the area for anything of that class and runs from the
 * nearest. So the whole of "correct mob behaviour" for fear is one line — put the morphs of that class
 * into what the sweep finds. Nothing here knows that a creeper fears a cat, or that a skeleton fears a
 * wolf, or that a rabbit fears both; each of them already said so, and so does every modded mob on the
 * server.</p>
 *
 * <p>The class being searched for is the argument to the very call being wrapped, so this needs no
 * accessor and cannot fall out of step with a goal that was built with something unusual.</p>
 *
 * <p><b>Why a player can be handed back from a list of cats.</b> {@code FleeEntityGoal}'s type parameter
 * erases to {@link LivingEntity} — its {@code targetEntity} field is a {@code LivingEntity} in the
 * bytecode and nothing casts it to the searched class — so the generic type is a compile-time fiction by
 * the time this runs. Verified against the compiled goal, not assumed.</p>
 *
 * <p>The goal's own range and sight predicate still decide whether the morph is actually seen, and that
 * predicate is a non-attackable one, so {@code LivingEntityMorphTargetMixin} does not quietly hide the
 * player from the thing that is supposed to be scared of them.</p>
 */
@Mixin(FleeEntityGoal.class)
public abstract class FleeEntityGoalMorphMixin {

    @SuppressWarnings({"unchecked", "rawtypes"})
    @WrapOperation(
            method = "canStart",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/World;getEntitiesByClass(Ljava/lang/Class;Lnet/minecraft/util/math/Box;Ljava/util/function/Predicate;)Ljava/util/List;"))
    private List cataclysm$alsoFleeMorphs(World world, Class type, Box box, Predicate predicate,
                                          Operation<List> original) {
        List found = original.call(world, type, box, predicate);

        List<PlayerEntity> wearing = MorphInstincts.wearing(world, type, box);
        if (wearing.isEmpty()) return found;

        // Copied rather than added to: what vanilla hands back here is its own list and adding a
        // player to it would be a lie told to whoever reads it next.
        List combined = new ArrayList(found);
        combined.addAll(wearing);
        return combined;
    }

    /**
     * And then let the mob actually see what it found.
     *
     * <p>Adding the morph to the sweep was only half of it, and the missing half is an unhappy piece of
     * vanilla naming: {@code FleeEntityGoal} filters its candidates with
     * {@code TargetPredicate.createAttackable()}. "Attackable" is what decides whether {@code canTarget}
     * is consulted, and {@code canTarget} is where a costume hides a player — so the creeper swept up
     * the cat and then refused to be frightened of it. Fear and hunting were asking the same question
     * and needed different answers.</p>
     *
     * <p>Marked around the one call that does the filtering, so nothing outside this goal is affected.
     * Note that vanilla also excludes creative-mode players here, through
     * {@code EntityPredicates.EXCEPT_CREATIVE_OR_SPECTATOR} — a creative morph frightens nobody, and
     * that is vanilla's rule rather than one of ours.</p>
     */
    @WrapOperation(
            method = "canStart",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/World;getClosestEntity(Ljava/util/List;Lnet/minecraft/entity/ai/TargetPredicate;Lnet/minecraft/entity/LivingEntity;DDD)Lnet/minecraft/entity/LivingEntity;"))
    private LivingEntity cataclysm$seeWhatItFears(World world, List candidates, TargetPredicate predicate,
                                                  LivingEntity mob, double x, double y, double z,
                                                  Operation<LivingEntity> original) {
        MorphInstincts.beginFear();
        try {
            return original.call(world, candidates, predicate, mob, x, y, z);
        } finally {
            MorphInstincts.endFear();
        }
    }
}
