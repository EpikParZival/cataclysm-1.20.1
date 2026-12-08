package parzival.cataclysm.mixin.character.build.power.illagerrts.raid;

import java.util.UUID;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.village.raid.Raid;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.Mutable;
import parzival.cataclysm.character.build.power.illagerrts.rts.RtsArmy;
import parzival.cataclysm.character.build.power.illagerrts.rts.RtsConfig;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.build.power.illagerrts.raid.CommandedRaid;
import parzival.cataclysm.character.build.power.illagerrts.raid.SeekHornRaid;
import parzival.cataclysm.character.build.power.illagerrts.raid.StoppedRaids;

@Mixin(Raid.class)
public abstract class SeekRaidMixin implements CommandedRaid, RtsArmy.ArmyRaid {
    @Shadow @Final private ServerWorld world;
    @Shadow private BlockPos center;
    @Unique private UUID cataclysm$commander;
    @Shadow @Final @Mutable private int waveCount;
    @Unique private int cataclysm$armyOption=-1;
    @Unique private int cataclysm$armyPopulation;
    @Unique private boolean cataclysm$defensive;
    @Unique private int cataclysm$spawnIndex;
    public boolean cataclysm$isDefensive(){return cataclysm$defensive;}
    public void cataclysm$setDefensive(boolean defensive){cataclysm$defensive=defensive;}
    @org.spongepowered.asm.mixin.injection.ModifyVariable(method="addRaider",at=@At("HEAD"),argsOnly=true)
    private BlockPos cataclysm$spreadWave(BlockPos ground){
        return cataclysm$commander==null||ground==null?ground:parzival.cataclysm.character.build.power.illagerrts.raid.RaidOrders.spread(world,ground,cataclysm$spawnIndex++);
    }
    @Override public int cataclysm$armyOption(){return cataclysm$armyOption;}
    @Override public int cataclysm$armyPopulation(){return cataclysm$armyPopulation;}
    @Override public void cataclysm$configureArmy(int option,int population){
        cataclysm$armyOption=option;cataclysm$armyPopulation=population;waveCount=RtsArmy.waves(option,population);
    }

    @Override public UUID cataclysm$getCommander() { return cataclysm$commander; }
    @Override public void cataclysm$setCommander(UUID commander) { cataclysm$commander = commander; }

    @Inject(method = "<init>(Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/nbt/NbtCompound;)V", at = @At("RETURN"))
    private void cataclysm$readCommander(ServerWorld world, NbtCompound nbt, CallbackInfo ci) {
        cataclysm$defensive=nbt.getBoolean("CataclysmDefensive");
        if (nbt.containsUuid("CataclysmRaidCommander")) cataclysm$commander = nbt.getUuid("CataclysmRaidCommander");
        if(nbt.contains("CataclysmArmyOption")){cataclysm$armyOption=nbt.getInt("CataclysmArmyOption");cataclysm$armyPopulation=nbt.getInt("CataclysmArmyPopulation");}
    }

    @Inject(method = "writeNbt", at = @At("RETURN"))
    private void cataclysm$saveCommander(NbtCompound nbt, CallbackInfoReturnable<NbtCompound> cir) {
        cir.getReturnValue().putBoolean("CataclysmDefensive",cataclysm$defensive);
        if (cataclysm$commander != null) cir.getReturnValue().putUuid("CataclysmRaidCommander", cataclysm$commander);
        if(cataclysm$armyOption>=0){cir.getReturnValue().putInt("CataclysmArmyOption",cataclysm$armyOption);cir.getReturnValue().putInt("CataclysmArmyPopulation",cataclysm$armyPopulation);}
    }

    @Redirect(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/world/ServerWorld;isNearOccupiedPointOfInterest(Lnet/minecraft/util/math/BlockPos;)Z"))
    private boolean cataclysm$allowOutsideVillage(ServerWorld world, BlockPos pos) {
        return cataclysm$commander != null || world.isNearOccupiedPointOfInterest(pos);
    }

    @Inject(method = "getRavagerSpawnLocation", at = @At("HEAD"), cancellable = true)
    private void cataclysm$spawnAtCallerElevation(int proximity, int tries, CallbackInfoReturnable<BlockPos> cir) {
        if (cataclysm$commander != null) cir.setReturnValue(SeekHornRaid.findSpawnGround(world, center, tries));
    }

    @Inject(method = "addRaider", at = @At("RETURN"))
    private void cataclysm$markSummonedRaider(int wave, RaiderEntity raider, BlockPos pos, boolean existing, CallbackInfo ci) {
        if (cataclysm$commander != null && raider.getRaid() == (Object) this) {
            raider.addCommandTag(SeekHornRaid.RAIDER_TAG);
            if(cataclysm$defensive)raider.addCommandTag(parzival.cataclysm.character.build.power.illagerrts.raid.RaidOrders.DEFENSIVE);
            StoppedRaids.bind(raider, ((Raid) (Object) this).getRaidId());
            if(parzival.cataclysm.character.build.power.illagerrts.raid.CaptainKind.of(raider)==null && !parzival.cataclysm.character.build.power.illagerrts.raid.BeastTamer.isMount(raider))RtsArmy.equip((Raid)(Object)this,raider);
        }
    }

    @Inject(method = "spawnNextWave", at = @At("RETURN"))
    private void cataclysm$addSpecialists(BlockPos pos, CallbackInfo ci) {
        if(cataclysm$commander!=null && !((Raid)(Object)this).getAllRaiders().isEmpty())
            parzival.cataclysm.character.build.power.illagerrts.rts.RtsSounds.emit(world,pos,parzival.cataclysm.character.build.power.illagerrts.rts.RtsSounds.Cue.MUSTER);
        parzival.cataclysm.character.build.power.illagerrts.raid.RaidCaptains.spawnForWave((Raid) (Object) this, world, pos, waveCount + (((Raid)(Object)this).getBadOmenLevel()>1 ? 1 : 0));
        if (cataclysm$commander != null&&!cataclysm$defensive) {SeekHornRaid.addSpecialists((Raid) (Object) this, world, pos);parzival.cataclysm.character.build.power.illagerrts.raid.RaidFireSupport.spawn((Raid)(Object)this,world);}
    }
    @Inject(method="getCount",at=@At("RETURN"),cancellable=true)
    private void cataclysm$scaleArmy(CallbackInfoReturnable<Integer> cir){
        cir.setReturnValue(RtsArmy.count((Raid)(Object)this,cir.getReturnValue()));
    }
}
