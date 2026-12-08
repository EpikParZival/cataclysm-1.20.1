package parzival.cataclysm.character.build.domain.overlay.vampire;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.HungerManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import parzival.cataclysm.compat.BewitchmentCompat;
import parzival.cataclysm.config.CataclysmPowersConfig;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Scott's blood, as agreed with his player: <b>blood is a boost, not a life-support.</b>
 *
 * <h2>Why</h2>
 * <p>Under plain Bewitchment a vampire's blood is spent to stay alive. Its only healing is paid for from the
 * hunger bar, which is refilled from blood; a killing blow is soaked up one blood per point of damage; and at
 * zero blood the vampire starves. In a fight that emptied Scott's blood in seconds and left him starving
 * after — "not how real vampires work". The deal: healing costs nothing, and blood instead gives a boost
 * that is simply gone when the blood is.</p>
 *
 * <h2>What changes, for Scott only, and only while he is a Bewitchment vampire</h2>
 * <ul>
 *   <li><b>Healing is free.</b> One point every {@code scottRegenSeconds} (2 s — Bewitchment's own pace),
 *       blood or no blood. Bewitchment's paid healing is switched off through its {@code AllowVampireHeal}
 *       event.</li>
 *   <li><b>No hunger.</b> The bar is kept full (Bewitchment hides it from a vampire anyway), so an empty
 *       vein no longer means starving, and sprinting is never lost.</li>
 *   <li><b>No death ward.</b> Blood is no longer burned to survive a killing blow
 *       ({@code BewitchmentBloodWardMixin}). A fight costs health, like anyone else's.</li>
 *   <li><b>The boost</b>, while there is any blood: healing twice as fast ({@code scottBoostRegenSeconds}),
 *       +2 attack damage, +10% speed. It burns one blood every 30 s; bat form burns one every 2 s. Empty,
 *       the boost is gone and bat form ends — Bewitchment's own rule.</li>
 * </ul>
 *
 * <p>Every number is in {@code config/cataclysm/powers.json} and read live, and {@code scott.grand_vampire_blood}
 * switches the whole of it off, which gives Scott plain Bewitchment blood back.</p>
 */
public final class GrandVampireBlood {

    private static final UUID BOOST_DAMAGE_ID = UUID.fromString("5c0a7f52-3a91-4c5e-9f0e-6d1b2b7e9a31");
    private static final UUID BOOST_SPEED_ID = UUID.fromString("a3f1e2d4-8b6c-4f7a-b5e9-2c4d6e8f0a13");
    private static final String BOOST_NAME = "Grand vampire blood";

    private static final int FULL_FOOD = 20;
    private static final float KEPT_SATURATION = 5.0F;

    private static Predicate<ServerPlayerEntity> scottCheck = player -> false;
    private static boolean registered;

    private static final Map<UUID, Burn> BURNS = new HashMap<>();

    /** Ticks towards the next point of blood each thing costs, and whether the boost was on last tick. */
    private static final class Burn {
        int boostTicks;
        int batTicks;
        Boolean boosting;
    }

    private GrandVampireBlood() {
    }

    public static void register(Predicate<ServerPlayerEntity> scott) {
        scottCheck = scott;
        if (registered) return;
        registered = true;

        if (BewitchmentCompat.present()) {
            BewitchmentCompat.stopPaidHealing(GrandVampireBlood::healsForFree);
        }

        // The boost's modifiers are temporary, so a relog clears them; this clears them the moment Scott's
        // book stops ticking instead — a character switch, the power switched off, a cure.
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                if (hasBoost(player) && !appliesTo(player)) removeBoost(player);
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> BURNS.remove(handler.player.getUuid()));
    }

    /** Scott, a Bewitchment vampire, with the rework switched on. Also asked by {@code BewitchmentBloodWardMixin}. */
    public static boolean appliesTo(ServerPlayerEntity player) {
        return scottCheck.test(player)
                && BewitchmentCompat.present()
                && CataclysmPowersConfig.isEnabled(CataclysmPowersConfig.Keys.SCOTT_GRAND_VAMPIRE_BLOOD)
                && BewitchmentCompat.isVampire(player);
    }

    private static boolean healsForFree(PlayerEntity player) {
        return player instanceof ServerPlayerEntity serverPlayer && appliesTo(serverPlayer);
    }

    public static void tick(ServerPlayerEntity player) {
        if (!appliesTo(player)) {
            BURNS.remove(player.getUuid());
            return;
        }

        CataclysmPowersConfig config = CataclysmPowersConfig.get();
        Burn burn = BURNS.computeIfAbsent(player.getUuid(), ignored -> new Burn());

        keepFed(player);

        boolean boosting = BewitchmentCompat.getBlood(player) > 0;
        if (boosting) {
            int every = ticks(config.scottBoostBurnSeconds);
            if (every > 0 && ++burn.boostTicks >= every) {
                burn.boostTicks = 0;
                BewitchmentCompat.drainBlood(player, 1);
            }
        }
        if (BewitchmentCompat.isInBatForm(player)) {
            int every = ticks(config.scottBatFormBurnSeconds);
            if (every > 0 && ++burn.batTicks >= every) {
                burn.batTicks = 0;
                BewitchmentCompat.drainBlood(player, 1);
            }
        }
        boosting = BewitchmentCompat.getBlood(player) > 0;

        int healEvery = Math.max(1, ticks(boosting ? config.scottBoostRegenSeconds : config.scottRegenSeconds));
        if (player.age % healEvery == 0 && player.isAlive() && player.getHealth() < player.getMaxHealth()) {
            player.heal(1.0F);
        }

        setModifier(player, EntityAttributes.GENERIC_ATTACK_DAMAGE, BOOST_DAMAGE_ID,
                boosting ? config.scottBoostAttackDamage : 0.0D, EntityAttributeModifier.Operation.ADDITION);
        setModifier(player, EntityAttributes.GENERIC_MOVEMENT_SPEED, BOOST_SPEED_ID,
                boosting ? config.scottBoostSpeedPercent / 100.0D : 0.0D, EntityAttributeModifier.Operation.MULTIPLY_TOTAL);

        if (burn.boosting != null && burn.boosting != boosting) {
            player.sendMessage(boosting
                    ? Text.literal("Fresh blood surges through you.").formatted(Formatting.DARK_RED)
                    : Text.literal("Your blood runs dry, and the surge fades.").formatted(Formatting.GRAY), true);
        }
        burn.boosting = boosting;
    }

    /**
     * Bewitchment empties a bloodless vampire's hunger bar every tick and feeds a hungry one from its blood.
     * Keeping the bar full makes both moot: nothing to starve, nothing to refill.
     */
    private static void keepFed(ServerPlayerEntity player) {
        HungerManager hunger = player.getHungerManager();
        if (hunger.getFoodLevel() < FULL_FOOD) hunger.setFoodLevel(FULL_FOOD);
        if (hunger.getSaturationLevel() < KEPT_SATURATION) hunger.setSaturationLevel(KEPT_SATURATION);
        hunger.setExhaustion(0.0F);
    }

    private static int ticks(double seconds) {
        return (int) Math.round(seconds * 20.0D);
    }

    private static void setModifier(ServerPlayerEntity player, EntityAttribute attribute, UUID id, double value,
                                    EntityAttributeModifier.Operation operation) {
        EntityAttributeInstance instance = player.getAttributeInstance(attribute);
        if (instance == null) return;

        EntityAttributeModifier current = instance.getModifier(id);
        if (value == 0.0D) {
            if (current != null) instance.removeModifier(id);
            return;
        }
        if (current != null && current.getValue() == value && current.getOperation() == operation) return;

        if (current != null) instance.removeModifier(id);
        instance.addTemporaryModifier(new EntityAttributeModifier(id, BOOST_NAME, value, operation));
    }

    private static boolean hasBoost(ServerPlayerEntity player) {
        EntityAttributeInstance damage = player.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE);
        EntityAttributeInstance speed = player.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        return (damage != null && damage.getModifier(BOOST_DAMAGE_ID) != null)
                || (speed != null && speed.getModifier(BOOST_SPEED_ID) != null);
    }

    private static void removeBoost(ServerPlayerEntity player) {
        EntityAttributeInstance damage = player.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE);
        if (damage != null) damage.tryRemoveModifier(BOOST_DAMAGE_ID);
        EntityAttributeInstance speed = player.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        if (speed != null) speed.tryRemoveModifier(BOOST_SPEED_ID);
    }
}
