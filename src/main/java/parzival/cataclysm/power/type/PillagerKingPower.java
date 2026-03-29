package parzival.cataclysm.power.type;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Box;
import parzival.cataclysm.index.CataclysmItems;
import parzival.cataclysm.power.Power;
import parzival.cataclysm.power.PowerAccess;
import parzival.cataclysm.power.PowerIds;

import java.util.List;

public final class PillagerKingPower extends Power {
    public static final PillagerKingPower INSTANCE = new PillagerKingPower();

    private static final double PACIFY_RADIUS = 32.0D;
    private static final String GRANTED_TAG = "CataclysmGrantedByPillagerKing";

    private PillagerKingPower() {
        super(PowerIds.PILLAGER_KING, "King of Pillagers");
    }

    @Override
    public boolean canUse(PlayerEntity player) {
        return PowerAccess.canUsePillagerKingPowers(player);
    }

    public static void register() {
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (!(entity instanceof ServerPlayerEntity player)) {
                return true;
            }

            if (!PowerAccess.canUsePillagerKingPowers(player)) {
                return true;
            }

            Entity attacker = source.getAttacker();
            return !(attacker instanceof RaiderEntity);
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                if (PowerAccess.isPillagerKing(player)) {
                    ensureGrantedItem(
                            player,
                            CataclysmItems.PILLAGER_RAID_HORN,
                            Text.literal("Raid Horn").formatted(Formatting.GOLD),
                            1
                    );
                }

                if (PowerAccess.canUsePillagerKingPowers(player)) {
                    pacifyNearbyRaiders(player);
                }
            }
        });
    }

    private static void pacifyNearbyRaiders(ServerPlayerEntity player) {
        Box box = player.getBoundingBox().expand(PACIFY_RADIUS);
        List<RaiderEntity> raiders = player.getServerWorld().getEntitiesByClass(
                RaiderEntity.class,
                box,
                raider -> true
        );

        for (RaiderEntity raider : raiders) {
            if (raider.getTarget() == player) {
                raider.setTarget(null);
            }

            if (raider.getAttacker() == player) {
                raider.setAttacker(null);
            }
        }
    }

    private static void ensureGrantedItem(ServerPlayerEntity player, Item item, Text customName, int count) {
        if (hasGrantedItem(player, item)) {
            return;
        }

        ItemStack stack = new ItemStack(item, count);
        stack.setCustomName(customName);

        NbtCompound nbt = stack.getOrCreateNbt();
        nbt.putBoolean(GRANTED_TAG, true);

        player.giveItemStack(stack);
        player.playerScreenHandler.sendContentUpdates();
    }

    private static boolean hasGrantedItem(ServerPlayerEntity player, Item item) {
        for (int i = 0; i < player.getInventory().size(); i++) {
            ItemStack stack = player.getInventory().getStack(i);
            if (isGrantedStackOf(stack, item)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isGrantedStackOf(ItemStack stack, Item item) {
        if (stack.isEmpty() || stack.getItem() != item) {
            return false;
        }

        if (!stack.hasNbt()) {
            return false;
        }

        return stack.getNbt().getBoolean(GRANTED_TAG);
    }

    public static boolean canCastHornSpells(ServerPlayerEntity player) {
        return PowerAccess.canUsePillagerKingPowers(player);
    }
}