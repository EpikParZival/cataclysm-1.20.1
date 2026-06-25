package parzival.cataclysm.character.type.rafiu.pillager_king.entity.type;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityData;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.IllusionerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.world.LocalDifficulty;
import net.minecraft.world.ServerWorldAccess;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.character.type.rafiu.pillager_king.entity.RoyalSiegeMob;

public class KingsIllusionerEntity extends IllusionerEntity implements RoyalSiegeMob {
    public KingsIllusionerEntity(EntityType<? extends IllusionerEntity> entityType, World world) {
        super(entityType, world);
        this.experiencePoints = 35;
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return IllusionerEntity.createIllusionerAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 70.0D)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.34D)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 8.0D)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 40.0D)
                .add(EntityAttributes.GENERIC_ARMOR, 8.0D)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.15D);
    }

    @Override
    public @Nullable EntityData initialize(ServerWorldAccess world, LocalDifficulty difficulty, SpawnReason spawnReason, @Nullable EntityData entityData, @Nullable NbtCompound entityNbt) {
        EntityData data = super.initialize(world, difficulty, spawnReason, entityData, entityNbt);
        cataclysm$prepareRoyalMob();
        this.equipStack(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        this.equipStack(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        this.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        return data;
    }

    @Override
    public boolean isTeammate(Entity other) {
        return RoyalSiegeMob.isRoyalAlly(other) || super.isTeammate(other);
    }
}
