package parzival.cataclysm.character.build.power.illagerrts.raid;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.EvokerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameRules;
import net.minecraft.world.event.GameEvent;
import parzival.cataclysm.character.build.power.illagerrts.rts.RtsProtection;
import parzival.cataclysm.combat.kinetic.CrookedBlock;

/** The crown protects the people inside the burst, including enemies. Terrain follows mobGriefing. */
final class WardOverload {
    private WardOverload() {}

    static void explode(ServerWorld world, EvokerEntity caster, Vec3d center, float radius,
                        boolean crowned, List<LivingEntity> occupants) {
        world.emitGameEvent(caster, GameEvent.EXPLODE, center);
        world.playSound(null, center.x,center.y,center.z, SoundEvents.ENTITY_GENERIC_EXPLODE, SoundCategory.HOSTILE,2.4f,.82f);
        world.playSound(null, center.x,center.y,center.z, parzival.cataclysm.character.build.power.illagerrts.IllagerSounds.WARD_SHATTER, SoundCategory.HOSTILE,2.6f,.8f);
        if (crowned) {
            Duskbinder.spendCrownOnOverload(world,caster);
        } else {
            // Damage with an unattributed explosion. A caster's own faction protections must not turn it into friendly fire immunity.
            var damage = world.getDamageSources().explosion(null,null);
            for (var living : occupants) {
                if (living == caster || !living.isAlive()) continue;
                double distance = Math.sqrt(living.getBoundingBox().getCenter().squaredDistanceTo(center));
                living.damage(damage, (float)(8 + 10 * MathHelper.clamp(1 - distance/radius,0,1)));
            }
            // Generic kill bypasses both vanilla held totems and the normal personal phase transition.
            caster.kill();
        }
        if (world.getGameRules().getBoolean(GameRules.DO_MOB_GRIEFING)) {
            excavate(world,center,radius*1.10);
        }
        CaptainWinds.ward(world,caster.getUuid(),center,radius);
        echoes.computeIfAbsent(world,k->new ArrayList<>()).add(new Echo(center,world.getTime()));
    }

    private record Echo(Vec3d center,long start){}
    private static final Map<ServerWorld, List<Echo>> echoes = new IdentityHashMap<>();
    static void register() {
        CaptainWinds.register();
        ServerWorldEvents.UNLOAD.register((s,w)->echoes.remove(w));
        ServerTickEvents.END_WORLD_TICK.register(w->{
            var pending=echoes.get(w);
            if(pending==null)return;
            pending.removeIf(e->{
                long age=w.getTime()-e.start;
                if(age==16)DuskbinderSounds.resolved(w,e.center);
                if(age==10||age==24){
                    var p=e.center;
                    w.playSound(null,p.x,p.y,p.z,age==10?SoundEvents.ENTITY_GENERIC_EXPLODE:parzival.cataclysm.character.build.power.illagerrts.IllagerSounds.WARD_CRACK,
                        SoundCategory.HOSTILE,age==10?1.35f:.9f,age==10?.64f:.78f);
                }
                return age>=24;
            });
            if(pending.isEmpty())echoes.remove(w);
        });
    }

    /** Occupant damage, the crater and its displaced rim all resolve before this game tick finishes. */
    private static void excavate(ServerWorld w,Vec3d center,double radius) {
        BlockPos base=BlockPos.ofFloored(center.x,center.y-.92,center.z);
        int range=(int)Math.ceil(radius+1.65);
        for(int z=-range;z<=range;z++)for(int x=-range;x<=range;x++){
            double d=Math.hypot(x,z);
            if(d<=radius+1.65)affect(w,center,base.add(x,0,z),radius,d);
        }
    }

    private static void affect(ServerWorld w,Vec3d center,BlockPos column,double radius,double d) {
        if(!w.isChunkLoaded(column)||!w.getWorldBorder().contains(column))return;
        double edge=radius+w.random.nextDouble()*.8-.4;
        if(d>edge+1.25)return;
        if(d>=edge-1.0){
            if(w.random.nextFloat()>.48f)return;
            for(int y=2;y>=-4;y--){
                var at=column.up(y);
                if(w.isOutOfHeightLimit(at)||w.getBlockState(at).getCollisionShape(w,at).isEmpty())continue;
                if(!RtsProtection.contains(w,at)&&CrookedBlock.crookable(w,at)){
                    var dir=at.toCenterPos().subtract(center).multiply(1,0,1).normalize();
                    CrookedBlock.crook(w,at,dir.multiply(.12).add(0,-.10,0),17,-1);
                }
                break;
            }
            return;
        }
        double radial=Math.sqrt(Math.max(0,1-d*d/(edge*edge)));
        int down=(int)Math.ceil(2.8*radial), up=(int)Math.ceil(4.5*radial);
        for(int y=-down+1;y<=up;y++){
            var at=column.up(y);
            if(w.isOutOfHeightLimit(at))continue;
            var state=w.getBlockState(at);
            if(state.isAir()||state.hasBlockEntity()||!state.getFluidState().isEmpty()
                ||state.getHardness(w,at)<0||state.getBlock().getBlastResistance()>18
                ||RtsProtection.contains(w,at))continue;
            w.setBlockState(at,Blocks.AIR.getDefaultState(),Block.NOTIFY_ALL);
        }
    }
}
