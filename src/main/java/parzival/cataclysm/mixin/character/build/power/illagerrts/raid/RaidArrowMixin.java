package parzival.cataclysm.mixin.character.build.power.illagerrts.raid;
import net.minecraft.entity.Entity;
import parzival.cataclysm.character.build.power.illagerrts.raid.RtsFaction;
import net.minecraft.entity.data.*;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtString;
import org.spongepowered.asm.mixin.Unique;
import parzival.cataclysm.character.build.power.illagerrts.raid.IncendiaryArrows;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.util.hit.BlockHitResult;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.build.power.illagerrts.raid.BeastTamerVolley;

import net.minecraft.util.hit.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.illagerrts.raid.IllusionerCaptain;
import parzival.cataclysm.character.build.power.illagerrts.raid.RaidFireProjectiles;
import parzival.cataclysm.character.build.power.illagerrts.raid.RoyalGuards;
import parzival.cataclysm.character.build.power.illagerrts.raid.SeekHornRaid;
@Mixin(PersistentProjectileEntity.class)
public abstract class RaidArrowMixin implements IncendiaryArrows.Tracked {
    @Unique private static final TrackedData<Boolean> CATACLYSM_FIRE_TRAIL=
            DataTracker.registerData(PersistentProjectileEntity.class,TrackedDataHandlerRegistry.BOOLEAN);
    @Inject(method="initDataTracker",at=@At("TAIL"))
    private void cataclysm$initFireTrail(CallbackInfo ci){
        ((Entity)(Object)this).getDataTracker().startTracking(CATACLYSM_FIRE_TRAIL,false);
    }
    @Override public boolean cataclysm$fireTrail(){return ((Entity)(Object)this).getDataTracker().get(CATACLYSM_FIRE_TRAIL);}
    @Override public void cataclysm$fireTrail(boolean set){((Entity)(Object)this).getDataTracker().set(CATACLYSM_FIRE_TRAIL,set);}
    @Inject(method="readCustomDataFromNbt",at=@At("TAIL"))
    private void cataclysm$restoreFireTrail(NbtCompound nbt,CallbackInfo ci){
        var tags=nbt.getList("Tags",NbtElement.STRING_TYPE);
        cataclysm$fireTrail(tags.contains(NbtString.of(RaidFireProjectiles.ARROW)) || tags.contains(NbtString.of(BeastTamerVolley.ARROW)));
    }
    @Inject(method="canHit",at=@At("HEAD"),cancellable=true)
    private void cataclysm$tamerArrowPassesAllies(Entity candidate, CallbackInfoReturnable<Boolean> cir) {
        var arrow=(PersistentProjectileEntity)(Object)this;
        if (!arrow.getWorld().isClient && arrow.getOwner() instanceof RaiderEntity
                && candidate instanceof LivingEntity living && !RtsFaction.enemy(living)) {
            cir.setReturnValue(false);
            return;
        }
        if (!arrow.getWorld().isClient && IncendiaryArrows.hasFireTrail(arrow)
                && (!(candidate instanceof LivingEntity victim) || !(arrow.getOwner() instanceof RaiderEntity owner)
                || !SeekHornRaid.validTarget(owner,victim))) cir.setReturnValue(false);
    }
    @Inject(method="onEntityHit",at=@At("HEAD"),cancellable=true)
    private void cataclysm$protectAllies(EntityHitResult hit, CallbackInfo ci) {
        var arrow = (PersistentProjectileEntity) (Object) this;
        if (!(hit.getEntity() instanceof LivingEntity target) || !(arrow.getOwner() instanceof RaiderEntity owner)) return;
        if ((RaidFireProjectiles.tagged(arrow) || RoyalGuards.isGuard(owner)
                || owner.getCommandTags().contains(IllusionerCaptain.TAG)) && !SeekHornRaid.validTarget(owner, target)) {
            arrow.discard();
            ci.cancel();
        }
    }
    @Inject(method="tick",at=@At("TAIL")) private void cataclysm$trail(CallbackInfo ci){RaidFireProjectiles.tick((PersistentProjectileEntity)(Object)this);}
    @Inject(method="onBlockHit",at=@At("HEAD")) private void cataclysm$ignite(BlockHitResult hit,CallbackInfo ci){RaidFireProjectiles.hit((PersistentProjectileEntity)(Object)this,hit);}
}
