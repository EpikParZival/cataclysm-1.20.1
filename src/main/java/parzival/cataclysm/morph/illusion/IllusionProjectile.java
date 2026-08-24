package parzival.cataclysm.morph.illusion;

/**
 * Marks a projectile as a prop: it flies exactly like the real thing and then does nothing.
 *
 * <p>A duck flag rather than an NBT marker, unlike the loyalty and hurling systems. Those markers
 * live on item stacks that have to survive world saves; a fake fireball exists for about two
 * seconds and is gone. Nothing here needs to outlive a chunk unload, so there is no reason to teach
 * a vanilla entity to serialise a field.</p>
 */
public interface IllusionProjectile {

    boolean cataclysm$isIllusion();

    void cataclysm$setIllusion(boolean illusion);
}
