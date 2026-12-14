package parzival.cataclysm.character.build.power.illagerrts.raid;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityGroup;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.Tameable;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.mob.VexEntity;
import net.minecraft.entity.passive.GolemEntity;
import net.minecraft.entity.passive.MerchantEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.character.build.power.illagerrts.rts.RaidAftermath;
import parzival.cataclysm.character.build.power.illagerrts.rts.RtsActors;

/** Shared by target acquisition, retaliation and impacts that can outlive their caster. */
public final class RtsFaction {
    private RtsFaction() {}

    public static boolean troop(Entity entity) {
        return entity instanceof RaiderEntity || entity instanceof VexEntity || Duskbinder.isBoundGolem(entity)
                || entity instanceof LivingEntity living && (living.getGroup() == EntityGroup.ILLAGER || RtsActors.isActor(living));
    }

    public static boolean enemy(LivingEntity target) {
        if (target == null || !target.isAlive() || target.isRemoved() || target.isSpectator()
                || troop(target) || RaidAftermath.active(target)) return false;
        if (target instanceof ServerPlayerEntity player) {
            return !player.isCreative() && !SeekHornRaid.isProtected(player);
        }
        if (target instanceof Tameable pet && pet.getOwnerUuid() != null) return false;
        return target instanceof MerchantEntity || target instanceof GolemEntity
                || target instanceof Monster || target.getType().getSpawnGroup() == SpawnGroup.MONSTER
                || target instanceof MobEntity mob && mob.getTarget() != null;
    }
}
