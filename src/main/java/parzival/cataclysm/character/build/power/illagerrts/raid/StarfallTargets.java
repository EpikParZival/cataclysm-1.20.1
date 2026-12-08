package parzival.cataclysm.character.build.power.illagerrts.raid;

import net.minecraft.entity.EntityGroup;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.Tameable;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.mob.IllusionerEntity;
import net.minecraft.entity.mob.VexEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import parzival.cataclysm.character.build.power.illagerrts.rts.RaidAftermath;
import parzival.cataclysm.character.build.power.illagerrts.rts.RtsActors;
import parzival.cataclysm.character.build.power.illagerrts.rts.RtsProtection;

/** Targeting for Starfall only. Other Illagers keep their normal raid/escort target lists. */
public final class StarfallTargets {
    private StarfallTargets() {}

    public static boolean canEngage(IllusionerEntity caster, LivingEntity target) {
        if (!volleyTargetAllowed(caster, target)) return false;
        return !RoyalGuards.isGuard(caster) || RoyalGuards.canEngage(caster, target);
    }

    /** Defensive raids deliberately aim only at aggressors or unprotected intruders. */
    public static boolean volleyTargetAllowed(IllusionerEntity caster, LivingEntity target) {
        return canHit(caster, target) && (!RaidOrders.defensive(caster) || RaidOrders.defensiveTarget(caster, target));
    }

    /** Recheck allies and PvP at the instant of impact, even when the shooter has lost its aim target. */
    public static boolean canHit(IllusionerEntity caster, LivingEntity target) {
        if (target == null || !CaptainEventCommand.allowsPracticeTarget(caster,target) || target == caster || !target.isAlive() || target.isSpectator()
                || caster.getWorld() != target.getWorld() || !(caster.getWorld() instanceof ServerWorld world)
                || Duskbinder.isBoundGolem(target) || target instanceof ArmorStandEntity || target instanceof RaiderEntity || target instanceof VexEntity
                || target.getGroup() == EntityGroup.ILLAGER || caster.isTeammate(target)
                || RtsActors.isActor(target) || RaidAftermath.active(target) || !caster.canTarget(target)) return false;
        if (target instanceof PlayerEntity && !(target instanceof ServerPlayerEntity)) return false;
        if (target instanceof ServerPlayerEntity player) {
            if (player.isCreative() || SeekHornRaid.isProtected(player) || !world.getServer().isPvpEnabled()) return false;
            ServerPlayerEntity commander = commander(caster, world);
            if (commander != null && (player == commander || commander.isTeammate(player) || !commander.shouldDamagePlayer(player))) return false;
        } else if (target instanceof Tameable companion && companion.getOwner() instanceof ServerPlayerEntity owner) {
            if (SeekHornRaid.isProtected(owner) || caster.isTeammate(owner) || commander(caster, world) == owner) return false;
        }
        if (RoyalGuards.isGuard(caster) && !RoyalGuards.canEngage(caster,target)) return false;
        if (RaidOrders.defensive(caster) && !RaidOrders.defensiveTarget(caster,target)) return false;
        return !RtsProtection.protects(target);
    }

    private static ServerPlayerEntity commander(IllusionerEntity caster, ServerWorld world) {
        if (RoyalGuards.isGuard(caster)) return RoyalGuards.owner(caster);
        if (caster.getRaid() instanceof CommandedRaid raid && raid.cataclysm$getCommander() != null)
            return world.getServer().getPlayerManager().getPlayer(raid.cataclysm$getCommander());
        return null;
    }
}
