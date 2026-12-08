package parzival.cataclysm.character.build.power.illagerrts.raid;

import java.util.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.minecraft.entity.*;
import net.minecraft.entity.boss.*;
import net.minecraft.entity.mob.*;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.*;
import net.minecraft.village.raid.Raid;
import parzival.cataclysm.character.build.power.illagerrts.rts.*;

public final class RaidCaptains {
    private RaidCaptains() {}
    private static final Map<ServerWorld,Set<RaiderEntity>> tracked = new IdentityHashMap<>();
    private static final Map<RaiderEntity,ServerBossBar> bars = new IdentityHashMap<>();

    public static void register() {
        CaptainEventCommand.trackProps();
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.ALLOW_DAMAGE.register((victim,source,amount)->
            !Duskbinder.isBoundGolem(victim) || !(source.getAttacker() instanceof RaiderEntity
            || source.getAttacker()!=null && (Duskbinder.isGuardian(source.getAttacker()) || Duskbinder.isBoundGolem(source.getAttacker()))));
        ServerEntityEvents.ENTITY_LOAD.register((entity,world)->{
            if (entity instanceof RaiderEntity r && (CaptainKind.of(r)!=null || BeastTamer.isMount(r) || RoyalGuards.isEscortMember(r)))
                {
                tracked.computeIfAbsent(world,k->new LinkedHashSet<>()).add(r);
                if(RoyalGuards.isEscortMember(r))RoyalDismissal.loaded(world,r);
            }
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((entity,world)->{
            if (entity instanceof RaiderEntity r) {
                if(RoyalGuards.isEscortMember(r)){
                    var state=RoyalEscortState.get(world);
                    if(r.getRemovalReason()!=null && r.getRemovalReason().shouldDestroy())state.removeMember(r);
                    else state.remember(r);
                    RoyalDismissal.unloaded(r);
                }
                var set=tracked.get(world); if(set!=null)set.remove(r); hide(r); }
        });
        ServerTickEvents.END_WORLD_TICK.register(w->{
            var set=tracked.get(w); if(set==null)return;
            for(var r : List.copyOf(set)) {
                if(r.isRemoved()) {set.remove(r);hide(r);continue;}
                if(RoyalGuards.isDeparting(r)){RoyalDismissal.tick(w,r);continue;}
                if(RoyalGuards.isEscortMember(r) && RoyalGuards.superseded(w,r)) {r.discard();hide(r);continue;}
                if(!r.isAlive() || RaidAftermath.active(r) || StoppedRaids.get(w).shouldRemove(r)) { hide(r);continue; }
                if(BeastTamer.isCaptain(r) || BeastTamer.isMount(r)) BeastTamer.tick(r);
                var kind=CaptainKind.of(r);
                if(kind!=null && r.age%5==0) updateBar(r,kind);
            }
        });
        ServerWorldEvents.UNLOAD.register((s,w)->{var members=tracked.remove(w);if(members!=null)members.forEach(RaidCaptains::hide);});
        CommandRegistrationCallback.EVENT.register((dispatcher,registry,environment)->{
            var root=CommandManager.literal("illagerrts").requires(s->s.hasPermissionLevel(2)
                || s.getEntity() instanceof ServerPlayerEntity p && RtsEngine.authorized(p));
            var summon=CommandManager.literal("summon_captain");
            var guards=CommandManager.literal("summon_royal_guards");
            for(var kind:CaptainKind.values()) {
                summon.then(summonCommand(kind.id,kind));
                root.then(summonCommand("summon_"+kind.id,kind));
                guards.then(CommandManager.literal(kind.id).executes(ctx->RoyalGuards.summon(ctx.getSource(),kind)));
            }
            dispatcher.register(root.then(summon).then(guards).then(CaptainEventCommand.commands()));
        });
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<net.minecraft.server.command.ServerCommandSource> summonCommand(String name,CaptainKind kind) {
        return CommandManager.literal(name)
            .requires(s->s.hasPermissionLevel(2) || s.getEntity() instanceof ServerPlayerEntity p && RtsEngine.authorized(p))
            .executes(ctx->summonOne(ctx.getSource(),kind,null))
            .then(CommandManager.argument("position",net.minecraft.command.argument.BlockPosArgumentType.blockPos())
                .executes(ctx->summonOne(ctx.getSource(),kind,net.minecraft.command.argument.BlockPosArgumentType.getLoadedBlockPos(ctx,"position"))));
    }
    private static int summonOne(net.minecraft.server.command.ServerCommandSource s,CaptainKind kind,BlockPos requested) {
        var world=s.getWorld();
        var pos=requested!=null?requested:RtsActors.standingPosition(world,
            BlockPos.ofFloored(s.getPosition().add(Vec3d.fromPolar(0,s.getRotation().y).multiply(5))).down());
        if(pos==null || !world.getWorldBorder().contains(pos) || create(kind,world,Vec3d.ofBottomCenter(pos))==null) {
            s.sendError(Text.literal("The captain needs more open ground."));return 0;
        }
        s.sendFeedback(()->Text.literal("Summoned "+kind.title+"."),false);return 1;
    }

    static List<RaiderEntity> loaded(ServerWorld world){return List.copyOf(tracked.getOrDefault(world,Set.of()));}
    static void retirePrevious(ServerWorld world,UUID owner) {
        for(var w:world.getServer().getWorlds()) for(var r:List.copyOf(tracked.getOrDefault(w,Set.of())))
            if(owner.equals(RoyalGuards.ownerId(r)) && RoyalGuards.superseded(w,r)) { r.discard(); hide(r); }
    }
    static void hide(RaiderEntity mob){var bar=bars.remove(mob);if(bar!=null)bar.clearPlayers();}
    private static void updateBar(RaiderEntity mob,CaptainKind kind) {
        var bar=bars.computeIfAbsent(mob,m->new ServerBossBar(Text.literal(kind.title),kind.color,BossBar.Style.PROGRESS));
        if(kind==CaptainKind.DUSKBINDER && mob instanceof EvokerEntity ev && Duskbinder.isPhaseTwo(ev)
                && bar.getColor()!=BossBar.Color.YELLOW){
            bar.setName(Text.literal("The Duskbinder — Phase II"));bar.setColor(BossBar.Color.YELLOW);
        }
        float hp=mob.getHealth(), max=mob.getMaxHealth();
        if(kind==CaptainKind.BEAST_TAMER && mob instanceof PillagerEntity p) {
            var mount=BeastTamer.mount(p); max+=mount==null?72:mount.getMaxHealth(); if(mount!=null && mount.isAlive())hp+=mount.getHealth();
        }
        bar.setPercent(MathHelper.clamp(hp/max,0,1));
        var watchers=PlayerLookup.tracking(mob);
        for(var p:List.copyOf(bar.getPlayers())) if(!watchers.contains(p)||p.squaredDistanceTo(mob)>64*64)bar.removePlayer(p);
        for(var p:watchers) if(p.squaredDistanceTo(mob)<=64*64 && !bar.getPlayers().contains(p))bar.addPlayer(p);
    }
    public static boolean canAttack(RaiderEntity caster,LivingEntity target) {
        if(target==null || !CaptainEventCommand.allowsPracticeTarget(caster,target) || !caster.isAlive() || RaidAftermath.active(caster) || !target.isAlive() || target.isSpectator()
            || caster.getWorld()!=target.getWorld() || target instanceof RaiderEntity || target instanceof VexEntity
            || Duskbinder.isBoundGolem(target) || caster.isTeammate(target) || RtsActors.isActor(target)
            || RaidAftermath.active(target) || RtsProtection.protects(target)
            || !(caster.getWorld() instanceof ServerWorld w) || StoppedRaids.get(w).shouldRemove(caster))return false;
        if(target instanceof PlayerEntity){
            if(!(target instanceof ServerPlayerEntity p) || p.isCreative() || SeekHornRaid.isProtected(p) || !w.getServer().isPvpEnabled())return false;
            ServerPlayerEntity owner=RoyalGuards.owner(caster);
            if(owner==null && caster.getRaid() instanceof CommandedRaid raid && raid.cataclysm$getCommander()!=null)
                owner=w.getServer().getPlayerManager().getPlayer(raid.cataclysm$getCommander());
            if(owner!=null && (owner==p || owner.isTeammate(p) || !owner.shouldDamagePlayer(p)))return false;
        }
        return SeekHornRaid.orderAllows(caster,target);
    }
    static RaiderEntity create(CaptainKind kind,ServerWorld world,Vec3d feet) {
        if(kind==CaptainKind.BEAST_TAMER)return BeastTamer.create(world,feet);
        if(kind==CaptainKind.DUSKBINDER)return Duskbinder.create(world,feet);
        var e=EntityType.ILLUSIONER.create(world);if(e==null)return null;
        e.refreshPositionAndAngles(feet.x,feet.y,feet.z,world.random.nextFloat()*360,0);
        if(!world.isSpaceEmpty(e))return null;
        e.initialize(world,world.getLocalDifficulty(e.getBlockPos()),SpawnReason.EVENT,null,null);
        IllusionerCaptain.equip(e);return world.spawnEntity(e)?e:null;
    }
    public static void spawnForWave(Raid raid,ServerWorld world,BlockPos ground,int totalWaves) {
        if(((CommandedRaid)raid).cataclysm$getCommander()==null)return;
        int wave=raid.getGroupsSpawned();
        var kind=CaptainKind.forWave(((RtsArmy.ArmyRaid)raid).cataclysm$armyOption(),wave,totalWaves);
        if(kind==null)return;
        var previous=raid.getCaptain(wave);
        if(previous!=null && CaptainKind.of(previous)!=null)return;
        RaiderEntity captain=null;
        for(int i=0;i<32 && captain==null;i++){
            int dx=i==0?0:(int)Math.round(Math.cos(i*2.39996)*(2+i/3));
            int dz=i==0?0:(int)Math.round(Math.sin(i*2.39996)*(2+i/3));
            var feet=RtsActors.standingPosition(world,ground.add(dx,0,dz));
            if(feet!=null)captain=create(kind,world,Vec3d.ofBottomCenter(feet));
        }
        if(captain==null)return;
        raid.addRaider(wave,captain,null,true);
        if(captain.getVehicle() instanceof RaiderEntity mount)raid.addRaider(wave,mount,null,true);
        if(previous!=null) {
            previous.setPatrolLeader(false);
            if(ItemStack.areEqual(previous.getEquippedStack(EquipmentSlot.HEAD),Raid.getOminousBanner()))
                previous.equipStack(EquipmentSlot.HEAD,ItemStack.EMPTY);
        }
        captain.setPatrolLeader(true);raid.setWaveCaptain(wave,captain);
    }
}
