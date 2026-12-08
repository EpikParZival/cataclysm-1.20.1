package parzival.cataclysm.character.build.power.illagerrts.client;

import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderPhase;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import parzival.cataclysm.character.build.power.illagerrts.client.IllusionerCaptainVisuals.Geometry;

/** Suspended letter bands. Vanilla's minecraft:alt font assigns each ASCII letter to one cell of this atlas. */
final class StarfallInscriptions {
    private static final Identifier ATLAS = new Identifier("minecraft", "textures/font/ascii_sga.png");
    // The textured eyes program is supported by vanilla and Iris. Use src-alpha/additive blending
    // and depth testing so transparent glyph backgrounds do not glow or shine through walls.
    static final RenderLayer LETTERS = RenderLayer.of("cataclysm:starfall_enchanting_letters",
            VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, VertexFormat.DrawMode.QUADS, 16384, false, false,
            RenderLayer.MultiPhaseParameters.builder().program(RenderPhase.EYES_PROGRAM)
                    .texture(new RenderPhase.Texture(ATLAS, false, false)).lightmap(RenderPhase.ENABLE_LIGHTMAP)
                    .transparency(RenderPhase.LIGHTNING_TRANSPARENCY).cull(RenderPhase.DISABLE_CULLING)
                    .writeMaskState(RenderPhase.COLOR_MASK).build(false));

    private static final int SAMPLES = 128;
    private static final double[] X = new double[SAMPLES+1], Z = new double[SAMPLES+1];
    static {
        for (int i=0;i<SAMPLES;i++) {
            double a=2*Math.PI*i/SAMPLES; X[i]=Math.cos(a); Z[i]=Math.sin(a);
        }
        X[SAMPLES]=X[0]; Z[SAMPLES]=Z[0];
    }
    private static final String LOWER="the stars remember  ", UPPER="beyond the veil  ", HALO="starfall ";
    private static final int MAX_DOMES=4, MAX_HALOS=8;
    private final Band[] bands=new Band[MAX_DOMES*2+MAX_HALOS];
    private int count,domes,halos;

    StarfallInscriptions(){for(int i=0;i<bands.length;i++)bands[i]=new Band();}
    void reset(){count=domes=halos=0;}

    void domain(Geometry g,Vec3d center,double radius,double time,int caster,float opacity){
        if(domes>=MAX_DOMES||radius<2||opacity<=0||!g.visible(center,radius+8,110))return;
        float fade=opacity*(float)MathHelper.clamp((radius-2)/7,0,1);
        double rise=MathHelper.clamp(radius/20,0,1), offset=(caster&63)*.36;
        add(g,center,3.8*rise,radius*.98,Math.min(1.7,radius*.12),.027,0x9DEBFF,fade,
                time*.010+offset,.058,-.026,LOWER,64);
        add(g,center,7.2*rise,radius*.86,Math.min(1.42,radius*.1),.023,0xBDA7FF,fade*.9F,
                -time*.008-offset,-.034,.052,UPPER,64);
        domes++;
    }

    void halo(Geometry g,Vec3d center,double time,int caster){
        if(halos>=MAX_HALOS||!g.visible(center,2,58))return;
        add(g,center,0,1.48,.46,.014,0xB4DFFF,.92F,time*.026+(caster&63)*.53,.14,.065,HALO,16);
        halos++;
    }

    private void add(Geometry g,Vec3d center,double above,double radius,double size,double line,int rgb,float opacity,
                     double angle,double tiltX,double tiltZ,String phrase,int slots){
        Band b=bands[count++];b.x=center.x;b.y=center.y+above;b.z=center.z;b.radius=radius;
        b.size=size;b.cos=Math.cos(angle);b.sin=Math.sin(angle);b.tiltX=tiltX;b.tiltZ=tiltZ;
        b.rgb=rgb;b.alpha=(int)(255*opacity);b.phrase=phrase;
        boolean distant=g.eye().squaredDistanceTo(center)>48*48;
        b.slots=distant && slots>16 ? slots/2 : slots;
        int stride=slots<=16?4:distant?2:1;
        double ax=b.x+radius,az=b.z,ay=b.y+radius*tiltX;
        for(int i=stride;i<=SAMPLES;i+=stride){
            double rx=radius*X[i],rz=radius*Z[i],nx=b.x+rx,nz=b.z+rz,ny=b.y+rx*tiltX+rz*tiltZ;
            // Tilt the complete circle as one plane. Twin rails frame each inscription.
            for(int side=-1;side<=1;side+=2){
                double h=side*size*.61;
                g.strip(ax,ay+h,az,nx,ny+h,nz,0,line,0,rgb,opacity*(side<0?.46F:.28F));
            }
            ax=nx;ay=ny;az=nz;
        }
    }

    void drawLetters(VertexConsumerProvider.Immediate consumers,Matrix4f matrix,Vec3d eye){
        if(count==0)return;
        var vertices=consumers.getBuffer(LETTERS);
        for(int i=0;i<count;i++)bands[i].draw(vertices,matrix,eye);
        consumers.draw(LETTERS);
    }

    private static final class Band {
        double x,y,z,radius,size,cos,sin,tiltX,tiltZ;
        int rgb,alpha,slots;String phrase;
        void draw(VertexConsumer v,Matrix4f m,Vec3d eye){
            for(int i=0;i<slots;i++){
                int ch=phrase.charAt(i%phrase.length());if(ch==' ')continue;
                int at=i*SAMPLES/slots;
                double nx=X[at]*cos-Z[at]*sin,nz=Z[at]*cos+X[at]*sin;
                double px=(x-eye.x)+radius*nx,pz=(z-eye.z)+radius*nz,py=(y-eye.y)+radius*(nx*tiltX+nz*tiltZ);
                double tx=-nz*size*.53,tz=nx*size*.53,ty=tx*tiltX+tz*tiltZ,h=size*.5;
                // Keep samples inside the cell. This uses the supplied texture, including resource-pack overrides.
                float u0=((ch&15)+.01F)/16F,u1=((ch&15)+.99F)/16F,v0=((ch>>4)+.01F)/16F,v1=((ch>>4)+.99F)/16F;
                // Show the actual letter on both faces. Looking in from beyond the circle reverses its tangent.
                if(px*nx+pz*nz<0){float u=u0;u0=u1;u1=u;}
                vertex(v,m,px-tx,py-ty+h,pz-tz,u0,v0,nx,nz);
                vertex(v,m,px+tx,py+ty+h,pz+tz,u1,v0,nx,nz);
                vertex(v,m,px+tx,py+ty-h,pz+tz,u1,v1,nx,nz);
                vertex(v,m,px-tx,py-ty-h,pz-tz,u0,v1,nx,nz);
            }
        }
        void vertex(VertexConsumer v,Matrix4f m,double px,double py,double pz,float u,float texV,double nx,double nz){
            v.vertex(m,(float)px,(float)py,(float)pz).color(rgb>>16&255,rgb>>8&255,rgb&255,alpha)
                    .texture(u,texV).overlay(OverlayTexture.DEFAULT_UV).light(LightmapTextureManager.MAX_LIGHT_COORDINATE)
                    .normal((float)nx,0,(float)nz).next();
        }
    }
}
