package parzival.cataclysm.combat.kinetic.client;

import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.BlockRenderManager;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import parzival.cataclysm.combat.kinetic.CrookedBlockEntity;

/**
 * A crooked block drawn: the block it was, pushed by its offset and tilted, lit by the world where it is, as a
 * piston draws the block it moves. Knocked in over its first tick and a half; a dent springs back over its last
 * second before it is the block again.
 */
public class CrookedBlockRenderer implements BlockEntityRenderer<CrookedBlockEntity> {

    private static final net.minecraft.util.math.Direction[] FACES=net.minecraft.util.math.Direction.values();
    private final java.util.IdentityHashMap<BlockState,CachedModel> roarModels=new java.util.IdentityHashMap<>();
    private final java.util.WeakHashMap<CrookedBlockEntity,Variant> weighted=new java.util.WeakHashMap<>();
    private record Variant(net.minecraft.client.render.model.BakedModel model,BlockState state,RoarMesh mesh){}
    private static final class CachedModel {
        final net.minecraft.client.render.model.BakedModel model;
        final RoarMesh mesh;
        CachedModel(net.minecraft.client.render.model.BakedModel m,BlockState s){model=m;mesh=new RoarMesh(m,s,0);}
    }
    private static final class RoarMesh {
        final java.util.List<net.minecraft.client.render.model.BakedQuad>[] faces;
        @SuppressWarnings("unchecked")
        RoarMesh(net.minecraft.client.render.model.BakedModel model,BlockState state,long seed){
            faces=new java.util.List[7];var rng=Random.create();
            for(int i=0;i<7;i++){
                rng.setSeed(seed);faces[i]=java.util.List.copyOf(model.getQuads(state,i==6?null:FACES[i],rng));
            }
        }
    }
    /** Full flat patches share baked geometry and a single moving-block buffer per layer. */
    private boolean drawRoar(CrookedBlockEntity dent,BlockState state,MatrixStack matrices,VertexConsumerProvider consumers,int light,float shown,double now){
        var client=MinecraftClient.getInstance();
        var model=client.getBlockRenderManager().getModel(state);
        if(state.getRenderType()!=BlockRenderType.MODEL || model.isBuiltin() || !model.isVanillaAdapter())return false;
        var world=dent.getWorld();var p=dent.getPos();RoarMesh mesh;
        if(model instanceof net.minecraft.client.render.model.BasicBakedModel){
            var cached=roarModels.get(state);
            if(cached==null || cached.model!=model){
                cached=new CachedModel(model,state);roarModels.put(state,cached);
            }
            mesh=cached.mesh;
        }else{
            // Weighted / multipart vanilla models must retain the exact variation from the terrain.
            var cached=weighted.get(dent);
            if(cached==null || cached.model!=model || cached.state!=state){
                cached=new Variant(model,state,new RoarMesh(model,state,state.getRenderingSeed(p)));weighted.put(dent,cached);
            }
            mesh=cached.mesh;
        }
        var buffer=consumers.getBuffer(RenderLayers.getMovingBlockLayer(state));
        matrices.push();roarTransform(matrices,dent,shown);
        var entry=matrices.peek();
        for(int i=0;i<7;i++){
            var quads=mesh.faces[i];if(quads.isEmpty())continue;
            // Underground and covered sides cannot be seen. Faces beside another depression
            // remain visible wherever the neighbouring top lies lower, including slopes and holes.
            if(!dent.isRoarStructure() && i!=6 && FACES[i]!=net.minecraft.util.math.Direction.UP){
                var adj=p.offset(FACES[i]);var neighbor=world.getBlockState(adj);
                if(neighbor.getBlock() instanceof parzival.cataclysm.combat.kinetic.CrookedBlock){
                    if(world.getBlockEntity(adj) instanceof CrookedBlockEntity other && other.isRoarDent() && !other.isRoarStructure()
                            && (FACES[i]==net.minecraft.util.math.Direction.DOWN || hiddenEdge(dent,other,FACES[i],shown,now)))continue;
                }else if(neighbor.isOpaqueFullCube(world,adj))continue;
            }
            for(var quad:quads){
                int color=quad.hasColor()?client.getBlockColors().getColor(state,world,p,quad.getColorIndex()):0xffffff;
                float shade=world.getBrightness(quad.getFace(),quad.hasShade())/255f;
                buffer.quad(entry,quad,((color>>16)&255)*shade,((color>>8)&255)*shade,(color&255)*shade,light,OverlayTexture.DEFAULT_UV);
            }
        }
        matrices.pop();return true;
    }

