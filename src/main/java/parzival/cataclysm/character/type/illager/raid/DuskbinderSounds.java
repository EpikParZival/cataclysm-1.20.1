package parzival.cataclysm.character.type.illager.raid;

import java.util.List;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;

public final class DuskbinderSounds {
    private static void at(ServerWorld world,Vec3d pos,SoundEvent sound,float volume,float pitch){
        world.playSound(null,pos.x,pos.y,pos.z,sound,SoundCategory.HOSTILE,volume,pitch);
    }

    static void raise(ServerWorld w,Vec3d p){
        at(w,p,SoundEvents.BLOCK_SCULK_CATALYST_BLOOM,1.1f,.73f);
        at(w,p,SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE,1.25f,1.19f);
    }

    static void corruption(ServerWorld w,Vec3d p){
        at(w,p,SoundEvents.ENTITY_EVOKER_CAST_SPELL,.9f,.62f);
        at(w,p,SoundEvents.BLOCK_SCULK_SENSOR_CLICKING,.85f,.71f);
    }

    static void takeover(ServerWorld w,Vec3d p){
        at(w,p,SoundEvents.ENTITY_IRON_GOLEM_REPAIR,.75f,.63f);
        at(w,p,SoundEvents.BLOCK_AMETHYST_CLUSTER_HIT,.65f,.73f);
    }

    static void jawOpens(ServerWorld w,Vec3d p){
        at(w,p,SoundEvents.BLOCK_DEEPSLATE_BREAK,1.15f,.65f);
        at(w,p,SoundEvents.ENTITY_EVOKER_PREPARE_ATTACK,.7f,1.18f);
    }

    static void chomp(ServerWorld w,Vec3d p){
        at(w,p,SoundEvents.ENTITY_EVOKER_FANGS_ATTACK,1.2f,.74f);
        at(w,p,SoundEvents.BLOCK_BONE_BLOCK_BREAK,.95f,.65f);
    }

    static void fracture(ServerWorld w,List<Vec3d> hits,int stage){
        for(int i=0;i<hits.size();i++){
            Vec3d p=hits.get(i);
            // Stacked players still have four notes. Mix down that cluster only.
            int cluster=0;for(Vec3d q:hits)if(p.squaredDistanceTo(q)<=9)cluster++;
            float volume=(float)(1./Math.sqrt(Math.max(1,cluster)));
            at(w,p,SoundEvents.BLOCK_GLASS_HIT,.93f*volume,.79f+.09f*stage+.045f*i);
            at(w,p,stage==3?SoundEvents.BLOCK_AMETHYST_CLUSTER_BREAK:SoundEvents.BLOCK_AMETHYST_BLOCK_BREAK,
                    .92f*volume,.64f+.12f*stage+.047f*i);
        }
    }

    /** Four chime notes lead into the overload. The delayed echo resolves them after the impact. */
    public static void overloadNote(ServerWorld w,Vec3d center,int pressure){
        int semitones=switch(pressure){case 213->0;case 220->3;case 227->7;case 234->10;default->-99;};
        if(semitones==-99)return;
        float pitch=(float)Math.pow(2,(semitones-5)/12.);
        at(w,center,SoundEvents.BLOCK_NOTE_BLOCK_CHIME.value(),2.70f,pitch);
        at(w,center,SoundEvents.BLOCK_NOTE_BLOCK_BASS.value(),2.5f,pitch*.68f);
    }

    static void resolved(ServerWorld w,Vec3d center){
        at(w,center,SoundEvents.BLOCK_NOTE_BLOCK_BELL.value(),2.70f,1.5f);
        at(w,center,SoundEvents.BLOCK_NOTE_BLOCK_CHIME.value(),2.50f,1f);
    }

    private DuskbinderSounds(){}
}
