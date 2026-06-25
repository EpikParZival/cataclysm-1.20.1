package parzival.cataclysm.character.type.rafiu.ability;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.VexEntity;
import net.minecraft.entity.passive.IronGolemEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.village.Merchant;
import net.minecraft.village.TradeOffer;
import net.minecraft.village.TradeOfferList;
import parzival.cataclysm.character.type.rafiu.pillager_king.entity.RoyalSiegeMob;

import java.util.function.Predicate;

/**
 * The Pillager Aura ability for Rafiu's character.
 *
 * <h2>Design contract</h2>
 * <p>This class is intentionally blind to Pillager Plus internals. It only knows
 * about two predicates injected by {@link parzival.cataclysm.character.type.rafiu.RafiuCharacter}:</p>
 * <ul>
 *   <li><b>auraOwnerCheck</b> — is this player the aura's owner (Rafiu herself)?
 *       Governs Iron Golem aggro and merchant trade penalties.</li>
 *   <li><b>protectedPlayerCheck</b> — is this player protected by the aura?
 *       Governs damage cancellation and mob-pacification for the full protected group.</li>
 * </ul>
 *
 * <h2>What the aura does</h2>
 * <ul>
 *   <li>Cancels damage to any protected player from raid mobs (Raiders, Vexes,
 *       {@link RoyalSiegeMob}s).</li>
 *   <li>Preemptively clears raid-mob targeting toward protected players each tick,
 *       redirecting aggro to the nearest Iron Golem or clearing it entirely.</li>
 *   <li>Enrages nearby Iron Golems against the aura <em>owner</em> (not against
 *       protected guests — they are innocent bystanders).</li>
 *   <li>Applies a price surcharge when the aura owner trades with a villager merchant.</li>
 * </ul>
 */
public final class PillagerAura {

    // -------------------------------------------------------------------------
    // Tuning constants
    // -------------------------------------------------------------------------

    /** Radius in which raid mobs are pacified toward protected players. */
    private static final double PACIFY_RADIUS = 96.0D;

    /** Radius in which Iron Golems are angered at the aura owner. */
    private static final double GOLEM_ANGER_RADIUS = 48.0D;

    /** Radius searched when looking for an Iron Golem to re-target a redirected mob. */
    private static final double RETARGET_RADIUS = 48.0D;

    /** How long (in ticks) golems stay angry at the aura owner. Re-applied each tick. */
    private static final int GOLEM_ANGER_TICKS = 600;

    /** Extra price penalty added to villager trades when Rafiu is the customer. */
    private static final int TRADE_SURCHARGE = 64;

    // -------------------------------------------------------------------------
    // Injected predicates
    // -------------------------------------------------------------------------

    private static Predicate<ServerPlayerEntity> auraOwnerCheck    = p -> false;
    private static Predicate<ServerPlayerEntity> protectedCheck     = p -> false;

    private static boolean registered = false;

    private PillagerAura() {}

    // -------------------------------------------------------------------------
    // Registration — called once from RafiuCharacter.register()
    // -------------------------------------------------------------------------

