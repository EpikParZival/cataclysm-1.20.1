package parzival.cataclysm.character.build.power.illagerrts.ability;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.mob.RavagerEntity;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameRules;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.combat.kinetic.CrookedBlock;
import parzival.cataclysm.combat.kinetic.Kinetics;
import parzival.cataclysm.character.build.power.illagerrts.raid.BeastTamer;
import parzival.cataclysm.character.build.power.illagerrts.rts.RtsProtection;

/** Test the collision volumes that obstructed this sweep, never just the block in front of the face. */
public final class RavagerStoneCollision {
    private static final TagKey<Block> STONE=TagKey.of(RegistryKeys.BLOCK,Cataclysm.id("ravager_stunning_stone"));
    private RavagerStoneCollision(){}
    public static boolean stone(BlockState state){return state.isIn(STONE);}
    static boolean collides(ServerWorld w,BlockPos at,Box probe,RavagerEntity mount){
        for(var piece:w.getBlockState(at).getCollisionShape(w,at,net.minecraft.block.ShapeContext.of(mount)).getBoundingBoxes())
            if(piece.offset(at).intersects(probe))return true;
        return false;
    }
    public static boolean canBreakWood(ServerWorld w,BlockPos pos,BlockState state){
        return (state.isIn(BlockTags.LOGS)||state.isIn(BlockTags.PLANKS))&&w.getGameRules().getBoolean(GameRules.DO_MOB_GRIEFING)&&!RtsProtection.contains(w,pos);
    }
    record Contact(BlockPos pos, Direction inward, double arrival, double centerDistance) {}
    static Contact first(Contact first, Contact next){
        if(next==null)return first;
        if(first==null || next.arrival<first.arrival-.00001
                || Math.abs(next.arrival-first.arrival)<.00001 && next.centerDistance<first.centerDistance)return next;
        return first;
    }

    /** Test shape cuboids against the moving box. The last-entered axis is the actual struck face. */
    static Contact contact(ServerWorld world, RavagerEntity mount, BlockPos pos, Box before, Box after, Vec3d step){
        Contact best=null;
        for(var box:world.getBlockState(pos).getCollisionShape(world,pos,net.minecraft.block.ShapeContext.of(mount)).getBoundingBoxes()){
            var tile=box.offset(pos);
            if(!tile.intersects(after))continue;
            double tx=step.x>0 ? (tile.minX-before.maxX)/step.x : step.x<0 ? (tile.maxX-before.minX)/step.x : Double.NEGATIVE_INFINITY;
            double tz=step.z>0 ? (tile.minZ-before.maxZ)/step.z : step.z<0 ? (tile.maxZ-before.minZ)/step.z : Double.NEGATIVE_INFINITY;
            boolean x=tx>tz || tx==tz && Math.abs(step.x)>=Math.abs(step.z);
            Direction inward=x ? (step.x>=0?Direction.EAST:Direction.WEST) : (step.z>=0?Direction.SOUTH:Direction.NORTH);
            double t=MathHelper.clamp(Math.max(tx,tz),0,1);
            double tangent=x ? pos.getZ()+.5-(mount.getZ()+t*step.z) : pos.getX()+.5-(mount.getX()+t*step.x);
            double vertical=pos.getY()+.5-(mount.getY()+mount.getHeight()*.58);
            best=first(best,new Contact(pos.toImmutable(),inward,t,tangent*tangent+vertical*vertical));
        }
        return best;
    }

    static boolean hit(RavagerEntity mount, Contact hit){
        if(!(mount.getWorld() instanceof ServerWorld w)||!stone(BeastTamer.dustMaterial(w,hit.pos)))return false;
        ((RavagerMountControl)(Object)mount).cataclysm$hitStone();
        if(!Kinetics.config().terrain || !w.getGameRules().getBoolean(GameRules.DO_MOB_GRIEFING)
                || !w.getWorldBorder().contains(hit.pos) || RtsProtection.contains(w,hit.pos) || !CrookedBlock.canDentWall(w,hit.pos))return true;
        // Dent the exposed plane only, strongest at chest contact. Deep masonry and blocks under the feet stay in place.
        final double radius=2.55;
        long expires=w.getTime()+Math.max(1,Kinetics.config().dentTicks);
        for(int tangent=-2;tangent<=2;tangent++)for(int dy=-2;dy<=2;dy++){
            double distance=Math.hypot(tangent,dy);
            if(distance>radius)continue;
            var at=hit.pos.add(hit.inward.getOffsetZ()*tangent,dy,hit.inward.getOffsetX()*tangent);
            var front=at.offset(hit.inward.getOpposite());
            if(at.getY()<MathHelper.floor(mount.getY()) || !w.isChunkLoaded(at) || !w.isChunkLoaded(front)
                    || !w.getWorldBorder().contains(at) || RtsProtection.contains(w,at) || !stone(BeastTamer.dustMaterial(w,at)))continue;
            if(!w.getBlockState(front).getCollisionShape(w,front).isEmpty())continue;
            double depth=.055+.435*Math.pow(1-distance/radius,1.3);
            CrookedBlock.dentWall(w,at,hit.inward,depth,expires);
        }
        return true;
    }

    /** Vanilla already resolved the warbeast movement. Probe only the axes it physically clipped. */
    public static boolean clipped(RavagerEntity mount,Vec3d wanted,Vec3d actual){
        if(!(mount.getWorld() instanceof ServerWorld w))return false;
        double x=Math.abs(wanted.x-actual.x)>.045?Math.signum(wanted.x)*.075:0;
        double z=Math.abs(wanted.z-actual.z)>.045?Math.signum(wanted.z)*.075:0;
        if(x==0&&z==0)return false;
        var step=new Vec3d(x,0,z);
        var before=mount.getBoundingBox().contract(.001,.08,.001);
        var probe=before.offset(step);
        Contact best=null;
        for(var p:BlockPos.iterate(BlockPos.ofFloored(probe.minX,probe.minY,probe.minZ),BlockPos.ofFloored(probe.maxX,probe.maxY,probe.maxZ))){
            if(w.isChunkLoaded(p) && stone(BeastTamer.dustMaterial(w,p)))
                best=first(best,contact(w,mount,p,before,probe,step));
        }
        return best!=null && hit(mount,best);
    }
    public static void clearWoodInStep(RavagerEntity mount,Vec3d step){
        if(!(mount.getWorld() instanceof ServerWorld w))return;
        var probe=mount.getBoundingBox().offset(step).contract(.001,.015,.001);
        for(var pos:BlockPos.iterate(BlockPos.ofFloored(probe.minX,probe.minY,probe.minZ),BlockPos.ofFloored(probe.maxX,probe.maxY,probe.maxZ))){
            if(w.isChunkLoaded(pos)&&canBreakWood(w,pos,w.getBlockState(pos))&&collides(w,pos,probe,mount))w.breakBlock(pos,true,mount);
        }
    }
}
