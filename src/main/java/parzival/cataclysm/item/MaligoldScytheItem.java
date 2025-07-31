package parzival.cataclysm.item;

import com.google.common.collect.LinkedHashMultimap;
import com.google.common.collect.Multimap;
import dev.doctor4t.arsenal.item.ScytheItem;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ToolMaterial;
import net.minecraft.text.Text;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;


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
        if (attacker.getWorld().isClient()) {
            double x = target.getX();
            double y = target.getBodyY(0.5);
            double z = target.getZ();

            attacker.getWorld().addParticle(net.minecraft.particle.ParticleTypes.ENTITY_EFFECT, x, y, z, 0, 0.1, 0);
            attacker.getWorld().addParticle(net.minecraft.particle.ParticleTypes.END_ROD, x + 0.1, y, z, 0, 0.1, 0);
            attacker.getWorld().addParticle(net.minecraft.particle.ParticleTypes.PORTAL, x - 0.1, y, z, 0, 0.1, 0);
            attacker.getWorld().addParticle(net.minecraft.particle.ParticleTypes.DRAGON_BREATH, x, y + 0.1, z, 0, 0.1, 0);
        }
        return false;
    }
}
