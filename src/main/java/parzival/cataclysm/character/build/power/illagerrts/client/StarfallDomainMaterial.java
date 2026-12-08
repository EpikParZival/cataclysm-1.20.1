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

final class StarfallDomainMaterial {
    private static final Identifier PROGRAM = new Identifier(Cataclysm.MOD_ID, "starfall_galaxy");
    private static final Identifier SKY = new Identifier(Cataclysm.MOD_ID, "textures/vfx/starfall_galaxy.png");
    private static ShaderProgram galaxy, active;
    private static GlUniform radiusSquared, clipCenter;

    private StarfallDomainMaterial() {}

    static void register() {
        CoreShaderRegistrationCallback.EVENT.register(context -> {
            galaxy = active = null;
            radiusSquared = clipCenter = null;
            try {
                context.register(PROGRAM, VertexFormats.POSITION_TEXTURE, program -> {
                    galaxy = program;
                    radiusSquared = program.getUniform("DomainRadiusSquared");
                    clipCenter = program.getUniform("DomainCenter");
                });
            } catch (IOException failed) {
                Cataclysm.LOGGER.warn("Could not load the animated Starfall sky. Using its still texture.", failed);
            }
        });
    }

    static void bind() {
        active = galaxy != null && !IrisCompat.shaderPackInUse() ? galaxy : GameRenderer.getPositionTexProgram();
        RenderSystem.setShaderTexture(0, SKY);
        RenderSystem.setShader(() -> active);
    }

    static ShaderProgram shader() { return active; }

    static void radius(float blocks, float dx, float dz) {
        if (active == galaxy && clipCenter != null) clipCenter.set(dx,dz);
        if (active == galaxy && radiusSquared != null) radiusSquared.set(blocks * blocks);
    }
}
