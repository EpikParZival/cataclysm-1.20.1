package parzival.cataclysm.character.build.power.morphing;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;

/**
 * What the rest of the world's animals make of somebody in a costume.
 *
 * <h2>Two halves, and they are not the same question</h2>
 * <p><b>Nobody hunts you</b> while you are wearing a mob or a block, because you are not a player to
 * look at. That is enforced where vanilla decides whether a target is worth having — see
 * {@code LivingEntityMorphTargetMixin} — and it deliberately does <em>not</em> extend to revenge: hit a
 * zombie as a chicken and it will hit you back, because vanilla's revenge goal asks a different
 * question and is left alone to answer it. A disguise, not invulnerability.</p>
 *
 * <p><b>And some of them run from you.</b> Mobs that flee a particular animal do it through one shared
 * goal that searches the world for that animal's class, so a morph can be added to what it finds — see
 * {@code FleeEntityGoalMorphMixin}. Nothing here has to know that a creeper fears a cat: the creeper
 * already says so, in the goal it built for itself, and every other pairing in the game and in every
 * mod on the server comes along for free.</p>
 *
 * <h2>Why a player form is not a disguise</h2>
 * <p>Wearing somebody's face still leaves you a player, and a zombie has never cared which one. Only
 * mob and block forms hide you.</p>
 */
public final class MorphInstincts {

    private MorphInstincts() {}

    /**
     * Whether a mob is currently choosing something to flee from rather than something to attack.
     *
     * <p><b>Both questions go through {@code canTarget}, and that is the trap.</b> {@code FleeEntityGoal}
     * builds its search with {@code TargetPredicate.createAttackable()} — an odd word for being
     * frightened, but that is the predicate that consults {@code canTarget} — so hiding a morph from
     * hostile mobs hid it from the creeper that was supposed to be running away from it as well. The
     * cat was invisible in both directions.</p>
     *
     * <p>The flee goal marks its own search instead, so for the length of that one call a costume is
     * something to be seen. A plain field rather than a {@link ThreadLocal} because goals are ticked
     * on the server thread and nothing else sets this; the {@code finally} is what keeps that true.</p>
     */
    private static boolean fearScope;

    public static void beginFear() {
        fearScope = true;
    }

    public static void endFear() {
        fearScope = false;
    }

    /**
     * Whether {@code target} is hidden from {@code hunter} by a costume.
     *
     * <p>Creative and spectator players are passed over rather than answered for: vanilla has its own
     * rules about them and they are not ours to restate.</p>
     */
    public static boolean hidden(LivingEntity hunter, LivingEntity target) {
        if (!(hunter instanceof MobEntity mob) || !(target instanceof PlayerEntity player)) return false;
        if (player.isSpectator() || player.getAbilities().creativeMode) return false;
        if (!(player instanceof MorphHolder holder)) return false;

        MorphState.Kind kind = holder.cataclysm$getMorph().kind();
        if (kind != MorphState.Kind.ENTITY && kind != MorphState.Kind.BLOCK) return false;

        // Except while a mob is deciding what to run away from — see beginFear. Fear and hunting
        // ask vanilla the same question through the same predicate, and the answer has to differ.
        if (fearScope) return false;

        // A costume hides you from a mob that has not met you. It does not hide you from one you have
        // just hit, and it does not un-hit you: a mob whose attacker is this player, or which is
        // already fighting them, can see them perfectly well.
        //
        // This was wrong in the first build and wrong for a reason worth writing down. Revenge looked
        // safe because it uses its own target predicate — but `RevengeGoal.VALID_AVOIDABLES` is
        // `createAttackable()`, and an attackable predicate is exactly the kind that consults
        // `canTarget`. So the block reached revenge after all and a mob you punched stood there
        // taking it. Checked in the compiled goal this time, not assumed.
        return mob.getAttacker() != player && mob.getTarget() != player;
    }

    /**
     * Throws {@code target} the way the attacker's form throws people, if its form throws people.
     *
     * <p>Copying a mob's damage number is only half of copying its attack. The two heavy hitters in
     * vanilla both do something to the target's <em>position</em>, and that arc is most of what the
     * attack is to whoever is on the end of it:</p>
     *
     * <ul>
     *   <li><b>Iron golem</b> — straight up, {@code 0.4}, scaled down by the target's knockback
     *       resistance, so armour that shrugs off a push shrugs off this too.</li>
     *   <li><b>Ravager</b> — away, hard, and only barely upward. It divides by the <em>squared</em>
     *       distance with a floor of a thousandth, which is why a ravager that catches you at point
     *       blank sends you over the treeline. That is not a bug being copied by accident; it is the
     *       ravager, and reproducing it faithfully is the point.</li>
     * </ul>
     *
     * <p>Both numbers are vanilla's own, out of the two {@code tryAttack} methods. Nothing was tuned.
     * {@code velocityModified} is what actually sends it — a player who is not told about their own
     * velocity simply corrects the server back.</p>
     */
    public static void strike(Entity attacker, LivingEntity target) {
        if (!(attacker instanceof PlayerEntity player) || attacker == target || !target.isAlive()) {
            return;
        }

        if (MorphTraits.has(player, MorphTraits.Trait.SLAM)) {
            double resistance = target.getAttributeValue(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE);
            double lift = SLAM_LIFT * Math.max(0.0D, 1.0D - resistance);
            if (lift <= 0.0D) return;

            target.setVelocity(target.getVelocity().add(0.0D, lift, 0.0D));
            target.velocityModified = true;
            return;
        }

        if (MorphTraits.has(player, MorphTraits.Trait.BATTER)) {
            double dx = target.getX() - player.getX();
            double dz = target.getZ() - player.getZ();
            double spread = Math.max(dx * dx + dz * dz, BATTER_MIN_SPREAD);

            target.addVelocity(dx / spread * BATTER_PUSH, BATTER_LIFT, dz / spread * BATTER_PUSH);
            target.velocityModified = true;
        }
    }

    /** Vanilla's own, from {@code IronGolemEntity#tryAttack}. */
    private static final double SLAM_LIFT = 0.4D;

    /** Vanilla's own, from {@code RavagerEntity#knockBack}. */
    private static final double BATTER_MIN_SPREAD = 0.001D;
    private static final double BATTER_PUSH = 4.0D;
    private static final double BATTER_LIFT = 0.2D;

    /**
     * The players inside {@code box} who are currently wearing something of class {@code feared}.
     *
     * <p>Empty for the overwhelming majority of calls, and cheap when it is: one pass over the world's
     * player list and a cached lookup each. The form's class comes from the profile rather than from
     * the registry, because an {@link net.minecraft.entity.EntityType} does not know what it builds —
     * the class is read off the probe once, when the type is first classified.</p>
     */
    public static List<PlayerEntity> wearing(World world, Class<?> feared, Box box) {
        List<PlayerEntity> found = null;

        for (PlayerEntity player : world.getPlayers()) {
            if (player.isSpectator() || !player.isAlive() || !box.intersects(player.getBoundingBox())) {
                continue;
            }

            Class<?> form = MorphTraits.profileOf(player).formClass();
            if (form == null || !feared.isAssignableFrom(form)) continue;

            if (found == null) found = new ArrayList<>(1);
            found.add(player);
        }

        return found == null ? List.of() : found;
    }
}
