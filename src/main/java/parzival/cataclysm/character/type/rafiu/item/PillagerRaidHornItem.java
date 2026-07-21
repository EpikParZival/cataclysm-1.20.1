package parzival.cataclysm.character.type.rafiu.item;

import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.character.type.rafiu.pillager_king.raidhorn.RaidHornManager;
import parzival.cataclysm.character.type.rafiu.pillager_king.raidhorn.RaidHornTier;

import java.util.List;

public class PillagerRaidHornItem extends Item {
    private final RaidHornTier tier;

    public PillagerRaidHornItem(RaidHornTier tier, Settings settings) {
        super(settings);
        this.tier = tier;
    }

    public RaidHornTier getTier() {
        return tier;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);

        if (world.isClient()) {
            return TypedActionResult.success(stack);
        }

        if (!(user instanceof ServerPlayerEntity player) || !(world instanceof ServerWorld serverWorld)) {
            return TypedActionResult.fail(stack);
        }

        ActionResult result = RaidHornManager.tryUseHorn(serverWorld, player, stack, tier);
        if (result.isAccepted()) {
            return TypedActionResult.success(stack, false);
        }

        return TypedActionResult.fail(stack);
    }

    @Override
    public Text getName(ItemStack stack) {
        return super.getName(stack).copy().formatted(tier.getFormatting());
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
        tooltip.add(Text.literal(tier.getDisplayName()).formatted(tier.getFormatting()));
        tooltip.add(Text.literal("Calls in raiders, towers, and royal pressure.").formatted(Formatting.GRAY));

        switch (tier) {
            case GOLD -> tooltip.add(Text.literal("Gold: Royal Raid only. No prince yet.").formatted(Formatting.DARK_GRAY));
            case DIAMOND -> tooltip.add(Text.literal("Diamond: Prince joins with stronger towers.").formatted(Formatting.DARK_GRAY));
            case NETHERITE -> tooltip.add(Text.literal("Netherite: Rafiu leads the King's Raid.").formatted(Formatting.DARK_GRAY));
        }

        tooltip.add(Text.literal("Cooldown: " + (tier.getCooldownTicks() / 20) + "s").formatted(Formatting.BLUE));
        super.appendTooltip(stack, world, tooltip, context);
    }
}
