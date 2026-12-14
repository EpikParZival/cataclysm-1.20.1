package parzival.cataclysm.character.build.power.sorcery;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.mob.IllusionerEntity;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.character.build.power.illagerrts.raid.Duskbinder;
import parzival.cataclysm.character.build.power.illagerrts.raid.IllusionerCaptain;

/**
 * The raid captains' clashes and Sorcery's beams (2026-12-08: beams only). A solo beam keeps out of a captain's
 * channels and joins an ordinary clash; a beam on the Illusioner Captain is readied along with, answered and lost to
 * him; a stun blast or a beam he cannot see never starts his duel; and removing him ends it harmlessly.
 */
public final class CaptainBeamIntegrationGameTest implements FabricGameTest {
    @GameTest(templateName=EMPTY_STRUCTURE, batchId="sorcery_captain_beam_integration")
    public void soloBeamCanJoinOrdinaryClashesButCannotHijackCaptainChannels(TestContext ctx) {
        ServerWorld world=ctx.getWorld();
        Vec3d at=Vec3d.ofCenter(ctx.getAbsolutePos(new BlockPos(1,48,1)));
        List<LivingEntity> actors=new ArrayList<>();
        try {
            var caster=spawn(world,EntityType.ARMOR_STAND,at,actors);
            var state=Sorcery.casterOf(caster);
            var config=Sorcery.config();
            var freeBeam=Sorcery.startBeam(caster,state,config);
            var hand=Sorcery.handOf(caster);

            var boss=spawn(world,EntityType.EVOKER,at.add(0,0,9),actors);
            ArmorStandEntity channeler=spawn(world,EntityType.ARMOR_STAND,at.add(0,0,-1),actors);
            var contact=new Duskbinder.BeamContact(boss,boss.getEyePos(),3,world.getTime(),at);
            ctx.assertTrue(DuskWardClash.play(world,List.of(channeler),contact,()->true),"A ward channel must open");
            var ward=Sorcery.casterOf(channeler).clash;
            freeBeam.point=ward.point;
            ctx.assertTrue(!Sorcery.meets(freeBeam,caster,state,hand,config) && state.clash==freeBeam
                            && ward.members.equals(List.of(channeler)) && DuskWardClash.attackingBeams(boss)==1,
                    "An intersecting solo beam must leave the ward channel and its attacker count unchanged");
            Sorcery.endClash(ward);

            var captain=spawn(world,EntityType.ILLUSIONER,at.add(-3,0,5),actors);
            captain.addCommandTag(IllusionerCaptain.TAG);
            var practice=spawn(world,EntityType.HUSK,at.add(3,0,5),actors);
            ctx.assertTrue(IllusionerCounterClash.play(captain,practice),"The practice caster must start charging at the captain");
            var practiceBeam=Sorcery.startBeam(practice,Sorcery.casterOf(practice),config,captain);
            ctx.assertTrue(IllusionerCounterClash.answer(practiceBeam,practice,captain)
                            && IllusionerCounterClash.channeling(captain),"The captain must answer the practice beam with a real counterclash");
            var duel=Sorcery.casterOf(captain).clash;
            freeBeam.point=duel.point;
            ctx.assertTrue(!Sorcery.meets(freeBeam,caster,state,hand,config) && state.clash==freeBeam
                            && duel.members.equals(List.of(captain,practice)),
                    "An intersecting solo beam must not add another caster to the captain's counterclash");
            Sorcery.endClash(duel);

            var left=spawn(world,EntityType.ARMOR_STAND,at.add(-3,0,5),actors);
            var right=spawn(world,EntityType.ARMOR_STAND,at.add(3,0,5),actors);
            var ordinary=Sorcery.startClash(world,List.of(left,right),at.add(0,1.4,5),false);
            freeBeam.point=ordinary.point;
            ctx.assertTrue(Sorcery.meets(freeBeam,caster,state,hand,config) && state.clash==ordinary
                            && ordinary.members.equals(List.of(left,right,caster)),
                    "The same solo beam must still join an ordinary clash on contact");
            ctx.complete();
        } finally {
            forget(actors);
        }
    }

