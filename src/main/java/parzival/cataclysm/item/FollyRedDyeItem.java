/* package parzival.cataclysm.item;

import net.minecraft.item.DyeItem;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.DyeColor;
import net.minecraft.util.Formatting;

import java.util.Arrays;

public class FollyRedDyeItem extends DyeItem {

    private static final DyeColor FOLLY_RED = Arrays.stream(DyeColor.values())
            .filter(color -> color.name().equals("FOLLY_RED"))
            .findFirst()
            .orElseThrow(() -> new IllegalStateException("Folly Red DyeColor not injected!"));

    public FollyRedDyeItem(Settings settings) {
        super(FOLLY_RED, settings);
    }

    @Override
    public Text getName(ItemStack stack) {
        return Text.translatable(this.getTranslationKey(stack)).formatted(Formatting.DARK_RED);
    }
} */
