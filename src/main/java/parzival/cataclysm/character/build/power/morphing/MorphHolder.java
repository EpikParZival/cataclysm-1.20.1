package parzival.cataclysm.character.build.power.morphing;

/**
 * Duck interface implemented on {@code PlayerEntity} by {@code PlayerEntityMorphMixin}.
 *
 * <p>The morph lives <b>on the player object</b> rather than in a side-specific map because the
 * dimension and eye-height hooks are common code that runs on both sides: the server can't reach a
 * client cache and the client can't reach {@link MorphManager}. Both sides write here — the server
 * from {@code MorphManager}, the client from the sync packet — so the hooks just read a field.</p>
 *
 * <p>The block morph's collision hooks ({@code Entity#isCollidable},
 * {@code LivingEntity#isPushable}) read the form from here for the same reason — they are common,
 * and they run for every candidate entity on every movement step.</p>
 *
 * <p>Never null; an unmorphed player holds {@link MorphState#NONE}.</p>
 */
public interface MorphHolder {

    MorphState cataclysm$getMorph();

    void cataclysm$setMorph(MorphState state);

    /**
     * The transformation currently running, or {@link MorphTransition#NONE}.
     *
     * <p>Lives here for exactly the reason the form does: both sides need it and neither can reach
     * the other's storage. The renderer reads it every frame to know how far the dissolve has got,
     * and the server reads it every tick to know when to perform the swap.</p>
     */
    MorphTransition cataclysm$getTransition();

    void cataclysm$setTransition(MorphTransition transition);

    /**
     * The kit borrowed from the person being imitated, or {@link MorphLoadout#NONE}.
     *
     * <p>Here rather than in a client cache because <b>a borrowed loadout is real</b>: the server
     * resolves armour points, enchantments and attribute modifiers from it, so it has to be readable
     * from common code on the server tick as well as from the renderer. The client still keeps its own
     * map for the picker, which asks about people nobody is currently wearing.</p>
     *
     * <p>Read on the hot path — {@code getEquippedStack} is called constantly — so it is resolved once
     * when the form is set, never a lookup that touches a save file.</p>
     *
     * <p><b>Keyed by who is being imitated, not stored as one current value.</b> A transformation shows
     * two forms at once and each is wearing a different kit, so a single slot cannot answer for both:
     * turning back into yourself blanked the departing form's gear the instant the morph ended, and the
     * borrowed armour snapped to your own for the length of the dissolve. Keeping one entry per face
     * means the form being drawn can always be asked about itself.</p>
     */
    MorphLoadout cataclysm$getLoadoutFor(java.util.UUID imitated);

    void cataclysm$putLoadout(java.util.UUID imitated, MorphLoadout loadout);
}
