package parzival.cataclysm.character.build.power.illagerrts.raid;

import net.minecraft.entity.EntityGroup;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.Tameable;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.RavagerEntity;
import net.minecraft.entity.mob.VexEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import parzival.cataclysm.character.build.power.illagerrts.rts.RaidAftermath;
import parzival.cataclysm.character.build.power.illagerrts.rts.RtsActors;

/** The same temporary rally applies to the horn rider's mount, the captain and natural ravagers. */
public final class RavagerRally {
    public static final int DURATION = 120;
    private RavagerRally() {}
    public static boolean ally(RavagerEntity beast, LivingEntity source, LivingEntity target) {
        if (!target.isAlive() || target.isSpectator() || RaidAftermath.active(target)) return false;
        if (target==source || target==beast || target.isTeammate(source) || target.isTeammate(beast)) return true;
        ServerPlayerEntity commander = source instanceof ServerPlayerEntity p ? p
                : source instanceof RaiderEntity r ? RoyalGuards.owner(r) : null;
        if (target instanceof ServerPlayerEntity p) return SeekHornRaid.isProtected(p) || p==commander
                || commander!=null && p.isTeammate(commander);
        if (target instanceof Tameable pet && pet.getOwner() instanceof ServerPlayerEntity owner)
            return owner==commander || SeekHornRaid.isProtected(owner) || commander!=null && owner.isTeammate(commander);
        if (source.getScoreboardTeam()!=null && target.getScoreboardTeam()!=null) return false;
        if (source instanceof RaiderEntity r && target instanceof RaiderEntity other && RoyalGuards.isGuard(r) && RoyalGuards.isGuard(other)
                && !java.util.Objects.equals(RoyalGuards.ownerId(r),RoyalGuards.ownerId(other))) return false;
        return target instanceof RaiderEntity || target instanceof VexEntity || target.getGroup()==EntityGroup.ILLAGER
                || Duskbinder.isBoundGolem(target) || RtsActors.isActor(target);
    }
    public static void apply(RavagerEntity beast, LivingEntity source, double radius) {
        if (!(beast.getWorld() instanceof ServerWorld w) || !beast.isAlive() || RaidAftermath.active(beast)) return;
        IllagerBattleSounds.play(beast,IllagerBattleSounds.Cue.RALLY);
        var center = beast.getBoundingBox().getCenter();
        for (var target : w.getEntitiesByClass(LivingEntity.class,beast.getBoundingBox().expand(radius),
                t->t.getBoundingBox().squaredMagnitude(center)<=radius*radius && ally(beast,source,t))) {
            target.addStatusEffect(new StatusEffectInstance(StatusEffects.STRENGTH,DURATION,0,false,true,true),source);
            target.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE,DURATION,0,false,true,true),source);
        }
    }
}
