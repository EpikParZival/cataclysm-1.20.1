package parzival.cataclysm.block;

import ladysnake.blast.common.block.BonesburrierBlock;
import ladysnake.blast.common.block.StripminerBlock;
import ladysnake.blast.common.entity.BonesburrierEntity;
import ladysnake.blast.common.entity.StripminerEntity;
import net.minecraft.entity.EntityType;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import static parzival.cataclysm.index.CataclysmEntities.DEFAULT_CATACLYSM_ENTITY;

public class CataclysmBlock extends StripminerBlock {

    private static final EntityType<? extends StripminerEntity> CATACLYSM_ENTITY_TYPE = DEFAULT_CATACLYSM_ENTITY;

    public CataclysmBlock(Settings settings) {
        super(settings, CATACLYSM_ENTITY_TYPE);
    }

    @Override
    public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player,
                              Hand hand, BlockHitResult hit) {
        ItemStack stack = player.getStackInHand(hand);

        // Disallow flint and steel / fire charge interaction
        if (stack.isOf(Items.FLINT_AND_STEEL) || stack.isOf(Items.FIRE_CHARGE)) {
            return ActionResult.PASS; // Ignore the interaction
        }

        // Otherwise, allow normal block usage
        return super.onUse(state, world, pos, player, hand, hit);
    }
}
