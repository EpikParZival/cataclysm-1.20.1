package parzival.cataclysm.character.build.domain.overlay.vampire;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.brain.Brain;
import net.minecraft.entity.ai.brain.MemoryModuleType;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.config.CataclysmPowersConfig;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * The undead leave Scott alone — until he picks a fight with one of them.
 *
 * <h2>Who</h2>
 * <p>Every mob whose group is {@code UNDEAD}: zombies and every kind of them, skeletons and strays and
 * wither skeletons, phantoms, drowned, zombified piglins, zoglins, the Wither, and anything a mod adds to
 * the group. Players are never counted, although Bewitchment reports its vampires — Scott included — as
 * undead too.</p>
 *
 * <h2>Picking a fight</h2>
 * <p>When Scott hurts an undead mob, <b>that mob and only that mob</b> may fight back, for
 * {@value #PROVOCATION_SECONDS} seconds after the last blow either of them landed. Nothing it calls for
 * help joins in: a zombie's reinforcements, a zombified piglin's horde and group revenge all hand their
 * target over through {@code MobEntity#setTarget}, and that refuses Scott for every mob he has not hurt
 * himself — the opposite of piglins, where one blow turns the pack.</p>
 *
 * <h2>How it holds</h2>
 * <ul>
 *   <li>{@code LivingEntityUndeadAuraTargetMixin} — {@code canTarget} says no. That is what every target
 *       goal, brain sensor and "keep chasing" check asks, so the mob never chooses him and lets go the
 *       moment a provocation runs out. The same root fix as Ace's aura.</li>
 *   <li>{@code MobEntityUndeadAuraSetTargetMixin} — {@code setTarget} refuses him, for the paths that hand
 *       a mob its target directly.</li>
 *   <li>A backstop here clears any undead still locked on to him, and a melee blow from an undead he never
 *       provoked is cancelled.</li>
 * </ul>
 *
 * <p>A stray arrow or a Wither skull aimed at someone else can still hit him: the aura stops them attacking
 * <em>him</em>, it does not make him untouchable.</p>
 */
public final class UndeadAura {

    private static final int PROVOCATION_SECONDS = 30;
    private static final int PROVOCATION_TICKS = PROVOCATION_SECONDS * 20;
    private static final double BACKSTOP_RADIUS = 32.0D;
    private static final int BACKSTOP_INTERVAL_TICKS = 10;
    private static final int PRUNE_INTERVAL_TICKS = 20 * 30;

    private static Predicate<ServerPlayerEntity> protectedCheck = player -> false;
    private static boolean registered;

    /** Mob → (player it may fight → server tick the provocation ends). Server thread only. */
    private static final Map<UUID, Map<UUID, Integer>> PROVOKED = new HashMap<>();

    private UndeadAura() {
    }

    public static void register(Predicate<ServerPlayerEntity> protectedPlayer) {
        protectedCheck = protectedPlayer;
        if (registered) return;
        registered = true;

        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            Entity attacker = source.getAttacker();

            // Scott hurting an undead: that one may answer.
            if (attacker instanceof ServerPlayerEntity player && isAuraUndead(entity) && isProtected(player)) {
                provoke((MobEntity) entity, player);
                return true;
            }

            // An undead hurting Scott.
            if (entity instanceof ServerPlayerEntity player && isAuraUndead(attacker) && isProtected(player)) {
                MobEntity mob = (MobEntity) attacker;
                if (isProvoked(mob, player)) {
                    provoke(mob, player);  // the fight is still on
                    return true;
                }
                // A blow struck by the mob's own hand, at a player it was never allowed to choose.
                return source.getSource() != attacker;
            }
            return true;
        });

        ServerTickEvents.END_SERVER_TICK.register(UndeadAura::tick);
    }

    /** Called from both targeting mixins. */
    public static boolean blocksTargeting(LivingEntity attacker, LivingEntity target) {
        return target instanceof ServerPlayerEntity player
                && isAuraUndead(attacker)
                && isProtected(player)
                && !isProvoked((MobEntity) attacker, player);
    }

    private static boolean isAuraUndead(Entity entity) {
        return entity instanceof MobEntity mob && mob.isUndead();
    }

    private static boolean isProtected(ServerPlayerEntity player) {
        return protectedCheck.test(player)
                && CataclysmPowersConfig.isEnabled(CataclysmPowersConfig.Keys.SCOTT_UNDEAD_AURA);
    }

    private static void provoke(MobEntity mob, ServerPlayerEntity player) {
        PROVOKED.computeIfAbsent(mob.getUuid(), ignored -> new HashMap<>())
                .put(player.getUuid(), player.server.getTicks() + PROVOCATION_TICKS);
    }

    private static boolean isProvoked(MobEntity mob, ServerPlayerEntity player) {
        Map<UUID, Integer> grudges = PROVOKED.get(mob.getUuid());
        if (grudges == null) return false;
        Integer until = grudges.get(player.getUuid());
        return until != null && player.server.getTicks() < until;
    }

    private static void tick(MinecraftServer server) {
        int now = server.getTicks();
        if (now % PRUNE_INTERVAL_TICKS == 0) {
            for (Iterator<Map<UUID, Integer>> it = PROVOKED.values().iterator(); it.hasNext(); ) {
                Map<UUID, Integer> grudges = it.next();
                grudges.values().removeIf(until -> until <= now);
                if (grudges.isEmpty()) it.remove();
            }
        }

        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            // Staggered by player age, like Ace's aura.
            if (player.age % BACKSTOP_INTERVAL_TICKS != 0 || !isProtected(player)) continue;

            for (MobEntity mob : player.getServerWorld().getEntitiesByClass(MobEntity.class,
                    player.getBoundingBox().expand(BACKSTOP_RADIUS), UndeadAura::isAuraUndead)) {
                if (!isProvoked(mob, player)) letGo(mob, player);
            }
        }
    }

    /** Clears a mob's hold on the player — goal target, revenge target and brain memory alike. */
    private static void letGo(MobEntity mob, ServerPlayerEntity player) {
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
}
