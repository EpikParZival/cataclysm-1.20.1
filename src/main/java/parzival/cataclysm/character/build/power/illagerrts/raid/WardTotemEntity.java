package parzival.cataclysm.character.build.power.illagerrts.raid;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.block.piston.PistonBehavior;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityGroup;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.Tameable;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.mob.EvokerEntity;
import net.minecraft.entity.mob.VexEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.illagerrts.rts.RaidAftermath;
import parzival.cataclysm.character.build.power.illagerrts.rts.RtsActors;

/** One transient, directly targetable ward keystone per captain. It is not a mob, a drop or a solid obstacle. */
public final class WardTotemEntity extends Entity {
    public static final EntityType<WardTotemEntity> TYPE=FabricEntityTypeBuilder.create(SpawnGroup.MISC,WardTotemEntity::new)
        .dimensions(EntityDimensions.fixed(1.05F,1.15F)).fireImmune().disableSaving().disableSummon()
        .trackRangeBlocks(96).trackedUpdateRate(1).forceTrackedVelocityUpdates(false).build();
    private static final Map<ServerWorld,Map<UUID,WardTotemEntity>> active=new WeakHashMap<>();
    private static final Map<ServerWorld,java.util.ArrayDeque<WardTotemEntity>> retiring=new WeakHashMap<>();
    private static final Map<ServerWorld,java.util.LinkedHashSet<WardTotemEntity>> replays=new WeakHashMap<>();
    private UUID casterId;
    private static final TrackedData<Integer> HITS=DataTracker.registerData(WardTotemEntity.class,TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> CASTER=DataTracker.registerData(WardTotemEntity.class,TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Float> OFFSET_Y=DataTracker.registerData(WardTotemEntity.class,TrackedDataHandlerRegistry.FLOAT);
    private static final int REPLAY_GAP=12;
    private static final String BOLT_HIT="cataclysm_dusk_crown_bolt_";
    private boolean struck;
    private long nextReplayHit=-1;
    public int getHitStage(){return dataTracker.get(HITS);}
    public int getCasterEntityId(){return dataTracker.get(CASTER);}
    public float getCrownOffsetY(){return dataTracker.get(OFFSET_Y);}

    public WardTotemEntity(EntityType<? extends WardTotemEntity> type,World world){
        super(type,world);setNoGravity(true);noClip=true;
    }
    public static void register(){
        Registry.register(Registries.ENTITY_TYPE,Cataclysm.id("duskbinder_ward_totem"),TYPE);
        ServerTickEvents.END_WORLD_TICK.register(w->{
            var old=retiring.remove(w);
            if(old!=null)for(var totem:old)if(!totem.isRemoved())totem.discard();
            // The ward and command advance in world ticks, even when individual entities are not ticking.
            // Copy before callbacks: the third hit removes the physical crown and its pending replay.
            var pending=replays.get(w);
            if(pending!=null)for(var crown:java.util.List.copyOf(pending))crown.advanceReplay(w);
        });
        ServerWorldEvents.UNLOAD.register((server,w)->{active.remove(w);retiring.remove(w);replays.remove(w);});
        ServerLifecycleEvents.SERVER_STOPPED.register(server->{active.clear();retiring.clear();replays.clear();});
    }
    /** The supplied point is the centre of both the model and the real target box. */
    public static void ensure(ServerWorld w,EvokerEntity caster,Vec3d top){
        if(!activeWard(w,caster))return;
        var entries=active.computeIfAbsent(w,k->new HashMap<>());
        var totem=entries.get(caster.getUuid());
        if(totem==null||totem.isRemoved()){
            totem=TYPE.create(w);if(totem==null)return;
            totem.casterId=caster.getUuid();
            totem.dataTracker.set(HITS,Duskbinder.wardTotemHits(caster));
            totem.anchor(caster,top);
            if(w.spawnEntity(totem))entries.put(caster.getUuid(),totem);
        }else totem.anchor(caster,top);
    }
    private void anchor(EvokerEntity caster,Vec3d top){
        dataTracker.set(CASTER,caster.getId());
        dataTracker.set(OFFSET_Y,(float)(top.y-caster.getY()));
        placeCenter(top.x,top.y,top.z);
    }
    private void follow(EvokerEntity caster){
        placeCenter(caster.getX(),caster.getY()+getCrownOffsetY(),caster.getZ());
    }
    private void placeCenter(double x,double y,double z){
        double feet=y-getHeight()*.5;
        if(squaredDistanceTo(x,feet,z)>1.0E-10)setPosition(x,feet,z);
    }
    public static void cleanup(ServerWorld w,EvokerEntity caster){
        var totem=detach(w,caster);
        if(totem!=null)totem.discard();
    }
    /** ENTITY_UNLOAD can run inside a live entity-section iterator. Detach first, then retire only the old instance. */
    public static void cleanupDeferred(ServerWorld w,EvokerEntity caster){
        var totem=detach(w,caster);if(totem==null||totem.isRemoved())return;
        totem.struck=true;
        retiring.computeIfAbsent(w,key->new java.util.ArrayDeque<>()).addLast(totem);
    }
    private static WardTotemEntity detach(ServerWorld w,EvokerEntity caster){
        var entries=active.get(w);if(entries==null)return null;
        var totem=entries.remove(caster.getUuid());if(entries.isEmpty())active.remove(w);
        return totem;
    }
    private static boolean activeWard(ServerWorld w,EvokerEntity caster){
        return caster.getWorld()==w && caster.isAlive() && !caster.isRemoved() && !RaidAftermath.active(caster)
            && !StoppedRaids.get(w).shouldRemove(caster) && Duskbinder.wardTotemEnabled(caster) && DuskbinderWard.has(w,caster);
    }
    public UUID casterId(){return casterId;}
    @Override public void tick(){
        // No physics, gravity, pushing, target acquisition, or area scans.
        if(getWorld().isClient){
            if(getWorld().getEntityById(getCasterEntityId()) instanceof EvokerEntity caster)follow(caster);
            return;
        }
        if(!(getWorld() instanceof ServerWorld w) || (age&3)!=0)return;
        if(casterId==null || !(w.getEntity(casterId) instanceof EvokerEntity caster) || !activeWard(w,caster))discard();
    }
    private void advanceReplay(ServerWorld w){
        if(nextReplayHit<0 || isRemoved() || struck || casterId==null || !(w.getEntity(casterId) instanceof EvokerEntity caster)
                || !activeWard(w,caster)){cancelReplay(w);return;}
        if(w.getTime()<nextReplayHit)return;
        if(!strike(w,caster,getBoundingBox().getCenter()) || isRemoved())cancelReplay(w);
        else nextReplayHit=w.getTime()+REPLAY_GAP;
    }
    private void cancelReplay(ServerWorld w){
        nextReplayHit=-1;
        var pending=replays.get(w);
        if(pending!=null){pending.remove(this);if(pending.isEmpty())replays.remove(w);}
    }
    @Override public void remove(RemovalReason reason){
        super.remove(reason);
        if(getWorld() instanceof ServerWorld w && casterId!=null){
            cancelReplay(w);
            var entries=active.get(w);
            if(entries!=null){entries.remove(casterId,this);if(entries.isEmpty())active.remove(w);}
        }
    }
    @Override public boolean canHit(){return !struck&&!isRemoved();}
    @Override public boolean canBeHitByProjectile(){return canHit();}
    @Override public boolean isAttackable(){return canHit();}
    @Override public boolean isCollidable(){return false;}
    @Override public boolean isPushable(){return false;}
    @Override public boolean isPushedByFluids(){return false;}
    @Override public boolean canAvoidTraps(){return true;}
    @Override public PistonBehavior getPistonBehavior(){return PistonBehavior.IGNORE;}
    @Override protected void initDataTracker(){
        dataTracker.startTracking(HITS,0);
        dataTracker.startTracking(CASTER,-1);
        dataTracker.startTracking(OFFSET_Y,0F);
    }
    @Override public void readCustomDataFromNbt(NbtCompound nbt){}
    @Override protected void writeCustomDataToNbt(NbtCompound nbt){}
    @Override public boolean damage(DamageSource source,float amount){
        if(!(getWorld() instanceof ServerWorld w)||casterId==null||struck||isRemoved()||!(amount>0)||!Float.isFinite(amount)
            || !(w.getEntity(casterId) instanceof EvokerEntity caster)||!activeWard(w,caster)
            || !(source.getAttacker() instanceof LivingEntity attacker)||!attacker.isAlive()||attacker.isSpectator()
            || attacker.getWorld()!=w||!enemy(caster,attacker)||source.isIn(DamageTypeTags.IS_EXPLOSION))return false;
        follow(caster);
        Entity direct=source.getSource();
        Vec3d center=getBoundingBox().getCenter(), impact;
        if(direct==attacker){
            if(!source.isOf(DamageTypes.PLAYER_ATTACK)&&!source.isOf(DamageTypes.MOB_ATTACK)&&!source.isOf(DamageTypes.MOB_ATTACK_NO_AGGRO))return false;
            Vec3d eye=attacker.getEyePos();
            if(getBoundingBox().squaredMagnitude(eye)>36 || w.raycast(new RaycastContext(eye,center,
                    RaycastContext.ShapeType.COLLIDER,RaycastContext.FluidHandling.NONE,attacker)).getType()!=HitResult.Type.MISS)return false;
            impact=getBoundingBox().raycast(eye,center).orElse(center);
        }else if(direct instanceof ProjectileEntity projectile && projectile.getOwner()==attacker && source.isIn(DamageTypeTags.IS_PROJECTILE)){
            // An arrow with Piercing can collide repeatedly with a non-living entity. Deduplicate across crown recasts as well.
            Box box=getBoundingBox().expand(.34);
            Vec3d at=projectile.getPos(),before=new Vec3d(projectile.prevX,projectile.prevY,projectile.prevZ);
            var crossing=box.raycast(at,at.add(projectile.getVelocity()));
            if(crossing.isEmpty()&&!box.contains(at))crossing=box.raycast(before,at);
            if(crossing.isEmpty()&&!box.contains(at))return false;
            // Vanilla inflates the collision box for a projectile. Place the flash on the real surface.
            Vec3d contact=crossing.orElse(at);
            impact=getBoundingBox().raycast(contact,center).orElse(contact);
            return projectileStrike(w,caster,attacker,projectile.getUuid(),impact);
        }else return false;
        return strike(w,caster,impact);
    }

    static WardTotemEntity current(ServerWorld w,UUID owner){
        var entries=active.get(w);
        var crown=entries==null?null:entries.get(owner);
        if(crown==null || !crown.canHit() || !(w.getEntity(owner) instanceof EvokerEntity caster) || !caster.isAlive())return null;
        // A ray may be checked after the caster moves but before the ward's next update.
        crown.follow(caster);
        return crown;
    }

    boolean projectileStrike(ServerWorld w,EvokerEntity caster,LivingEntity attacker,UUID shotId,Vec3d point){
        if(attacker==null||attacker.isSpectator()||!attacker.isAlive()||attacker.getWorld()!=w
                ||!activeWard(w,caster)||!enemy(caster,attacker)||shotId==null)return false;
        String tag=BOLT_HIT+shotId;
        if(caster.getCommandTags().contains(tag))return false;
        if(getHitStage()<2)caster.addCommandTag(tag);
        return strike(w,caster,point);
    }

    /** A single accepted impact always performs exactly one state change, including in playback commands. */
    private boolean strike(ServerWorld w,EvokerEntity caster,Vec3d impact){
        if(struck||isRemoved()||!activeWard(w,caster))return false;
        int stage=Duskbinder.wardTotemHits(caster)+1;
        if(stage>=3){
            struck=true;
            if(!Duskbinder.breakWardTotem(w,caster))return false;
        }else{
            Duskbinder.setCrownChip(caster,stage);
            dataTracker.set(HITS,stage);
        }
        Duskbinder.crownHit(w,caster,impact,stage);
        w.playSound(null,impact.x,impact.y,impact.z,stage==3?parzival.cataclysm.character.build.power.illagerrts.IllagerSounds.WARD_SHATTER:parzival.cataclysm.character.build.power.illagerrts.IllagerSounds.WARD_CRACK,
                SoundCategory.HOSTILE,stage==3?1.3F:1F,stage==3?.72F:1.55F-stage*.17F);
        if(stage==3)w.playSound(null,impact.x,impact.y,impact.z,SoundEvents.ENTITY_ITEM_BREAK,SoundCategory.HOSTILE,.85F,.9F);
        return true;
    }

    static boolean playHits(ServerWorld w,EvokerEntity caster,boolean sequence){
        var ward=Duskbinder.activeWard(caster);
        if(ward==null||!Duskbinder.wardTotemEnabled(caster))return false;
        Vec3d top=ward.center().add(0,ward.radius()+1.25,0);
        ensure(w,caster,top);
        var map=active.get(w);
        var crown=map==null?null:map.get(caster.getUuid());
        if(crown==null||crown.nextReplayHit>=0||!crown.strike(w,caster,top))return false;
        if(sequence && !crown.isRemoved()){
            crown.nextReplayHit=w.getTime()+REPLAY_GAP;
            replays.computeIfAbsent(w,key->new java.util.LinkedHashSet<>()).add(crown);
        }
        return true;
    }
    private static boolean enemy(EvokerEntity caster,LivingEntity attacker){
        // A player can deliberately dismiss their own captain's protection too. The hit still
        // has to be a direct, in-range weapon strike or an actual owned projectile crossing.
        if(attacker instanceof PlayerEntity)return attacker instanceof ServerPlayerEntity;
        if(attacker==caster||caster.isTeammate(attacker)||attacker instanceof RaiderEntity||attacker.getGroup()==EntityGroup.ILLAGER
            || attacker instanceof VexEntity || Duskbinder.isBoundGolem(attacker)||RtsActors.isActor(attacker)||RaidAftermath.active(attacker))return false;
        if(attacker instanceof Tameable companion && companion.getOwner() instanceof ServerPlayerEntity owner)
            return !SeekHornRaid.isProtected(owner)&&RoyalGuards.owner(caster)!=owner&&!caster.isTeammate(owner);
        return true;
    }
}
