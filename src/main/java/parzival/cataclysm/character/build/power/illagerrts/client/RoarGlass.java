package parzival.cataclysm.character.build.power.illagerrts.client;

import com.mojang.blaze3d.systems.RenderSystem;
import java.io.IOException;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.render.*;
import net.minecraft.util.Identifier;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import parzival.cataclysm.Cataclysm;

/** One reduced scene-colour snapshot per visible frame, shared by every roar. No depth copy or readback. */
final class RoarGlass {
    private static ShaderProgram shader;
    private static SimpleFramebuffer copy;
    private static boolean unsupported;
    static final RenderLayer LAYER = RenderLayer.of("cataclysm_sonic_glass",VertexFormats.POSITION_COLOR_TEXTURE,
            VertexFormat.DrawMode.QUADS,65536,false,false,RenderLayer.MultiPhaseParameters.builder()
            .program(new RenderPhase.ShaderProgram(()->shader)).transparency(RenderPhase.TRANSLUCENT_TRANSPARENCY)
            .cull(RenderPhase.DISABLE_CULLING).writeMaskState(RenderPhase.COLOR_MASK).build(false));

    static void register(){
        CoreShaderRegistrationCallback.EVENT.register(ctx->{
            shader=null; unsupported=false;
            try { ctx.register(new Identifier("cataclysm","roar_glass"),VertexFormats.POSITION_COLOR_TEXTURE,p->shader=p); }
            catch(IOException ex){Cataclysm.LOGGER.warn("Could not load the sonic glass shader. Using reflected highlights.",ex);}
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(c->clear());
    }
    static void clear(){if(copy!=null){copy.delete();copy=null;}}
    static boolean capture(){
        if(shader==null||unsupported)return false;
        var main=MinecraftClient.getInstance().getFramebuffer();
        if(main==null||main.fbo<0||main.textureWidth<=1||main.textureHeight<=1)return false;
        int read=GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING),draw=GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        if(draw!=main.fbo) return false;
        int[] viewport=new int[4];GL11.glGetIntegerv(GL11.GL_VIEWPORT,viewport);
        try {
            int w=Math.max(2,Math.min(640,main.textureWidth/3)),h=Math.max(2,(int)Math.round(w*(main.textureHeight/(double)main.textureWidth)));
            if(copy==null||copy.textureWidth!=w||copy.textureHeight!=h){
                clear();copy=new SimpleFramebuffer(w,h,false,MinecraftClient.IS_SYSTEM_MAC);
                copy.setTexFilter(GL11.GL_LINEAR);
            }
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,main.fbo);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER,copy.fbo);
            GL30.glBlitFramebuffer(0,0,main.textureWidth,main.textureHeight,0,0,w,h,GL11.GL_COLOR_BUFFER_BIT,GL11.GL_LINEAR);
            RenderSystem.setShaderTexture(0,copy.getColorAttachment());
            return true;
        }catch(RuntimeException ex){
            unsupported=true;clear();
            Cataclysm.LOGGER.warn("Sonic glass scene copy unavailable. Using reflected highlights.",ex);return false;
        }finally{
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,read);GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER,draw);
            RenderSystem.viewport(viewport[0],viewport[1],viewport[2],viewport[3]);
        }
    }
    private RoarGlass(){}
}
