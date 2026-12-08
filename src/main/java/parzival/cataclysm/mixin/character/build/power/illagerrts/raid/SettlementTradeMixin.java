package parzival.cataclysm.mixin.character.build.power.illagerrts.raid;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.nbt.NbtCompound;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.illagerrts.rts.RtsTrades;

@Mixin(RaiderEntity.class)
public abstract class SettlementTradeMixin implements RtsTrades.Holder {
    @Unique private static final net.minecraft.entity.data.TrackedData<Boolean> CATACLYSM_TRADER = net.minecraft.entity.data.DataTracker.registerData(RaiderEntity.class, net.minecraft.entity.data.TrackedDataHandlerRegistry.BOOLEAN);
    @Unique private static final net.minecraft.entity.data.TrackedData<Integer> CATACLYSM_PROFESSION = net.minecraft.entity.data.DataTracker.registerData(RaiderEntity.class, net.minecraft.entity.data.TrackedDataHandlerRegistry.INTEGER);
    public int cataclysm$profession(){return ((RaiderEntity)(Object)this).getDataTracker().get(CATACLYSM_PROFESSION);}
    public void cataclysm$setProfession(int profession){((RaiderEntity)(Object)this).getDataTracker().set(CATACLYSM_PROFESSION,profession);}
    @Inject(method="tickMovement",at=@At("TAIL"))
    private void cataclysm$workTick(CallbackInfo ci){RaiderEntity mob=(RaiderEntity)(Object)this;if(!mob.getWorld().isClient&&mob.age%20==0)parzival.cataclysm.character.build.power.illagerrts.rts.RtsJobs.tick(mob);}
    @Inject(method="initDataTracker",at=@At("TAIL"))
    private void cataclysm$initTrader(CallbackInfo ci){((RaiderEntity)(Object)this).getDataTracker().startTracking(CATACLYSM_TRADER,false);((RaiderEntity)(Object)this).getDataTracker().startTracking(CATACLYSM_PROFESSION,0);}
    public boolean cataclysm$isSettlementTrader(){return ((RaiderEntity)(Object)this).getDataTracker().get(CATACLYSM_TRADER);}
    public void cataclysm$setSettlementTrader(boolean resident){((RaiderEntity)(Object)this).getDataTracker().set(CATACLYSM_TRADER,resident);}
    @Unique private final RtsTrades.Data cataclysm$trades=new RtsTrades.Data();
    public RtsTrades.Data cataclysm$tradeData(){return cataclysm$trades;}
    @Inject(method="writeCustomDataToNbt",at=@At("TAIL"))
    private void cataclysm$saveTrades(NbtCompound nbt,CallbackInfo ci){if(cataclysm$isSettlementTrader()||cataclysm$trades.station!=null||cataclysm$trades.job!=null)nbt.put("SettlementTrades",cataclysm$trades.save());}
    @Inject(method="readCustomDataFromNbt",at=@At("TAIL"))
    private void cataclysm$loadTrades(NbtCompound nbt,CallbackInfo ci){if(nbt.contains("SettlementTrades")){cataclysm$trades.load(nbt.getCompound("SettlementTrades"));cataclysm$setProfession(cataclysm$trades.job==null?0:cataclysm$trades.job.ordinal()+1);}}
}