    @GameTest(templateName=EMPTY_STRUCTURE, batchId="captain_beam_duel", tickLimit=800)
    public void beamAtCaptainIsReadiedAnsweredAndStillLost(TestContext ctx) {
        var w=ctx.getWorld();var p=ctx.getAbsolutePos(new BlockPos(0,38,0));
        floor(w,p.down(),22);
        whenArenaReady(ctx,p.south(8),9,()->{
            boolean pvp=w.getServer().isPvpEnabled();w.getServer().setPvpEnabled(true);
            var shooter=player(w,p);var c=captain(w,p.south(16));
            var config=Sorcery.config();
            IllusionerCounterClash.readies(c,shooter,config.beamChargeTicks/2,config.beamChargeTicks);
            var ready=Sorcery.CASTERS.get(c.getUuid());
            boolean readied=ready!=null && ready.holding && Math.abs(ready.charge-.5F)<.01F;
            Sorcery.startBeam(shooter,Sorcery.casterOf(shooter),config,c);
            long started=w.getTime();int[] active={0};boolean[] heldSixSeconds={false},done={false};
            ctx.runAtEveryTick(()->{
                if(done[0])return;
                if(IllusionerCounterClash.channeling(c)){active[0]++;Sorcery.INSTANCE.onStrike(shooter,0);}
                if(w.getTime()-started==123)heldSixSeconds[0]=IllusionerCounterClash.channeling(c)&&shooter.getHealth()==160;
                if(w.getTime()-started<190)return;
                done[0]=true;
                try{
                    ctx.assertTrue(readied,"Charging a beam at him, the captain must ready his at the same charge");
                    ctx.assertTrue(heldSixSeconds[0],"The captain must still be contesting the beam after six seconds");
                    ctx.assertTrue(active[0]>=IllusionerCounterClash.HOLD_TICKS,"The beam must be answered into a sustained duel: active="+active[0]);
                    ctx.assertTrue(!IllusionerCounterClash.channeling(c)&&shooter.getHealth()<160&&c.getHealth()==c.getMaxHealth(),
                            "Even perfect player strikes end with the captain's beam hitting only the shooter: hp="+shooter.getHealth()+" captain="+c.getHealth());
                }finally{forget(List.of(shooter,c));w.getServer().setPvpEnabled(pvp);}
                ctx.complete();
            });
        });
    }

    @GameTest(templateName=EMPTY_STRUCTURE, batchId="captain_beam_controls", tickLimit=600)
    public void stunBlastsAndCaptainsBehindCoverNeverDuel(TestContext ctx) {
        var w=ctx.getWorld();var origin=ctx.getAbsolutePos(new BlockPos(0,55,0));floor(w,origin.down(),22);
        whenArenaReady(ctx,origin.south(6),8,()->{
            boolean pvp=w.getServer().isPvpEnabled();w.getServer().setPvpEnabled(true);
            var a=player(w,origin.west(5));var b=player(w,origin.east(5));
            var visible=captain(w,origin.west(5).south(6));var hidden=captain(w,origin.east(5).south(12));
            for(int y=0;y<4;y++)for(int x=3;x<=7;x++)w.setBlockState(origin.add(x,y,5),Blocks.STONE.getDefaultState());
            // A tap: with the beam within reach (400 levels), Z held on would be the beam (2026-12-12); let go of, a stun blast.
            Sorcery.INSTANCE.onSecondary(a);Sorcery.INSTANCE.onSecondaryUp(a,1);
            Sorcery.startBeam(b,Sorcery.casterOf(b),Sorcery.config(),hidden);
            var arena=new Box(origin).expand(24);
            boolean[] seen={false},done={false};long start=w.getTime();
            ctx.runAtEveryTick(()->{
                if(done[0])return;
                seen[0]|=IllusionerCounterClash.channeling(visible)||IllusionerCounterClash.channeling(hidden)
                        ||!w.getEntitiesByClass(EnergyBoltEntity.class,arena,e->e.getOwner()==visible||e.getOwner()==hidden).isEmpty();
                if(w.getTime()-start<20)return;done[0]=true;
                try{ctx.assertTrue(!seen[0]&&hidden.getHealth()==hidden.getMaxHealth(),
                        "A stun blast never starts a captain's duel, and a wall keeps a beam from the hidden captain");}
                finally{forget(List.of(a,b,visible,hidden));w.getServer().setPvpEnabled(pvp);}
                ctx.complete();
            });
        });
    }

