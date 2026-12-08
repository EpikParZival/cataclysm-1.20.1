package parzival.cataclysm.character.build.power.illagerrts.client;

import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.character.build.power.illagerrts.raid.CaptainArrowEntity;
import parzival.cataclysm.character.build.power.illagerrts.client.IllusionerCaptainVisuals.Geometry;

/** Three bounded ribbons behind the actual flight path. Shader and normal mode share the Starfall batch. */
final class StarfallArrowTrail {
    static void draw(Geometry g,Vec3d center,Vec3d dir,CaptainArrowEntity arrow,float delta) {
        boolean great=arrow.finisher(),ward=arrow.ward();
        double back=great?2.48:ward?.49:.78;
        double max=great?11.8:ward?3.7:5.7;
        double length=Math.min(max,(arrow.age+delta)*arrow.getVelocity().length());
        if (length<.12)return;
        double x=center.x-dir.x*back,y=center.y-dir.y*back,z=center.z-dir.z*back;
        Vec3d view=g.eye().subtract(center);
        double nx=dir.y*view.z-dir.z*view.y,ny=dir.z*view.x-dir.x*view.z,nz=dir.x*view.y-dir.y*view.x;
        double mag=Math.sqrt(nx*nx+ny*ny+nz*nz);
        if(mag<.001){nx=-dir.z;ny=0;nz=dir.x;mag=Math.sqrt(nx*nx+nz*nz);}
        if(mag<.001){nx=1;ny=0;nz=0;mag=1;}
        nx/=mag;ny/=mag;nz/=mag;
        double d2=view.lengthSquared(),w=great?.30:ward?.095:.15;
        if(d2>50*50)w*=1.24;
        int n=(d2>42*42?5:great?11:8);
        double phase=(arrow.getId()&31)*.72+(arrow.age+delta)*.32;
        double bx=x,by=y,bz=z,bw=w,bd=0;
        for(int i=1;i<=n;i++){
            double t=i/(double)n,one=1-t,fade=one*(2-one),nw=w*(.025+.975*fade);
            double ax=x-dir.x*length*t,ay=y-dir.y*length*t,az=z-dir.z*length*t;
            int opacity=(int)(125*(1-(i-.5)/n));
            tapered(g,bx,by,bz,ax,ay,az,nx,ny,nz,bw*2.7,nw*2.7,0x2357FF,opacity);
            tapered(g,bx,by,bz,ax,ay,az,nx,ny,nz,bw*.82,nw*.82,0x42CBFF,Math.min(230,opacity+57));
            double wave=Math.sin(t*7.8-phase)*(.66*w)*t*one*4;
            if(d2<42*42||great)
                tapered(g,bx+nx*bd,by+ny*bd,bz+nz*bd,ax+nx*wave,ay+ny*wave,az+nz*wave,
                        nx,ny,nz,bw*.23,nw*.23,0xCCF8FF,Math.min(245,opacity+84));
            bx=ax;by=ay;bz=az;bw=nw;bd=wave;
        }
    }
    private static void tapered(Geometry g,double ax,double ay,double az,double bx,double by,double bz,
                                double nx,double ny,double nz,double aw,double bw,int rgb,int a){
        g.vertex(ax+nx*aw,ay+ny*aw,az+nz*aw,rgb,a);g.vertex(bx+nx*bw,by+ny*bw,bz+nz*bw,rgb,a);
        g.vertex(bx-nx*bw,by-ny*bw,bz-nz*bw,rgb,a);g.vertex(ax-nx*aw,ay-ny*aw,az-nz*aw,rgb,a);
    }
    private StarfallArrowTrail(){}
}
