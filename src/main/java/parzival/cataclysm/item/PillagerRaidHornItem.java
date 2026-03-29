package parzival.cataclysm.item;

import net.minecraft.client.item.TooltipContext;
import net.minecraft.item.GoatHornItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.InstrumentTags;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class PillagerRaidHornItem extends Item {
    public PillagerRaidHornItem(Item.Settings settings) {
        super(settings);
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
        tooltip.add(Text.literal("The Royal King's Raid Horn.").formatted(Formatting.GRAY));
        tooltip.add(Text.literal("Call raids upon kingdoms and villages.").formatted(Formatting.DARK_RED));
        super.appendTooltip(stack, world, tooltip, context);
    }
}