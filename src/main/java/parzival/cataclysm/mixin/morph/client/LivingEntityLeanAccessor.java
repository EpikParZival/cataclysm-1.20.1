package parzival.cataclysm.mixin.morph.client;

import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Reaches the fields that tilt a body over when it swims, crawls or flies.
 *
 * <h2>The recurring shape of every morph animation bug</h2>
 * <p>Anything vanilla advances inside {@code tick()} is <b>zero on a proxy</b>, because a proxy is
 * never ticked — it is dragged onto the player once per frame and drawn. That single fact has now
 * produced five separate symptoms: legs that did not swing (the limb animator), a cape held out
 * sideways (the cape trail), a mannequin that would not crouch (the pose), a creeper that would not
 * swell (the fuse), and a dragon collapsed at the world origin (its segment ring buffer).</p>
 *
 * <p>This is the same bug once more. {@code getLeaningPitch} is what leans a model forward into a
 * swim or flattens it into a crawl, and it is interpolated from these two fields, which
 * {@code updateLeaningPitch()} advances from {@code tickMovement}. On a proxy they stay at zero, so
 * the form stood bolt upright in water while its wearer was plainly swimming — and the pose being
 * correct was not enough, because the pose says <em>which</em> animation and this says <em>how far
 * through it</em>.</p>
 *
 * <p>{@code roll} is the elytra equivalent and is copied alongside for the same reason.</p>
 */
@Mixin(LivingEntity.class)
public interface LivingEntityLeanAccessor {

    @Accessor("leaningPitch")
    float cataclysm$getLeaningPitch();

    @Accessor("leaningPitch")
    void cataclysm$setLeaningPitch(float value);

    @Accessor("lastLeaningPitch")
    float cataclysm$getLastLeaningPitch();

    @Accessor("lastLeaningPitch")
    void cataclysm$setLastLeaningPitch(float value);

    @Accessor("roll")
    int cataclysm$getRoll();

    @Accessor("roll")
    void cataclysm$setRoll(int value);
}
