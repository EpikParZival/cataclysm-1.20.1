package parzival.cataclysm.character.build.power.sorcery;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.character.build.power.illagerrts.raid.Duskbinder;
import parzival.cataclysm.character.build.power.illagerrts.raid.IllusionerCaptain;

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
            var shot=bolt(practice);var answer=bolt(captain);
            answer.commandedCaptainCounter=true;answer.captainCounterTarget=shot;
            ctx.assertTrue(IllusionerCounterClash.meet(answer,shot,world,at.add(0,1.4,5))
                            && IllusionerCounterClash.channeling(captain),"The captain must enter a real counterclash");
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
            for(var entity:actors) {
                var state=Sorcery.CASTERS.get(entity.getUuid());
                if(state!=null && state.clash!=null)Sorcery.endClash(state.clash);
                Sorcery.CASTERS.remove(entity.getUuid());
                entity.discard();
            }
        }
    }

    private static <T extends LivingEntity> T spawn(ServerWorld world,EntityType<T> type,Vec3d at,List<LivingEntity> actors) {
        T entity=java.util.Objects.requireNonNull(type.create(world));
        entity.setPosition(at);entity.setNoGravity(true);world.spawnEntity(entity);actors.add(entity);
        return entity;
    }

    private static EnergyBoltEntity bolt(LivingEntity caster) {
        return EnergyBoltEntity.fire(caster,EnergyBoltEntity.KIND_STUN,0,0,Sorcery.paletteOf(caster),0,0,0,1,20,0);
    }
}
