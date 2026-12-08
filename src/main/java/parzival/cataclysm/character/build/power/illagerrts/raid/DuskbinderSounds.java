package parzival.cataclysm.character.build.power.illagerrts.raid;

import java.util.List;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.character.build.power.illagerrts.IllagerSounds;

/**
 * The Duskbinder's, heard: the ward and its cracks, his dusk magic and his fangs. Each the Illager RTS's own
 * ({@link IllagerSounds}, 2026-12-08) over one vanilla layer that keeps it of the evoker's kind.
 */
public final class DuskbinderSounds {
    private static void at(ServerWorld world,Vec3d pos,SoundEvent sound,float volume,float pitch){
        world.playSound(null,pos.x,pos.y,pos.z,sound,SoundCategory.HOSTILE,volume,pitch);
    }

    static void raise(ServerWorld w,Vec3d p){
        at(w,p,IllagerSounds.WARD_RAISE,1.6f,1f);
        at(w,p,SoundEvents.BLOCK_SCULK_CATALYST_BLOOM,.8f,.73f);
    }

    static void corruption(ServerWorld w,Vec3d p){
        at(w,p,IllagerSounds.DUSK_CAST,1.2f,1f);
        at(w,p,SoundEvents.ENTITY_EVOKER_CAST_SPELL,.7f,.62f);
    }

    static void takeover(ServerWorld w,Vec3d p){
        at(w,p,IllagerSounds.DUSK_CAST,1.0f,.74f);
        at(w,p,SoundEvents.ENTITY_IRON_GOLEM_REPAIR,.6f,.63f);
    }

    static void jawOpens(ServerWorld w,Vec3d p){
        at(w,p,SoundEvents.BLOCK_DEEPSLATE_BREAK,1.15f,.65f);
        at(w,p,IllagerSounds.DUSK_CAST,.7f,1.3f);
    }

    static void chomp(ServerWorld w,Vec3d p){
        at(w,p,IllagerSounds.FANG_SNAP,1.3f,1f);
        at(w,p,SoundEvents.ENTITY_EVOKER_FANGS_ATTACK,.8f,.74f);
    }

    /** A beam starting on the ward, where it meets it. */
    public static void beamOnWard(ServerWorld w,Vec3d p,int beams){
        at(w,p,IllagerSounds.WARD_NOTE,1.1f,.75f+.12f*Math.min(4,beams));
        at(w,p,IllagerSounds.WARD_CRACK,.5f,1.4f);
    }

    /** Something striking the ward: its glass rings. */
    public static void wardStruck(ServerWorld w,Vec3d p){
        at(w,p,IllagerSounds.WARD_CRACK,.55f,1.5f);
    }

    /** The ward shattering at {@code hit}. */
    public static void shatter(ServerWorld w,Vec3d hit){
        at(w,hit,IllagerSounds.WARD_SHATTER,2.4f,1f);
        at(w,hit,SoundEvents.BLOCK_GLASS_BREAK,1.4f,.70f);
    }

    static void fracture(ServerWorld w,List<Vec3d> hits,int stage){
        for(int i=0;i<hits.size();i++){
            Vec3d p=hits.get(i);
            // Stacked players still have four notes. Mix down that cluster only.
            int cluster=0;for(Vec3d q:hits)if(p.squaredDistanceTo(q)<=9)cluster++;
            float volume=(float)(1./Math.sqrt(Math.max(1,cluster)));
            at(w,p,IllagerSounds.WARD_CRACK,1.1f*volume,.82f+.08f*stage+.045f*i);
            at(w,p,stage==3?SoundEvents.BLOCK_AMETHYST_CLUSTER_BREAK:SoundEvents.BLOCK_AMETHYST_BLOCK_BREAK,
                    .6f*volume,.64f+.12f*stage+.047f*i);
        }
    }

    /** Four chime notes lead into the overload. The delayed echo resolves them after the impact. */
    public static void overloadNote(ServerWorld w,Vec3d center,int pressure){
        int semitones=switch(pressure){case 213->0;case 220->3;case 227->7;case 234->10;default->-99;};
        if(semitones==-99)return;
        float pitch=(float)Math.pow(2,(semitones-5)/12.);
        at(w,center,IllagerSounds.WARD_NOTE,2.70f,pitch);
        at(w,center,IllagerSounds.WAR_DRUM,1.6f,Math.max(.5f,pitch*.9f));
    }

    static void resolved(ServerWorld w,Vec3d center){
        at(w,center,IllagerSounds.WARD_NOTE,2.70f,1.5f);
        at(w,center,IllagerSounds.WARD_NOTE,2.50f,1f);
    }

    private DuskbinderSounds(){}
}
