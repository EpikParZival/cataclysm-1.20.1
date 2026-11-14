package parzival.cataclysm.character.build.power.morphing.client;

import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.PiglinEntity;
import net.minecraft.entity.mob.WitchEntity;
import net.minecraft.entity.passive.AllayEntity;
import net.minecraft.entity.passive.AxolotlEntity;
import net.minecraft.entity.passive.CamelEntity;
import net.minecraft.entity.passive.CatEntity;
import net.minecraft.entity.passive.FoxEntity;
import net.minecraft.entity.passive.GoatEntity;
import net.minecraft.entity.passive.IronGolemEntity;
import net.minecraft.entity.passive.PandaEntity;
import net.minecraft.entity.passive.PolarBearEntity;
import net.minecraft.entity.passive.PufferfishEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.player.PlayerEntity;

/**
 * The second thing every morph can do: <b>hold sneak and it settles</b> — and the third,
 * <b>hold left alt and it lies down.</b>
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
    public static void apply(Entity proxy, PlayerEntity player, float lying) {
        // Run every frame against a proxy that is kept between frames, so getting up has to be as
        // explicit as lying down was. Nothing about a proxy resets itself.
        lie(proxy, lying);

        if (lying > 0.0F) return;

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
     * Lays the form out, or stands it back up. {@code lying} runs 0 to 1 as the animal settles.
     *
     * <h2>Two mobs can lie down, and finding out why only two was the whole job</h2>
     * <p>The first two attempts both assumed there was a general "this thing is lying down" state to
     * set, and there is not. Reading Fresh Animations' own files settled it: the pack has a lying
     * animation for six mobs and <b>none of them is driven by a state a morph can set</b>.</p>
     *
     * <ul>
     *   <li><b>Fox</b> — {@code var.sleep} is {@code body.rz != 0}, and vanilla rolls the body straight
     *       off {@code isSleeping()}. A flag, so it works.</li>
     *   <li><b>Cat and ocelot</b> — {@code var.sleep} is read from {@code head.rz}, which vanilla rolls
     *       from an animation counter rather than from the flag ({@code CatEntity.sleepAnimation}): the
     *       counter is advanced in {@code tickMovement} and a proxy never ticks, which is exactly why
     *       setting the flag alone did nothing.</li>
     *   <li><b>Wolf, turtle and villager</b> — these are <em>idle timers</em>. A wolf's counter builds
     *       while it is sitting still and unhurt and takes the better part of a minute; a turtle's
     *       while it is on land and not moving. There is no state to set, and no key can shortcut
     *       them. A wolf morph does lie down — by sneaking and waiting, exactly as a real wolf
     *       does.</li>
     * </ul>
     *
     * <p>So this sets the two that can be set and leaves everything else standing. Earlier versions
     * tried the sleeping <em>pose</em>, which sends {@code LivingEntityRenderer} down a branch built
     * for a villager in a bed — it skips the usual facing, tips the model ninety degrees and adds a
     * three-quarter turn, so a wolf came out like a felled tree pointing the wrong way — and then the
     * sleeping <em>position</em>, which no animation in the pack reads at all.</p>
     *
     * <p>Sitting is deliberately not touched. Sneak sits a cat and the key lies it down; doing both at
     * once was why holding the key made a cat sit rather than sleep.</p>
     */
    private static void lie(Entity proxy, float lying) {
        if (proxy instanceof CatEntity cat) {
            cat.setInSleepingPose(lying > 0.0F);

            // The counter, not the flag, is what the model reads — and what the pack reads after it.
            cat.sleepAnimation = lying;
            cat.prevSleepAnimation = lying;
            cat.tailCurlAnimation = lying;
            cat.prevTailCurlAnimation = lying;
            return;
        }

        if (proxy instanceof FoxEntity fox) {
            fox.setSleeping(lying > 0.0F);
        }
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
