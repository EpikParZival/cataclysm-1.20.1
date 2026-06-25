package parzival.cataclysm.character.type.rafiu.pillager_king.entity;

import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.raid.RaiderEntity;

public interface RoyalSiegeMob {
    default void cataclysm$prepareRoyalMob() {
        if (this instanceof MobEntity mob) {
            mob.setPersistent();
            mob.setCanPickUpLoot(false);
        }
    }

    static boolean isRoyalAlly(Entity other) {
        return other instanceof RoyalSiegeMob || other instanceof RaiderEntity;
    }
}
