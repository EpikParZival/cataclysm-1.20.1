package parzival.cataclysm.mixin.fix.villager;

import net.minecraft.block.CropBlock;
import net.minecraft.item.ItemConvertible;
import net.minecraft.state.property.IntProperty;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Exposes {@code CropBlock.getSeedsItem()}, which is protected.
 *
 * <p>Right-click style harvesting leaves the plant standing, so the seed that would normally have
 * been dropped for replanting must be withheld from the loot — otherwise every harvest quietly
 * duplicates a seed. Every {@code CropBlock} already knows its own seed item; this just reads it,
 * which keeps the behaviour correct for modded crops without needing to know anything about them.</p>
 */
@Mixin(CropBlock.class)
public interface CropBlockAccessor {

    @Invoker("getSeedsItem")
    ItemConvertible cataclysm$getSeedsItem();

    /**
     * Needed so a harvest can reset the age <em>on the existing state</em>.
     *
     * <p>{@code CropBlock.withAge(n)} is {@code getDefaultState().with(ageProperty, n)} — it rebuilds
     * from the <em>default</em> state and therefore silently discards every other property the block
     * carries. Farm &amp; Charm's lettuce and onion hold {@code BIG} and {@code GIANT} flags beside
     * age, so resetting through {@code withAge} wiped them and destroyed the plant.</p>
     */
    @Invoker("getAgeProperty")
    IntProperty cataclysm$getAgeProperty();
}
