package parzival.cataclysm;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactories;
import net.minecraft.client.render.entity.*;
import parzival.cataclysm.client.fx.CataclysmScreenShakeClient;
import parzival.cataclysm.client.render.*;
import parzival.cataclysm.client.render.cataclysmblockentityrender.types.DefaultCataclysmBlockEntityRenderer;
import parzival.cataclysm.client.render.cataclysmentityrender.type.DefaultCataclysmEntityRenderer;
import parzival.cataclysm.explosion.cataclysmexplosion.CataclysmExplosion;
import parzival.cataclysm.index.CataclysmBlockEntities;
import parzival.cataclysm.index.CataclysmBlocks;
import parzival.cataclysm.index.CataclysmEntities;
import parzival.cataclysm.index.CataclysmKeybinds;
import parzival.cataclysm.scythe.client.ScytheKeybindHandler;
import parzival.cataclysm.scythe.client.render.ThrownScytheRenderer;

public class CataclysmClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {

        CataclysmKeybinds.registerKeybinds();
        
        ScytheKeybindHandler.register();

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.world != null) {
                CataclysmExplosion.tickEntitySmokeTrail(client.world);
            }
        });

        CataclysmScreenShakeClient.init();

        BlockEntityRendererFactories.register(
                CataclysmBlockEntities.DEFAULT_CATACLYSM_BLOCK_ENTITY,
                DefaultCataclysmBlockEntityRenderer::new
        );

        BloodsparkRodBeamRenderer.init();

        EntityRendererRegistry.register(CataclysmEntities.SPEAR_OF_DIVINITY_ENTITY, SpearOfDivinityEntityRenderer::new);
        EntityRendererRegistry.register(CataclysmEntities.THROWN_SCYTHE, ThrownScytheRenderer::new);

        EntityRendererRegistry.register(CataclysmEntities.ROYAL_PILLAGER_GUARD, PillagerEntityRenderer::new);
        EntityRendererRegistry.register(CataclysmEntities.PRINCES_GUARD, VindicatorEntityRenderer::new);
        EntityRendererRegistry.register(CataclysmEntities.ROYAL_ALCHEMIST, WitchEntityRenderer::new);
        EntityRendererRegistry.register(CataclysmEntities.BLACKPOWDER_BREACHER, VindicatorEntityRenderer::new);
        EntityRendererRegistry.register(CataclysmEntities.ASHEN_TORCHBEARER, VindicatorEntityRenderer::new);
        EntityRendererRegistry.register(CataclysmEntities.KINGS_ILLUSIONER, IllusionerEntityRenderer::new);
        EntityRendererRegistry.register(CataclysmEntities.PILLAGER_PRINCE, PillagerEntityRenderer::new);
        EntityRendererRegistry.register(CataclysmEntities.DEADGUARD, ZombieEntityRenderer::new);
        EntityRendererRegistry.register(CataclysmEntities.BANNER_CAPTAIN, PillagerEntityRenderer::new);
        EntityRendererRegistry.register(CataclysmEntities.ROYAL_VEX, VexEntityRenderer::new);


    //    BlockRenderLayerMap.INSTANCE.putBlock(CataclysmBlocks.SMALL_CURSED_AMETHYST_BUD, RenderLayer.getCutout());
    //    BlockRenderLayerMap.INSTANCE.putBlock(CataclysmBlocks.MEDIUM_CURSED_AMETHYST_BUD, RenderLayer.getCutout());
    //    BlockRenderLayerMap.INSTANCE.putBlock(CataclysmBlocks.LARGE_CURSED_AMETHYST_BUD, RenderLayer.getCutout());
    //    BlockRenderLayerMap.INSTANCE.putBlock(CataclysmBlocks.CURSED_AMETHYST_CLUSTER, RenderLayer.getCutout());

        BlockRenderLayerMap.INSTANCE.putBlock(CataclysmBlocks.DEFAULT_CATACLYSM_BLOCK, RenderLayer.getCutout());
    //    BlockRenderLayerMap.INSTANCE.putBlock(CataclysmBlocks.EARTH_CATACLYSM_BLOCK, RenderLayer.getCutout());

        EntityRendererRegistry.register(CataclysmEntities.FALLING_SPINNING_BLOCK, FallingSpinningBlockRenderer::new);

        EntityRendererRegistry.register(CataclysmEntities.DEFAULT_CATACLYSM_ENTITY, DefaultCataclysmEntityRenderer::new);
      //  EntityRendererRegistry.register(CataclysmEntities.EARTH_CATACLYSM_ENTITY, EarthCataclysmEntityRenderer::new);
    }
}
