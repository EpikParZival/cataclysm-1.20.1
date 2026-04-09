package parzival.cataclysm.character.type.rafiu.pillager_king;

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

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class PillagerKingPower {
    private static final double PACIFY_RADIUS = 32.0D;
    private static final String GRANTED_TAG = "CataclysmGrantedByPillagerKing";
    private static final Set<UUID> RAFIU_PLAYERS = ConcurrentHashMap.newKeySet();

    private PillagerKingPower() {
    }

    public static void register() {
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (!(entity instanceof ServerPlayerEntity player)) {
                return true;
            }

            if (!hasAccess(player)) {
                return true;
            }

            Entity attacker = source.getAttacker();
            return !(attacker instanceof RaiderEntity);
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                if (!hasAccess(player)) {
                    continue;
                }

                ensureGrantedHornItems(player);
                pacifyNearbyRaiders(player);
            }
        });
    }

    public static void setKnownHolders(Collection<UUID> uuids) {
        RAFIU_PLAYERS.clear();
        RAFIU_PLAYERS.addAll(uuids);
    }

    public static void grantAccess(UUID uuid) {
        RAFIU_PLAYERS.add(uuid);
    }

    public static void revokeAccess(UUID uuid) {
        RAFIU_PLAYERS.remove(uuid);
    }

    public static boolean hasAccess(PlayerEntity player) {
        return RAFIU_PLAYERS.contains(player.getUuid());
    }

    public static boolean isPillagerKing(PlayerEntity player) {
        return hasAccess(player);
    }

    public static boolean canCastHornSpells(ServerPlayerEntity player) {
        return !hasAccess(player);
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

    private static void ensureGrantedHornItems(ServerPlayerEntity player) {
        ensureGrantedItem(
                player,
                CataclysmItems.GOLDEN_RAID_HORN,
                Text.literal("Royal Raid Horn").formatted(Formatting.GOLD)
        );
        ensureGrantedItem(
                player,
                CataclysmItems.DIAMOND_RAID_HORN,
                Text.literal("Prince's Raid Horn").formatted(Formatting.AQUA)
        );
        ensureGrantedItem(
                player,
                CataclysmItems.NETHERITE_RAID_HORN,
                Text.literal("King's Raid Horn").formatted(Formatting.DARK_GRAY)
        );
    }

    private static void ensureGrantedItem(ServerPlayerEntity player, Item item, Text customName) {
        if (hasGrantedItem(player, item)) {
            return;
        }

        ItemStack stack = new ItemStack(item, 1);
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

        assert stack.getNbt() != null;
        return stack.getNbt().getBoolean(GRANTED_TAG);
    }
}
