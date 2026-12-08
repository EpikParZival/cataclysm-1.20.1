package parzival.cataclysm.character.build.power.illagerrts.raid;

import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.entity.Entity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.character.build.power.illagerrts.IllagerSounds;

/**
 * Short diegetic accents. Nearby units playing the same accent share a sound source. The war drums, the snare, the
 * bowstring, the fire and the bellow are the Illager RTS's own ({@link IllagerSounds}, 2026-12-08); the rest vanilla.
 */
public final class IllagerBattleSounds {
    public enum Cue {
        RALLY(IllagerSounds.WAR_DRUM,.95f,1.0f),
        BELLOW_ECHO(IllagerSounds.BELLOW,.55f,.82f),
        BELLOW_END(IllagerSounds.WAR_DRUM,.70f,.74f),
        CHARGE_STEP(IllagerSounds.WAR_DRUM,.90f,1.06f),
        CHARGE_ANSWER(IllagerSounds.SNARE,.62f,1.0f),
        CHARGE_RELEASE(IllagerSounds.WAR_DRUM,1.0f,1.32f),
        BOW_DRAW(SoundEvents.ITEM_CROSSBOW_LOADING_MIDDLE,.70f,.82f),
        BOW_RELEASE(IllagerSounds.BOWSTRING,.75f,1.0f),
        FIRE_VOLLEY(IllagerSounds.FIRE_WHOOSH,.62f,1.18f),
        TORCH_CAST(IllagerSounds.FIRE_WHOOSH,.70f,.86f),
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
        source.playSound(IllagerSounds.BELLOW,2.2F,1.0F);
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
