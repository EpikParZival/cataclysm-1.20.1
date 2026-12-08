package parzival.cataclysm.mixin.character.build.power.illagerrts;

import net.minecraft.entity.mob.RavagerEntity;
import net.minecraft.entity.LivingEntity;
import java.util.function.Predicate;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import parzival.cataclysm.character.build.power.illagerrts.raid.RavagerRally;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.illagerrts.raid.WarbeastEntity;

@Mixin(RavagerEntity.class)
public abstract class BeastTamerRoarMixin {
    // This invocation is reached only by an ordinary shield roar. Scripted roars
    // are handled at their own start and cancel the vanilla method at its head.
    @ModifyArg(method="roar",at=@At(value="INVOKE",target="Lnet/minecraft/world/World;getEntitiesByClass(Ljava/lang/Class;Lnet/minecraft/util/math/Box;Ljava/util/function/Predicate;)Ljava/util/List;"),index=2)
    private Predicate<LivingEntity> cataclysm$rallyOnShieldRoar(Predicate<LivingEntity> original){
        var beast=(RavagerEntity)(Object)this;
        if (!(beast.getWorld() instanceof ServerWorld)) return original;
        RavagerRally.apply(beast,beast,5);
        return target -> original.test(target) && !RavagerRally.ally(beast,beast,target);
    }
    @Inject(method="roar",at=@At("HEAD"),cancellable=true)
    private void cataclysm$filterWarbeastRoar(CallbackInfo ci){
        if((Object)this instanceof WarbeastEntity beast){
            if(beast.getWorld() instanceof ServerWorld world)beast.shieldRoar(world);
            ci.cancel();
        }
    }
}
