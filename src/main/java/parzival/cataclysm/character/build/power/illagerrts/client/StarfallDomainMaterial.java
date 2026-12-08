package parzival.cataclysm.character.build.power.illagerrts.client;

import com.mojang.blaze3d.systems.RenderSystem;
import java.io.IOException;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.compat.IrisCompat;

/**
 * The Starfall domain's floor: the End portal (2026-12-08: "for the starfall maybe its better to use the animated end
 * portal texture"), vanilla's sky and stars in its own program, cut to the domain's circle in pixel steps
 * ({@code starfall_portal}). Under a shader pack, the still galaxy it had before.
 */
final class StarfallDomainMaterial {
    private static final Identifier PROGRAM = new Identifier(Cataclysm.MOD_ID, "starfall_portal");
    private static final Identifier SKY = new Identifier(Cataclysm.MOD_ID, "textures/vfx/starfall_galaxy.png");
    private static final Identifier END_SKY = new Identifier("minecraft", "textures/environment/end_sky.png");
    private static final Identifier END_PORTAL = new Identifier("minecraft", "textures/entity/end_portal.png");
    private static ShaderProgram portal, active;
    private static GlUniform radiusSquared, clipCenter, grid;
    private static int previousSecond;

    private StarfallDomainMaterial() {}

    static void register() {
        CoreShaderRegistrationCallback.EVENT.register(context -> {
            portal = active = null;
            radiusSquared = clipCenter = grid = null;
            try {
                context.register(PROGRAM, VertexFormats.POSITION_TEXTURE, program -> {
                    portal = program;
                    radiusSquared = program.getUniform("DomainRadiusSquared");
                    clipCenter = program.getUniform("DomainCenter");
                    grid = program.getUniform("DomainGrid");
                });
            } catch (IOException failed) {
                Cataclysm.LOGGER.warn("Could not load the Starfall's End portal floor. Using its still texture.", failed);
            }
        });
    }

    /** Binds the floor's program and textures; {@link #unbind} puts the second texture back. */
    static void bind() {
        active = portal != null && !IrisCompat.shaderPackInUse() ? portal : GameRenderer.getPositionTexProgram();
        previousSecond = RenderSystem.getShaderTexture(1);
        if (active == portal) {
            RenderSystem.setShaderTexture(0, END_SKY);
            RenderSystem.setShaderTexture(1, END_PORTAL);
        } else RenderSystem.setShaderTexture(0, SKY);
        RenderSystem.setShader(() -> active);
    }

    static void unbind() {
        RenderSystem.setShaderTexture(1, previousSecond);
    }

    static ShaderProgram shader() { return active; }

    /** The circle it is cut to, {@code blocks} round the domain's origin moved by dx, dz; the grid is the world's. */
    static void radius(float blocks, float dx, float dz, double originX, double originZ) {
        if (active == portal && clipCenter != null) clipCenter.set(dx,dz);
        if (active == portal && radiusSquared != null) radiusSquared.set(blocks * blocks);
        if (active == portal && grid != null)
            grid.set((float) (originX - Math.floor(originX)), (float) (originZ - Math.floor(originZ)));
    }
}
