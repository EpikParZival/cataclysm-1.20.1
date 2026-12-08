package parzival.cataclysm.character.build.power.illagerrts.rts;

import java.util.ArrayList;
import net.minecraft.block.Blocks;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

public final class RtsDefaults {
    private RtsDefaults() {}
    public static void ensure(ServerWorld world, RtsState state) {
        if (state.templates.size()==3) return;
        var camp=new ArrayList<RtsTemplate.Entry>();
        for(int x=0;x<9;x++) for(int z=0;z<9;z++) {
            camp.add(new RtsTemplate.Entry(new BlockPos(x,0,z),Blocks.SPRUCE_PLANKS.getDefaultState()));
            if((x==0||x==8||z==0||z==8)&&!(z==0&&x==4)) camp.add(new RtsTemplate.Entry(new BlockPos(x,1,z),Blocks.OAK_FENCE.getDefaultState()));
        }
        camp.add(new RtsTemplate.Entry(new BlockPos(4,1,4),Blocks.CAMPFIRE.getDefaultState()));
        camp.add(new RtsTemplate.Entry(new BlockPos(1,1,1),Blocks.CRAFTING_TABLE.getDefaultState()));
        camp.add(new RtsTemplate.Entry(new BlockPos(7,1,1),Blocks.BARREL.getDefaultState()));
        for(int x=2;x<=6;x++) for(int z=6;z<=8;z++) camp.add(new RtsTemplate.Entry(new BlockPos(x,3,z),Blocks.WHITE_WOOL.getDefaultState()));
        camp.add(new RtsTemplate.Entry(new BlockPos(2,1,6),Blocks.OAK_FENCE.getDefaultState())); camp.add(new RtsTemplate.Entry(new BlockPos(2,2,6),Blocks.OAK_FENCE.getDefaultState()));
        camp.add(new RtsTemplate.Entry(new BlockPos(6,1,6),Blocks.OAK_FENCE.getDefaultState())); camp.add(new RtsTemplate.Entry(new BlockPos(6,2,6),Blocks.OAK_FENCE.getDefaultState()));
        state.templates.putIfAbsent(BuildingKind.CAMP,new RtsTemplate("Built-in pillager camp",camp));
        var vanilla=world.getStructureTemplateManager().getTemplate(new Identifier("minecraft","pillager_outpost/watchtower"))
                .orElseThrow(()->new IllegalStateException("Vanilla pillager outpost template is missing"));
        RtsTemplate outpost=RtsTemplate.vanilla("Minecraft pillager outpost",vanilla.writeNbt(new NbtCompound()));
        state.templates.putIfAbsent(BuildingKind.OUTPOST,outpost);
        var big=new ArrayList<>(outpost.blocks);
        for(var b:outpost.blocks) big.add(new RtsTemplate.Entry(b.pos().east(outpost.width+5),b.state()));
        for(int x=0;x<outpost.width*2+5;x++) for(int z=0;z<outpost.length;z++) {
            if(x>=outpost.width&&x<outpost.width+5) big.add(new RtsTemplate.Entry(new BlockPos(x,0,z),Blocks.COBBLESTONE.getDefaultState()));
        }
        state.templates.putIfAbsent(BuildingKind.BIG_OUTPOST,new RtsTemplate("Built-in twin outpost",big)); state.markDirty();
    }
}
