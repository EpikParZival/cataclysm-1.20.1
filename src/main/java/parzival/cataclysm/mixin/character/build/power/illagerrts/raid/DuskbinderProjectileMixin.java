package parzival.cataclysm.mixin.character.build.power.illagerrts.raid;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import parzival.cataclysm.character.build.power.sorcery.EnergyBoltEntity;
import parzival.cataclysm.character.build.power.illagerrts.raid.DuskbinderDefenses;

@Mixin(ServerWorld.class)
public abstract class DuskbinderProjectileMixin {
    @WrapMethod(method="tickEntity")
    private void cataclysm$shieldCrossing(Entity entity,Operation<Void> vanilla){
        if(!(entity instanceof ProjectileEntity p)||!DuskbinderDefenses.tracksCrossings(p)){
            vanilla.call(entity);return;
        }
        // Sorcery starts a real stun-orb clash before considering an ordinary reflection.
        if(!(p instanceof EnergyBoltEntity)&&DuskbinderDefenses.blockIncoming(p))return;
        var start=p.getPos();
        vanilla.call(entity);
        DuskbinderDefenses.crossedOutwards(p,start);
    }
}
