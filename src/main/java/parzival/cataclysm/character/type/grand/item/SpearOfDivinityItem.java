package parzival.cataclysm.character.type.grand.item;

import dev.doctor4t.arsenal.item.AnchorbladeItem;
import net.minecraft.item.ToolMaterial;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;

public class SpearOfDivinityItem extends AnchorbladeItem {

    // === Hardcoded model + texture references ===
    public static final Identifier CHAIN_TEXTURE = Cataclysm.id("textures/entity/spear_of_divinity_chain");

    public SpearOfDivinityItem(ToolMaterial material, int attackDamage, float attackSpeed, Settings settings) {
        super(material, attackDamage, attackSpeed, settings);
    }

}
