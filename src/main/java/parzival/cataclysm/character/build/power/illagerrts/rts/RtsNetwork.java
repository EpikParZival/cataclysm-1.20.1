package parzival.cataclysm.character.build.power.illagerrts.rts;

import java.io.ByteArrayOutputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.*;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import parzival.cataclysm.character.build.power.illagerrts.raid.RoyalGuards;

public final class RtsNetwork {
    public static final Identifier ACTION=new Identifier("cataclysm","rts_action"), SNAPSHOT=new Identifier("cataclysm","rts_snapshot"), UPLOAD=new Identifier("cataclysm","rts_upload");
    public static final int CHUNK=28000;
    // Action 9 belonged to Recall. Ignore it so older clients cannot dismiss a squad by accident.
    public static final int SELECT_SETTLEMENT = 2, SELECT_DEFENSE = 11;
    public static final int SUMMON_ROYAL_GUARDS = 8, DISMISS_ROYAL_GUARDS = 10;
    private record Upload(BuildingKind kind,int total,long deadline,ByteArrayOutputStream data) {}
    private static final Map<UUID,Upload> uploads=new HashMap<>();
    private RtsNetwork() {}
    public static void register() {
        ServerPlayNetworking.registerGlobalReceiver(ACTION,(server,player,handler,buf,sender)->{
            int action=buf.readUnsignedByte();
            if(action==0) {server.execute(()->sync(player));return;}
            if(action==1) {int kind=buf.readVarInt();BlockPos pos=buf.readBlockPos();server.execute(()->{if(kind>=0&&kind<3)RtsEngine.build(player,BuildingKind.values()[kind],pos);});}
            else if (action == SELECT_SETTLEMENT || action == SELECT_DEFENSE) {
                BlockPos first = buf.readBlockPos(), second = buf.readBlockPos();
                server.execute(() -> RtsEngine.selectArea(player, first, second, action == SELECT_DEFENSE));
            }
            else if(action==3||action==4) {String id=buf.readString(64);server.execute(()->{if(action==3)RtsEngine.removeArea(player,id);else RtsEngine.cancelBuild(player,id);});}
            else if(action==6){int mode=buf.readVarInt();server.execute(()->{if(!RtsEngine.authorized(player)||mode<0||mode>1)return;var state=RtsState.get(server);state.defensiveRaid=mode==1;state.markDirty();sync(player);});}
            else if(action==7){server.execute(()->{if(RtsEngine.authorized(player))parzival.cataclysm.character.build.power.illagerrts.raid.RaidOrders.retreat(player);});}
            else if(action==DISMISS_ROYAL_GUARDS)server.execute(()->dismissRoyalGuards(player));
            else if(action==SUMMON_ROYAL_GUARDS){
                int kind=buf.isReadable()?buf.readVarInt():0;
                server.execute(()->summonRoyalGuards(player,kind));
            }
            else if(action==5) {int option=buf.readVarInt();server.execute(()->{
                if(!RtsEngine.authorized(player)||option<0||option>=5)return;
                var state=RtsState.get(server);state.selectedRaid=RaidOption.values()[option];state.markDirty();
                RtsEngine.message(player,"Selected "+state.selectedRaid.title+". Blow the Seek horn to summon it.");
            });}
        });
        ServerPlayNetworking.registerGlobalReceiver(UPLOAD,(server,player,handler,buf,sender)->{
            int kind=buf.readVarInt(),total=buf.readVarInt(),offset=buf.readVarInt();byte[] chunk=buf.readByteArray(CHUNK);
            server.execute(()->{
                if(!RtsEngine.authorized(player)||kind<0||kind>=3||total<=0||total>RtsTemplate.MAX_FILE_BYTES||offset<0||chunk.length==0)return;
                if(offset==0)uploads.put(player.getUuid(),new Upload(BuildingKind.values()[kind],total,server.getTicks()+1200L,new ByteArrayOutputStream()));
                Upload upload=uploads.get(player.getUuid());
                if(upload==null||upload.deadline<server.getTicks()||upload.kind.ordinal()!=kind||upload.total!=total
                        ||upload.data.size()!=offset||offset+chunk.length>total){uploads.remove(player.getUuid());return;}
                upload.data.writeBytes(chunk);
                if(upload.data.size()==total){
                    uploads.remove(player.getUuid());
                    try{
                        RtsTemplate template=RtsTemplate.importLitematic(upload.data.toByteArray());
                        var state=RtsState.get(server);state.templates.put(upload.kind,template);state.markDirty();
                        RtsEngine.message(player,"Imported "+template.name+" for "+upload.kind.title+".");
                    }catch(Exception ex){RtsEngine.message(player,"Import failed: "+(ex.getMessage()==null?"Invalid schematic.":ex.getMessage()));}
                }
            });
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server)->uploads.remove(handler.player.getUuid()));
    }
    public static int dismissRoyalGuards(ServerPlayerEntity player) {
        if (!RtsEngine.authorized(player)) return 0;
        int count = RoyalGuards.dismiss(player);
        if (count > 0) RtsSounds.emit(player.getServerWorld(), player.getPos(), RtsSounds.Cue.GUARD_DISMISS);
        RtsEngine.message(player, count > 0 ? "Your Royal Guards are leaving." : "You have no Royal Guards to dismiss.");
        return count;
    }
    public static int summonRoyalGuards(ServerPlayerEntity player) {
        if (!RtsEngine.authorized(player)) return 0;
        return RoyalGuards.summon(player.getCommandSource());
    }
    public static int summonRoyalGuards(ServerPlayerEntity player,int choice) {
        var kinds=parzival.cataclysm.character.build.power.illagerrts.raid.CaptainKind.values();
        if (!RtsEngine.authorized(player) || choice<0 || choice>=kinds.length)return 0;
        return RoyalGuards.summon(player.getCommandSource(),kinds[choice]);
    }

