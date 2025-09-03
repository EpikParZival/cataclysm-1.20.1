package parzival.cataclysm;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.minecraft.client.render.RenderLayer;
import parzival.cataclysm.client.ClientNetworking;
import parzival.cataclysm.client.render.*;
import parzival.cataclysm.events.KeybindHandler;
import parzival.cataclysm.explosion.CataclysmExplosion;
import parzival.cataclysm.index.CataclysmBlocks;
import parzival.cataclysm.index.CataclysmEntities;
import parzival.cataclysm.index.CataclysmKeybinds;

public class CataclysmClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {

        CataclysmKeybinds.registerKeybinds();
        KeybindHandler.register();

        ClientNetworking.registerClientReceivers();

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.world != null) {
                CataclysmExplosion.tickEntitySmokeTrail(client.world);
            }
        });

        EntityRendererRegistry.register(CataclysmEntities.SPEAR_OF_DIVINITY_ENTITY, SpearOfDivinityEntityRenderer::new);
        EntityRendererRegistry.register(CataclysmEntities.THROWN_SCYTHE, ThrownScytheRenderer::new);


        BlockRenderLayerMap.INSTANCE.putBlock(CataclysmBlocks.MYRTLES_FOLLY, RenderLayer.getCutout());
        BlockRenderLayerMap.INSTANCE.putBlock(CataclysmBlocks.POTTED_MYRTLES_FOLLY, RenderLayer.getCutout());
    //    BlockRenderLayerMap.INSTANCE.putBlock(CataclysmBlocks.SMALL_CURSED_AMETHYST_BUD, RenderLayer.getCutout());
    //    BlockRenderLayerMap.INSTANCE.putBlock(CataclysmBlocks.MEDIUM_CURSED_AMETHYST_BUD, RenderLayer.getCutout());
    //    BlockRenderLayerMap.INSTANCE.putBlock(CataclysmBlocks.LARGE_CURSED_AMETHYST_BUD, RenderLayer.getCutout());
    //    BlockRenderLayerMap.INSTANCE.putBlock(CataclysmBlocks.CURSED_AMETHYST_CLUSTER, RenderLayer.getCutout());

        BlockRenderLayerMap.INSTANCE.putBlock(CataclysmBlocks.DEFAULT_CATACLYSM_BLOCK, RenderLayer.getCutout());
        BlockRenderLayerMap.INSTANCE.putBlock(CataclysmBlocks.EARTH_CATACLYSM_BLOCK, RenderLayer.getCutout());

        EntityRendererRegistry.register(CataclysmEntities.FALLING_SPINNING_BLOCK, FallingSpinningBlockRenderer::new);

        EntityRendererRegistry.register(CataclysmEntities.DEFAULT_CATACLYSM_ENTITY, DefaultCataclysmEntityRenderer::new);
        EntityRendererRegistry.register(CataclysmEntities.EARTH_CATACLYSM_ENTITY, EarthCataclysmEntityRenderer::new);
    }
}
