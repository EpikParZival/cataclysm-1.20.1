package parzival.cataclysm.item;

import dev.doctor4t.arsenal.item.AnchorbladeItem;
import dev.doctor4t.arsenal.entity.AnchorbladeEntity;
import dev.doctor4t.arsenal.util.AnchorOwner;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ToolMaterial;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
import parzival.cataclysm.Cataclysm;

public class SpearOfDivinityItem extends AnchorbladeItem {

    // === Hardcoded model + texture references ===
    public static final Identifier CHAIN_TEXTURE = Cataclysm.id("textures/entity/spear_of_divinity_chain");

    public SpearOfDivinityItem(ToolMaterial material, int attackDamage, float attackSpeed, Settings settings) {
        super(material, attackDamage, attackSpeed, settings);
    }

}
