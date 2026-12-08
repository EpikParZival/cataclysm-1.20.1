package parzival.cataclysm.character.build.power.illagerrts.ability;

import net.minecraft.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

/** Per-ravager animation and cooldown state, implemented by the ravager mixin. */
public interface RavagerMountControl {
    boolean cataclysm$bite(@Nullable LivingEntity target);
    boolean cataclysm$beginRoar();
    boolean cataclysm$beginCharge();
    boolean cataclysm$isCharging();
    void cataclysm$hitStone();
    boolean cataclysm$stoneStunned();
    void cataclysm$animateRoar();
}
