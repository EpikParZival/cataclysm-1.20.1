package parzival.cataclysm.morph.client;

import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.PiglinEntity;
import net.minecraft.entity.mob.WitchEntity;
import net.minecraft.entity.passive.AllayEntity;
import net.minecraft.entity.passive.AxolotlEntity;
import net.minecraft.entity.passive.CamelEntity;
import net.minecraft.entity.passive.FoxEntity;
import net.minecraft.entity.passive.GoatEntity;
import net.minecraft.entity.passive.IronGolemEntity;
import net.minecraft.entity.passive.PandaEntity;
import net.minecraft.entity.passive.PolarBearEntity;
import net.minecraft.entity.passive.PufferfishEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.player.PlayerEntity;

/**
 * The second thing every morph can do: <b>hold sneak and it settles.</b>
 *
 * <h2>Why this needs no key, no packet and no state</h2>
 * <p>Sneaking is already part of every player's synced flags — every client knows who is crouching,
 * for free, all the time. So the pose is not a mode to be toggled, announced and remembered; it is a
 * reading of something already on the wire. There is nothing here to desync, nothing to persist, and
 * nothing to clean up when a morph ends.</p>
 *
 * <h2>Found by sweeping, not by guessing</h2>
 * <p>Vanilla exposes a resting or settled state on far more mobs than the obvious three, and they
 * share no interface — every one is its own method on its own class. The list below came from
 * reading every living entity class for a public state setter, which is why it includes the ones
 * nobody thinks of: a pufferfish puffs, a witch drinks, an iron golem holds out its poppy, a piglin
 * dances.</p>
 *
 * <p>A form with nothing of its own still crouches, because the proxy is handed the player's sneak
 * flag regardless. No morph does nothing.</p>
 */
public final class MorphPoses {

    private MorphPoses() {}

    /**
     * Settles the proxy if its wearer is sneaking, and unsettles it otherwise.
     *
     * <p>Written as a straight if/else chain rather than a map because each case calls a differently
     * named method on an unrelated class — there is no common type to key on. Ordered specific
     * before general for the same reason as everything else: a camel is an animal, a piglin is a
     * mob, and the narrow case has to be tested first.</p>
     */
    public static void apply(Entity proxy, PlayerEntity player) {
        boolean settled = player.isSneaking();

        if (proxy instanceof TameableEntity tameable) {
            // Wolves, cats and parrots all sit through the same flag.
            tameable.setInSittingPose(settled);
        } else if (proxy instanceof FoxEntity fox) {
            fox.setSitting(settled);
        } else if (proxy instanceof PandaEntity panda) {
            // Lying on its back is the pose everyone knows a panda for.
            panda.setLyingOnBack(settled);
        } else if (proxy instanceof CamelEntity camel) {
            settleCamel(camel, settled);
        } else if (proxy instanceof AxolotlEntity axolotl) {
            axolotl.setPlayingDead(settled);
        } else if (proxy instanceof PufferfishEntity pufferfish) {
            pufferfish.setPuffState(settled ? PUFFED : 0);
        } else if (proxy instanceof PolarBearEntity bear) {
            // Rearing up, which is a polar bear settling about as much as one ever does.
            bear.setWarning(settled);
        } else if (proxy instanceof GoatEntity goat) {
            goat.setScreaming(settled);
        } else if (proxy instanceof AllayEntity allay) {
            allay.setDancing(settled);
        } else if (proxy instanceof PiglinEntity piglin) {
            piglin.setDancing(settled);
        } else if (proxy instanceof IronGolemEntity golem) {
            // Offering the poppy.
            golem.setLookingAtVillager(settled);
        } else if (proxy instanceof WitchEntity witch) {
            witch.setDrinking(settled);
        }
        // Anything not listed still crouches: the proxy is handed the player's sneak flag either
        // way, so a form with no pose of its own is not a form with nothing.
    }

    /**
     * The camel, which needs more than a flag set and got it wrong the first time.
     *
     * <p>Two things it does not share with anything else here. First, <b>sitting is not stored as a
     * pose</b> — it is the <em>sign</em> of {@code LAST_POSE_TICK}, negative meaning down. Calling
     * {@code setPose(SITTING)} therefore wrote the pose and left {@code isSitting()} answering false,
     * which is why nothing happened. {@code startSitting()} and {@code startStanding()} are public
     * and set both, so they are what to call — and they play the grunt as a bonus.</p>
     *
     * <p>Second, the camel is <b>animated</b> rather than posed: the model reads five
     * {@code AnimationState}s that vanilla drives from {@code updateAnimations()}, which runs in
     * {@code tick()} — and a proxy never ticks. So they are driven here instead, reproducing what
     * vanilla does from the two public predicates it exposes.</p>
     *
     * <p>The pay-off is the fold-down: because {@code isChangingPose()} is honoured, the camel
     * tucks its legs and lowers itself properly instead of snapping flat.</p>
     */
    private static void settleCamel(CamelEntity camel, boolean settled) {
        if (settled != camel.isSitting()) {
            if (settled) {
                camel.startSitting();
            } else {
                camel.startStanding();
            }
        }

        boolean sitting = camel.isSitting();
        boolean midway = camel.isChangingPose();

        camel.dashingAnimationState.stop();

        // Each branch stops only the states it isn't using, and never the one it is about to start.
        // Stopping them all first and then calling startIfNotRunning looks tidier and is broken:
        // the state is never running, so it restarts every frame and the animation sits frozen on
        // its first frame — a twitch for the length of the transition, then a snap to the end pose.
        if (sitting && midway) {
            camel.sittingAnimationState.stop();
            camel.standingTransitionAnimationState.stop();
            camel.sittingTransitionAnimationState.startIfNotRunning(camel.age);
        } else if (sitting) {
            camel.sittingTransitionAnimationState.stop();
            camel.standingTransitionAnimationState.stop();
            camel.sittingAnimationState.startIfNotRunning(camel.age);
        } else if (midway) {
            camel.sittingAnimationState.stop();
            camel.sittingTransitionAnimationState.stop();
            camel.standingTransitionAnimationState.startIfNotRunning(camel.age);
        } else {
            camel.sittingAnimationState.stop();
            camel.sittingTransitionAnimationState.stop();
            camel.standingTransitionAnimationState.stop();
            camel.idlingAnimationState.startIfNotRunning(camel.age);
        }
    }

    /** Vanilla's fully-inflated pufferfish state. */
    private static final int PUFFED = 2;
}
