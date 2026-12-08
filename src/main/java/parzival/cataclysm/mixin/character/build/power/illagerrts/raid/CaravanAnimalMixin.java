package parzival.cataclysm.mixin.character.build.power.illagerrts.raid;

import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.ai.goal.GoalSelector;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.illagerrts.rts.CaravanAnimalGoal;

@Mixin(MobEntity.class)
public abstract class CaravanAnimalMixin {
    @Shadow @Final protected GoalSelector goalSelector;
    @Inject(method="<init>",at=@At("TAIL"))
    private void cataclysm$followCaravan(CallbackInfo ci){if((Object)this instanceof AnimalEntity animal)goalSelector.add(-3,new CaravanAnimalGoal(animal));}
}
