package parzival.cataclysm.character.build.power.illagerrts.rts;

import java.util.*;
import net.minecraft.block.StairsBlock;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

/** Derived scheduling metadata; template/save indices never change. */
public final class RtsBuildOrder {
    public final int[] phase, component;
    public final List<Integer> floors = new ArrayList<>();
    private final List<List<Integer>> components = new ArrayList<>();

    public RtsBuildOrder(RtsTemplate template) {
        int[] surfaces=new int[template.height];
        for(int i=template.accessBlocks.nextSetBit(0);i>=0;i=template.accessBlocks.nextSetBit(i+1))
            if(!(template.blocks.get(i).state().getBlock() instanceof StairsBlock))surfaces[template.blocks.get(i).pos().getY()]++;
        floors.add(0);
        for(int y=3;y<surfaces.length;y++) {
            if(surfaces[y]<Math.max(4,Math.min(12,template.width*template.length/12)))continue;
            boolean peak=true;
            for(int other=Math.max(0,y-2);other<=Math.min(surfaces.length-1,y+2);other++)
                if(surfaces[other]>surfaces[y]||other<y&&surfaces[other]==surfaces[y])peak=false;
            if(peak&&y-floors.get(floors.size()-1)>=3)floors.add(y);
        }
        phase=new int[template.blocks.size()];component=new int[phase.length];Arrays.fill(component,-1);
        Map<BlockPos,Integer> indices=new HashMap<>();
        for(int i=0;i<phase.length;i++) {
            var pos=template.blocks.get(i).pos();int storey=0;
            while(storey+1<floors.size()&&floors.get(storey+1)<=pos.getY())storey++;
            phase[i]=storey*2+(pos.getY()==floors.get(storey)?0:1);indices.put(pos,i);
        }
        for(int i=0;i<phase.length;i++)if(component[i]<0) {
            int id=components.size();List<Integer> group=new ArrayList<>();ArrayDeque<Integer> queue=new ArrayDeque<>();
            component[i]=id;queue.add(i);
            while(!queue.isEmpty()) {
                int next=queue.remove();group.add(next);
                for(Direction d:Direction.values()) {
                    Integer neighbor=indices.get(template.blocks.get(next).pos().offset(d));
                    if(neighbor!=null&&phase[neighbor]==phase[i]&&component[neighbor]<0){component[neighbor]=id;queue.add(neighbor);}
                }
            }
            components.add(group);
        }
    }

    public BitSet available(ServerWorld world,RtsState.Construction job) {
        BitSet result=new BitSet();int first=job.placed.nextClearBit(0);
        if(first>=phase.length)return result;
        int stage=phase[first];
        for(var group:components) {
            if(phase[group.get(0)]!=stage)continue;
            boolean anchored=false;int seed=Integer.MAX_VALUE;
            for(int index:group) {
                BlockPos pos=job.origin.add(job.template.blocks.get(index).pos());
                if(!world.isChunkLoaded(pos)){anchored=true;continue;}
                boolean attached=attached(world,pos)||world.getBlockState(pos).equals(job.template.blocks.get(index).state());
                anchored|=attached||job.placed.get(index);
                if(job.placed.get(index))continue;
                if(attached)result.set(index);
                seed=Math.min(seed,index);
            }
            // Only a genuinely disconnected component may start with one floating
            // seed. Obstruction, distance, occupied tasks or retry delays never allow it.
            if(!anchored&&seed<Integer.MAX_VALUE)result.set(seed);
        }
        return result;
    }

    private static boolean attached(ServerWorld world,BlockPos pos) {
        for(Direction d:Direction.values()) {
            BlockPos neighbor=pos.offset(d);var state=world.getBlockState(neighbor);
            if(!state.isReplaceable()&&!state.getCollisionShape(world,neighbor).isEmpty())return true;
        }
        return false;
    }
}
