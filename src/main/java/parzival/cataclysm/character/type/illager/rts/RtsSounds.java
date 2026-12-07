package parzival.cataclysm.character.type.illager.rts;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import static net.minecraft.sound.SoundCategory.*;
import static net.minecraft.sound.SoundEvents.*;

/** Short positional command signals. Delay is in server ticks; only real accepted orders enqueue notes. */
public final class RtsSounds {
    private RtsSounds(){}
    private record Note(int delay,SoundEvent sample,float volume,float pitch){}
    private static Note n(int delay,SoundEvent sample,double volume,double pitch){
        return new Note(delay,sample,(float)volume,(float)pitch);
    }
    public enum Cue {
        // The Seek horn itself already plays. Answer it with a marching rhythm or a held shield.
        ATTACK(HOSTILE,20,n(0,BLOCK_NOTE_BLOCK_BASEDRUM.value(),.80,.70),n(4,BLOCK_NOTE_BLOCK_SNARE.value(),.57,.82),n(8,BLOCK_NOTE_BLOCK_BASEDRUM.value(),.78,.93)),
        DEFEND(HOSTILE,20,n(0,ITEM_SHIELD_BLOCK,.58,.76),n(5,BLOCK_NOTE_BLOCK_BASS.value(),.72,.79),n(11,BLOCK_NOTE_BLOCK_BASS.value(),.58,.79)),
        RETREAT(HOSTILE,24,n(0,BLOCK_NOTE_BLOCK_BASS.value(),.75,1.05),n(5,BLOCK_NOTE_BLOCK_BASS.value(),.66,.84),n(11,BLOCK_NOTE_BLOCK_BASEDRUM.value(),.64,.63)),
        MUSTER(HOSTILE,28,n(0,BLOCK_NOTE_BLOCK_SNARE.value(),.54,.81),n(4,ITEM_ARMOR_EQUIP_IRON,.46,.88)),
        BUILD_ORDER(BLOCKS,12,n(0,ITEM_BOOK_PAGE_TURN,.54,.91),n(4,BLOCK_WOOD_PLACE,.46,.77)),
        BUILD_COMPLETE(BLOCKS,25,n(0,BLOCK_ANVIL_USE,.47,1.24),n(5,BLOCK_NOTE_BLOCK_BELL.value(),.60,1.0),n(10,BLOCK_NOTE_BLOCK_BELL.value(),.49,1.26)),
        CLAIM(PLAYERS,14,n(0,ITEM_BOOK_PAGE_TURN,.53,.88),n(5,BLOCK_NOTE_BLOCK_HAT.value(),.42,.70)),
        MOBILIZE(HOSTILE,28,n(4,ITEM_ARMOR_EQUIP_IRON,.55,.91),n(8,BLOCK_NOTE_BLOCK_SNARE.value(),.48,.84)),
        STATION(NEUTRAL,32),
        TRADE(NEUTRAL,8,n(0,ITEM_BUNDLE_INSERT,.48,1.02),n(3,ENTITY_EXPERIENCE_ORB_PICKUP,.30,1.25)),
        GUARD_SUMMON(HOSTILE,20,n(0,BLOCK_CHAIN_PLACE,.49,.79),n(3,BLOCK_NOTE_BLOCK_SNARE.value(),.56,.84),n(7,BLOCK_NOTE_BLOCK_BASS.value(),.64,1.12)),
        GUARD_DISMISS(PLAYERS,20,n(0,BLOCK_NOTE_BLOCK_FLUTE.value(),.71,1.12),n(5,BLOCK_NOTE_BLOCK_FLUTE.value(),.64,.84)),
        VICTORY(HOSTILE,60,n(0,BLOCK_NOTE_BLOCK_BASEDRUM.value(),.75,.71),n(3,BLOCK_NOTE_BLOCK_BELL.value(),.76,.94),
                n(8,BLOCK_NOTE_BLOCK_BELL.value(),.72,1.18),n(14,BLOCK_NOTE_BLOCK_BELL.value(),.74,1.40),n(18,ENTITY_PILLAGER_CELEBRATE,.59,.98));
        final SoundCategory category;final int cooldown;final Note[] notes;
        Cue(SoundCategory category,int cooldown,Note... notes){this.category=category;this.cooldown=cooldown;this.notes=notes;}
    }
    private record Key(Cue cue,BlockPos cell){}
    private record Pending(long when,Vec3d at,SoundCategory category,Note note){}
    private static final class Scene{
        final Map<Key,Long> cooldowns=new HashMap<>();
        final List<Pending> pending=new ArrayList<>();
    }
    private static final Map<ServerWorld,Scene> scenes=new WeakHashMap<>();
    public static void register(){
        ServerWorldEvents.UNLOAD.register((server,w)->scenes.remove(w));
        ServerTickEvents.END_WORLD_TICK.register(w->{
            var scene=scenes.get(w);if(scene==null)return;
            long time=w.getTime();
            scene.pending.removeIf(p->{
                if(p.when>time)return false;
                play(w,p.at,p.category,p.note);return true;
            });
            if((time&31)==0){scene.cooldowns.values().removeIf(until->until<=time);
                if(scene.pending.isEmpty()&&scene.cooldowns.isEmpty())scenes.remove(w);}
        });
    }
    public static boolean emit(ServerWorld w,BlockPos at,Cue cue){return emit(w,at.toCenterPos(),cue);}
    public static boolean emit(ServerWorld w,Vec3d at,Cue cue){
        if(!w.isChunkLoaded(BlockPos.ofFloored(at)))return false;
        long time=w.getTime();
        var scene=scenes.computeIfAbsent(w,k->new Scene());
        var b=BlockPos.ofFloored(at);var key=new Key(cue,new BlockPos(b.getX()>>2,b.getY()>>2,b.getZ()>>2));
        if(scene.cooldowns.getOrDefault(key,Long.MIN_VALUE)>time)return false;
        scene.cooldowns.put(key,time+cue.cooldown);
        for(var note:cue.notes){
            if(note.delay==0)play(w,at,cue.category,note);
            else if(scene.pending.size()<192)scene.pending.add(new Pending(time+note.delay,at,cue.category,note));
        }
        return true;
    }
    private static void play(ServerWorld w,Vec3d p,SoundCategory category,Note note){
        if(w.isChunkLoaded(BlockPos.ofFloored(p)))w.playSound(null,p.x,p.y,p.z,note.sample,category,note.volume,note.pitch);
    }
    static void work(ServerWorld w,BlockPos station,RtsJobs.Job job){
        if(job==null||!emit(w,station,Cue.STATION))return;
        SoundEvent tool=switch(job){
            case FARMER->ENTITY_VILLAGER_WORK_FARMER;case FLETCHER->ENTITY_VILLAGER_WORK_FLETCHER;
            case FISHERMAN->ENTITY_VILLAGER_WORK_FISHERMAN;case SHEPHERD->ENTITY_VILLAGER_WORK_SHEPHERD;
            case ARMORER->ENTITY_VILLAGER_WORK_ARMORER;case TOOLSMITH->ENTITY_VILLAGER_WORK_TOOLSMITH;
            case WEAPONSMITH->ENTITY_VILLAGER_WORK_WEAPONSMITH;case BUTCHER->ENTITY_VILLAGER_WORK_BUTCHER;
            case LEATHERWORKER->ENTITY_VILLAGER_WORK_LEATHERWORKER;case LIBRARIAN->ENTITY_VILLAGER_WORK_LIBRARIAN;
            case CARTOGRAPHER->ENTITY_VILLAGER_WORK_CARTOGRAPHER;case CLERIC->ENTITY_VILLAGER_WORK_CLERIC;case MASON->ENTITY_VILLAGER_WORK_MASON;
        };
        w.playSound(null,station,tool,NEUTRAL,.52f,.92f+w.random.nextFloat()*.10f);
    }
}
