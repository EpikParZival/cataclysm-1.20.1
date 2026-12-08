package parzival.cataclysm.character.build.power.illagerrts.raid;

import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.raid.RaiderEntity;
import parzival.cataclysm.character.build.power.illagerrts.rts.RtsVillageRewards;

/** A synchronized visual marker, separate from the vanilla burning flag used by other arrows. */
public final class IncendiaryArrows {
    public interface Tracked { boolean cataclysm$fireTrail(); void cataclysm$fireTrail(boolean value); }
    private IncendiaryArrows() {}
    public static boolean hasFireTrail(PersistentProjectileEntity arrow) { return ((Tracked)arrow).cataclysm$fireTrail(); }
    public static void mark(PersistentProjectileEntity arrow, RaiderEntity owner) {
        arrow.setOwner(owner);
        arrow.addCommandTag(RaidFireProjectiles.ARROW);
        ((Tracked)arrow).cataclysm$fireTrail(true);
        arrow.setOnFireFor(100);
        arrow.pickupType=PersistentProjectileEntity.PickupPermission.DISALLOWED;
        int id=RtsVillageRewards.raidId(owner);
        if(id>=0) StoppedRaids.bind(arrow,id);
    }
}
