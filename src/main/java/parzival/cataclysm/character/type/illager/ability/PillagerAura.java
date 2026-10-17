package parzival.cataclysm.character.type.illager.ability;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.ai.brain.MemoryModuleType;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.VexEntity;
import net.minecraft.entity.passive.IronGolemEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.GlobalPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.village.Merchant;
import net.minecraft.village.TradeOffer;
import net.minecraft.village.TradeOfferList;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * The Pillager Aura ability for Rafiu's character.
 *
 * <h2>Design contract</h2>
 * <p>This class is intentionally blind to Pillager Plus internals. It only knows
 * about one predicate injected by {@link parzival.cataclysm.character.type.illager.IllagerCharacter}:</p>
 * <ul>
 *   <li><b>protectedCheck</b> — is this player protected by the aura (Rafiu herself
 *       or any current Pillager Plus member)? Every effect below targets this group.</li>
 * </ul>
 *
 * <h2>What the aura does, for every protected player</h2>
 * <ul>
 *   <li>Cancels damage from raid mobs (Raiders and Vexes).</li>
 *   <li>Preemptively clears raid-mob targeting each tick, redirecting aggro to the
 *       nearest Iron Golem or clearing it entirely.</li>
 *   <li>Enrages nearby Iron Golems against them.</li>
 *   <li>Makes nearby villagers flee — running home if they have one, or just away
 *       if they don't.</li>
 *   <li>Applies a price surcharge whenever they trade with a merchant.</li>
 * </ul>
 */
public final class PillagerAura {

    // -------------------------------------------------------------------------
    // Tuning constants
    // -------------------------------------------------------------------------

    /** Radius in which raid mobs are pacified toward protected players. */
    // 48 rather than 96. The scan is a cube, so a radius is cubed before it is a cost: at 96 this
    // swept 192x192x192 blocks — about 3,500 entity sections — every five ticks, for every protected
    // player. Ace's PiglinAura does the same job at 32. Halving it is an eightfold cut and still
    // reaches three chunks, which is further than a raid mob will ever path from its target.
    private static final double PACIFY_RADIUS = 48.0D;

    /** Radius in which Iron Golems are angered at a protected player. */
    private static final double GOLEM_ANGER_RADIUS = 48.0D;

    /** Radius searched when looking for an Iron Golem to re-target a redirected mob. */
    // Halved with it, and this one matters twice: the golem lookup box is PACIFY + RETARGET, so the
    // pair went from a 288-block cube to a 144-block one — an eightfold cut on the larger of the two.
    private static final double RETARGET_RADIUS = 24.0D;

    /** How long (in ticks) golems stay angry at a protected player. */
    private static final int GOLEM_ANGER_TICKS = 600;

    /**
     * Anger is only topped up once it drops below this. Refreshing a golem that is already
     * mid-chase is what made them twitch, so leave it alone until the timer nearly runs out.
     */
    private static final int GOLEM_ANGER_REFRESH_THRESHOLD = 100;

    /** Extra price penalty added to villager trades when a protected player is the customer. */
    private static final int TRADE_SURCHARGE = 64;

    /** Radius in which villagers flee from a protected player. */
    private static final double VILLAGER_FEAR_RADIUS = 24.0D;

    /** Distance a villager runs when fleeing with no known home to retreat to. */
    private static final double VILLAGER_FLEE_DISTANCE = 10.0D;

    /**
     * How often the aggro-control scan runs, in ticks.
     *
     * <p>Damage from raid allies is cancelled outright by the {@code ALLOW_DAMAGE}
     * handler below, so this pass only governs how mobs <em>behave</em> — it can never
     * open a window in which a protected player actually gets hurt. A quarter-second
     * cadence is imperceptible while cutting the cost of the {@link #PACIFY_RADIUS}
     * entity query by five.</p>
     */
    private static final int PACIFY_INTERVAL_TICKS = 5;

    /**
     * How often golem anger and villager fear are refreshed, in ticks.
     *
     * <p>Both are long-lived states — golem anger lasts {@link #GOLEM_ANGER_TICKS} and a
     * fleeing villager needs many ticks to walk its path — so re-asserting them any
     * faster than this was pure overhead.</p>
     */
    private static final int AMBIENT_INTERVAL_TICKS = 20;

    /** Movement speed used when redirecting a fleeing/homebound villager. */
    private static final double VILLAGER_FLEE_SPEED = 1.0D;

    // -------------------------------------------------------------------------
    // Injected predicates
    // -------------------------------------------------------------------------

