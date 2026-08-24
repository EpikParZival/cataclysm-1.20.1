package parzival.cataclysm.mixin.morph;

import net.minecraft.entity.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Ages a dropped item on creation so it expires early.
 *
 * <p>Vanilla despawns an item at 6000 ticks and exposes no way to shorten that. A fake egg should be
 * gone in a minute, so it is simply born five minutes old. Cheaper and more robust than tracking the
 * eggs ourselves and discarding them on a timer — vanilla's own despawn does the work, and it keeps
 * working across chunk unloads and restarts.</p>
 */
@Mixin(ItemEntity.class)
public interface ItemEntityAgeAccessor {

    @Accessor("itemAge")
    void cataclysm$setItemAge(int itemAge);
}