    /**
     * Wires the global Fabric events that back this ability.
     *
     * <p>The two predicates are supplied by {@code RafiuCharacter} so this class
     * has no direct import of anything from {@code pillager_plus}.</p>
     *
     * @param ownerCheck     returns true for Rafiu's own player
     * @param protectedCheck returns true for any player protected by the aura
     *                       (Rafiu herself + Pillager Plus members)
     */
    public static void register(
            Predicate<ServerPlayerEntity> ownerCheck,
            Predicate<ServerPlayerEntity> protectedCheck
    ) {
        PillagerAura.auraOwnerCheck = ownerCheck;
        PillagerAura.protectedCheck = protectedCheck;

        if (registered) return;
        registered = true;

        // Block incoming damage from raid mobs to any protected player
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (!(entity instanceof ServerPlayerEntity player)) return true;
            if (!isProtected(player)) return true;

            Entity directSource = source.getSource();
            Entity attacker     = source.getAttacker();

            // Cancel if the damage originates from any raid-allied entity
            return !isRaidAlly(directSource) && !isRaidAlly(attacker);
        });

        // Proactively pacify raid mobs targeting any protected player each server tick
        ServerTickEvents.START_SERVER_TICK.register(PillagerAura::tickAllProtectedPlayers);
    }

    // -------------------------------------------------------------------------
    // Per-player tick — called by RafiuCharacter.tick()
    // -------------------------------------------------------------------------

    /**
     * Runs per-tick logic scoped to Rafiu's player specifically.
     * Called only when Rafiu's book is active.
     */
    public static void tick(ServerPlayerEntity player) {
        pacifyNearby(player);
        enrageNearbyGolems(player);
    }

    // -------------------------------------------------------------------------
    // Interaction hook — called by RafiuCharacter.onUseEntity()
    // -------------------------------------------------------------------------

    public static void onUseEntity(ServerPlayerEntity player, Entity entity) {
        if (!isOwner(player)) return;
        if (entity instanceof Merchant merchant) {
            applyTradeSurcharge(merchant);
        }
    }

    // -------------------------------------------------------------------------
    // Server-tick event handler
    // -------------------------------------------------------------------------

    /**
     * Iterates all online players and pacifies raid mobs near any protected player.
     * This covers Pillager Plus members even when Rafiu is offline or in a different
     * dimension, because their protection is backed by persistent world data rather
     * than Rafiu's proximity.
     */
    private static void tickAllProtectedPlayers(MinecraftServer server) {
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (isProtected(player)) {
                pacifyNearby(player);
            }
        }
    }

    // -------------------------------------------------------------------------
    // Mob pacification
    // -------------------------------------------------------------------------

    private static void pacifyNearby(ServerPlayerEntity protectedPlayer) {
        Box searchBox = protectedPlayer.getBoundingBox().expand(PACIFY_RADIUS);

        for (MobEntity mob : protectedPlayer.getServerWorld()
                .getEntitiesByClass(MobEntity.class, searchBox, PillagerAura::isRaidAllyMob)) {
            pacifyMobAgainstPlayer(mob, protectedPlayer);
        }
    }

    /**
     * Clears a raid mob's aggro toward one specific protected player.
     *
     * <p>If the mob was targeting the protected player it is redirected to the
     * nearest Iron Golem (a legitimate threat), or de-aggroed entirely.
     * The mob is still free to fight other non-protected targets.</p>
     */
    private static void pacifyMobAgainstPlayer(MobEntity mob, ServerPlayerEntity protectedPlayer) {
        boolean targetingProtected = mob.getTarget() == protectedPlayer;
        boolean attackedByProtected = mob.getAttacker() == protectedPlayer;

        if (!targetingProtected && !attackedByProtected) return;

        if (attackedByProtected) {
            mob.setAttacker(null);
        }

        if (!targetingProtected) return;

        mob.clearActiveItem();

        LivingEntity replacement = findReplacementThreat(mob, protectedPlayer);
        if (replacement != null) {
            mob.setTarget(replacement);
            mob.setAttacking(true);
            mob.getLookControl().lookAt(replacement);
            mob.getNavigation().startMovingTo(replacement, 1.0D);
        } else {
            mob.setTarget(null);
            mob.setAttacking(false);
            mob.getNavigation().stop();
        }
    }

    /**
     * Finds the nearest valid re-target for a mob that was just pulled off a
     * protected player.
     *
     * <p>Priority: the mob's current attacker (if it is a genuine threat),
     * then the nearest Iron Golem.</p>
     */
    private static LivingEntity findReplacementThreat(MobEntity mob, ServerPlayerEntity protectedPlayer) {
        LivingEntity currentAttacker = mob.getAttacker();
        if (isValidThreat(currentAttacker, protectedPlayer)) {
            return currentAttacker;
        }

        Box searchBox = mob.getBoundingBox().expand(RETARGET_RADIUS);
        IronGolemEntity nearest = null;
        double nearestDist = Double.MAX_VALUE;

        for (IronGolemEntity golem : protectedPlayer.getServerWorld()
                .getEntitiesByClass(IronGolemEntity.class, searchBox, IronGolemEntity::isAlive)) {
            double d = mob.squaredDistanceTo(golem);
            if (d < nearestDist) {
                nearest = golem;
                nearestDist = d;
            }
        }

        return nearest;
    }

    /**
     * A candidate replacement target is valid when it is alive, is not the
     * protected player, is not itself a raid ally, and is not another protected player.
     */
    private static boolean isValidThreat(LivingEntity candidate, ServerPlayerEntity protectedPlayer) {
        if (candidate == null || !candidate.isAlive()) return false;
        if (candidate == protectedPlayer) return false;
        if (isRaidAlly(candidate)) return false;
        if (candidate instanceof ServerPlayerEntity p && isProtected(p)) return false;
        return true;
    }

    // -------------------------------------------------------------------------
    // Golem aggro (aura-owner-only)
    // -------------------------------------------------------------------------

    /**
     * Enrages Iron Golems within range against the aura <em>owner</em> only.
     * Pillager Plus guests do not inherit this penalty — they're just under protection,
     * not themselves posing a threat.
     */
    private static void enrageNearbyGolems(ServerPlayerEntity player) {
        if (!isOwner(player)) return;

        Box searchBox = player.getBoundingBox().expand(GOLEM_ANGER_RADIUS);

        for (IronGolemEntity golem : player.getServerWorld()
                .getEntitiesByClass(IronGolemEntity.class, searchBox, IronGolemEntity::isAlive)) {
            golem.setTarget(player);
            golem.setAngryAt(player.getUuid());

            if (golem.getAngerTime() < GOLEM_ANGER_TICKS) {
                golem.setAngerTime(GOLEM_ANGER_TICKS);
            }
        }
    }

    // -------------------------------------------------------------------------
    // Trade penalty (aura-owner-only)
    // -------------------------------------------------------------------------

    private static void applyTradeSurcharge(Merchant merchant) {
        TradeOfferList offers = merchant.getOffers();
        for (TradeOffer offer : offers) {
            if (offer.getSpecialPrice() < TRADE_SURCHARGE) {
                offer.setSpecialPrice(TRADE_SURCHARGE);
            }
        }
    }

    // -------------------------------------------------------------------------
    // Predicate helpers
    // -------------------------------------------------------------------------

    private static boolean isOwner(ServerPlayerEntity player) {
        return auraOwnerCheck.test(player);
    }

    private static boolean isProtected(ServerPlayerEntity player) {
        return protectedCheck.test(player);
    }

    // -------------------------------------------------------------------------
    // Raid-ally classifiers
    // -------------------------------------------------------------------------

    /**
     * Predicate form of {@link #isRaidAlly(Entity)} — suitable for
     * {@link net.minecraft.world.World#getEntitiesByClass} filters.
     */
    private static boolean isRaidAllyMob(MobEntity mob) {
        return mob instanceof RaiderEntity
                || mob instanceof VexEntity
                || mob instanceof RoyalSiegeMob;
    }

    /**
     * Returns true for any entity that fights on the raid's side.
     * Used for damage-source filtering where the entity may not be a {@link MobEntity}.
     */
    private static boolean isRaidAlly(Entity entity) {
        return entity instanceof RaiderEntity
                || entity instanceof VexEntity
                || entity instanceof RoyalSiegeMob;
    }
}
