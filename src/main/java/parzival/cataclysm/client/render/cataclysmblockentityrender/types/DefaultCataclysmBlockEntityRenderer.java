package parzival.cataclysm.client.render.cataclysmblockentityrender.types;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.util.Identifier;
import parzival.cataclysm.block.entity.cataclysmblockentity.type.DefaultCataclysmBlockEntity;
import parzival.cataclysm.client.render.cataclysmblockentityrender.CataclysmBlockEntityRenderer;

@Environment(EnvType.CLIENT)
public class DefaultCataclysmBlockEntityRenderer extends CataclysmBlockEntityRenderer<DefaultCataclysmBlockEntity> {

    private static final Identifier DEFAULT_CATACLYSM_CRYSTAL_TEXTURE =
            new Identifier("cataclysm", "textures/entity/default_cataclysm_crystal.png");

    private static final String NO_BOB_TAG = "cataclysm_no_bob";

    public DefaultCataclysmBlockEntityRenderer(BlockEntityRendererFactory.Context ctx) {
        super(ctx);
    }

    @Override
    protected Identifier getCrystalTexture(DefaultCataclysmBlockEntity be) {
        return DEFAULT_CATACLYSM_CRYSTAL_TEXTURE;
    }

    @Override
    protected double getCrystalYOffset(DefaultCataclysmBlockEntity be) {
        return -2.0;
    }

    @Override
    protected int getCrystalPackedLight(DefaultCataclysmBlockEntity be, int light) {
        return LightmapTextureManager.MAX_LIGHT_COORDINATE;
    }

    @Override
    protected String getNoBobTag(DefaultCataclysmBlockEntity be) {
        return NO_BOB_TAG;
    }
}
