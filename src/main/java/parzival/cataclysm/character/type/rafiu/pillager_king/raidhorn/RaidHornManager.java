package parzival.cataclysm.character.type.rafiu.pillager_king.raidhorn;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import parzival.cataclysm.index.CataclysmEffects;
import parzival.cataclysm.character.type.rafiu.item.PillagerRaidHornItem;
import parzival.cataclysm.character.type.rafiu.pillager_king.PillagerKingPower;
import parzival.cataclysm.character.type.rafiu.pillager_king.RoyalRaidManager;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class RaidHornManager {
    private static final Map<UUID, Long> LAST_PENDING_PROCESS_TICK = new HashMap<>();

    private RaidHornManager() {
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(RaidHornManager::tickPendingRaidCalls);
    }

    public static ActionResult tryUseHorn(ServerWorld world, ServerPlayerEntity player, ItemStack stack, RaidHornTier tier) {
        if (PillagerKingPower.canCastHornSpells(player)) {
            player.sendMessage(Text.literal("You are not bound to the raid call."), true);
            return ActionResult.FAIL;
        }

        if (player.getItemCooldownManager().isCoolingDown(stack.getItem())) {
            return ActionResult.FAIL;
        }

        return startRaid(world, player, stack, tier) ? ActionResult.SUCCESS : ActionResult.FAIL;
    }

    private static void tickPendingRaidCalls(MinecraftServer server) {
        long gameTime = server.getOverworld().getTime();

        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (!player.hasStatusEffect(CataclysmEffects.KINGS_OMEN)) {
                continue;
            }

            Long lastProcessed = LAST_PENDING_PROCESS_TICK.get(player.getUuid());
            if (lastProcessed != null && lastProcessed == gameTime) {
                continue;
            }

            StatusEffectInstance pending = player.getStatusEffect(CataclysmEffects.KINGS_OMEN);
            if (pending == null || !(player.getWorld() instanceof ServerWorld world)) {
                continue;
            }

            RaidHornTier tier = RaidHornTier.fromAmplifier(pending.getAmplifier());
            Optional<ItemStack> matchingHorn = findMatchingHorn(player, tier);

            player.removeStatusEffect(CataclysmEffects.KINGS_OMEN);
            LAST_PENDING_PROCESS_TICK.put(player.getUuid(), gameTime);

            if (matchingHorn.isEmpty() || PillagerKingPower.canCastHornSpells(player)) {
                continue;
            }

            startRaid(world, player, matchingHorn.get(), tier);
        }
    }

    private static Optional<ItemStack> findMatchingHorn(ServerPlayerEntity player, RaidHornTier tier) {
        for (Hand hand : Hand.values()) {
            ItemStack stack = player.getStackInHand(hand);
            if (stack.getItem() instanceof PillagerRaidHornItem hornItem && hornItem.getTier() == tier) {
                return Optional.of(stack);
            }
        }

        return Optional.empty();
    }

    private static boolean startRaid(ServerWorld world, ServerPlayerEntity player, ItemStack sourceStack, RaidHornTier tier) {
        if (!RoyalRaidManager.startRaid(world, player.getBlockPos(), player.getUuid(), tier)) {
            player.sendMessage(Text.literal("A raid is already active too close to here."), true);
            return false;
        }

        if (!sourceStack.isEmpty()) {
            player.getItemCooldownManager().set(sourceStack.getItem(), tier.getCooldownTicks());
        }

        player.addStatusEffect(new StatusEffectInstance(
                StatusEffects.BAD_OMEN,
                20 * 30,
                tier.getPendingAmplifier(),
                false,
                true,
                true
        ));

        player.sendMessage(
                Text.literal(tier.getDisplayName() + " has begun.").formatted(tier.getFormatting()),
                true
        );

        return true;
    }
}
