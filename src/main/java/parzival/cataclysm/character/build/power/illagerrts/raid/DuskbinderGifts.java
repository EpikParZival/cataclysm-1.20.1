package parzival.cataclysm.character.build.power.illagerrts.raid;

import java.util.*;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.PersistentState;

/** One charge per recipient, sponsored by one or more live ward totems across all dimensions. */
public final class DuskbinderGifts extends PersistentState {
    private static final String KEY="cataclysm_dusk_ward_gifts";
    private final Map<UUID,Set<UUID>> recipients=new HashMap<>(), sponsors=new HashMap<>();
    public static DuskbinderGifts get(ServerWorld w){
        return w.getServer().getOverworld().getPersistentStateManager().getOrCreate(DuskbinderGifts::fromNbt,DuskbinderGifts::new,KEY);
    }
    boolean has(UUID recipient){return sponsors.containsKey(recipient);}
    void grant(UUID source,UUID recipient){if(attach(source,recipient))markDirty();}
    private boolean attach(UUID source,UUID recipient){
        if(!recipients.computeIfAbsent(source,k->new HashSet<>()).add(recipient))return false;
        sponsors.computeIfAbsent(recipient,k->new HashSet<>()).add(source);return true;
    }
    /** Spending a charge consumes every contribution to this one charge. */
    boolean spend(UUID recipient){
        var sources=sponsors.remove(recipient);if(sources==null)return false;
        for(var source:sources)unlink(recipients,source,recipient);
        markDirty();return true;
    }
    void revoke(UUID source){
        var targets=recipients.remove(source);if(targets==null)return;
        for(var target:targets)unlink(sponsors,target,source);
        markDirty();
    }
    private static void unlink(Map<UUID,Set<UUID>> index,UUID key,UUID link){
        var set=index.get(key);if(set!=null&&set.remove(link)&&set.isEmpty())index.remove(key);
    }
    public static DuskbinderGifts fromNbt(NbtCompound nbt){
        var state=new DuskbinderGifts();
        var rows=nbt.getList("Contributions",NbtElement.COMPOUND_TYPE);
        for(int i=0;i<rows.size();i++){var row=rows.getCompound(i);
            if(row.containsUuid("Source")&&row.containsUuid("Recipient"))state.attach(row.getUuid("Source"),row.getUuid("Recipient"));
        }
        return state;
    }
    @Override public NbtCompound writeNbt(NbtCompound nbt){
        var rows=new NbtList();for(var source:recipients.entrySet())for(UUID target:source.getValue()){
            var pair=new NbtCompound();pair.putUuid("Source",source.getKey());pair.putUuid("Recipient",target);rows.add(pair);
        }
        nbt.put("Contributions",rows);return nbt;
    }
}
