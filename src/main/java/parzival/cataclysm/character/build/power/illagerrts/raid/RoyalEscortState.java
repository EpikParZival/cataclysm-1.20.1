package parzival.cataclysm.character.build.power.illagerrts.raid;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.PersistentState;

/** Escort membership follows the commander across dimensions. A dismissed squad never becomes current again. */
final class RoyalEscortState extends PersistentState {
    record Entry(UUID captain, CaptainKind kind, Set<UUID> members, boolean completeRoster) {}
    record Departure(UUID owner, Set<UUID> remaining, boolean completeRoster) {}
    private final Map<UUID, Entry> active = new HashMap<>();
    private final Map<UUID, CaptainKind> choices = new HashMap<>();
    private final Map<UUID, Departure> departures = new HashMap<>();
    static RoyalEscortState get(ServerWorld world) {
        return world.getServer().getOverworld().getPersistentStateManager().getOrCreate(
            RoyalEscortState::read, RoyalEscortState::new, "cataclysm_royal_escorts");
    }
    Entry current(UUID owner) { return active.get(owner); }
    CaptainKind choice(UUID owner) { return choices.getOrDefault(owner,CaptainKind.ILLUSIONER); }
    boolean superseded(RaiderEntity mob) {
        UUID owner=RoyalGuards.ownerId(mob);
        if(owner==null || !choices.containsKey(owner))return false;
        Entry generation=current(owner);
        return generation==null || !generation.captain.equals(RoyalGuards.squadId(mob));
    }
    Entry escort(RaiderEntity r) {
        var e=current(RoyalGuards.ownerId(r));
        return e!=null && e.captain.equals(RoyalGuards.squadId(r))?e:null;
    }
    boolean departing(RaiderEntity r) {
        var d=departures.get(RoyalGuards.squadId(r));
        return d!=null && d.owner.equals(RoyalGuards.ownerId(r));
    }
    void replace(UUID owner, UUID captain, CaptainKind kind) {
        active.put(owner,new Entry(captain,kind,new HashSet<>(),true));
        choices.put(owner,kind);markDirty();
    }
    void dismiss(UUID owner,Entry e) {
        active.remove(owner);
        if(!e.completeRoster || !e.members.isEmpty())
            departures.put(e.captain,new Departure(owner,new HashSet<>(e.members),e.completeRoster));
        markDirty();
    }
    void remember(RaiderEntity r) {
        Entry e=escort(r); if(e!=null && e.members.add(r.getUuid()))markDirty();
    }
    void removeMember(RaiderEntity r) {
        Entry e=escort(r);if(e!=null && e.members.remove(r.getUuid()))markDirty();
        UUID squad=RoyalGuards.squadId(r);var d=departures.get(squad);
        if(d!=null && d.owner.equals(RoyalGuards.ownerId(r)) && d.remaining.remove(r.getUuid())){
            if(d.completeRoster && d.remaining.isEmpty())departures.remove(squad);
            markDirty();
        }
    }
    private static Set<UUID> readMembers(NbtCompound data){
        Set<UUID> ids=new HashSet<>();
        for(var elem:data.getList("Members",NbtElement.COMPOUND_TYPE)){
            var member=(NbtCompound)elem;if(member.containsUuid("Id"))ids.add(member.getUuid("Id"));
        }
        return ids;
    }
    private static void writeMembers(NbtCompound data,Set<UUID> ids,boolean complete) {
        var members=new NbtList();
        ids.forEach(id->{var tag=new NbtCompound();tag.putUuid("Id",id);members.add(tag);});
        data.put("Members",members);data.putBoolean("CompleteRoster",complete);
    }
    static RoyalEscortState read(NbtCompound nbt) {
        var state = new RoyalEscortState();
        for(String id:nbt.getKeys()){
            if(!nbt.contains(id,NbtElement.COMPOUND_TYPE))continue;
            var data=nbt.getCompound(id);var kind=CaptainKind.byId(data.getString("Kind"));
            if(kind==null)continue;
            try{
                var owner=UUID.fromString(id);state.choices.put(owner,kind);
                if(data.containsUuid("Captain"))
                    state.active.put(owner,new Entry(data.getUuid("Captain"),kind,readMembers(data),data.getBoolean("CompleteRoster")));
            }catch(IllegalArgumentException ignored){}
        }
        for(var elem:nbt.getList("Departures",NbtElement.COMPOUND_TYPE)){
            var d=(NbtCompound)elem;
            if(d.containsUuid("Squad")&&d.containsUuid("Owner"))
                state.departures.put(d.getUuid("Squad"),new Departure(d.getUuid("Owner"),readMembers(d),d.getBoolean("CompleteRoster")));
        }
        return state;
    }
    @Override public NbtCompound writeNbt(NbtCompound nbt) {
        choices.forEach((id, kind)->{
            var data=new NbtCompound();data.putString("Kind",kind.id);
            var e=active.get(id);
            if(e!=null){data.putUuid("Captain",e.captain);writeMembers(data,e.members,e.completeRoster);}
            nbt.put(id.toString(),data);
        });
        var list=new NbtList();
        departures.forEach((squad,d)->{
            var data=new NbtCompound();data.putUuid("Squad",squad);data.putUuid("Owner",d.owner);
            writeMembers(data,d.remaining,d.completeRoster);list.add(data);
        });
        nbt.put("Departures",list);return nbt;
    }
}
