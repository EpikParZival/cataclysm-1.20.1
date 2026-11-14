package parzival.cataclysm.mixin.character.build.power.sorcery;

import net.minecraft.entity.ai.goal.GoalSelector;
import net.minecraft.entity.mob.MobEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * A mob's goals, for Sorcery's sparring dummies ({@code SorceryEcho}): a husk with every goal taken away
 * stands still and fights nobody, yet falls, is thrown and hangs in the air like any mob, which a mob with
 * its AI turned off does not (with no AI it does not move at all, not even when hit).
 */
@Mixin(MobEntity.class)
public interface MobEntityGoalsAccessor {

    @Accessor("goalSelector")
    GoalSelector cataclysm$goals();

    @Accessor("targetSelector")
    GoalSelector cataclysm$targets();
}
