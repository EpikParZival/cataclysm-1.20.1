package parzival.cataclysm.mixin.character.build.power.sorcery;

import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.sorcery.client.SorceryClient;
import parzival.cataclysm.character.build.power.telekinesis.client.TelekinesisClient;
import parzival.cataclysm.combat.client.ComboClient;

/**
 * A casting player's arms: the casting arm along the look while charging or beaming, both up in front
 * while parrying or holding the bubble. At the end of the biped's own posing, so it wins over walking
 * and holding; a player model copies its sleeves from the arms after this, so they follow. And a sword held
 * up to parry ({@code ComboClient}). Before them, telekinesis's reach ({@code TelekinesisClient}), which Sorcery's wins over.
 */
@Mixin(BipedEntityModel.class)
public abstract class BipedEntityModelSorceryMixin {

    @Inject(method = "setAngles(Lnet/minecraft/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void cataclysm$castingArms(LivingEntity entity, float limbAngle, float limbDistance, float age,
                                       float headYaw, float headPitch, CallbackInfo ci) {
        TelekinesisClient.pose(entity, (BipedEntityModel<?>) (Object) this);
        SorceryClient.pose(entity, (BipedEntityModel<?>) (Object) this);
        ComboClient.pose(entity, (BipedEntityModel<?>) (Object) this);
    }
}
