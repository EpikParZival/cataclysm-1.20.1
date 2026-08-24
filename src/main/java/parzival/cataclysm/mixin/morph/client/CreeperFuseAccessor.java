package parzival.cataclysm.mixin.morph.client;

import net.minecraft.entity.mob.CreeperEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Drives a proxy creeper's swell and white flash by hand.
 *
 * <p>The client's morph proxy <em>is</em> a real {@code CreeperEntity}, so the whole fuse animation
 * already exists — {@code CreeperEntityRenderer} scales the model and ramps the overlay from
 * {@code getClientFuseTime}, which interpolates these two private fields. Setting them is therefore
 * the entire fuse illusion: no custom renderer, no model work, and it looks exactly like a real
 * creeper because it is the real creeper code path.</p>
 *
 * <p>{@code setFuseSpeed} is not a substitute — that only writes the tracked "am I lit" flag, which
 * on a proxy entity nothing ever ticks into an actual fuse time.</p>
 */

@Mixin(CreeperEntity.class)
public interface CreeperFuseAccessor {

    @Accessor("currentFuseTime")
    void cataclysm$setCurrentFuseTime(int currentFuseTime);

    @Accessor("lastFuseTime")
    void cataclysm$setLastFuseTime(int lastFuseTime);

    @Accessor("fuseTime")
    int cataclysm$getFuseTime();
}
