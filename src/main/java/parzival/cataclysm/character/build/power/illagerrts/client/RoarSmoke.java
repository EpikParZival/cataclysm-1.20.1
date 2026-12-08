package parzival.cataclysm.character.build.power.illagerrts.client;

import java.util.ArrayList;
import java.util.Comparator;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.ParticlesMode;
import net.minecraft.client.render.*;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.*;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import parzival.cataclysm.character.build.power.illagerrts.raid.BeastTamer;
import parzival.cataclysm.character.build.power.illagerrts.raid.WarbeastEntity;
import parzival.cataclysm.client.render.LateWorldDraw;

/** Material-coloured, lit smoke cards. Each tuft rises, rolls outwards and disperses independently. */
final class RoarSmoke {
    private static final Identifier ATLAS=new Identifier("cataclysm","textures/vfx/roar_dust.png");
    static final RenderLayer LAYER=RenderLayer.of("cataclysm_roar_dust",VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL,
            VertexFormat.DrawMode.QUADS,24576,false,false,RenderLayer.MultiPhaseParameters.builder().program(RenderPhase.ENTITY_TRANSLUCENT_PROGRAM)
            .texture(new RenderPhase.Texture(ATLAS,true,false)).transparency(RenderPhase.TRANSLUCENT_TRANSPARENCY)
            .cull(RenderPhase.DISABLE_CULLING).lightmap(RenderPhase.ENABLE_LIGHTMAP).overlay(RenderPhase.ENABLE_OVERLAY_COLOR)
            .writeMaskState(RenderPhase.COLOR_MASK).build(false));
    static final ArrayList<Puff> puffs=new ArrayList<>(96);
    static final class Puff{
        final ClientWorld world; final Vec3d origin;final double dx,dz,twist,scale;final int tint,tile,life,light;final long born;
        double distance;
        Puff(ClientWorld world,Vec3d at,double dx,double dz,int rgb,int light,int hash){
            this.world=world;origin=at;this.dx=dx;this.dz=dz;tint=rgb;this.light=light;born=world.getTime();
            tile=hash&15;life=34+((hash>>>4)&15);twist=((hash>>>10)&255)/92.0-1.38;scale=.60+((hash>>>18)&255)/275.;
        }
    }
    static void emit(ClientWorld w,Vec3d at,int seed,double reach,int age,ParticlesMode quality){
        int cap=quality==ParticlesMode.MINIMAL?14:quality==ParticlesMode.DECREASED?47:96;
        if(puffs.size()>=cap||age<1||age>WarbeastEntity.ROAR_TICKS||quality==ParticlesMode.MINIMAL&&age%3!=0)return;
        double dist=MinecraftClient.getInstance().gameRenderer.getCamera().getPos().squaredDistanceTo(at);
        if(dist>57*57)return;
        int n=quality==ParticlesMode.MINIMAL?2:quality==ParticlesMode.DECREASED||dist>32*32?4:8;
        double radius=reach*age/WarbeastEntity.ROAR_TICKS;
        for(int i=0;i<n&&puffs.size()<cap;i++){
            int h=(seed*199+age*1439+i*6181)*0x45d9f3b;h^=h>>>16;
            double a=2*Math.PI*((i+.61803399*age)/n+(seed&511)/511.0);
            double dx=Math.cos(a),dz=Math.sin(a),x=at.x+dx*radius,z=at.z+dz*radius;
            var ground=BeastTamer.dustSurface(w,x,at.y,z);if(ground==null)continue;
            BlockState b=BeastTamer.dustMaterial(w,ground);
            // Falling blocks keep their original material while the existing impact renderer sinks them.
            int color=b.getMapColor(w,ground).color;
            if(b.isOf(Blocks.GRAVEL))color=0x9E9995;
            else if(b.isIn(BlockTags.SAND))color=b.isOf(Blocks.RED_SAND)?0xCD8051:0xE2CF9C;
            else if(b.isIn(BlockTags.DIRT) && (color==0||b.isOf(Blocks.GRASS_BLOCK)||b.isOf(Blocks.MYCELIUM)))color=0x9C7454;
            int sky=w.getLightLevel(net.minecraft.world.LightType.SKY,ground.up()),block=w.getLightLevel(net.minecraft.world.LightType.BLOCK,ground.up());
            var foot=new Vec3d(x,ground.getY()+1.10,z);
            puffs.add(new Puff(w,foot,dx,dz,color,LightmapTextureManager.pack(block,sky),h));
        }
    }
    static void tick(ClientWorld world){puffs.removeIf(p->p.world!=world||world.getTime()-p.born>=p.life);}
    static void render(WorldRenderContext ctx){
        if(puffs.isEmpty())return;
        double now=ctx.world().getTime()+ctx.tickDelta();Vec3d eye=ctx.camera().getPos();
        for(Puff p:puffs)p.distance=p.origin.squaredDistanceTo(eye);
        puffs.sort(Comparator.comparingDouble((Puff p)->p.distance).reversed());
        var immediate=LateWorldDraw.consumers();VertexConsumer out=null;
        Vector3f right=new Vector3f(1,0,0).rotate(ctx.camera().getRotation()),up=new Vector3f(0,1,0).rotate(ctx.camera().getRotation());
        Matrix4f m=ctx.matrixStack().peek().getPositionMatrix();
        for(Puff p:puffs){
            if(p.world!=ctx.world()||p.distance>58*58)continue;
            double age=now-p.born;if(age<0||age>=p.life)continue;
            double k=age/p.life,roll=p.twist*k*2.7;
            double travel=(1-Math.exp(-age*.088))*(1.15+.66*p.scale),curl=Math.sin(roll)*k*.5;
            double x=p.origin.x+p.dx*travel+p.dz*curl, z=p.origin.z+p.dz*travel-p.dx*curl;
            double y=p.origin.y+age*(.112+.018*p.scale)-.00135*age*age;
            double size=(.32+1.00*Math.sin(k*1.52))*p.scale;
            if(ctx.frustum()!=null&&!ctx.frustum().isVisible(new Box(x-size,y-size,z-size,x+size,y+size,z+size)))continue;
            if(out==null)out=immediate.getBuffer(LAYER);
            float alpha=(float)(.77*Math.min(1,(age+.5)/3)*Math.pow(1-k,1.30));
            card(out,m,right,up,x-eye.x,y-eye.y,z-eye.z,size*1.18,size*(.81+.22*k),
                    (p.tile*.7+roll)*.42,p.tile,p.tint,p.light,alpha);
        }
        if(out!=null)immediate.draw(LAYER);
    }
    /** A lit camera-facing tuft from the shared, soft sixteen-tile smoke atlas. Coordinates are camera relative. */
    static void card(VertexConsumer out,Matrix4f m,Vector3f right,Vector3f up,double x,double y,double z,
                     double sx,double sy,double angle,int tile,int tint,int light,float alpha){
        double cs=Math.cos(angle),sn=Math.sin(angle);
        double rx=(right.x*cs+up.x*sn)*sx,ry=(right.y*cs+up.y*sn)*sx,rz=(right.z*cs+up.z*sn)*sx;
        double ux=(-right.x*sn+up.x*cs)*sy,uy=(-right.y*sn+up.y*cs)*sy,uz=(-right.z*sn+up.z*cs)*sy;
        float u=(tile&3)*.25F+.001F,v=(tile>>>2)*.25F+.001F;
        point(out,m,x-rx-ux,y-ry-uy,z-rz-uz,u,v+.248F,tint,light,alpha);
        point(out,m,x+rx-ux,y+ry-uy,z+rz-uz,u+.248F,v+.248F,tint,light,alpha);
        point(out,m,x+rx+ux,y+ry+uy,z+rz+uz,u+.248F,v,tint,light,alpha);
        point(out,m,x-rx+ux,y-ry+uy,z-rz+uz,u,v,tint,light,alpha);
    }
    static void point(VertexConsumer o,Matrix4f m,double x,double y,double z,float u,float v,int tint,int light,float alpha){
        o.vertex(m,(float)x,(float)y,(float)z).color((tint>>16)&255,(tint>>8)&255,tint&255,(int)(255*alpha)).texture(u,v)
                .overlay(OverlayTexture.DEFAULT_UV).light(light).normal(0,1,0).next();
    }
    private RoarSmoke(){}
}
