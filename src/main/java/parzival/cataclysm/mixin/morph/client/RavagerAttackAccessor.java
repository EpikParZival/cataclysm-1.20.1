package parzival.cataclysm.mixin.morph.client;

import net.minecraft.entity.mob.RavagerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Lets a ravager morph throw its head-bump.
 *
 * <p>A ravager's attack is not an arm swing — {@code RavagerEntityModel} drives the whole lunge from
 * {@code attackTick}, a countdown vanilla sets in {@code tryAttack} and decrements each tick. A proxy
 * runs neither, so the field is written directly and derived from the player's swing instead.</p>
 */
@Mixin(RavagerEntity.class)
public interface RavagerAttackAccessor {

    @Accessor("attackTick")
    void cataclysm$setAttackTick(int attackTick);
}
