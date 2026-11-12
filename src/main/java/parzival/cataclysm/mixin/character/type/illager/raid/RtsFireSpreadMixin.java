package parzival.cataclysm.mixin.character.type.illager.raid;

import net.minecraft.block.BlockState;
import net.minecraft.block.FireBlock;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.type.illager.rts.RtsVillageRewards;

@Mixin(FireBlock.class)
public class RtsFireSpreadMixin {
    @Inject(method="scheduledTick",at=@At("HEAD"),cancellable=true)
    private void cataclysm$beginSpread(BlockState state,ServerWorld world,BlockPos pos,Random random,CallbackInfo ci){
        RtsVillageRewards.beginSpread(world,pos);parzival.cataclysm.character.type.illager.rts.RtsProtection.beginFireTick(world,pos);
        if(parzival.cataclysm.character.type.illager.rts.RtsProtection.raidFireTick(world)
                &&parzival.cataclysm.character.type.illager.rts.RtsProtection.contains(world,pos)){
            RtsVillageRewards.endSpread();parzival.cataclysm.character.type.illager.rts.RtsProtection.endFireTick();
            world.removeBlock(pos,false);ci.cancel();
        }
    }
    @Inject(method="scheduledTick",at=@At("RETURN"))
    private void cataclysm$endSpread(BlockState state,ServerWorld world,BlockPos pos,Random random,CallbackInfo ci){RtsVillageRewards.endSpread();parzival.cataclysm.character.type.illager.rts.RtsProtection.endFireTick();}
    @Inject(method="trySpreadingFire",at=@At("HEAD"),cancellable=true)
    private void cataclysm$protectFlammables(net.minecraft.world.World world,BlockPos pos,int factor,Random random,int age,CallbackInfo ci){
        if(world instanceof ServerWorld server&&parzival.cataclysm.character.type.illager.rts.RtsProtection.raidFireTick(server)
                &&parzival.cataclysm.character.type.illager.rts.RtsProtection.contains(server,pos))ci.cancel();
    }
}
