package parzival.cataclysm.mixin;

import com.sammy.malum.MalumMod;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.render.model.ModelLoader;
import net.minecraft.client.render.model.json.JsonUnbakedModel;
import net.minecraft.client.util.ModelIdentifier;
import net.minecraft.util.Identifier;
import net.minecraft.util.profiler.Profiler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.Cataclysm;

import java.util.List;
import java.util.Map;

@Mixin(ModelLoader.class)
public abstract class ModelLoaderMixin {
    @Shadow
    protected abstract void addModel(ModelIdentifier modelId);

    @Inject(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/model/ModelLoader;addModel(Lnet/minecraft/client/util/ModelIdentifier;)V", ordinal = 3, shift = At.Shift.AFTER))
    public void addPawheldModels(BlockColors blockColors, Profiler profiler, Map<Identifier, JsonUnbakedModel> jsonUnbakedModels, Map<Identifier, List<ModelLoader.SourceTrackedData>> blockStates, CallbackInfo ci) {
        this.addModel(new ModelIdentifier(Cataclysm.MOD_ID, "maligold_scythe_pawheld", "inventory"));
        this.addModel(new ModelIdentifier(Cataclysm.MOD_ID, "spear_of_divinity_pawheld", "inventory"));
        this.addModel(new ModelIdentifier(Cataclysm.MOD_ID, "pollum_pawheld", "inventory"));
        this.addModel(new ModelIdentifier(Cataclysm.MOD_ID, "obscurium_dagger_pawheld", "inventory"));
        this.addModel(new ModelIdentifier(Cataclysm.MOD_ID, "bloodspark_rod_pawheld", "inventory"));
        this.addModel(new ModelIdentifier(Cataclysm.MOD_ID, "golden_raid_horn_pawheld", "inventory"));
        this.addModel(new ModelIdentifier(Cataclysm.MOD_ID, "diamond_raid_horn_pawheld", "inventory"));
        this.addModel(new ModelIdentifier(Cataclysm.MOD_ID, "netherite_raid_horn_pawheld", "inventory"));
        this.addModel(new ModelIdentifier(Cataclysm.MOD_ID, "wooden_scythe_pawheld", "inventory"));
        this.addModel(new ModelIdentifier(Cataclysm.MOD_ID, "stone_scythe_pawheld", "inventory"));
        this.addModel(new ModelIdentifier(Cataclysm.MOD_ID, "iron_scythe_pawheld", "inventory"));
        this.addModel(new ModelIdentifier(Cataclysm.MOD_ID, "golden_scythe_pawheld", "inventory"));
        this.addModel(new ModelIdentifier(Cataclysm.MOD_ID, "diamond_scythe_pawheld", "inventory"));
        this.addModel(new ModelIdentifier(Cataclysm.MOD_ID, "netherite_scythe_pawheld", "inventory"));
    }
}
