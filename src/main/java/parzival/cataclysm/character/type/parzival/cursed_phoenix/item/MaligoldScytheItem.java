package parzival.cataclysm.character.type.parzival.cursed_phoenix.item;

import com.google.common.collect.LinkedHashMultimap;
import com.google.common.collect.Multimap;
import dev.doctor4t.arsenal.item.ScytheItem;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ToolMaterial;

import java.util.UUID;


/**
 * The Maligold Scythe as one of Arsenal's scythes. Only ever made where Arsenal is installed
 * ({@code CataclysmWeapons}); without it the scythe is a plain tool with the same touch.
 */
public class MaligoldScytheItem extends ScytheItem {

    private static final UUID REACH_MODIFIER_UUID = UUID.fromString("911af262-067d-4da2-854c-20f03cc2dd8b");

    public MaligoldScytheItem(ToolMaterial material, int attackDamage, float attackSpeed, Settings settings) {
        super(material, attackDamage, attackSpeed, settings);
    }

    @Override
    public Multimap<EntityAttribute, EntityAttributeModifier> getAttributeModifiers(EquipmentSlot slot) {
        return LinkedHashMultimap.create(super.getAttributeModifiers(slot));
    }

    @Override
    public boolean postHit(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        parzival.cataclysm.item.CataclysmWeapons.maligoldHit(target, attacker);
        return false;
    }
}
