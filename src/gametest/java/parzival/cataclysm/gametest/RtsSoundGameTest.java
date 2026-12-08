package parzival.cataclysm.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.PlaySoundS2CPacket;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import parzival.cataclysm.character.build.power.illagerrts.rts.RtsSounds;

public final class RtsSoundGameTest implements FabricGameTest {
    private record Heard(long tick,PlaySoundS2CPacket packet){}
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "rts_signal_audio", tickLimit = 90)
    public void hearVictoryOnceAtTheVillageWithSpacedVanillaNotes(TestContext ctx){
        var world=ctx.getWorld();var pos=ctx.getAbsolutePos(new BlockPos(2,100,2));var source=pos.toCenterPos();
        var nearby=SeekRaidGameTest.player(world,UUID.randomUUID(),"NearbyEar",pos.east(3));
        var distant=SeekRaidGameTest.player(world,UUID.randomUUID(),"DistantEar",pos.east(64));
        var close=new ArrayList<Heard>();var far=new ArrayList<Heard>();var players=world.getServer().getPlayerManager().getPlayerList();
        for(var ear:List.of(nearby,distant)){
            var out=ear==nearby?close:far;
            ear.networkHandler=new ServerPlayNetworkHandler(world.getServer(),new ClientConnection(NetworkSide.SERVERBOUND),ear){
                @Override public void sendPacket(Packet<?> packet){
                    if(packet instanceof PlaySoundS2CPacket p && p.getX()==source.x && p.getY()==source.y && p.getZ()==source.z)
                        out.add(new Heard(world.getTime(),p));
                }
            };
            // Vanilla's positioned sound broadcast uses the player manager's online listeners.
            players.add(ear);
        }
        Runnable cleanup=()->{players.remove(nearby);players.remove(distant);nearby.discard();distant.discard();};
        try{
            long first=world.getTime();
            ctx.assertTrue(RtsSounds.emit(world,pos,RtsSounds.Cue.VICTORY) && !RtsSounds.emit(world,pos,RtsSounds.Cue.VICTORY),
                    "One successful victory must queue one fanfare even if notified twice in the same tick");
            ctx.waitAndRun(22,()->{
                try{
                    int[] beats={0,3,8,14,18};
                    ctx.assertTrue(close.size()==beats.length && far.isEmpty(),"Only nearby listeners must hear the five spatial samples, exactly once");
                    for(int i=0;i<beats.length;i++){
                        var h=close.get(i);var p=h.packet();
                        ctx.assertTrue(h.tick()==first+beats[i] && p.getCategory()==SoundCategory.HOSTILE && p.getVolume()>0 && p.getVolume()<=1,
                                "The sound packets must follow the intended rhythm and Minecraft mixer category");
                        var expected=i==0?SoundEvents.BLOCK_NOTE_BLOCK_BASEDRUM.value():i==4?SoundEvents.ENTITY_PILLAGER_CELEBRATE:SoundEvents.BLOCK_NOTE_BLOCK_BELL.value();
                        ctx.assertTrue(p.getSound().value()==expected,"The fanfare may use only the selected vanilla samples");
                    }
                    ctx.assertTrue(close.get(1).packet().getPitch()<close.get(2).packet().getPitch()
                            && close.get(2).packet().getPitch()<close.get(3).packet().getPitch(),"The victory bells must rise in pitch");
                    ctx.complete();
                }finally{cleanup.run();}
            });
        }catch(Throwable failure){cleanup.run();throw failure;}
    }
}
