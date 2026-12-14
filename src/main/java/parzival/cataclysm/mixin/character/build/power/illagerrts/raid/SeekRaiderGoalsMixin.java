package parzival.cataclysm.mixin.character.build.power.illagerrts.raid;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.mob.PatrolEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.illagerrts.raid.*;

@Mixin(RaiderEntity.class)
public abstract class SeekRaiderGoalsMixin extends PatrolEntity {
    protected SeekRaiderGoalsMixin(EntityType<? extends PatrolEntity> type, World world) { super(type, world); }

    @Inject(method = "initGoals", at = @At("TAIL"))
    private void cataclysm$addRaidGoals(CallbackInfo ci) {
        RaiderEntity self = (RaiderEntity) (Object) this;
        if (self instanceof net.minecraft.entity.mob.IllusionerEntity caster) {
            goalSelector.add(-1, new IllusionerCaptain.DomainGoal(caster));
            goalSelector.add(0, new IllusionerCaptain.WardBowGoal(caster));
        }
        if (self instanceof net.minecraft.entity.mob.PillagerEntity pillager) {
            goalSelector.add(2, new RoyalGuards.AxeCombat(pillager));
        }
        goalSelector.add(4, new RoyalGuards.Escort(self));
        goalSelector.add(-2, new parzival.cataclysm.character.build.power.illagerrts.rts.RaidAftermath.Procession(self));
        goalSelector.add(-1, new parzival.cataclysm.character.build.power.illagerrts.rts.RtsTrades.Trading(self));
        targetSelector.add(-1, new SeekRaidTargetGoal(self));
        goalSelector.add(0, new RaidTntEscapeGoal(self));
        goalSelector.add(1, new RaidSabotageGoal(self));
        goalSelector.add(2, new SpecialistMeleeGoal(self));
        goalSelector.add(1,new parzival.cataclysm.character.build.power.illagerrts.raid.RaidOrders.Hold(self));
        goalSelector.add(2,new parzival.cataclysm.character.build.power.illagerrts.raid.RaidFireSupport.Volley(self));
        goalSelector.add(2, new SeekRaidAdvanceGoal(self));
        targetSelector.add(0, new parzival.cataclysm.character.build.power.illagerrts.rts.RtsActors.Target(self));
        goalSelector.add(-3, new parzival.cataclysm.character.build.power.illagerrts.rts.RtsSentry(self));
        goalSelector.add(0, new parzival.cataclysm.character.build.power.illagerrts.rts.RtsActors.Flee(self));
        goalSelector.add(1, new parzival.cataclysm.character.build.power.illagerrts.rts.RtsActors.RingBell(self));
        goalSelector.add(2, new parzival.cataclysm.character.build.power.illagerrts.rts.RtsActors.Melee(self));
        goalSelector.add(2, new parzival.cataclysm.character.build.power.illagerrts.rts.RtsBuilders.Work(self));
        goalSelector.add(3, new parzival.cataclysm.character.build.power.illagerrts.rts.RtsJobs.Worksite(self));
        goalSelector.add(4, new parzival.cataclysm.character.build.power.illagerrts.rts.RtsActors.StayHome(self));
    }

    @Inject(method = "readCustomDataFromNbt", at = @At("TAIL"))
    private void cataclysm$rememberSavedRaid(NbtCompound nbt, CallbackInfo ci) {
        // Also covers entities saved by older mod versions, before explicit raid tags existed.
        if (nbt.contains("RaidId", NbtElement.INT_TYPE)) StoppedRaids.bind(this, nbt.getInt("RaidId"));
    }
}
