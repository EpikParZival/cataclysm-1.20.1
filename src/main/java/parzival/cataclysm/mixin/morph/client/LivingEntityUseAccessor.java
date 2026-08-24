package parzival.cataclysm.mixin.morph.client;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes the "am I using an item" state a morph proxy has to be told about.
 *
 * <p>Every arm pose a biped can strike — drawing a bow, cranking a crossbow, raising a shield,
 * levelling a spyglass — is decided from these three, and none of them are reachable from outside.
 * {@code setCurrentHand} is not a substitute: it explicitly skips setting the flags on the client
 * ({@code if (!getWorld().isClient)}), which is exactly the side a proxy lives on.</p>
 *
 * <p>{@code LIVING_FLAGS} is copied wholesale rather than bit by bit, so using-item, off-hand-active
 * and spin-attack all cross over in one assignment and a future flag needs no change here.</p>
 */
@Mixin(LivingEntity.class)
public interface LivingEntityUseAccessor {

    @Accessor("LIVING_FLAGS")
    static TrackedData<Byte> cataclysm$livingFlags() {
        throw new AssertionError("mixin accessor");
    }

    @Accessor("activeItemStack")
    void cataclysm$setActiveItemStack(ItemStack stack);

    @Accessor("itemUseTimeLeft")
    void cataclysm$setItemUseTimeLeft(int itemUseTimeLeft);
}
