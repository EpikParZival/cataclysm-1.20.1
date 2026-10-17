package parzival.cataclysm.character.type.scott.item;

import dev.emi.trinkets.api.TrinketItem;
import dev.emi.trinkets.api.TrinketsApi;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.compat.BewitchmentCompat;
import parzival.cataclysm.index.CataclysmItems;

import java.util.List;

/**
 * Photoderm Capsules — sun allergy medicine for a vampire, worn on the belt.
 *
 * <p>While they are worn, Bewitchment's sun does not set the wearer alight: its {@code AllowVampireBurn}
 * event is answered "no". That is the only thing they do — ordinary fire still burns a vampire, Bewitchment
 * turns that into sun damage on its own, and Scott's daytime weakness ({@code Nyctophilia}) is a matter of the
 * clock, not the sky, and stays.</p>
 *
 * <h2>The slot</h2>
 * <p>Trinkets' {@code legs/belt} — the slot Artifacts' Cloud in a Bottle, Crystal Heart and the rest of its
 * belt artifacts use, so the capsules compete for it with them. A plain {@link TrinketItem} rather than an
 * Artifacts class: the slot is Trinkets', and extending Artifacts would make this mod fail to load wherever
 * Artifacts is missing. {@code data/trinkets/tags/items/legs/belt.json} lets it into the slot, and
 * {@code data/trinkets/entities/cataclysm.json} makes sure players have the slot even without Artifacts.</p>
 *
 * <p>Anyone may wear them, like every other character item; only a Bewitchment vampire has any use for
 * them. There is no recipe — they are handed out.</p>
 */
public class PhotodermCapsules extends TrinketItem {

    private static boolean registered;

    public PhotodermCapsules(Settings settings) {
        super(settings);
    }

    /** Hooks Bewitchment's sun burn, when Bewitchment is installed. */
    public static void register() {
        if (registered) return;
        registered = true;
        if (BewitchmentCompat.present()) {
            BewitchmentCompat.preventSunBurn(PhotodermCapsules::isWorn);
        }
    }

    public static boolean isWorn(LivingEntity entity) {
        return TrinketsApi.getTrinketComponent(entity)
                .map(component -> component.isEquipped(CataclysmItems.PHOTODERM_CAPSULES))
                .orElse(false);
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
        tooltip.add(Text.translatable("item.cataclysm.photoderm_capsules.tooltip").formatted(Formatting.GRAY));
        tooltip.add(Text.translatable("item.cataclysm.photoderm_capsules.tooltip.effect").formatted(Formatting.DARK_AQUA));
    }
}
