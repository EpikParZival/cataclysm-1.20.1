package parzival.cataclysm.mixin.character.build.power.illagerrts.raid;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.mob.IllusionerEntity;
import net.minecraft.entity.mob.SpellcastingIllagerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import parzival.cataclysm.character.build.power.illagerrts.raid.StarfallLastStand;

@Mixin(IllusionerEntity.class)
public abstract class IllusionerLastStandMixin extends SpellcastingIllagerEntity implements StarfallLastStand.Holder {
    @Unique private StarfallLastStand.State cataclysm$lastStand;

    protected IllusionerLastStandMixin(EntityType<? extends SpellcastingIllagerEntity> type, World world) { super(type, world); }
    @Override public StarfallLastStand.State cataclysm$getLastStand() { return cataclysm$lastStand; }
    @Override public void cataclysm$setLastStand(StarfallLastStand.State value) { cataclysm$lastStand = value; }
    @Override public void cataclysm$clearSpell() { spellTicks = 0; setSpell(Spell.NONE); }

    @Override public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        if (cataclysm$lastStand != null) nbt.put("StarfallLastStand", cataclysm$lastStand.write());
    }

    @Override public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        cataclysm$lastStand = nbt.contains("StarfallLastStand", NbtElement.COMPOUND_TYPE)
            ? StarfallLastStand.State.read(nbt.getCompound("StarfallLastStand")) : null;
    }
}