    @GameTest(templateName=EMPTY_STRUCTURE, batchId="captain_beam_cleanup", tickLimit=600)
    public void removingCaptainEndsTheBeamDuelWithoutHurtingShooter(TestContext ctx) {
        var w=ctx.getWorld();var p=ctx.getAbsolutePos(new BlockPos(0,70,0));floor(w,p.down(),22);
        whenArenaReady(ctx,p.south(7),8,()->{
            boolean pvp=w.getServer().isPvpEnabled();w.getServer().setPvpEnabled(true);
            var shooter=player(w,p);var c=captain(w,p.south(12));
            Sorcery.startBeam(shooter,Sorcery.casterOf(shooter),Sorcery.config(),c);
            boolean[] seen={false},done={false};long start=w.getTime();
            ctx.runAtEveryTick(()->{
                if(done[0])return;
                if(!seen[0]&&IllusionerCounterClash.channeling(c)){seen[0]=true;c.discard();}
                if(w.getTime()-start<27)return;done[0]=true;
                try{ctx.assertTrue(seen[0]&&!IllusionerCounterClash.channeling(c)&&shooter.getHealth()==160,
                        "Removing a captain must cancel the real clash and pending damage");}
                finally{forget(List.of(shooter,c));w.getServer().setPvpEnabled(pvp);}
                ctx.complete();
            });
        });
    }

    private static <T extends LivingEntity> T spawn(ServerWorld world,EntityType<T> type,Vec3d at,List<LivingEntity> actors) {
        T entity=java.util.Objects.requireNonNull(type.create(world));
        entity.setPosition(at);entity.setNoGravity(true);world.spawnEntity(entity);actors.add(entity);
        return entity;
    }

    private static void forget(List<? extends LivingEntity> actors) {
        for(var entity:actors) {
            var state=Sorcery.CASTERS.get(entity.getUuid());
            if(state!=null && state.clash!=null)Sorcery.endClash(state.clash);
            Sorcery.CASTERS.remove(entity.getUuid());
            entity.discard();
        }
    }

    private static IllusionerEntity captain(ServerWorld w,BlockPos pos) {
        var c=EntityType.ILLUSIONER.create(w);c.setPosition(Vec3d.ofBottomCenter(pos));c.setAiDisabled(true);
        c.addCommandTag(IllusionerCaptain.TAG);w.spawnEntity(c);return c;
    }

    /** A real server player, levels enough for a long beam, facing south. */
    private static ServerPlayerEntity player(ServerWorld w,BlockPos origin) {
        var p=new ServerPlayerEntity(w.getServer(),w,new GameProfile(UUID.randomUUID(),"BeamCaster"));
        p.networkHandler=new ServerPlayNetworkHandler(w.getServer(),new ClientConnection(NetworkSide.SERVERBOUND),p);
        p.refreshPositionAndAngles(origin.getX()+.5,origin.getY(),origin.getZ()+.5,0,0);
        p.setHeadYaw(0);p.addExperienceLevels(400);
        p.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(160);p.setHealth(160);
        w.spawnEntity(p);return p;
    }

    /** A stone floor, the air above it cleared and its chunks forced, for a test that runs a while. */
    private static void floor(ServerWorld world,BlockPos center,int radius) {
        for(int x=(center.getX()-radius-16)>>4;x<=(center.getX()+radius+16)>>4;x++)
            for(int z=(center.getZ()-radius-16)>>4;z<=(center.getZ()+radius+16)>>4;z++){
                world.setChunkForced(x,z,false);world.setChunkForced(x,z,true);
            }
        Box area=new Box(center).expand(radius,0,radius).stretch(0,5,0);
        for(var entity:world.getOtherEntities(null,area))entity.discard();
        for(BlockPos pos:BlockPos.iterate(center.add(-radius,0,-radius),center.add(radius,0,radius))){
            world.setBlockState(pos,Blocks.STONE.getDefaultState());
            for(int y=1;y<=4;y++)world.setBlockState(pos.up(y),Blocks.AIR.getDefaultState());
        }
    }

    private static void whenArenaReady(TestContext ctx,BlockPos center,int radius,Runnable ready) {
        ctx.createTimedTaskRunner().createAndAdd(()->{
            var world=ctx.getWorld();
            for(int x=(center.getX()-radius)>>4;x<=(center.getX()+radius)>>4;x++)
                for(int z=(center.getZ()-radius)>>4;z<=(center.getZ()+radius)>>4;z++)
                    ctx.assertTrue(world.shouldTickEntity(new BlockPos((x<<4)+8,center.getY(),(z<<4)+8)),
                            "Waiting for entity-ticking arena chunk "+x+", "+z);
        }).createAndAddReported(ready);
    }
}
