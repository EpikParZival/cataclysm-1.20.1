package parzival.cataclysm.entity;

import dev.doctor4t.arsenal.entity.AnchorbladeEntity;
import net.minecraft.client.render.item.ItemModels;
import net.minecraft.data.client.Model;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.client.render.SpearOfDivinityEntityRenderer;
import parzival.cataclysm.index.CataclysmEntities;
import parzival.cataclysm.index.CataclysmItems;

public class SpearOfDivinityEntity  extends AnchorbladeEntity {

    public SpearOfDivinityEntity(EntityType<? extends SpearOfDivinityEntity> entityType, World world) {
        super(entityType, world);
    }

    public SpearOfDivinityEntity(World world, LivingEntity owner, ItemStack stack) {
        super(world, owner, stack);
        this.setItem(stack.copy());
        this.setReeling(true);
        this.setNoGravity(false);
    }

/*    public ItemStack getTrackedItemCustom() {
        return new ItemStack(CataclysmItems.SPEAR_OF_DIVINITY);
    }

    @Override
    public ItemStack getStack() {
        return new ItemStack(CataclysmItems.SPEAR_OF_DIVINITY);
    } */
}