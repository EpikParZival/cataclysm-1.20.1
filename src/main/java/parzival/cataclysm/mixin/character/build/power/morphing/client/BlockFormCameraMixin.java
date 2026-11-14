package parzival.cataclysm.mixin.character.build.power.morphing.client;

import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.morphing.MorphHolder;
import parzival.cataclysm.character.build.power.morphing.block.BlockMorphHandler;
import parzival.cataclysm.character.build.power.morphing.client.render.BlockFormRenderer;

/**
 * Puts the view over the block a block form actually draws, not over the middle of its box.
 *
 * <p>A button, a wall sign or a door fills one edge of its block space; the wearer's box is the
 * whole space, and the camera sat over its middle, beside what anybody else would see. The block is
 * drawn where a placed one would be — a button against its wall — so it is the view that moves onto
 * it, turned with the form ({@link BlockFormRenderer#cameraOffset}). Applied straight after vanilla
 * places the camera on the entity, so third person then pulls back from the block itself.</p>
 *
 * <p>The view only. The reach and aim still come from the body, which is at most half a block away,
 * and moving those would put the client and server in disagreement about what can be hit.</p>
 */
@Mixin(Camera.class)
public abstract class BlockFormCameraMixin {

    @Shadow
    protected abstract void setPos(double x, double y, double z);

    @Shadow
    public abstract Vec3d getPos();

    @Inject(method = "update", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/render/Camera;setPos(DDD)V", shift = At.Shift.AFTER))
    private void cataclysm$lookFromTheBlockItself(BlockView area, Entity focusedEntity, boolean thirdPerson,
                                                  boolean inverseView, float tickDelta, CallbackInfo ci) {
        if (!(focusedEntity instanceof PlayerEntity player) || !BlockMorphHandler.isBlockMorph(player)) return;

        Vec3d offset = BlockFormRenderer.cameraOffset(player,
                ((MorphHolder) player).cataclysm$getMorph().blockState(), tickDelta);
        if (offset.lengthSquared() < 1.0E-6D) return;

        Vec3d at = getPos();
        setPos(at.x + offset.x, at.y, at.z + offset.z);
    }
}