    public static void syncWearers(net.minecraft.server.MinecraftServer server) {
        for (var player : server.getPlayerManager().getPlayerList()) sync(player);
    }
    public static void sync(ServerPlayerEntity player) {
        if(!RtsEngine.authorized(player)||!ServerPlayNetworking.canSend(player,SNAPSHOT))return;
        var state=RtsState.get(player.getServer());RtsDefaults.ensure(player.getServerWorld(),state);
        NbtCompound n=new NbtCompound();n.putInt("Materials",state.materials);n.putInt("Population",state.population());n.putInt("Kills",state.villagerKills);
        n.putString("RoyalCaptain", RoyalGuards.selected(player).id);n.putBoolean("DefensiveRaid",state.defensiveRaid);n.putInt("ActiveRaids",parzival.cataclysm.character.build.power.illagerrts.raid.RaidOrders.activeCount(player.getServer()));
        n.putInt("SelectedRaid",state.selectedRaid.ordinal());n.putIntArray("Costs",RtsConfig.INSTANCE.raidCosts);n.putIntArray("RequiredPopulation",RtsConfig.INSTANCE.raidPopulation);
        int[] waves=new int[5];for(int i=0;i<5;i++)waves[i]=RtsArmy.waves(i,state.population())+(i==4?1:0);
        n.putIntArray("Waves",waves);n.putInt("Radius",RtsConfig.INSTANCE.effectRadius);
        NbtList templates=new NbtList();
        for(BuildingKind kind:BuildingKind.values()){
            var t=state.templates.get(kind);if(t==null)continue;NbtCompound e=new NbtCompound();e.putInt("Kind",kind.ordinal());e.putString("Name",t.name);
            e.putInt("Width",t.width);e.putInt("Height",t.height);e.putInt("Length",t.length);e.putInt("Blocks",t.blocks.size());e.putIntArray("Preview",t.preview);templates.add(e);
        }n.put("Templates",templates);
        NbtList jobs=new NbtList(),areas=new NbtList();
        for(var b:state.buildings){NbtCompound e=new NbtCompound();e.putString("Id",b.id);e.putString("Title",b.kind.title);e.putInt("Work",b.workTicks);
            e.putBoolean("Destroyed",b.destroyed);e.putInt("Duration",b.kind.ticks());e.putBoolean("Complete",b.complete);e.putBoolean("Blocked",b.blocked);e.putInt("Speed",RtsEngine.buildSpeed(state,b));jobs.add(e);}
        for(var a:state.areas){NbtCompound e=new NbtCompound();e.putString("Id",a.id);e.putInt("Size",(int)a.size());e.putLong("Alarm",a.alarmUntil);e.putBoolean("Defense",a.defense);areas.add(e);}
        n.put("Buildings",jobs);n.put("Areas",areas);var packet=PacketByteBufs.create();packet.writeNbt(n);ServerPlayNetworking.send(player,SNAPSHOT,packet);
    }
}
