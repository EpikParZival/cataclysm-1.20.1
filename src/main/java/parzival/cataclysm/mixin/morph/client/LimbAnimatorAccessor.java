package parzival.cataclysm.mixin.morph.client;

import net.minecraft.entity.LimbAnimator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes all three of {@code LimbAnimator}'s fields so a morph proxy can be given the player's
 * exact limb state.
 *
 * <p><b>Why not the public API.</b> {@code pos} — what the limb angle is actually derived from
 * ({@code getPos(tickDelta) = pos - speed * (1 - tickDelta)}) — has no setter at all; copying speed
 * alone leaves the phase at zero forever and a walking morph slides along legs-straight. The only
 * public way to advance it is {@code updateLimbs}, which adds speed once per call — per
 * <em>frame</em> here, which would make the gait framerate-dependent.</p>
 *
 * <p>{@code setSpeed} is worse than useless: it shifts {@code prevSpeed = speed} on every call, and
 * the sync runs once per <em>frame</em> while the value it copies only changes once per
 * <em>tick</em>. The first frame of a tick therefore lands the correct
 * {@code (prevSpeed, speed)} pair and every frame after it collapses both to the tick's end value,
 * so the swing amplitude jumped part-way through every tick — the involuntary leg twitch. Writing
 * the fields raw makes the whole copy idempotent, which is what a per-frame sync has to be.</p>
 */
@Mixin(LimbAnimator.class)
public interface LimbAnimatorAccessor {

    @Accessor("pos")
    float cataclysm$getPos();

    @Accessor("pos")
    void cataclysm$setPos(float pos);

    @Accessor("speed")
    float cataclysm$getSpeed();

    @Accessor("speed")
    void cataclysm$setSpeed(float speed);

    @Accessor("prevSpeed")
    float cataclysm$getPrevSpeed();

    @Accessor("prevSpeed")
    void cataclysm$setPrevSpeed(float prevSpeed);
}
