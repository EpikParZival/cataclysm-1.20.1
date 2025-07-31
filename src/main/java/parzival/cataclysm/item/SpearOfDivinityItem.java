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
import parzival.cataclysm.entity.SpearOfDivinityEntity;

public class SpearOfDivinityItem extends AnchorbladeItem {

    // === Hardcoded model + texture references ===
    public static final Identifier SPEAR_MODEL_ID = Cataclysm.id("models/item/spear_of_divinity_entity");
    public static final Identifier CHAIN_TEXTURE = Cataclysm.id("textures/entity/spear_of_divinity_chain");

    public SpearOfDivinityItem(ToolMaterial material, int attackDamage, float attackSpeed, Settings settings) {
        super(material, attackDamage, attackSpeed, settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);

        if (user instanceof AnchorOwner owner) {
            // Skip if already thrown
            if (owner.arsenal$isAnchorActive(hand, true)) {
                AnchorbladeEntity existing = owner.arsenal$getAnchor(hand, true);
                if (existing != null) {
                    existing.setRecalled(true); // Prevent rethrow until recall
                }

                return TypedActionResult.pass(stack);

            }

            if (!world.isClient) {
                SpearOfDivinityEntity spear = new SpearOfDivinityEntity(world, user, stack);
                spear.setVelocity(user, user.getPitch(), user.getYaw(), 0.0F, 3.5F, 1.0F);
                owner.arsenal$setAnchor(hand, spear); // Register active anchor
                world.spawnEntity(spear);

                world.playSound(null, user.getX(), user.getY(), user.getZ(),
                        SoundEvents.ITEM_TRIDENT_THROW, user.getSoundCategory(), 1.0F, 1.0F);

                stack.damage(1, user, p -> p.sendToolBreakStatus(hand));
            }

            user.swingHand(hand);
            return TypedActionResult.success(stack, world.isClient);
        }

        return TypedActionResult.pass(stack);
    }
}
