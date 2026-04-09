package parzival.cataclysm.character.type.rafiu.royalraid;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.mob.MobEntity;

public record RaidCallEntityEntry(
        EntityType<? extends MobEntity> entityType,
        String customName,
        int count,
        boolean elite,
        boolean boss
) {
}
