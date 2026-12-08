package parzival.cataclysm.character.build.domain.base.piglin;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityGroup;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.brain.Brain;
import net.minecraft.entity.ai.brain.MemoryModuleType;
import net.minecraft.entity.boss.WitherEntity;
import net.minecraft.entity.mob.AbstractPiglinEntity;
import net.minecraft.entity.mob.BlazeEntity;
import net.minecraft.entity.mob.GhastEntity;
import net.minecraft.entity.mob.HoglinEntity;
import net.minecraft.entity.mob.MagmaCubeEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Box;

import java.util.Optional;
import java.util.function.Predicate;

/**
 * The Piglin Aura ability for Ace's character — the Nether equivalent of
 * {@code PillagerAura}.
 *
 * <h2>What it pacifies</h2>
 * <p>Piglins, Piglin Brutes, Hoglins, Blazes, Magma Cubes, Ghasts, and every undead
 * mob (Zombified Piglins, Skeletons, Wither Skeletons, Zombies, Husks, Drowned,
 * Strays, etc. — anything with {@link EntityGroup#UNDEAD}) refuse to attack a
 * protected player. The Wither itself is explicitly excluded — it keeps fighting
 * regardless.</p>
 *
 * <h2>Why there's a mixin behind this</h2>
 * <p>Clearing {@code MobEntity#getTarget()} and the Brain's {@code ATTACK_TARGET}
 * memory every tick isn't enough on its own: vanilla AI re-evaluates targets from
 * scratch on its own schedule, so the protected player keeps getting re-acquired
 * and then un-acquired in a loop — which still produces a visible swing/shot most
 * cycles and, for Piglins, replays their "became hostile" sound on every
 * re-acquisition. {@code LivingEntityCanTargetMixin} stops the loop at the root by
 * making {@link #blocksTargeting} consulted from {@code LivingEntity#canTarget}
 * itself, so pacified mobs never select the player as a target in the first place.
 * The per-tick clearing here remains as a harmless backstop.</p>
 */
public final class PiglinAura {

    private static final double PACIFY_RADIUS = 32.0D;

    /**
     * How often the backstop scan runs, in ticks.
     *
     * <p>{@code LivingEntityCanTargetMixin} is what actually stops these mobs acquiring
     * a protected player, and {@code ALLOW_DAMAGE} cancels anything that slips through,
     * so this pass is the third line of defence — per-tick was far more than it needed.</p>
     */
    private static final int PACIFY_INTERVAL_TICKS = 5;

    private static Predicate<ServerPlayerEntity> protectedCheck = p -> false;
    private static boolean registered = false;

    private PiglinAura() {}

    /**
     * Wires the global Fabric events that back this ability.
     *
     * @param protectedCheck returns true for any player protected by the aura
     */
    public static void register(Predicate<ServerPlayerEntity> protectedCheck) {
        PiglinAura.protectedCheck = protectedCheck;

        if (registered) return;
        registered = true;

        // Block incoming damage from pacified Nether/undead mobs to any protected player
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (!(entity instanceof ServerPlayerEntity player)) return true;
            if (!isProtected(player)) return true;

            Entity directSource = source.getSource();
            Entity attacker     = source.getAttacker();

            return !isPacifiedAlly(directSource) && !isPacifiedAlly(attacker);
        });

        // Proactively clear pacified-mob targeting toward protected players each server tick
        ServerTickEvents.START_SERVER_TICK.register(PiglinAura::tickAllProtectedPlayers);
    }

    private static void tickAllProtectedPlayers(MinecraftServer server) {
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            // Player ages differ, so this staggers players across ticks rather than
            // scanning every one of them on the same tick.
            if (player.age % PACIFY_INTERVAL_TICKS != 0) continue;
            if (isProtected(player)) {
                pacifyNearby(player);
            }
        }
    }

    private static void pacifyNearby(ServerPlayerEntity player) {
        Box searchBox = player.getBoundingBox().expand(PACIFY_RADIUS);

        for (MobEntity mob : player.getServerWorld()
                .getEntitiesByClass(MobEntity.class, searchBox, PiglinAura::isPacifiedAlly)) {
            pacifyMobAgainstPlayer(mob, player);
        }
    }

    /**
     * Clears a pacified mob's aggro toward the protected player entirely.
     * Unlike {@code PillagerAura}, there's no legitimate Nether-side threat to
     * redirect onto, so the mob simply stops being hostile.
     *
     * <p>Brain-driven mobs (Piglins, Piglin Brutes, Hoglins) track their attack
     * target in a {@code Brain} memory independent of {@link MobEntity#getTarget()}.
     * Clearing only the latter leaves the brain's own attack behavior free to keep
     * swinging or firing crossbow bolts, so the {@code ATTACK_TARGET} memory has to
     * be forgotten too.</p>
     */
    private static void pacifyMobAgainstPlayer(MobEntity mob, ServerPlayerEntity player) {
        if (mob.getAttacker() == player) {
            mob.setAttacker(null);
        }

        if (mob.getTarget() == player) {
            mob.clearActiveItem();
            mob.setTarget(null);
            mob.setAttacking(false);
            mob.getNavigation().stop();
        }

        Brain<?> brain = mob.getBrain();
        if (!brain.hasMemoryModule(MemoryModuleType.ATTACK_TARGET)) return;

        Optional<LivingEntity> attackTarget = brain.getOptionalMemory(MemoryModuleType.ATTACK_TARGET);
        if (attackTarget != null && attackTarget.filter(target -> target == player).isPresent()) {
            brain.forget(MemoryModuleType.ATTACK_TARGET);
        }
    }

    private static boolean isProtected(ServerPlayerEntity player) {
        return protectedCheck.test(player);
    }

    /**
     * True for any mob this aura pacifies: Piglins/Piglin Brutes, Hoglins, Blazes,
     * Magma Cubes, Ghasts, and every undead mob — except the Wither, which is
     * never pacified.
     *
     * <p>Never a player. Bewitchment reports a vampire <em>player</em> as
     * {@code EntityGroup.UNDEAD}, human form included, and without this check the
     * damage gate in {@link #register} cancelled every blow any vampire player
     * struck at Ace — Scott's included.</p>
     */
    private static boolean isPacifiedAlly(Entity entity) {
        if (entity instanceof WitherEntity || entity instanceof PlayerEntity) return false;

        return entity instanceof AbstractPiglinEntity
                || entity instanceof HoglinEntity
                || entity instanceof BlazeEntity
                || entity instanceof MagmaCubeEntity
                || entity instanceof GhastEntity
                || (entity instanceof LivingEntity living && living.getGroup() == EntityGroup.UNDEAD);
    }

    /**
     * Called from {@code LivingEntityCanTargetMixin}: true if {@code attacker}
     * should be prevented from ever targeting {@code target} because it's a
     * pacified Nether mob and {@code target} is a protected player.
     */
    public static boolean blocksTargeting(LivingEntity attacker, LivingEntity target) {
        return target instanceof ServerPlayerEntity player
                && isProtected(player)
                && isPacifiedAlly(attacker);
    }
}
