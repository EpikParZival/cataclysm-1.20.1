package parzival.cataclysm.client.render.cataclysmentityrender.type;

import net.minecraft.block.BlockState;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.util.Identifier;
import parzival.cataclysm.block.cataclysmblock.CataclysmBlock;
import parzival.cataclysm.client.render.cataclysmentityrender.CataclysmEntityRenderer;
import parzival.cataclysm.entity.cataclysmentity.type.DefaultCataclysmEntity;

public class DefaultCataclysmEntityRenderer extends CataclysmEntityRenderer<DefaultCataclysmEntity> {

    private static final Identifier DEFAULT_CATACLYSM_CRYSTAL_TEXTURE =
            new Identifier("cataclysm", "textures/entity/default_cataclysm_crystal.png");

    public DefaultCataclysmEntityRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.0F;
    }

    @Override
    protected BlockState getRenderState(DefaultCataclysmEntity entity) {
        BlockState s = entity.getDisplayBlockState();

        if (s.contains(CataclysmBlock.TRIGGERED)) {
            s = s.with(CataclysmBlock.TRIGGERED, false);
        }
        return s;
    }

    @Override
    protected Identifier getCrystalTexture(DefaultCataclysmEntity entity) {
        return DEFAULT_CATACLYSM_CRYSTAL_TEXTURE;
    }

    // Optional: if you want the same exact placement as your block entity renderer
    @Override
    protected double getCrystalYOffset(DefaultCataclysmEntity entity) {
        return -2.0;
    }
}
