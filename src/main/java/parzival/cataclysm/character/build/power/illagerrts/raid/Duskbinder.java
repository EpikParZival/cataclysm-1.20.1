package parzival.cataclysm.character.build.power.illagerrts.raid;

import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.*;
import net.minecraft.entity.attribute.*;
import net.minecraft.entity.effect.*;
import net.minecraft.entity.mob.*;
import net.minecraft.entity.passive.IronGolemEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.*;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.*;
import net.minecraft.util.hit.HitResult;
import net.minecraft.world.RaycastContext;
import parzival.cataclysm.character.build.power.illagerrts.rts.RaidAftermath;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;

/** Server-owned spell phases. Bound vanilla entities retain their identities and inventories. */
public final class Duskbinder {
    private Duskbinder() {}
    public static final double WARD_CENTER_HEIGHT=.9;
    public static final String TAG="cataclysm_duskbinder";
    private static final String OWNER="cataclysm_dusk_owner_", GOLEM="cataclysm_dusk_golem", VEX="cataclysm_dusk_vex",
            LINK="cataclysm_dusk_link", FANG="cataclysm_dusk_fang", ARROW="cataclysm_dusk_arrow";
    private static final String PHASE_II="cataclysm_dusk_phase_ii", OLD_LIFE="cataclysm_dusk_ward_life", WARD_BROKEN="cataclysm_dusk_ward_broken";
    public static final Identifier WARD_FX=new Identifier("cataclysm","dusk_ward");
    public static final Identifier FX=new Identifier("cataclysm","duskbinder_fx");
    public static final int ECLIPSE=0, TENDRIL=1, FANG_WARN=2, BITE=3, SINK=4, AURA=5, TAKEOVER=6;
    private static final UUID SPEED=UUID.fromString("5348959e-2bf3-4719-9932-4c7a132c90a9"),
            ARMOR=UUID.fromString("90331639-c19e-4288-b49b-c92e51637c85");
    private static final Map<ServerWorld,Registry> WORLDS=new WeakHashMap<>();
    private static class Registry {
        final Map<UUID,Cast> captains=new HashMap<>();
        final Set<UUID> children=new HashSet<>();
        final Set<UUID> unloadedCaptains=new HashSet<>();
    }
    private static class Cast {
        int poseUntil,age,nextCorrupt=32,nextFang=104;
        Vec3d fang; int fangAt; EvokerFangsEntity jaw;
        DuskSerpents serpents;
        final Set<UUID> previousGolems=new HashSet<>();
        final Map<UUID,Vec3d> rooted=new HashMap<>();
        final Map<UUID,Integer> corruptAt=new HashMap<>();
    }
    public interface Pose {void cataclysm$pose(int kind);}
    public interface CasterMark {boolean cataclysm$duskRenderer(); void cataclysm$markDuskRenderer(); boolean cataclysm$duskPhase(); void cataclysm$duskPhase(boolean v);}
    public interface GolemStage {int cataclysm$duskStage(); void cataclysm$duskStage(int stage);}
    public interface Giant {boolean cataclysm$isGiant(); void cataclysm$setGiant(boolean value); boolean cataclysm$quietFang(); void cataclysm$markQuietFang();}
    private static Registry registry(ServerWorld w){return WORLDS.computeIfAbsent(w,k->new Registry());}
    public static boolean isCaptain(Entity e){return e instanceof EvokerEntity && e.getCommandTags().contains(TAG);}
    public static boolean isPhaseTwo(EvokerEntity e){return ((CasterMark)e).cataclysm$duskPhase();}
    public static boolean hasWardLife(LivingEntity e){return e.getWorld() instanceof ServerWorld w && DuskbinderGifts.get(w).has(e.getUuid());}
    static void giveWardLife(ServerWorld w,EvokerEntity caster,LivingEntity recipient){
        if(wardTotemEnabled(caster))DuskbinderGifts.get(w).grant(caster.getUuid(),recipient.getUuid());
    }
    public static boolean wardShattered(EvokerEntity caster){return caster.getCommandTags().contains("cataclysm_dusk_ward_shattered");}
    /** Moving ward encountered by a swept real Sorcery stun projectile. */
    public record BeamContact(EvokerEntity caster,Vec3d center,float radius,long opening,Vec3d hit){}
    public static BeamContact wardBeamContact(ServerWorld w,Vec3d from,Vec3d to){return DuskbinderWard.contact(w,from,to);}
    public static BeamContact activeWard(EvokerEntity e){return e.getWorld() instanceof ServerWorld w?DuskbinderWard.describe(w,e):null;}
    public static int wardCrackStage(EvokerEntity e){return e.getWorld() instanceof ServerWorld w?DuskbinderWard.crackStage(w,e):0;}
    public static void wardCrack(EvokerEntity e,int stage,Vec3d hit){if(e.getWorld() instanceof ServerWorld w)DuskbinderWard.crack(w,e,stage,List.of(hit));}
    public static void wardCracks(EvokerEntity e,int stage,List<Vec3d> contacts){
        if(e.getWorld() instanceof ServerWorld w)DuskbinderWard.crack(w,e,stage,contacts);
    }
    public static List<Vec3d> wardCrackPoints(EvokerEntity e){
        return e.getWorld() instanceof ServerWorld w?DuskbinderWard.crackPoints(w,e):List.of();
    }
    public static void wardBeamRipple(EvokerEntity caster,Vec3d contact,int beams){
        if(caster.getWorld() instanceof ServerWorld w)DuskbinderWard.beamRipple(w,caster,contact,beams);
    }
    public static void shatterWard(EvokerEntity e,Vec3d hit){if(e.getWorld() instanceof ServerWorld w)DuskbinderWard.shatter(w,e,hit);}
    // Entity command tags are saved on the captain, including while its temporary ward and crown are unloaded.
    public static void shatterWard(EvokerEntity e,List<Vec3d> hits){
        if(e.getWorld() instanceof ServerWorld w&&!hits.isEmpty())DuskbinderWard.shatter(w,e,hits);
    }
    private static final String CROWN_CHIP_1="cataclysm_dusk_crown_chip_1", CROWN_CHIP_2="cataclysm_dusk_crown_chip_2";
    public static int wardTotemHits(EvokerEntity caster){
        var tags=caster.getCommandTags();
        return tags.contains(WARD_BROKEN)?3:tags.contains(CROWN_CHIP_2)?2:tags.contains(CROWN_CHIP_1)?1:0;
    }
    static void setCrownChip(EvokerEntity caster,int hits){
        if(hits==1)caster.addCommandTag(CROWN_CHIP_1);
        else if(hits==2){caster.addCommandTag(CROWN_CHIP_2);caster.removeScoreboardTag(CROWN_CHIP_1);}
    }
    public static boolean wardTotemEnabled(EvokerEntity caster){return isCaptain(caster)&&!caster.getCommandTags().contains(WARD_BROKEN);}
    public static void crownHit(ServerWorld w,EvokerEntity caster,Vec3d at,int stage){DuskbinderWard.crownHit(w,caster,at,stage);}
    public static boolean breakWardTotem(ServerWorld w,EvokerEntity caster){
        return breakWardTotem(w,caster,false);
    }
    private static boolean breakWardTotem(ServerWorld w,EvokerEntity caster,boolean unloading){
        if(caster.getWorld()!=w||!wardTotemEnabled(caster))return false;
        caster.addCommandTag(WARD_BROKEN);
        DuskbinderGifts.get(w).revoke(caster.getUuid());
        DuskbinderWard.onTotemBroken(w,caster,unloading);
        return true;
    }
    public static boolean saveFromDeath(LivingEntity victim,DamageSource source){
        if(!(victim.getWorld() instanceof ServerWorld w)||source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY))return false;
        if(isCaptain(victim)&&victim instanceof EvokerEntity ev && !ev.getCommandTags().contains(PHASE_II)
                &&!ev.isRemoved()&&!RaidAftermath.active(ev)&&!StoppedRaids.get(w).shouldRemove(ev)
                &&(!RoyalGuards.isGuard(ev)||RoyalGuards.owner(ev)!=null)){
            enterSecondPhase(w,ev,false);
            return true;
        }
        if(!DuskbinderGifts.get(w).spend(victim.getUuid()))return false;
        victim.setHealth(1);revivalEffects(victim);
        if(victim instanceof ServerPlayerEntity)w.sendEntityStatus(victim,EntityStatuses.USE_TOTEM_OF_UNDYING);
        else sound(w,victim.getPos(),SoundEvents.ITEM_TOTEM_USE,.85f,1.12f);
        return true;
    }
    static void spendCrownOnOverload(ServerWorld w,EvokerEntity ev){
        if(!isPhaseTwo(ev))enterSecondPhase(w,ev,true);
        else sound(w,ev.getPos(),SoundEvents.ITEM_TOTEM_USE,1.15f,.82f);
        w.sendEntityStatus(ev,EntityStatuses.USE_TOTEM_OF_UNDYING);
    }
    private static void enterSecondPhase(ServerWorld w,EvokerEntity ev,boolean keepHealth){
        // Mark before sending events so reentrant damage and reload can never trigger a second transition.
        ev.addCommandTag(PHASE_II);((CasterMark)ev).cataclysm$duskPhase(true);DuskbinderGifts.get(w).spend(ev.getUuid());
        ev.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(112);
        ev.setHealth(keepHealth?Math.max(ev.getHealth(),64):64);revivalEffects(ev);DuskbinderWard.phase(w,ev);
        var state=registry(w).captains.computeIfAbsent(ev.getUuid(),ignored->new Cast());
        state.nextFang=Math.min(state.nextFang,state.age+38);state.nextCorrupt=Math.min(state.nextCorrupt,state.age+27);
        guards(w,ev);
        sound(w,ev.getPos(),SoundEvents.ITEM_TOTEM_USE,1.15f,.82f);
    }
    private static void revivalEffects(LivingEntity v){
        v.clearStatusEffects();
        v.addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION,160,1,false,false,true));
        v.addStatusEffect(new StatusEffectInstance(StatusEffects.ABSORPTION,100,1,false,false,true));
        v.addStatusEffect(new StatusEffectInstance(StatusEffects.FIRE_RESISTANCE,400,0,false,false,true));
    }
    public static boolean isBoundGolem(Entity e){return e instanceof IronGolemEntity && e.getCommandTags().contains(GOLEM);}
    public static boolean isGuardian(Entity e){return e instanceof VexEntity && e.getCommandTags().contains(VEX);}
    public static int stage(IronGolemEntity g){return ((GolemStage)g).cataclysm$duskStage();}
    public static boolean giant(EvokerFangsEntity e){return ((Giant)e).cataclysm$isGiant();}
    private static UUID ownerId(Entity e){
        for(String tag:e.getCommandTags()) if(tag.startsWith(OWNER))try{return UUID.fromString(tag.substring(OWNER.length()));}catch(IllegalArgumentException ex){return null;}
        return null;
    }
    private static EvokerEntity master(Entity e){
        if(!(e.getWorld() instanceof ServerWorld w))return null;
        UUID id=ownerId(e);
        return id!=null && w.getEntity(id) instanceof EvokerEntity ev && active(ev)?ev:null;
    }
    private static boolean active(EvokerEntity e){return isCaptain(e)&&e.isAlive()&&!e.isRemoved()&&!RaidAftermath.active(e)
            &&e.getWorld() instanceof ServerWorld w&&!StoppedRaids.get(w).shouldRemove(e)
            &&(!RoyalGuards.isGuard(e)||RoyalGuards.owner(e)!=null);}
    private static void bind(ServerWorld w,Entity e,EvokerEntity ev,String type){
        e.addCommandTag(type);e.addCommandTag(OWNER+ev.getUuid());registry(w).children.add(e.getUuid());
    }
    public static void equip(EvokerEntity e){
        e.addCommandTag(TAG);((CasterMark)e).cataclysm$markDuskRenderer();e.setCustomName(Text.literal("The Duskbinder"));e.setPersistent();e.setCanPickUpLoot(false);
        e.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(90);
        e.setHealth(e.getMaxHealth());
        if(e.getWorld() instanceof ServerWorld w && w.getEntity(e.getUuid())==e)registry(w).captains.putIfAbsent(e.getUuid(),new Cast());
    }
    public static EvokerEntity create(ServerWorld w,Vec3d pos){
        var e=EntityType.EVOKER.create(w); if(e==null)return null;
        e.refreshPositionAndAngles(pos.x,pos.y,pos.z,0,0);
        if(!w.isSpaceEmpty(e))return null;
        e.initialize(w,w.getLocalDifficulty(e.getBlockPos()),SpawnReason.EVENT,null,null);
        equip(e);return w.spawnEntity(e)?e:null;
    }
    public static void init(){
        WardOverload.register();
        DuskSerpentBurial.register();
        ServerLivingEntityEvents.AFTER_DEATH.register((victim,source)->{
            if(victim.getWorld() instanceof ServerWorld w){
                if(isCaptain(victim)){
                    var caster=(EvokerEntity)victim;breakWardTotem(w,caster);DuskbinderWard.close(w,caster);
                    stopSerpents(w,caster,registry(w).captains.get(caster.getUuid()));
                    var r=WORLDS.get(w);if(r!=null)unbindAll(w,caster.getUuid(),r);
                }
                DuskbinderGifts.get(w).spend(victim.getUuid());
            }
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((victim,source,amount)->{
            Entity attacker=source.getAttacker();Entity direct=source.getSource();
            if(direct instanceof PersistentProjectileEntity arrow && arrow.getCommandTags().contains(ARROW)){
                var ev=master(arrow);return ev!=null&&valid(ev,victim);
            }
            if(attacker!=null && (isGuardian(attacker)||isBoundGolem(attacker))){
                var ev=master(attacker);return ev!=null && (!(attacker instanceof IronGolemEntity g)||stage(g)==4) && valid(ev,victim);
            }
            return true;
        });
        ServerEntityEvents.ENTITY_LOAD.register((e,w)->{
            // Earlier unsourced gifts cannot be safely attributed to an active caster.
            if(e.getCommandTags().contains(OLD_LIFE))e.removeScoreboardTag(OLD_LIFE);
            if(isCaptain(e)){((CasterMark)e).cataclysm$markDuskRenderer();((CasterMark)e).cataclysm$duskPhase(e.getCommandTags().contains(PHASE_II));registry(w).captains.putIfAbsent(e.getUuid(),new Cast());}
            if(ownerId(e)!=null)registry(w).children.add(e.getUuid());
            if(e instanceof VexEntity v && v.getOwner() instanceof EvokerEntity ev && isCaptain(ev)){
                // These guards are leased to the captain and are released with him. Do not let
                // the vanilla 128-block hostile despawn rule remove them mid-raid.
                v.setPersistent();
                if(!isGuardian(v))bind(w,v,ev,VEX);
            }
            if(e instanceof EvokerFangsEntity f){
                if(f.getCommandTags().contains(FANG))((Giant)f).cataclysm$setGiant(true);
                if(giant(f)||isCaptain(f.getOwner()))((Giant)f).cataclysm$markQuietFang();
            }
            if(e instanceof PersistentProjectileEntity p && !p.getCommandTags().contains(ARROW) && p.getOwner() instanceof PillagerEntity shooter){
                var caster=DuskbinderWard.bowSource(w,shooter);
                if(caster!=null){p.setDamage(p.getDamage()*1.35);bind(w,p,caster,ARROW);}
            }
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((e,w)->{
            if(e.getRemovalReason()!=null&&e.getRemovalReason().shouldDestroy()){
                if(isCaptain(e))breakWardTotem(w,(EvokerEntity)e,true);
                if(e instanceof LivingEntity)DuskbinderGifts.get(w).spend(e.getUuid());
            }
            DuskbinderWard.entityUnloaded(w,e);var r=WORLDS.get(w);if(r==null)return;
            if(e instanceof EvokerEntity ev)stopSerpents(w,ev,r.captains.get(e.getUuid()));
            r.captains.remove(e.getUuid());r.children.remove(e.getUuid());
            // Tracking events can run inside a live vanilla section iterator. Never remove another entity here.
            if(isCaptain(e))r.unloadedCaptains.add(e.getUuid());
        });
        ServerWorldEvents.UNLOAD.register((server,w)->{WORLDS.remove(w);DuskbinderWard.unloadWorld(w);});
        ServerTickEvents.END_WORLD_TICK.register(w->{
            var r=WORLDS.get(w);if(r==null)return;
            for(var id:List.copyOf(r.unloadedCaptains)){
                r.unloadedCaptains.remove(id);
                if(!r.captains.containsKey(id))unbindAll(w,id,r);
            }
            for(var id:List.copyOf(r.captains.keySet())){
                var state=r.captains.get(id);
                if(state==null)continue;
                var entity=w.getEntity(id);
                if(entity instanceof EvokerEntity ev && active(ev)){tick(w,ev,state);continue;}
                if(entity instanceof EvokerEntity ev)stopSerpents(w,ev,state);
                unbindAll(w,id,r);
                if(!(entity instanceof EvokerEntity ev)){r.captains.remove(id);continue;}
                if(!isCaptain(ev)||!ev.isAlive()||RaidAftermath.active(ev)||StoppedRaids.get(w).shouldRemove(ev)){
                    breakWardTotem(w,ev);
                    DuskbinderWard.close(w,ev);
                }else{
                    // A loaded royal captain keeps an already raised shield while his commander is away.
                    DuskbinderWard.tick(w,ev);
                }
                ((Pose)ev).cataclysm$pose(-1);
            }
            // Reconcile loaded minions even if their summoner was in an unloaded chunk at dismissal.
            if(w.getTime()%10==0)for(var id:List.copyOf(r.children)){
                var child=w.getEntity(id);if(child==null){r.children.remove(id);continue;}
                var caster=master(child);
                if(caster==null||caster.squaredDistanceTo(child)>72*72){release(child,r);continue;}
                var state=r.captains.get(caster.getUuid());
                if(state==null||isBoundGolem(child)&&!state.corruptAt.containsKey(id)
                        ||child.getCommandTags().contains(LINK)){release(child,r);continue;}
                if(child instanceof VexEntity v){
                    if(v.getOwner()!=caster)v.setOwner(caster);v.setBounds(caster.getBlockPos());
                    v.setTarget(valid(caster,caster.getTarget())?caster.getTarget():null);
                    if(v.squaredDistanceTo(caster)>15*15 && v.getTarget()==null)v.getMoveControl().moveTo(caster.getX(),caster.getY()+2,caster.getZ(),1);
                }
            }
        });
    }
    private static void stopSerpents(ServerWorld world,EvokerEntity caster,Cast state){
        if(state==null||state.serpents==null)return;
        state.serpents=null;
        DuskSerpentFx.clear(world,caster.getId(),caster.getPos());
        DuskSerpentBurial.releaseOwner(world,caster.getUuid());
    }
    private static DuskSerpents serpents(Cast state){
        if(state.serpents==null)state.serpents=new DuskSerpents();
        return state.serpents;
    }
    private static void unbindAll(ServerWorld w,UUID owner,Registry r){
        for(var id:List.copyOf(r.children)){var e=w.getEntity(id);if(e!=null&&owner.equals(ownerId(e)))release(e,r);}
    }
    private static void release(Entity e,Registry r){
        r.children.remove(e.getUuid());UUID id=ownerId(e);
        if(id!=null)e.removeScoreboardTag(OWNER+id);
        if(e instanceof IronGolemEntity golem){
            e.removeScoreboardTag(GOLEM);((GolemStage)golem).cataclysm$duskStage(0);
            golem.setTarget(null);golem.setAttacker(null);golem.setAngryAt(null);golem.setAngerTime(0);
            golem.getNavigation().stop();
        }else if(e instanceof PillagerEntity p){
            e.removeScoreboardTag(LINK);p.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED).removeModifier(SPEED);
            p.getAttributeInstance(EntityAttributes.GENERIC_ARMOR).removeModifier(ARMOR);
        }else if(isGuardian(e)||e.getCommandTags().contains(FANG)||e.getCommandTags().contains(ARROW))e.discard();
    }
    private static boolean valid(EvokerEntity e,LivingEntity t){return t!=null&&!isBoundGolem(t)&&!isGuardian(t)&&RaidCaptains.canAttack(e,t);}
    /** Applied to both natural and commanded target goals on bound vanilla mobs. */
    public static boolean denyTarget(MobEntity m,LivingEntity t){
        if(t==null)return false;
        if(isBoundGolem(m)||isGuardian(m)){
            EvokerEntity ev=master(m);return ev==null || m instanceof IronGolemEntity g&&stage(g)<4 || !valid(ev,t);
        }
        return isBoundGolem(t) && (m instanceof RaiderEntity || isGuardian(m));
    }
    public static boolean denyFang(EvokerFangsEntity fang,LivingEntity target){
        if(giant(fang))return true; // giant bite has one area-wide impact in tick().
        return fang.getOwner() instanceof EvokerEntity ev&&isCaptain(ev)&&(!active(ev)||!valid(ev,target));
    }
    private static void tick(ServerWorld w,EvokerEntity e,Cast s){
        s.age++;
        if(s.age==s.poseUntil)((Pose)e).cataclysm$pose(-1);
        if(s.age==1||s.age%100==0)guards(w,e);
        if(s.age%26==1)fx(w,AURA,e.getPos(),e.getPos(),e.getId());
        var t=e.getTarget();boolean combat=valid(e,t)&&e.canSee(t)&&e.squaredDistanceTo(t)<32*32;
        if(combat&&s.age>=s.nextCorrupt && e.squaredDistanceTo(t)<=16*16)castCorruption(w,e,s);
        DuskbinderWard.tick(w,e);
        if(combat&&s.age>=20&&!wardShattered(e)&&!DuskbinderWard.has(w,e))castWard(w,e,s);
        if(s.fang==null){
            if(DuskSerpents.enabled(e))serpents(s).tick(w,e,s.age);
            else if(combat&&s.age>=s.nextFang)castFang(w,e,s,t);
        }
        if(s.fang!=null)tickBite(w,e,s);
        for(var id:List.copyOf(s.corruptAt.keySet())){
            if(!(w.getEntity(id) instanceof IronGolemEntity g)||!g.isAlive()||!e.getUuid().equals(ownerId(g))){s.corruptAt.remove(id);s.rooted.remove(id);continue;}
            int age=s.age-s.corruptAt.get(id);
            if(age>640||e.squaredDistanceTo(g)>48*48){release(g,registry(w));s.corruptAt.remove(id);s.rooted.remove(id);continue;}
            int channel=isPhaseTwo(e)?24:36;int stage=age>=channel?4:Math.min(3,1+age/(channel/3));((GolemStage)g).cataclysm$duskStage(stage);
            if(stage<4){
                g.getNavigation().stop();g.setTarget(null);g.setVelocity(Vec3d.ZERO);g.setForwardSpeed(0);
                Vec3d anchor=s.rooted.get(id);if(anchor!=null&&g.squaredDistanceTo(anchor)>.0001)g.requestTeleport(anchor.x,anchor.y,anchor.z);
            }else if(s.age%6==0){
                LivingEntity prey=valid(e,t)&&g.squaredDistanceTo(t)<22*22?t:null;
                if(prey==null)prey=w.getEntitiesByClass(LivingEntity.class,g.getBoundingBox().expand(13),a->valid(e,a)&&g.canSee(a))
                        .stream().min(Comparator.comparingDouble(g::squaredDistanceTo)).orElse(null);
                g.setTarget(prey);
                if(prey==null&&g.squaredDistanceTo(e)>25)g.getNavigation().startMovingTo(e,.95);
            }
        }
    }
    private static void castWard(ServerWorld w,EvokerEntity e,Cast s){
        boolean second=isPhaseTwo(e);
        DuskbinderWard.open(w,e,second);
        e.getLookControl().lookAt(e.getX(),e.getY()-.5,e.getZ());((Pose)e).cataclysm$pose(TENDRIL);s.poseUntil=s.age+14;
        DuskbinderSounds.raise(w,e.getPos());
    }
    private static void castCorruption(ServerWorld w,EvokerEntity e,Cast s){
        corruption(w,e,s);s.nextCorrupt=s.age+(isPhaseTwo(e)?125:185);
    }
    private static boolean castFang(ServerWorld w,EvokerEntity e,Cast s,LivingEntity t){
        if(s.fang!=null||!startBite(w,e,s,t))return false;
        s.nextFang=s.age+(isPhaseTwo(e)?82:112);return true;
    }
    static boolean commandWard(ServerWorld w,EvokerEntity e){
        var s=registry(w).captains.get(e.getUuid());
        if(s==null||!active(e)||wardShattered(e))return false;
        if(DuskbinderWard.has(w,e))return true;
        castWard(w,e,s);
        return true;
    }
    static boolean commandCorruption(ServerWorld w,EvokerEntity e,IronGolemEntity g){
        var s=registry(w).captains.get(e.getUuid());
        if(s==null||!active(e)||!valid(e,g)||s.previousGolems.contains(g.getUuid()))return false;
        castCorruption(w,e,s);
        corruptInWard(w,e,g);
        return isBoundGolem(g);
    }
    static boolean commandFang(ServerWorld w,EvokerEntity e,LivingEntity t){
        var s=registry(w).captains.get(e.getUuid());
        if(s==null||s.fang!=null||!active(e)||!valid(e,t))return false;
        return DuskSerpents.enabled(e)?serpents(s).command(w,e,s.age,t):castFang(w,e,s,t);
    }
    private static void guards(ServerWorld w,EvokerEntity e){
        int n=0;for(var id:registry(w).children)if(w.getEntity(id) instanceof VexEntity v&&v.isAlive()&&e.getUuid().equals(ownerId(v)))n++;
        while(n<(isPhaseTwo(e)?3:2)){var v=EntityType.VEX.create(w);if(v==null)break;
            v.refreshPositionAndAngles(e.getX()+(n==0?-1.35:1.35),e.getY()+1.35,e.getZ(),e.getYaw(),0);
            v.initialize(w,w.getLocalDifficulty(e.getBlockPos()),SpawnReason.MOB_SUMMONED,null,null);
            v.setOwner(e);v.setBounds(e.getBlockPos());v.setPersistent();bind(w,v,e,VEX);
            if(!w.spawnEntity(v)){registry(w).children.remove(v.getUuid());break;}n++;
        }
    }
    private static void corruption(ServerWorld w,EvokerEntity e,Cast s){
        ((Pose)e).cataclysm$pose(ECLIPSE);s.poseUntil=s.age+16;
        fx(w,ECLIPSE,e.getPos(),e.getPos(),e.getId());
        DuskbinderSounds.corruption(w,e.getPos());
        var victims=w.getEntitiesByClass(LivingEntity.class,e.getBoundingBox().expand(14),a->valid(e,a)&&e.squaredDistanceTo(a)<=14*14&&e.canSee(a));
        victims.sort(Comparator.comparingDouble(e::squaredDistanceTo));
        for(var a:victims){
            if(a instanceof IronGolemEntity golem){
                if(wardShattered(e))corruptInWard(w,e,golem);
            }else{
                a.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS,45,0,false,false,true),e);
                a.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS,80,0,false,false,true),e);
            }
        }
    }
    static void corruptInWard(ServerWorld w,EvokerEntity e,IronGolemEntity g){
        var s=registry(w).captains.get(e.getUuid());
        if(s==null||!valid(e,g)||!s.previousGolems.add(g.getUuid()))return;
        bind(w,g,e,GOLEM);s.corruptAt.put(g.getUuid(),s.age);s.rooted.put(g.getUuid(),g.getPos());
        g.setTarget(null);g.getNavigation().stop();((GolemStage)g).cataclysm$duskStage(1);
        fx(w,TAKEOVER,e.getPos(),g.getPos(),g.getId());DuskbinderSounds.takeover(w,g.getPos());
    }
    private static boolean startBite(ServerWorld w,EvokerEntity e,Cast s,LivingEntity t){
        Vec3d pos=t.getPos();var ray=w.raycast(new RaycastContext(pos.add(0,1.3,0),pos.add(0,-5,0),RaycastContext.ShapeType.COLLIDER,RaycastContext.FluidHandling.NONE,e));
        if(ray.getType()!=HitResult.Type.BLOCK||ray.getSide()!=Direction.UP)return false;
        s.fang=ray.getPos();s.fangAt=s.age;((Pose)e).cataclysm$pose(FANG_WARN);s.poseUntil=s.age+20;
        fx(w,FANG_WARN,s.fang,s.fang,t.getId());
        DuskbinderSounds.jawOpens(w,s.fang);
        return true;
    }
    private static void tickBite(ServerWorld w,EvokerEntity e,Cast s){
        Vec3d p=s.fang;int age=s.age-s.fangAt;
        if(age==12){
            var f=new EvokerFangsEntity(w,p.x,p.y,p.z,e.getYaw()*(float)Math.PI/180,0,e);
            ((Giant)f).cataclysm$setGiant(true);bind(w,f,e,FANG);if(w.spawnEntity(f))s.jaw=f;
        }
        if(age==20&&s.jaw!=null&&s.jaw.isAlive()){
            fx(w,BITE,p,p,e.getId());DuskbinderSounds.chomp(w,p);
            for(var a:w.getEntitiesByClass(LivingEntity.class,new Box(p.add(-2.8,-.4,-2.8),p.add(2.8,3.8,2.8)),v->valid(e,v))){
                if(a.getPos().subtract(p).horizontalLengthSquared()>2.8*2.8)continue;
                if(w.raycast(new RaycastContext(p.add(0,.35,0),a.getEyePos(),RaycastContext.ShapeType.COLLIDER,RaycastContext.FluidHandling.NONE,e)).getType()!=HitResult.Type.MISS)continue;
                if(!a.damage(w.getDamageSources().indirectMagic(e,e),isPhaseTwo(e)?16:12))continue;
                Vec3d pull=p.subtract(a.getPos()).multiply(.32,0,.32);a.addVelocity(pull.x,-1.15,pull.z);a.velocityModified=true;
                a.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS,16,3,false,false,true),e);
                fx(w,SINK,a.getPos(),p,a.getId());
            }
        }
        if(age>=38){s.fang=null;s.jaw=null;}
    }
    private static void sound(ServerWorld w,Vec3d p,SoundEvent sound,float volume,float pitch){w.playSound(null,p.x,p.y,p.z,sound,SoundCategory.HOSTILE,volume,pitch);}
    private static void fx(ServerWorld w,int kind,Vec3d a,Vec3d b,int id){
        for(var player:w.getPlayers())if(player.networkHandler!=null&&player.squaredDistanceTo(a)<=72*72){
            var buf=PacketByteBufs.create();buf.writeByte(kind);buf.writeDouble(a.x);buf.writeDouble(a.y);buf.writeDouble(a.z);
            buf.writeDouble(b.x);buf.writeDouble(b.y);buf.writeDouble(b.z);buf.writeVarInt(id);ServerPlayNetworking.send(player,FX,buf);
        }
    }
}