    private static Predicate<ServerPlayerEntity> protectedCheck = p -> false;

    private static boolean registered = false;

    /** Players who were protected as of the last server tick — used to detect drop-off. */
    private static final Set<UUID> previouslyProtected = new HashSet<>();

    private PillagerAura() {}

    // -------------------------------------------------------------------------
    // Registration — called once from IllagerCharacter.register()
    // -------------------------------------------------------------------------

    /**
     * Wires the global Fabric events that back this ability.
     *
     * <p>The predicate is supplied by {@code IllagerCharacter} so this class has no
     * direct import of anything from {@code pillager_plus}.</p>
     *
     * @param protectedCheck returns true for any player protected by the aura
     *                       (Rafiu herself + Pillager Plus members)
     */
    public static void register(Predicate<ServerPlayerEntity> protectedCheck) {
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
    // Interaction hook — called by IllagerCharacter.onUseEntity()
    // -------------------------------------------------------------------------

    public static void onUseEntity(ServerPlayerEntity player, Entity entity) {
        if (!isProtected(player)) return;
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
     *
     * <p>Also detects players who just dropped out of the protected group (e.g. a
     * Pillager Plus member removed from the book) and immediately calms any Iron
     * Golems we had previously enraged against them, rather than waiting out the
     * full {@link #GOLEM_ANGER_TICKS} decay.</p>
     */
    private static void tickAllProtectedPlayers(MinecraftServer server) {
        Set<UUID> stillProtected = new HashSet<>();

        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (isProtected(player)) {
                // Membership bookkeeping stays per-tick — it is only a predicate test,
                // and throttling it would let a player slip out of `previouslyProtected`
                // between scans so their drop-off went undetected and their golems
                // stayed angry.
                stillProtected.add(player.getUuid());

                // The entity queries are the expensive part, and the only thing rated.
                // Player ages differ, so this also staggers players across ticks rather
                // than scanning them all on the same one.
                if (player.age % PACIFY_INTERVAL_TICKS == 0) {
                    pacifyNearby(player);
                }
                if (player.age % AMBIENT_INTERVAL_TICKS == 0) {
                    enrageNearbyGolems(player);
                    frightenNearbyVillagers(player);
                }
            } else if (previouslyProtected.contains(player.getUuid())) {
                // One-shot on the transition tick — never throttled, or the drop-off
                // would be missed entirely and the golems would stay angry for the
                // full GOLEM_ANGER_TICKS decay.
                calmNearbyGolems(player);
            }
        }

        previouslyProtected.clear();
        previouslyProtected.addAll(stillProtected);
    }

    // -------------------------------------------------------------------------
    // Mob pacification
    // -------------------------------------------------------------------------

    private static void pacifyNearby(ServerPlayerEntity protectedPlayer) {
        Box searchBox = protectedPlayer.getBoundingBox().expand(PACIFY_RADIUS);

        List<MobEntity> mobs = protectedPlayer.getServerWorld()
                .getEntitiesByClass(MobEntity.class, searchBox, PillagerAura::isRaidAllyMob);
        if (mobs.isEmpty()) return;

        // Shared across every mob in this pass. Golems are only looked up once a mob
        // actually has to be redirected, so a pass where nothing is targeting the
        // player costs nothing extra, and a raid with thirty mobs on her costs one
        // query instead of thirty.
        GolemLookup golems = new GolemLookup(protectedPlayer);

        for (MobEntity mob : mobs) {
            pacifyMobAgainstPlayer(mob, protectedPlayer, golems);
        }
    }

    /**
     * Fetches nearby Iron Golems at most once per pacify pass, and only if something
     * asks for them.
     *
     * <p>The box is centred on the player and sized {@link #PACIFY_RADIUS} +
     * {@link #RETARGET_RADIUS}, which is a superset of the per-mob boxes it replaces:
     * any golem within retarget range of a mob that is itself within pacify range of
     * the player necessarily falls inside it.</p>
     */
    private static final class GolemLookup {
        private final ServerPlayerEntity player;
        private List<IronGolemEntity> golems;

        GolemLookup(ServerPlayerEntity player) {
            this.player = player;
        }

        List<IronGolemEntity> get() {
            if (golems == null) {
                Box box = player.getBoundingBox().expand(PACIFY_RADIUS + RETARGET_RADIUS);
                golems = player.getServerWorld()
                        .getEntitiesByClass(IronGolemEntity.class, box, IronGolemEntity::isAlive);
            }
            return golems;
        }
    }

    /**
     * Clears a raid mob's aggro toward one specific protected player.
     *
     * <p>If the mob was targeting the protected player it is redirected to the
     * nearest Iron Golem (a legitimate threat), or de-aggroed entirely.
     * The mob is still free to fight other non-protected targets.</p>
     */
    private static void pacifyMobAgainstPlayer(MobEntity mob, ServerPlayerEntity protectedPlayer,
                                               GolemLookup golems) {
        boolean targetingProtected = mob.getTarget() == protectedPlayer;
        boolean attackedByProtected = mob.getAttacker() == protectedPlayer;

        if (!targetingProtected && !attackedByProtected) return;

        if (attackedByProtected) {
            mob.setAttacker(null);
        }

        if (!targetingProtected) return;

        mob.clearActiveItem();

        LivingEntity replacement = findReplacementThreat(mob, protectedPlayer, golems);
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
    private static LivingEntity findReplacementThreat(MobEntity mob, ServerPlayerEntity protectedPlayer,
                                                      GolemLookup golems) {
        LivingEntity currentAttacker = mob.getAttacker();
        if (isValidThreat(currentAttacker, protectedPlayer)) {
            return currentAttacker;
        }

        // Range is now a true radius rather than the bounding cube the old per-mob
        // query used, so this is very slightly tighter at the corners — but it still
        // picks the nearest golem, which is all the result is used for.
        double maxDistSq = RETARGET_RADIUS * RETARGET_RADIUS;
        IronGolemEntity nearest = null;
        double nearestDist = Double.MAX_VALUE;

        for (IronGolemEntity golem : golems.get()) {
            double d = mob.squaredDistanceTo(golem);
            if (d <= maxDistSq && d < nearestDist) {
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
    // Golem aggro (whole protected group)
    // -------------------------------------------------------------------------

    /**
     * Enrages Iron Golems within range against any protected player —
     * Rafiu herself and every current Pillager Plus member alike.
     */
    /**
     * Marks the player as someone this golem is angry at, and lets the golem's own
     * {@code ActiveTargetGoal} do the acquiring.
     *
     * <p>The previous version called {@code setTarget(player)} directly and re-asserted the
     * anger on every pass. Both fought the AI. {@code setTarget} bypasses the goal that owns
     * the target, so the goal re-evaluated on its next tick and frequently dropped it — then
     * the next pass forced it back. That start/stop cycle is the twitching: the golem kept
     * restarting its approach instead of committing to one.</p>
     *
     * <p>Iron Golems already have {@code ActiveTargetGoal<PlayerEntity>} gated on
     * {@code shouldAngerAt}, so setting anger alone is enough — the goal picks the player up
     * on its own schedule and holds it properly. Anger is only refreshed when it is actually
     * close to lapsing, so a golem chasing a protected player is left alone in between.</p>
     */
    private static void enrageNearbyGolems(ServerPlayerEntity player) {
        Box searchBox = player.getBoundingBox().expand(GOLEM_ANGER_RADIUS);

        for (IronGolemEntity golem : player.getServerWorld()
                .getEntitiesByClass(IronGolemEntity.class, searchBox, IronGolemEntity::isAlive)) {
            boolean alreadyAngryAtPlayer = player.getUuid().equals(golem.getAngryAt());

            if (!alreadyAngryAtPlayer) {
                golem.setAngryAt(player.getUuid());
                golem.setAngerTime(GOLEM_ANGER_TICKS);
                continue;
            }

            // Already ours — only top the timer up when it is nearly out, so the goal is
            // never disturbed mid-chase.
            if (golem.getAngerTime() < GOLEM_ANGER_REFRESH_THRESHOLD) {
                golem.setAngerTime(GOLEM_ANGER_TICKS);
            }
        }
    }

    /**
     * Immediately clears Iron Golem anger toward a player who just lost protected
     * status, instead of letting the {@link #GOLEM_ANGER_TICKS} timer decay naturally.
     */
    private static void calmNearbyGolems(ServerPlayerEntity player) {
        Box searchBox = player.getBoundingBox().expand(GOLEM_ANGER_RADIUS);

        for (IronGolemEntity golem : player.getServerWorld()
                .getEntitiesByClass(IronGolemEntity.class, searchBox, IronGolemEntity::isAlive)) {
            if (player.getUuid().equals(golem.getAngryAt())) {
                golem.setAngerTime(0);
                golem.setAngryAt(null);
                if (golem.getTarget() == player) {
                    golem.setTarget(null);
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Villager fear (whole protected group)
    // -------------------------------------------------------------------------

    /**
     * Makes villagers flee from any protected player who comes near. A villager
     * with a known home (bed/work site in the same dimension) runs there instead
     * of fleeing blindly — covering the "runs home when Rafiu enters the village"
     * case. A villager with no known home just runs directly away.
     */
    /**
     * Fear needs line of sight. Without it the 24-block radius reached straight through
     * terrain, so villagers sealed in trading halls and breeders — the ones with no way to
     * see anybody — bolted for their beds whenever a protected player walked past outside
     * or underneath. That is what was breaking farms: the villagers were never in danger,
     * they just permanently believed they were.
     *
     * <p>{@code canSee} raycasts eye-to-eye against block collision, so a wall, floor or
     * closed door stops the fear and an open doorway or window gap does not.</p>
     */
    private static void frightenNearbyVillagers(ServerPlayerEntity player) {
        Box searchBox = player.getBoundingBox().expand(VILLAGER_FEAR_RADIUS);

        for (VillagerEntity villager : player.getServerWorld()
                .getEntitiesByClass(VillagerEntity.class, searchBox, VillagerEntity::isAlive)) {
            if (!villager.canSee(player)) continue;
            fleeFromProtectedPlayer(villager, player);
        }
    }

    private static void fleeFromProtectedPlayer(VillagerEntity villager, ServerPlayerEntity threat) {
        // startMovingTo runs a fresh A* search. Issuing one every tick per villager was
        // the single most expensive thing this ability did — and it also fought itself,
        // since restarting the path each tick stopped the villager ever getting far
        // along it. Only path when it has nowhere left to go.
        if (!villager.getNavigation().isIdle()) return;

        Optional<GlobalPos> home = villager.getBrain().getOptionalMemory(MemoryModuleType.HOME);

        if (home.isPresent() && home.get().getDimension() == villager.getWorld().getRegistryKey()) {
            BlockPos homePos = home.get().getPos();
            villager.getNavigation().startMovingTo(
                    homePos.getX() + 0.5, homePos.getY(), homePos.getZ() + 0.5, VILLAGER_FLEE_SPEED);
            return;
        }

        Vec3d away = villager.getPos().subtract(threat.getPos());
        if (away.lengthSquared() < 1.0E-4) {
            away = new Vec3d(1.0D, 0.0D, 0.0D);
        }
        Vec3d fleeTarget = villager.getPos().add(away.normalize().multiply(VILLAGER_FLEE_DISTANCE));
        villager.getNavigation().startMovingTo(fleeTarget.x, fleeTarget.y, fleeTarget.z, VILLAGER_FLEE_SPEED);
    }

    // -------------------------------------------------------------------------
    // Trade penalty (whole protected group)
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

    private static boolean isProtected(ServerPlayerEntity player) {
        return protectedCheck.test(player);
    }

    // -------------------------------------------------------------------------
    // Root-level hooks (called from mixins)
    // -------------------------------------------------------------------------

    /**
     * Called from {@code LivingEntityPillagerTargetMixin}: true when {@code attacker} must
     * never select {@code target} because it is a raid ally and {@code target} is protected.
     *
     * <p>This is what stops the aiming-but-never-firing behaviour. Clearing
     * {@code getTarget()} after the fact leaves the mob free to re-acquire on its next AI
     * pass, so a pillager would raise its crossbow, get pulled off a tick or two later, and
     * start over — a permanent charge/cancel loop that never produces a shot. Blocking at
     * {@code canTarget} means the target is never selected in the first place, so no goal
     * ever starts and there is nothing to visibly cancel.</p>
     */
    public static boolean blocksTargeting(LivingEntity attacker, LivingEntity target) {
        return target instanceof ServerPlayerEntity player
                && isProtected(player)
                && isRaidAlly(attacker);
    }

    /**
     * Called from {@code LivingEntityBadOmenMixin}: true for any player the aura protects.
     *
     * <p>Used to refuse Bad Omen — a Pillager Plus member killing a raid captain should not
     * be able to trigger a raid on themselves, and Rafiu commanding the pillagers least of
     * all.</p>
     */
    public static boolean isPillagerAlly(ServerPlayerEntity player) {
        return isProtected(player);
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
                || mob instanceof VexEntity;
    }

    /**
     * Returns true for any entity that fights on the raid's side.
     * Used for damage-source filtering where the entity may not be a {@link MobEntity}.
     */
    private static boolean isRaidAlly(Entity entity) {
        return entity instanceof RaiderEntity
                || entity instanceof VexEntity;
    }
}
