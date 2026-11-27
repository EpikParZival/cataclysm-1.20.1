package parzival.cataclysm.mixin.character.type.illager.raid;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.util.hit.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.type.illager.raid.RaidFireProjectiles;
@Mixin(PersistentProjectileEntity.class)
public abstract class RaidArrowMixin {
    @Inject(method="onEntityHit",at=@At("HEAD"),cancellable=true)
    private void cataclysm$protectAllies(net.minecraft.util.hit.EntityHitResult hit,CallbackInfo ci){
        var arrow=(PersistentProjectileEntity)(Object)this;
        if(RaidFireProjectiles.tagged(arrow)&&hit.getEntity() instanceof net.minecraft.entity.LivingEntity target
                &&arrow.getOwner() instanceof net.minecraft.entity.raid.RaiderEntity owner
                &&!parzival.cataclysm.character.type.illager.raid.SeekHornRaid.validTarget(owner,target)){arrow.discard();ci.cancel();}
    }
    @Inject(method="tick",at=@At("TAIL")) private void cataclysm$trail(CallbackInfo ci){RaidFireProjectiles.tick((PersistentProjectileEntity)(Object)this);}
    @Inject(method="onBlockHit",at=@At("HEAD")) private void cataclysm$ignite(BlockHitResult hit,CallbackInfo ci){RaidFireProjectiles.hit((PersistentProjectileEntity)(Object)this,hit);}
}
