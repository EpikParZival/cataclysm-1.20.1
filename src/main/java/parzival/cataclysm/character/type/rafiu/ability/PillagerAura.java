package parzival.cataclysm.character.type.rafiu.ability;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.VexEntity;
import net.minecraft.entity.passive.IronGolemEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.village.Merchant;
import net.minecraft.village.TradeOffer;
import net.minecraft.village.TradeOfferList;
import parzival.cataclysm.character.CharacterSpellBookRegistry;
import parzival.cataclysm.entity.kingsraidentity.RoyalSiegeMob;

public final class PillagerAura {
    private static final double PACIFY_RADIUS = 48.0D;
    private static final double GOLEM_ANGER_RADIUS = 48.0D;
    private static final int GOLEM_ANGER_TICKS = 600;
    private static final int TRADE_SURCHARGE = 48;

    private PillagerAura() {
    }

    public static void register() {
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (!(entity instanceof ServerPlayerEntity player)) {
                return true;
            }

            if (!isRafiu(player)) {
                return true;
            }

            Entity attacker = source.getAttacker();
            Entity sourceEntity = source.getSource();

            return !isRaidAlly(attacker) && !isRaidAlly(sourceEntity);
        });
    }

    public static void tick(ServerPlayerEntity player) {
        pacifyNearbyRaidMobs(player);
        enrageNearbyIronGolems(player);
    }

    public static void onUseEntity(ServerPlayerEntity player, Entity entity) {
        if (entity instanceof Merchant merchant) {
            applyTradePenalty(merchant);
        }
    }

    private static void pacifyNearbyRaidMobs(ServerPlayerEntity player) {
        Box box = player.getBoundingBox().expand(PACIFY_RADIUS);

        for (MobEntity mob : player.getServerWorld().getEntitiesByClass(MobEntity.class, box, PillagerAura::isRaidAllyMob)) {
            if (mob.getTarget() == player) {
                mob.setTarget(null);
                mob.setAttacking(false);
            }

            if (mob.getAttacker() == player) {
                mob.setAttacker(null);
            }
        }
    }

    private static void enrageNearbyIronGolems(ServerPlayerEntity player) {
        Box box = player.getBoundingBox().expand(GOLEM_ANGER_RADIUS);

        for (IronGolemEntity golem : player.getServerWorld().getEntitiesByClass(IronGolemEntity.class, box, golem -> true)) {
            golem.setTarget(player);
            golem.setAngryAt(player.getUuid());

            if (golem.getAngerTime() < GOLEM_ANGER_TICKS) {
                golem.setAngerTime(GOLEM_ANGER_TICKS);
            }
        }
    }

    private static void applyTradePenalty(Merchant merchant) {
        TradeOfferList offers = merchant.getOffers();

        for (TradeOffer offer : offers) {
            if (offer.getSpecialPrice() < TRADE_SURCHARGE) {
                offer.setSpecialPrice(TRADE_SURCHARGE);
            }
        }
    }

    private static boolean isRafiu(ServerPlayerEntity player) {
        return CharacterSpellBookRegistry.getBookKey(player.getUuid())
                .filter("rafiu"::equals)
                .isPresent();
    }

    private static boolean isRaidAllyMob(MobEntity mob) {
        return mob instanceof RaiderEntity
                || mob instanceof VexEntity
                || mob instanceof RoyalSiegeMob;
    }

    private static boolean isRaidAlly(Entity entity) {
        return entity instanceof RaiderEntity
                || entity instanceof VexEntity
                || entity instanceof RoyalSiegeMob;
    }
}