    /** Difference of two linear top edges is linear: if its largest endpoint lies below the neighbour, omit the quad. */
    private static boolean hiddenEdge(CrookedBlockEntity a,CrookedBlockEntity b,net.minecraft.util.math.Direction face,float t,double now){
        double u=b.roarFraction(now);
        double dx=face.getOffsetX(),dz=face.getOffsetZ();
        double ax=a.roarSlopeX()*t,az=a.roarSlopeZ()*t,bx=b.roarSlopeX()*u,bz=b.roarSlopeZ()*u;
        double middle=a.offset().y*t-b.offset().y*u+.5*((ax+bx)*dx+(az+bz)*dz);
        return middle+.5*Math.abs(dx!=0?az-bz:ax-bx)<=.00001;
    }
    private static void roarTransform(MatrixStack m,CrookedBlockEntity dent,float shown){
        if(dent.isRoarStructure()){
            // Rotate the original wall or roof model around its centre, including the lighting normals.
            var push=dent.offset();
            m.translate(.5+push.x*shown,.5+push.y*shown,.5+push.z*shown);
            m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(dent.tiltX()*shown));
            m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(dent.tiltZ()*shown));
            m.translate(-.5,-.5,-.5);
            return;
        }
        // Ground only shears vertically, so neighbouring footprints still meet.
        m.translate(.5,Math.max(-1+1.0/1024,dent.offset().y*shown),.5);
        float sx=dent.roarSlopeX()*shown;
        float sz=dent.roarSlopeZ()*shown;
        m.peek().getPositionMatrix().mul(1,sx,0,0, 0,1,0,0, 0,sz,1,0, 0,0,0,1);
        m.translate(-.5,0,-.5);
    }

    @Override
    public void render(CrookedBlockEntity entity, float tickDelta, MatrixStack matrices, VertexConsumerProvider consumers, int light, int overlay) {
        BlockState original = entity.original();
        if (entity.getWorld() == null || original.isAir() || original.getRenderType() == BlockRenderType.INVISIBLE) return;
        double preciseTime = entity.getWorld().getTime() + (double)tickDelta;
        float in = (float)MathHelper.clamp((preciseTime - entity.since()) / 1.5, 0, 1);
        float out = entity.until() < 0L ? 1.0F : (float)MathHelper.clamp((entity.until() - preciseTime) / 20.0, 0, 1);
        float shown = in * (out * out * (3.0F - 2.0F * out));
        if(entity.isRoarDent())shown=(float)entity.roarFraction(preciseTime);
        if(entity.isRoarDent() && drawRoar(entity,original,matrices,consumers,light,shown,preciseTime))return;
        matrices.push();
        if(entity.isRoarDent())roarTransform(matrices,entity,shown);
        else {
            Vec3d offset=entity.offset().multiply(shown);
            matrices.translate(0.5D + offset.x, 0.5D + offset.y, 0.5D + offset.z);
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(entity.tiltX() * shown));
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(entity.tiltY() * shown));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(entity.tiltZ() * shown));
            matrices.translate(-0.5F, -0.5F, -0.5F);
        }
        BlockRenderManager blocks = MinecraftClient.getInstance().getBlockRenderManager();
        if (original.getRenderType() == BlockRenderType.MODEL) {
            blocks.getModelRenderer().render(entity.getWorld(), blocks.getModel(original), original, entity.getPos(), matrices,
                    consumers.getBuffer(RenderLayers.getMovingBlockLayer(original)), false, Random.create(),
                    original.getRenderingSeed(entity.getPos()), OverlayTexture.DEFAULT_UV);
        } else {
            blocks.renderBlockAsEntity(original, matrices, consumers, light, overlay);
        }
        matrices.pop();
    }
}
