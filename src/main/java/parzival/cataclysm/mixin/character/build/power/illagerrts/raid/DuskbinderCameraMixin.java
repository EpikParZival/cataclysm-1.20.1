package parzival.cataclysm.mixin.character.build.power.illagerrts.raid;

import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.illagerrts.client.StarfallSoulSink;

@Mixin(Camera.class)
public abstract class DuskbinderCameraMixin {
    @Shadow public abstract Vec3d getPos();
    @Shadow protected abstract void setPos(double x,double y,double z);
    @Inject(method="update",at=@At("TAIL"))
    private void cataclysm$feelJaw(BlockView world,Entity focus,boolean thirdPerson,boolean inverse,float dt,CallbackInfo ci){
        if(thirdPerson||focus==null)return;
        double sink=StarfallSoulSink.renderDepth(focus,dt);
        if(sink>0){
            Vec3d eye=getPos();
            // Follow the visible body while keeping the eye above the victim's feet.
            setPos(eye.x,Math.max(focus.getY()+.12,eye.y-sink),eye.z);
        }
    }
}
