package parzival.cataclysm.mixin;

import com.sammy.malum.MalumMod;
import com.sammy.malum.common.item.curiosities.trinkets.MalumTinketsItem;
import com.sammy.malum.common.item.curiosities.weapons.scythe.MalumScytheItem;
import com.sammy.malum.data.item.MalumItemModels;
import com.sammy.malum.registry.common.item.ItemRegistry;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.ModelIdentifier;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.index.CataclysmItems;

@Mixin(ItemRenderer.class)
public abstract class ItemRendererMixin {
    @ModifyVariable(method = "renderItem", at = @At(value = "HEAD"), argsOnly = true)
    public BakedModel useCustomPawheldModels(BakedModel value, ItemStack stack, ModelTransformationMode renderMode, boolean leftHanded, MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, int overlay) {
        if (renderMode == ModelTransformationMode.GUI || renderMode == ModelTransformationMode.GROUND) {
            return value;
        }

        ModelIdentifier modelId = null;

        if (stack.isOf(CataclysmItems.POLLUM)) {
            modelId = new ModelIdentifier(Cataclysm.MOD_ID, "pollum_pawheld", "inventory");
        } else if (stack.isOf(CataclysmItems.SPEAR_OF_DIVINITY)) {
            modelId = new ModelIdentifier(Cataclysm.MOD_ID, "spear_of_divinity_pawheld", "inventory");
        } else if (stack.isOf(CataclysmItems.MALIGOLD_SCYTHE)) {
            modelId = new ModelIdentifier(Cataclysm.MOD_ID, "maligold_scythe_pawheld", "inventory");
        } else if (stack.isOf(CataclysmItems.BLOODSPARK_ROD)) {
            modelId = new ModelIdentifier(Cataclysm.MOD_ID, "bloodspark_rod_pawheld", "inventory");
        } else if (stack.isOf(CataclysmItems.GOLDEN_RAID_HORN)) {
            modelId = new ModelIdentifier(Cataclysm.MOD_ID, "golden_raid_horn_pawheld", "inventory");
        } else if (stack.isOf(CataclysmItems.DIAMOND_RAID_HORN)) {
            modelId = new ModelIdentifier(Cataclysm.MOD_ID, "diamond_raid_horn_pawheld", "inventory");
        } else if (stack.isOf(CataclysmItems.NETHERITE_RAID_HORN)) {
            modelId = new ModelIdentifier(Cataclysm.MOD_ID, "netherite_raid_horn_pawheld", "inventory");
        } else if (stack.isOf(CataclysmItems.WOODEN_SCYTHE)) {
            modelId = new ModelIdentifier(Cataclysm.MOD_ID, "wooden_scythe_pawheld", "inventory");
        } else if (stack.isOf(CataclysmItems.STONE_SCYTHE)) {
            modelId = new ModelIdentifier(Cataclysm.MOD_ID, "stone_scythe_pawheld", "inventory");
        } else if (stack.isOf(CataclysmItems.IRON_SCYTHE)) {
            modelId = new ModelIdentifier(Cataclysm.MOD_ID, "iron_scythe_pawheld", "inventory");
        } else if (stack.isOf(CataclysmItems.GOLDEN_SCYTHE)) {
            modelId = new ModelIdentifier(Cataclysm.MOD_ID, "golden_scythe_pawheld", "inventory");
        } else if (stack.isOf(CataclysmItems.DIAMOND_SCYTHE)) {
            modelId = new ModelIdentifier(Cataclysm.MOD_ID, "diamond_scythe_pawheld", "inventory");
        } else if (stack.isOf(CataclysmItems.NETHERITE_SCYTHE)) {
            modelId = new ModelIdentifier(Cataclysm.MOD_ID, "netherite_scythe_pawheld", "inventory");
        }





        if (modelId != null) {
            return ((ItemRendererAccessor) this).mccourse$getModels().getModelManager().getModel(modelId);
        }

        return value;
    }
}
