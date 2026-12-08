package parzival.cataclysm.mixin.character.build.power.illagerrts.raid;

import net.minecraft.entity.ai.goal.BreakDoorGoal;
import net.minecraft.entity.ai.goal.DoorInteractGoal;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.build.power.illagerrts.rts.RtsProtection;

@Mixin(BreakDoorGoal.class)
public abstract class RtsRaidDoorProtectionMixin extends DoorInteractGoal {
    protected RtsRaidDoorProtectionMixin(MobEntity mob){super(mob);}
    private boolean cataclysm$protectedDoor(){return mob.getWorld() instanceof ServerWorld world
            &&RtsProtection.isRaidSource(mob)&&RtsProtection.contains(world,doorPos);}
    @Inject(method="canStart",at=@At("RETURN"),cancellable=true)
    private void cataclysm$rejectDoor(CallbackInfoReturnable<Boolean> cir){if(cir.getReturnValue()&&cataclysm$protectedDoor())cir.setReturnValue(false);}
    @Inject(method="shouldContinue",at=@At("HEAD"),cancellable=true)
    private void cataclysm$stopDoor(CallbackInfoReturnable<Boolean> cir){if(cataclysm$protectedDoor())cir.setReturnValue(false);}
    @Inject(method="tick",at=@At("HEAD"),cancellable=true)
    private void cataclysm$preserveDoor(CallbackInfo ci){if(cataclysm$protectedDoor())ci.cancel();}
}
