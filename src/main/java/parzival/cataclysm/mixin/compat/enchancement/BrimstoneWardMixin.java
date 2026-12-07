package parzival.cataclysm.mixin.compat.enchancement;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.compat.BrimstoneWardCompat;

/** Optional Enchancement 1.20.x integration. No Enchancement types are required to load Cataclysm. */
@Pseudo
@Mixin(targets="moriyashiine.enchancement.common.entity.projectile.BrimstoneEntity",remap=false)
public abstract class BrimstoneWardMixin extends PersistentProjectileEntity implements BrimstoneWardCompat.Ray {
    @Shadow @Final public static TrackedData<Float> FORCED_YAW;
    @Shadow @Final public static TrackedData<Float> FORCED_PITCH;
    @Shadow public int ticksExisted;
    @Unique private static final TrackedData<Float> cataclysm$wardLimit=DataTracker.registerData(BrimstoneWardMixin.class,TrackedDataHandlerRegistry.FLOAT);
    @Unique private boolean cataclysm$reflected;

    protected BrimstoneWardMixin(EntityType<? extends PersistentProjectileEntity> type,World world){super(type,world);}

    @Inject(method={"initDataTracker","method_5693"},at=@At("TAIL"),require=1)
    private void cataclysm$trackLimit(CallbackInfo ci){getDataTracker().startTracking(cataclysm$wardLimit,-1F);}

    @Override public void cataclysm$aim(float yaw,float pitch,boolean returned){
        cataclysm$reflected=returned;
        getDataTracker().set(FORCED_YAW,yaw);
        getDataTracker().set(FORCED_PITCH,pitch);
        setYaw(yaw);setPitch(pitch);prevYaw=yaw;prevPitch=pitch;
    }

    @Inject(method={"tick","method_5773"},at=@At("HEAD"),require=1)
    private void cataclysm$wardContact(CallbackInfo ci){
        if(!(getWorld() instanceof ServerWorld w)||cataclysm$reflected||ticksExisted>2)return;
        var hit=BrimstoneWardCompat.contact(w,this);
        getDataTracker().set(cataclysm$wardLimit,hit==null?-1F:(float)getPos().distanceTo(hit.point()));
        // In the actual mod ticksExisted is incremented just before its raycast. Only tick 3 applies damage.
        if(hit!=null&&ticksExisted==2)BrimstoneWardCompat.reflect(w,this,hit);
    }

    @ModifyConstant(method={"tick","method_5773"},constant=@Constant(floatValue=256F),require=1)
    private float cataclysm$cutBeam(float normalRange){
        float limit=getDataTracker().get(cataclysm$wardLimit);
        return limit<0?normalRange:(float)Math.floor(limit);
    }

    // Brimstone searches an expanded box at each step. Stop that box from tagging people through the shell.
    @Inject(method="canEntityBeHit",at=@At("HEAD"),cancellable=true,require=1)
    private void cataclysm$wardProtectsBeyond(Entity owner,Entity target,CallbackInfoReturnable<Boolean> ci){
        float limit=getDataTracker().get(cataclysm$wardLimit);
        if(limit>=0 && target.getBoundingBox().getCenter().subtract(getPos()).dotProduct(getRotationVector())>=limit)ci.setReturnValue(false);
    }

    @Inject(method={"writeCustomDataToNbt","method_5652"},at=@At("TAIL"),require=1)
    private void cataclysm$saveReflection(NbtCompound nbt,CallbackInfo ci){
        if(cataclysm$reflected)nbt.putBoolean("CataclysmBrimstoneReturn",true);
        float limit=getDataTracker().get(cataclysm$wardLimit);
        if(limit>=0)nbt.putFloat("CataclysmBrimstoneLimit",limit);
    }
    @Inject(method={"readCustomDataFromNbt","method_5749"},at=@At("TAIL"),require=1)
    private void cataclysm$loadReflection(NbtCompound nbt,CallbackInfo ci){
        cataclysm$reflected=nbt.getBoolean("CataclysmBrimstoneReturn");
        if(nbt.contains("CataclysmBrimstoneLimit"))getDataTracker().set(cataclysm$wardLimit,nbt.getFloat("CataclysmBrimstoneLimit"));
    }
}
