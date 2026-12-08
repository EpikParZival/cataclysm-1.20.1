package parzival.cataclysm.mixin.character.build.power.illagerrts.raid;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.build.power.illagerrts.rts.RtsVillageRewards;

@Mixin(World.class)
public class RtsWorldFireMixin {
    @Inject(method="breakBlock(Lnet/minecraft/util/math/BlockPos;ZLnet/minecraft/entity/Entity;I)Z",at=@At("HEAD"),cancellable=true)
    private void cataclysm$protectFromRaidGrief(BlockPos pos,boolean drop,net.minecraft.entity.Entity source,int depth,CallbackInfoReturnable<Boolean> cir){
        if((Object)this instanceof ServerWorld world&&parzival.cataclysm.character.build.power.illagerrts.rts.RtsProtection.isRaidSource(source)
                &&parzival.cataclysm.character.build.power.illagerrts.rts.RtsProtection.contains(world,pos))cir.setReturnValue(false);
    }
    @Inject(method="setBlockState(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/BlockState;II)Z",at=@At("HEAD"),cancellable=true)
    private void cataclysm$protectFromRaidFire(BlockPos pos,BlockState state,int flags,int depth,CallbackInfoReturnable<Boolean> cir){
        if((Object)this instanceof ServerWorld world&&parzival.cataclysm.character.build.power.illagerrts.rts.RtsProtection.raidFireTick(world)
                &&parzival.cataclysm.character.build.power.illagerrts.rts.RtsProtection.contains(world,pos))cir.setReturnValue(false);
    }
    @Inject(method="setBlockState(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/BlockState;II)Z",at=@At("RETURN"))
    private void cataclysm$creditSpread(BlockPos pos,BlockState state,int flags,int depth,CallbackInfoReturnable<Boolean> cir){
        if(cir.getReturnValue()&&(Object)this instanceof ServerWorld world){
            if(state.isOf(Blocks.FIRE))RtsVillageRewards.spreadTo(world,pos);
            parzival.cataclysm.character.build.power.illagerrts.rts.RtsProtection.changed(world,pos,state);
        }
    }
}
