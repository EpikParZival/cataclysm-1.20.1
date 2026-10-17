package parzival.cataclysm.compat;

import moriyashiine.bewitchment.api.BewitchmentAPI;
import moriyashiine.bewitchment.api.component.BloodComponent;
import moriyashiine.bewitchment.api.event.AllowVampireBurn;
import moriyashiine.bewitchment.api.event.AllowVampireHeal;
import moriyashiine.bewitchment.common.registry.BWComponents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import parzival.cataclysm.Cataclysm;

import java.util.function.Predicate;

/**
 * Every reference to Bewitchment lives in this file, and nothing calls into it without asking
 * {@link #present()} first — the class loads fine without Bewitchment, its references resolve on first use.
 *
 * <h2>What Bewitchment does to a vampire, read out of the 1.20-10 jar</h2>
 * <ul>
 *   <li><b>Sun</b> — {@code TransformationComponent.serverTick}: in the day, out of rain, under open sky, and
 *       if {@code AllowVampireBurn} agrees, {@code setOnFireFor(8)}.</li>
 *   <li><b>Healing and hunger</b> — same method, every 40 ticks (30 pledged to Lilith) with blood above zero
 *       and {@code AllowVampireHeal} agreeing: heal one point and add 3 exhaustion; and if the hunger bar is
 *       not full, drain one blood into it. Vampires cannot heal from food at all ({@code canFoodHeal} is
 *       false), so this is their only regeneration.</li>
 *   <li><b>No blood</b> — exhaustion {@code Float.MAX_VALUE} every tick, so the hunger bar empties and the
 *       vampire starves; and bat form is forced off.</li>
 *   <li><b>The death ward</b> — {@code BWDamageSources.handleVampireDamage}: a blow that would kill, from
 *       anything that is not silver, a vampire, a werewolf, Smite, or sun, is reduced one point at a time,
 *       <em>one blood per point</em>, until it no longer kills. This is what drained Scott in PvP.</li>
 *   <li><b>Undead</b> — a vampire player's {@code getGroup()} is {@code UNDEAD}, human form included.</li>
 * </ul>
 *
 * <p>A version of Bewitchment that moved any of this would fail here with a {@link LinkageError}; that is
 * caught, logged once, and every answer falls back to "not a vampire", so the worst case is Scott losing his
 * vampire extras rather than the server a tick.</p>
 */
public final class BewitchmentCompat {

    private static final String MOD = "bewitchment";

    private static boolean broken;

    private BewitchmentCompat() {
    }

    public static boolean present() {
        return !broken && FabricLoader.getInstance().isModLoaded(MOD);
    }

    /** The sun does not set anyone alight for whom {@code sunProof} holds. */
    public static void preventSunBurn(Predicate<PlayerEntity> sunProof) {
        try {
            AllowVampireBurn.EVENT.register(player -> !sunProof.test(player));
        } catch (LinkageError error) {
            fail(error);
        }
    }

    /** Bewitchment's blood-paid healing and blood-fed hunger are switched off for anyone {@code freeHealer} holds for. */
    public static void stopPaidHealing(Predicate<PlayerEntity> freeHealer) {
        try {
            AllowVampireHeal.EVENT.register((player, pledgedToLilith) -> !freeHealer.test(player));
        } catch (LinkageError error) {
            fail(error);
        }
    }

    public static boolean isVampire(PlayerEntity player) {
        if (!present()) return false;
        try {
            return BewitchmentAPI.isVampire(player, true);
        } catch (LinkageError error) {
            fail(error);
            return false;
        }
    }

    /** In bat form — Bewitchment's "alternate form" for a vampire. */
    public static boolean isInBatForm(PlayerEntity player) {
        if (!present()) return false;
        try {
            return BewitchmentAPI.isVampire(player, false);
        } catch (LinkageError error) {
            fail(error);
            return false;
        }
    }

    public static int getBlood(LivingEntity entity) {
        if (!present()) return 0;
        try {
            return BWComponents.BLOOD_COMPONENT.maybeGet(entity).map(BloodComponent::getBlood).orElse(0);
        } catch (LinkageError error) {
            fail(error);
            return 0;
        }
    }

    public static void drainBlood(LivingEntity entity, int amount) {
        if (!present()) return;
        try {
            BWComponents.BLOOD_COMPONENT.maybeGet(entity).ifPresent(blood -> blood.drainBlood(amount, false));
        } catch (LinkageError error) {
            fail(error);
        }
    }

    private static void fail(LinkageError error) {
        if (broken) return;
        broken = true;
        Cataclysm.LOGGER.error("[Scott] This Bewitchment does not match the one Cataclysm was built against "
                + "(1.20-10). Scott's vampire extras are off until the two agree.", error);
    }
}
