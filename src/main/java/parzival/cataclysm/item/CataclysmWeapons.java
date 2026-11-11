package parzival.cataclysm.item;

import net.minecraft.entity.LivingEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.MiningToolItem;
import net.minecraft.item.PickaxeItem;
import net.minecraft.item.ToolMaterial;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.BlockTags;
import parzival.cataclysm.compat.ArsenalBackSlotCompat;
import parzival.cataclysm.compat.arsenal.ArsenalBridge;

/**
 * Our scythes and the Spear of Divinity (2026-10-21: Arsenal no longer required, and still used where it
 * is installed): Arsenal's own kinds of weapon when Arsenal is there, its scythe and its anchorblade with
 * everything they do; without it, the vanilla tools Arsenal builds them on (a hoe-like tool, a pickaxe),
 * with the same damage and speed, and none of Arsenal's reach, sweeps or throws.
 */
public final class CataclysmWeapons {

    private CataclysmWeapons() {
    }

    public static Item scythe(ToolMaterial material, float damage, float speed, Item.Settings settings) {
        return ArsenalBackSlotCompat.present() ? ArsenalBridge.scythe(material, damage, speed, settings)
                : new MiningToolItem(damage, speed, material, BlockTags.HOE_MINEABLE, settings);
    }

    public static Item maligoldScythe(ToolMaterial material, int damage, float speed, Item.Settings settings) {
        return ArsenalBackSlotCompat.present() ? ArsenalBridge.maligoldScythe(material, damage, speed, settings)
                : new PlainMaligoldScythe(material, damage, speed, settings);
    }

    public static Item spearOfDivinity(ToolMaterial material, int damage, float speed, Item.Settings settings) {
        return ArsenalBackSlotCompat.present() ? ArsenalBridge.spearOfDivinity(material, damage, speed, settings)
                : new PickaxeItem(material, damage, speed, settings);
    }

    /** The Maligold Scythe's own touch on what it hits, on the client: the end's light coming off them. */
    public static void maligoldHit(LivingEntity target, LivingEntity attacker) {
        if (!attacker.getWorld().isClient()) return;
        double x = target.getX();
        double y = target.getBodyY(0.5);
        double z = target.getZ();
        attacker.getWorld().addParticle(ParticleTypes.ENTITY_EFFECT, x, y, z, 0, 0.1, 0);
        attacker.getWorld().addParticle(ParticleTypes.END_ROD, x + 0.1, y, z, 0, 0.1, 0);
        attacker.getWorld().addParticle(ParticleTypes.PORTAL, x - 0.1, y, z, 0, 0.1, 0);
        attacker.getWorld().addParticle(ParticleTypes.DRAGON_BREATH, x, y + 0.1, z, 0, 0.1, 0);
    }

    /** The Maligold Scythe without Arsenal: the tool Arsenal's scythe is built on, with the scythe's touch. */
    private static final class PlainMaligoldScythe extends MiningToolItem {
        PlainMaligoldScythe(ToolMaterial material, int damage, float speed, Item.Settings settings) {
            super(damage, speed, material, BlockTags.HOE_MINEABLE, settings);
        }

        @Override
        public boolean postHit(ItemStack stack, LivingEntity target, LivingEntity attacker) {
            maligoldHit(target, attacker);
            return false;
        }
    }
}
