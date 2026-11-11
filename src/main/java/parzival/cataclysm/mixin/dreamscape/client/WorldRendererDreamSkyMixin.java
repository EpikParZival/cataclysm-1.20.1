package parzival.cataclysm.mixin.dreamscape.client;

import com.llamalad7.mixinextras.injector.WrapWithCondition;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.VertexBuffer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.dreamscape.client.DreamSky;

/**
 * In a dream world the sun, moon and stars are the scene's ({@link DreamSky}).
 *
 * <p>Vanilla's sky pass still runs, so the sky's colour, the sunrise and the dark below the horizon are as
 * they always are and a shader pack sees the pass it expects. Only the sun's, the moon's and the stars' own
 * draws are skipped, and the scene's drawn where the moon was. Each draw is found by a slice between the
 * textures and calls around it rather than by counting, which is how Iris finds them too.</p>
 *
 * <p><b>Priority above the default</b>, so these conditions wrap whatever other mods wrap the same draws
 * with: Astrocraft wraps the moon's to hide vanilla's and draw a real sky after it, the sun's and the stars'
 * likewise, and with this outermost a dream skips all of that as well.</p>
 */
@Mixin(value = WorldRenderer.class, priority = 1500)
public abstract class WorldRendererDreamSkyMixin {

    private static final String RENDER_SKY = "renderSky(Lnet/minecraft/client/util/math/MatrixStack;Lorg/joml/Matrix4f;FLnet/minecraft/client/render/Camera;ZLjava/lang/Runnable;)V";
    private static final String DRAW = "Lnet/minecraft/client/render/BufferRenderer;drawWithGlobalProgram(Lnet/minecraft/client/render/BufferBuilder$BuiltBuffer;)V";
    private static final String SUN = "Lnet/minecraft/client/render/WorldRenderer;SUN:Lnet/minecraft/util/Identifier;";
    private static final String MOON = "Lnet/minecraft/client/render/WorldRenderer;MOON_PHASES:Lnet/minecraft/util/Identifier;";
    // The star brightness; unnamed in yarn 1.20.1+build.10.
    private static final String STAR_BRIGHTNESS = "Lnet/minecraft/client/world/ClientWorld;method_23787(F)F";
    private static final String DARKNESS_HEIGHT = "Lnet/minecraft/client/world/ClientWorld$Properties;getSkyDarknessHeight(Lnet/minecraft/world/HeightLimitView;)D";

    @Shadow
    private ClientWorld world;

    @Shadow
    private VertexBuffer starsBuffer;

    /** The pass's matrix as it came in, before vanilla — or anyone — turned it for the sky. */
    @Unique
    private final Matrix4f cataclysm$camera = new Matrix4f();

    @Inject(method = RENDER_SKY, at = @At("HEAD"))
    private void cataclysm$rememberCamera(MatrixStack matrices, Matrix4f projection, float tickDelta, Camera camera,
                                          boolean thickFog, Runnable fogCallback, CallbackInfo ci) {
        cataclysm$camera.set(matrices.peek().getPositionMatrix());
    }

    @WrapWithCondition(method = RENDER_SKY,
            slice = @Slice(from = @At(value = "FIELD", target = SUN), to = @At(value = "FIELD", target = MOON)),
            at = @At(value = "INVOKE", target = DRAW))
    private boolean cataclysm$vanillaSun(BufferBuilder.BuiltBuffer buffer) {
        return DreamSky.of(world) == null;
    }

    @WrapWithCondition(method = RENDER_SKY,
            slice = @Slice(from = @At(value = "FIELD", target = MOON), to = @At(value = "INVOKE", target = STAR_BRIGHTNESS)),
            at = @At(value = "INVOKE", target = DRAW))
    private boolean cataclysm$vanillaMoon(BufferBuilder.BuiltBuffer buffer) {
        return DreamSky.of(world) == null;
    }

    @WrapWithCondition(method = RENDER_SKY,
            slice = @Slice(from = @At(value = "INVOKE", target = STAR_BRIGHTNESS), to = @At(value = "INVOKE", target = DARKNESS_HEIGHT)),
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gl/VertexBuffer;draw(Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lnet/minecraft/client/gl/ShaderProgram;)V"))
    private boolean cataclysm$vanillaStars(VertexBuffer buffer, Matrix4f view, Matrix4f projection, ShaderProgram program) {
        return DreamSky.of(world) == null;
    }

    @Inject(method = RENDER_SKY,
            slice = @Slice(from = @At(value = "FIELD", target = MOON), to = @At(value = "INVOKE", target = STAR_BRIGHTNESS)),
            at = @At(value = "INVOKE", target = DRAW, shift = At.Shift.AFTER))
    private void cataclysm$sceneSky(MatrixStack matrices, Matrix4f projection, float tickDelta, Camera camera,
                                    boolean thickFog, Runnable fogCallback, CallbackInfo ci) {
        DreamSky.Sky sky = DreamSky.of(world);
        if (sky != null) DreamSky.draw(sky, cataclysm$camera, projection, world, tickDelta, starsBuffer, fogCallback);
    }
}
