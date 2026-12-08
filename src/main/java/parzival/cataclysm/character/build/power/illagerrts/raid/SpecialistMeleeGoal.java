package parzival.cataclysm.character.build.power.illagerrts.raid;

import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.raid.RaiderEntity;

public final class SpecialistMeleeGoal extends MeleeAttackGoal {
    private final RaiderEntity raider;
    public SpecialistMeleeGoal(RaiderEntity mob) { super(mob, 1.1, false); raider = mob; }
    @Override public boolean canStart() { return SeekHornRaid.isSpecialist(raider) && super.canStart(); }
    @Override public boolean shouldContinue() { return SeekHornRaid.isSpecialist(raider) && super.shouldContinue(); }
    @Override public void start() { SeekHornRaid.equipSword(raider); super.start(); }
}
