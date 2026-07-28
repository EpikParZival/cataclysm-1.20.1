package parzival.cataclysm.mixin.fix.villager;

import net.minecraft.entity.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.UUID;

/**
 * Exposes {@code ItemEntity.thrower}, which 1.20.1 can set but not read.
 *
 * <p>{@code setThrower} is public; there is no matching getter. The villager ground sweep needs to
 * know who threw a stack so a farmer cannot immediately reclaim its own hand-off, so this reads the
 * field directly.</p>
 */
@Mixin(ItemEntity.class)
public interface ItemEntityThrowerAccessor {

    @Accessor("thrower")
    UUID cataclysm$getThrower();
}
