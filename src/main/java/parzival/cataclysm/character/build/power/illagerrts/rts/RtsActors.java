package parzival.cataclysm.character.build.power.illagerrts.rts;

import java.util.*;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.block.BellBlock;
import net.minecraft.block.Blocks;
import net.minecraft.entity.*;
import net.minecraft.entity.ai.NoPenaltyTargeting;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.ai.pathing.Path;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.character.build.power.illagerrts.raid.RtsFaction;
import parzival.cataclysm.character.build.power.illagerrts.raid.SeekHornRaid;

public final class RtsActors {
    public static final String TAG="cataclysm_rts", BUILDER="rts_builder", CITIZEN="rts_citizen", GUARD="rts_guard", MILITARY="rts_military", MILITIA="rts_militia";
    public static final String SENTRY = "rts_sentry";
    static final String GROUP="rts_group_";
    private RtsActors() {}
    public static boolean isActor(Entity e){return e.getCommandTags().contains(TAG);}
    public static boolean role(Entity e,String role){return e.getCommandTags().contains(role);}
    public static boolean belongs(Entity e,String id){return e.getCommandTags().contains(GROUP+id);}
    public static String group(Entity e){return e.getCommandTags().stream().filter(t->t.startsWith(GROUP)).map(t->t.substring(GROUP.length())).findFirst().orElse("");}
    public static RtsState.Settlement area(RaiderEntity mob){
        if(!(mob.getWorld() instanceof ServerWorld world))return null;
        return RtsState.get(world.getServer()).areas.stream().filter(a->a.matches(group(mob))&&a.dimension.equals(RtsEngine.dimension(world))).findFirst().orElse(null);
    }
    public static boolean isResident(Entity e){return isActor(e)&&(role(e,CITIZEN)||role(e,GUARD));}
    public static boolean canFight(RaiderEntity mob){
        if(role(mob,MILITARY) || role(mob,SENTRY))return true;
        var a=area(mob);return a!=null&&a.bellRung&&(role(mob,GUARD)||role(mob,MILITIA));
    }
    public static boolean nearHome(RtsState.Settlement area,Vec3d pos,int margin){
        return area.footprint().stream().anyMatch(r->pos.x>=r.min().getX()-margin&&pos.x<=r.max().getX()+1+margin
                &&pos.z>=r.min().getZ()-margin&&pos.z<=r.max().getZ()+1+margin);
    }
    public static EntityType<? extends RaiderEntity> residentType(int roll){
        return roll<10?EntityType.PILLAGER:roll<20?EntityType.EVOKER:roll<50?EntityType.VINDICATOR:EntityType.PILLAGER;
    }
    public static RaiderEntity spawnResident(ServerWorld world,BlockPos ground,String group,int roll){
        BlockPos feet=standingPosition(world,ground);if(feet==null)return null;
        RaiderEntity mob=(roll==100?EntityType.ILLUSIONER:residentType(roll)).create(world);
        mob.addCommandTag(TAG);mob.addCommandTag(roll<10?GUARD:CITIZEN);mob.addCommandTag(GROUP+group);mob.addCommandTag("rts_typed_resident");
        mob.setPersistent();mob.setAbleToJoinRaid(false);mob.setCanPickUpLoot(false);mob.setPosition(Vec3d.ofBottomCenter(feet));
        mob.getAttributeInstance(EntityAttributes.GENERIC_FOLLOW_RANGE).setBaseValue(64);restoreWeapon(mob);
        ((RtsTrades.Holder)mob).cataclysm$setSettlementTrader(isResident(mob));
        return world.spawnEntity(mob)?mob:null;
    }
    public static void restoreWeapon(RaiderEntity mob){
        net.minecraft.item.Item item=role(mob,GUARD)?Items.IRON_SWORD
                :mob instanceof net.minecraft.entity.mob.VindicatorEntity?Items.IRON_AXE
                :mob instanceof net.minecraft.entity.mob.IllusionerEntity?Items.BOW
                :mob instanceof net.minecraft.entity.mob.PillagerEntity?Items.CROSSBOW:Items.AIR;
        mob.equipStack(EquipmentSlot.MAINHAND,new ItemStack(item));mob.setEquipmentDropChance(EquipmentSlot.MAINHAND,0);
    }
    public static void register(){
        RtsTrades.register();
        RtsJobs.register();
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AFTER_DEATH.register((entity,source)->{
            if(entity.getWorld() instanceof ServerWorld world&&entity instanceof RaiderEntity mob&&role(mob,MILITARY)){
                var state=RtsState.get(world.getServer());for(var b:state.buildings)if(b.garrison.remove(mob.getUuid()))state.markDirty();
            }
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, world) -> {
            if (entity instanceof RaiderEntity mob && role(mob, SENTRY)
                    && mob.getRemovalReason() != null && mob.getRemovalReason().shouldDestroy()) {
                var area = area(mob);
                if (area != null && area.posts.remove(mob.getUuid()) != null) RtsState.get(world.getServer()).markDirty();
            }
        });
        ServerEntityEvents.ENTITY_LOAD.register((entity,world)->{
            if(!(entity instanceof RaiderEntity mob)||!isActor(mob))return;
            mob.setAbleToJoinRaid(false);
            ((RtsTrades.Holder)mob).cataclysm$setSettlementTrader(isResident(mob));
            var state=RtsState.get(world.getServer());String group=group(mob);
            boolean exists=role(mob,BUILDER)?state.buildings.stream().anyMatch(b->b.id.equals(group))
                    :role(mob,MILITARY)?state.buildings.stream().anyMatch(b->b.id.equals(group)&&b.complete)
                    :state.areas.stream().anyMatch(a->a.matches(group)&&a.dimension.equals(RtsEngine.dimension(world)));
            if (!exists || role(mob, SENTRY) && !area(mob).posts.containsKey(mob.getUuid())) mob.discard();
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((victim,source,amount)->{
            if(victim instanceof RaiderEntity mob&&isResident(mob)&&source.getAttacker() instanceof LivingEntity threat&&validThreat(threat)){
                var area=area(mob);if(area!=null)raiseAlarm((ServerWorld)mob.getWorld(),area,threat);
            }return true;
        });
    }
    public static RaiderEntity spawn(ServerWorld world,BlockPos ground,String role,String group){
        BlockPos feet=standingPosition(world,ground);
        if(feet==null)return null;
        RaiderEntity mob=(role.equals(MILITARY)&&world.random.nextBoolean()?EntityType.VINDICATOR:EntityType.PILLAGER).create(world);
        mob.addCommandTag(TAG);mob.addCommandTag(role);mob.addCommandTag(GROUP+group);
        mob.setPersistent();mob.setAbleToJoinRaid(false);mob.setCanPickUpLoot(false);mob.setPosition(Vec3d.ofBottomCenter(feet));
        if(role.equals(GUARD)||role.equals(CITIZEN)||role.equals(BUILDER))mob.getAttributeInstance(EntityAttributes.GENERIC_FOLLOW_RANGE).setBaseValue(128);
        mob.equipStack(EquipmentSlot.MAINHAND,role.equals(GUARD)||role.equals(MILITARY)?new ItemStack(Items.IRON_SWORD):ItemStack.EMPTY);
        mob.setEquipmentDropChance(EquipmentSlot.MAINHAND,0);
        if(role.equals(MILITARY)){
            var state=RtsState.get(world.getServer());var building=state.buildings.stream().filter(b->b.id.equals(group)).findFirst().orElse(null);
            if(building!=null&&building.kind!=BuildingKind.CAMP){mob.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(36);mob.setHealth(36);
                mob.getMainHandStack().addEnchantment(net.minecraft.enchantment.Enchantments.SHARPNESS,building.kind==BuildingKind.OUTPOST?1:2);}
        }
        ((RtsTrades.Holder)mob).cataclysm$setSettlementTrader(isResident(mob));
        return world.spawnEntity(mob)?mob:null;
    }
    public static BlockPos standingPosition(ServerWorld world,BlockPos ground){
        for(int dy=0;dy<=16;dy++)for(int sign:new int[]{1,-1}){
            BlockPos feet=ground.up(1+dy*sign);
            if(!world.isChunkLoaded(feet)||!world.getWorldBorder().contains(feet))continue;
            if(world.getBlockState(feet.down()).isSideSolidFullSquare(world,feet.down(),Direction.UP)
                    &&world.getBlockState(feet).getCollisionShape(world,feet).isEmpty()
                    &&world.getBlockState(feet.up()).getCollisionShape(world,feet.up()).isEmpty()
                    &&world.getFluidState(feet).isEmpty())return feet;
        }return null;
    }
    public static List<RaiderEntity> residents(ServerWorld world,RtsState.Settlement area){
        return world.getEntitiesByClass(RaiderEntity.class,area.box().expand(48),m->area.matches(group(m))&&m.isAlive());
    }
    public static void tickSettlements(MinecraftServer server,RtsState state){
        for(var area:state.areas){
            ServerWorld world=RtsEngine.world(server,area.dimension);if(world==null||!world.isChunkLoaded(area.center()))continue;
            if (area.defense) {
                RtsSentry.reinforce(world, state, area);
                continue;
            }
            var mobs=residents(world,area);
            if(area.alarmUntil>0&&world.getTime()>=area.alarmUntil){
                area.alarmUntil=0;area.bellRung=false;area.threat=null;area.messenger=null;area.bell=null;area.militia.clear();
                for(var mob:mobs)if(role(mob,CITIZEN)){mob.removeScoreboardTag(MILITIA);if(role(mob,"rts_typed_resident"))restoreWeapon(mob);else mob.equipStack(EquipmentSlot.MAINHAND,ItemStack.EMPTY);mob.setTarget(null);}
                state.markDirty();
            }
            if(area.threat!=null&&!area.bellRung&&(area.messenger==null||!(world.getEntity(area.messenger) instanceof LivingEntity messenger)||!messenger.isAlive())
                    &&world.getTime()%60==0)chooseMessenger(world,area);
            int cap=Math.min(RtsConfig.INSTANCE.maxResidentsPerArea,Math.max(2,(int)(area.size()/128)+state.population()/10));
            if(area.threat==null&&world.getTime()>=area.nextSpawn&&mobs.size()<cap){
                BlockPos ground=area.randomGround(world.random);
                spawnResident(world,ground,area.id,world.random.nextInt(100));
                if(mobs.size()+1<cap&&world.random.nextInt(200)==0)spawnResident(world,area.randomGround(world.random),area.id,100);
                area.nextSpawn=world.getTime()+100;state.markDirty();
            }
        }
    }
    public static boolean validThreat(LivingEntity target) {
        return RtsFaction.enemy(target);
    }
    public static void raiseAlarm(ServerWorld world,RtsState.Settlement area,LivingEntity threat){
        if(!validThreat(threat))return;
        if(area.threat!=null){if(area.alarmUntil>0)area.alarmUntil=world.getTime()+1200;return;}
        area.threat=threat.getUuid();area.alarmUntil=world.getTime()+1200;
        area.bellRung=false;chooseMessenger(world,area);
    }
    public static void chooseMessenger(ServerWorld world,RtsState.Settlement area){
        area.messenger=null;area.bell=null;
        var guards=residents(world,area).stream().sorted(Comparator.comparingInt(m->role(m,GUARD)?0:1)).toList();
        List<BlockPos> availableBells=new ArrayList<>();
        for(int x=(area.min.getX()-24)>>4;x<=(area.max.getX()+24)>>4;x++)for(int z=(area.min.getZ()-24)>>4;z<=(area.max.getZ()+24)>>4;z++){
            if(!world.isChunkLoaded(x,z))continue;
            for(var entry:world.getChunk(x,z).getBlockEntities().entrySet())if(entry.getValue() instanceof net.minecraft.block.entity.BellBlockEntity
                    &&area.box().expand(24).contains(entry.getKey().toCenterPos()))availableBells.add(entry.getKey());
        }
        for(var guard:guards){
            List<BlockPos> bells=new ArrayList<>(availableBells);BlockPos center=guard.getBlockPos();
            bells.sort(Comparator.comparingDouble(p->p.getSquaredDistance(center)));
            for(BlockPos bell:bells){Path path=guard.getNavigation().findPathTo(bell,2);if(path!=null&&path.reachesTarget()){
                area.bell=bell;area.messenger=guard.getUuid();RtsState.get(world.getServer()).markDirty();return;
            }}
        }
        RtsState.get(world.getServer()).markDirty();RtsEngine.notifyOwner(world.getServer(),"Settlement under attack! No guard can reach a bell.");
    }
    public static void mobilize(ServerWorld world,RtsState.Settlement area){
        if(area.bellRung||area.bell==null||!world.getBlockState(area.bell).isOf(Blocks.BELL)||area.messenger==null
                ||!(world.getEntity(area.messenger) instanceof RaiderEntity messenger)||messenger.squaredDistanceTo(area.bell.toCenterPos())>9)return;
        area.bellRung=true;
        ((BellBlock)Blocks.BELL).ring(null,world,area.bell,null);
        RtsSounds.emit(world,area.bell,RtsSounds.Cue.MOBILIZE);
        var civilians=residents(world,area).stream().filter(m->role(m,CITIZEN)).sorted(Comparator.comparing(Entity::getUuid)).toList();
        for(int i=0;i<civilians.size();i++){
            var mob=civilians.get(i);boolean armed=i<(civilians.size()+1)/2;
            if(armed){area.militia.add(mob.getUuid());mob.addCommandTag(MILITIA);if(role(mob,"rts_typed_resident"))restoreWeapon(mob);else mob.equipStack(EquipmentSlot.MAINHAND,new ItemStack(Items.IRON_SWORD));}
        }
        area.messenger=null;area.alarmUntil=world.getTime()+1200;RtsState.get(world.getServer()).markDirty();
        RtsEngine.notifyOwner(world.getServer(),"Alarm! Half of the citizens are defending the settlement.");
    }

    public static final class Target extends Goal {
        private final RaiderEntity mob;private int scan;
        public Target(RaiderEntity mob){this.mob=mob;setControls(EnumSet.of(Control.TARGET));}
        @Override public boolean canStart(){return isActor(mob);}
        @Override public boolean shouldContinue(){return canStart();}
        @Override public boolean shouldRunEveryTick(){return true;}
        @Override public void start(){scan=0;tick();}
        @Override public void tick(){
            if (role(mob, SENTRY)) {
                if (--scan <= 0 || mob.getTarget() != null && !RtsSentry.inRange(mob, mob.getTarget())) {
                    mob.setTarget(RtsSentry.findTarget(mob));
                    scan = 5;
                }
                return;
            }
            if (mob.getTarget() != null && !validThreat(mob.getTarget())) mob.setTarget(null);
            if(--scan>0)return;scan=10;LivingEntity target=null;
            if(role(mob,MILITARY))target=SeekHornRaid.findTarget(mob);
            else if(canFight(mob)){
                var area=area(mob);if(area!=null&&area.threat!=null&&mob.getWorld() instanceof ServerWorld world&&world.getEntity(area.threat) instanceof LivingEntity e&&validThreat(e)&&nearHome(area,e.getPos(),32))target=e;
            }
            mob.setTarget(target);if(role(mob,CITIZEN)&&!role(mob,MILITIA)&&!role(mob,"rts_typed_resident"))mob.equipStack(EquipmentSlot.MAINHAND,ItemStack.EMPTY);
        }
        @Override public void stop(){mob.setTarget(null);}
    }
    public static final class Melee extends MeleeAttackGoal {
        private final RaiderEntity mob;
        public Melee(RaiderEntity mob){super(mob,1.1,false);this.mob=mob;}
        private boolean active(){return isActor(mob)&&canFight(mob)&&(mob.getMainHandStack().isOf(Items.IRON_SWORD)||mob.getMainHandStack().isOf(Items.IRON_AXE));}
        @Override public boolean canStart(){return active()&&super.canStart();}
        @Override public boolean shouldContinue(){return active()&&super.shouldContinue();}
    }
    public static final class RingBell extends Goal {
        private final RaiderEntity mob;private RtsState.Settlement area;private int ticks;
        public RingBell(RaiderEntity mob){this.mob=mob;setControls(EnumSet.of(Control.MOVE,Control.LOOK));}
        @Override public boolean canStart(){area=area(mob);return area!=null&&mob.getUuid().equals(area.messenger)&&area.bell!=null;}
        @Override public boolean shouldContinue(){return canStart()&&ticks<400;}
        @Override public boolean shouldRunEveryTick(){return true;}
        @Override public void start(){ticks=0;}
        @Override public void tick(){
            ticks++;if(area==null||area.bell==null)return;
            if(mob.squaredDistanceTo(area.bell.toCenterPos())<=9){mobilize((ServerWorld)mob.getWorld(),area);mob.getNavigation().stop();}
            else if(ticks%20==1)mob.getNavigation().startMovingTo(area.bell.getX()+0.5,area.bell.getY(),area.bell.getZ()+0.5,1.35);
        }
        @Override public void stop(){mob.getNavigation().stop();if(area!=null&&ticks>=400){area.messenger=null;RtsState.get(mob.getServer()).markDirty();}}
    }
    public static final class Flee extends Goal {
        private final RaiderEntity mob;private RtsState.Settlement area;private int ticks;
        public Flee(RaiderEntity mob){this.mob=mob;setControls(EnumSet.of(Control.MOVE));}
        @Override public boolean canStart(){area=area(mob);return isResident(mob)&&area!=null&&area.threat!=null&&!mob.getUuid().equals(area.messenger)&&(!area.bellRung||!canFight(mob));}
        @Override public boolean shouldContinue(){return canStart();}
        @Override public boolean shouldRunEveryTick(){return true;}
        @Override public void start(){ticks=0;tick();}
        @Override public void tick(){if(ticks++%20!=0)return;var threat=((ServerWorld)mob.getWorld()).getEntity(area.threat);
            Vec3d danger=threat==null?area.center().toCenterPos():threat.getPos();
            Vec3d dest=NoPenaltyTargeting.findFrom(mob,16,7,danger);if(dest!=null&&!nearHome(area,dest,32))dest=area.randomGround(mob.getRandom()).up().toCenterPos();if(dest!=null)mob.getNavigation().startMovingTo(dest.x,dest.y,dest.z,1.3);
        }
        @Override public void stop(){mob.getNavigation().stop();}
    }
    public static final class StayHome extends Goal {
        private final RaiderEntity mob;private BlockPos destination;
        public StayHome(RaiderEntity mob){this.mob=mob;setControls(EnumSet.of(Control.MOVE));}
        @Override public boolean canStart(){
            if(!isActor(mob)||mob.getTarget()!=null)return false;
            var area=area(mob);destination=null;
            if(area!=null&&!nearHome(area,mob.getPos(),24)&&area.threat==null)destination=area.randomGround(mob.getRandom()).up();
            return destination!=null;
        }
        @Override public void start(){mob.getNavigation().startMovingTo(destination.getX()+0.5,destination.getY(),destination.getZ()+0.5,1.0);}
        @Override public boolean shouldContinue(){return !mob.getNavigation().isIdle()&&mob.squaredDistanceTo(destination.toCenterPos())>4;}
    }
}
