package parzival.cataclysm.hurling.client.render;

import net.minecraft.client.render.RenderPhase;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import team.lodestar.lodestone.registry.client.LodestoneRenderTypeRegistry;
import team.lodestar.lodestone.registry.client.LodestoneShaderRegistry;
import team.lodestar.lodestone.systems.rendering.LodestoneRenderType;

/**
 * Render type for the weapon tip trails, built through Lodestone's registry
 * rather than hand-rolled: {@code LODESTONE_TEXTURE} is the shader its own VFX
 * uses, and going through {@link LodestoneRenderTypeRegistry} means the trail
 * is drawn in Lodestone's deferred VFX buffer alongside every other Lodestone
 * effect (so it batches and sorts correctly with them).
 */
public final class HurlingTrailRenderTypes {
    public static final Identifier TRAIL_TEXTURE = new Identifier(Cataclysm.MOD_ID, "textures/vfx/hurling_trail.png");

    /** Additive: the streak glows and stacks where the trail overlaps itself. */
    public static final LodestoneRenderType TRAIL = LodestoneRenderTypeRegistry.createGenericRenderType(
            Cataclysm.MOD_ID + ":hurling_trail",
            VertexFormats.POSITION_TEXTURE_COLOR_LIGHT,
            VertexFormat.DrawMode.QUADS,
            LodestoneRenderTypeRegistry.builder()
                    .setShaderState(LodestoneShaderRegistry.LODESTONE_TEXTURE)
                    .setTextureState(TRAIL_TEXTURE)
                    .setTransparencyState(RenderPhase.ADDITIVE_TRANSPARENCY)
                    .setCullState(LodestoneRenderTypeRegistry.NO_CULL)
                    .setWriteMaskState(RenderPhase.COLOR_MASK)
                    .setLightmapState(LodestoneRenderTypeRegistry.NO_LIGHTMAP)
    );

    private HurlingTrailRenderTypes() {
    }
}
