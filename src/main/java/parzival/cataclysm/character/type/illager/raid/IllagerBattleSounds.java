package parzival.cataclysm.character.type.illager.raid;

import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.entity.Entity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;

/** Short diegetic accents. Nearby units playing the same accent share a sound source. */
public final class IllagerBattleSounds {
    public enum Cue {
        RALLY(SoundEvents.BLOCK_NOTE_BLOCK_BASEDRUM.value(),.9f,.70f),
        BELLOW_ECHO(SoundEvents.BLOCK_NOTE_BLOCK_DIDGERIDOO.value(),.72f,.67f),
        BELLOW_END(SoundEvents.BLOCK_NOTE_BLOCK_BASS.value(),.60f,.53f),
        CHARGE_STEP(SoundEvents.BLOCK_NOTE_BLOCK_BASEDRUM.value(),.88f,.72f),
        CHARGE_ANSWER(SoundEvents.BLOCK_NOTE_BLOCK_SNARE.value(),.53f,.78f),
        CHARGE_RELEASE(SoundEvents.BLOCK_NOTE_BLOCK_BASEDRUM.value(),.89f,.94f),
        BOW_DRAW(SoundEvents.ITEM_ARMOR_EQUIP_LEATHER,.75f,.88f),
        BOW_RELEASE(SoundEvents.BLOCK_NOTE_BLOCK_HARP.value(),.50f,.76f),
        FIRE_VOLLEY(SoundEvents.ITEM_FIRECHARGE_USE,.41f,1.52f),
        TORCH_CAST(SoundEvents.ITEM_FIRECHARGE_USE,.52f,.83f),
        KINDLE(SoundEvents.BLOCK_CAMPFIRE_CRACKLE,.68f,1.48f),
        TNT_PLACE(SoundEvents.BLOCK_WOOL_PLACE,.80f,.63f);
        final SoundEvent sound; final float volume,pitch;
        Cue(SoundEvent sound,float volume,float pitch){this.sound=sound;this.volume=volume;this.pitch=pitch;}
    }

    private record Echo(Cue type, Vec3d position, long tick) {}
    private static final Map<ServerWorld,ArrayList<Echo>> recent = new WeakHashMap<>();
    private IllagerBattleSounds(){}
    public static void startBellow(Entity source) {
        source.playSound(SoundEvents.ENTITY_RAVAGER_ROAR,2.4F,.67F);
        source.playSound(SoundEvents.ENTITY_WARDEN_SONIC_BOOM,1.35F,.68F);
    }
    public static void bellowEcho(Entity source,Vec3d origin,int elapsed) {
        if(elapsed==5) at(source,origin,Cue.BELLOW_ECHO);
        if(elapsed==11) at(source,origin,Cue.BELLOW_END);
    }
    public static void play(Entity source, Cue cue) { at(source,source.getPos(),cue); }
    public static void at(Entity source, Vec3d point, Cue cue) {
        if (!(source.getWorld() instanceof ServerWorld w) || source.isSilent()) return;
        long tick=w.getTime();
        var echoes=recent.computeIfAbsent(w,key->new ArrayList<>());
        echoes.removeIf(e->tick-e.tick>=6);
        for(var e:echoes)
            if(e.type==cue && e.position.squaredDistanceTo(point)<14*14) return;
        if(echoes.size()>=96) echoes.remove(0);
        echoes.add(new Echo(cue,point,tick));
        w.playSound(null,point.x,point.y,point.z,cue.sound,SoundCategory.HOSTILE,cue.volume,cue.pitch);
    }
}
