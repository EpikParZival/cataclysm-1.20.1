package parzival.cataclysm.mixin.character.build.power.illagerrts.client;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.*;
import net.minecraft.client.render.entity.model.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.mob.IllusionerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.illagerrts.client.StarfallKneelingModel;
import parzival.cataclysm.character.build.power.illagerrts.client.StarfallLastStandVisuals;
import parzival.cataclysm.character.build.power.illagerrts.raid.StarfallLastStand;

@Mixin(IllusionerEntityRenderer.class)
abstract class IllusionerLastStandModelMixin extends IllagerEntityRenderer<IllusionerEntity> {
    @Unique private StarfallKneelingModel cataclysm$kneeling;
    @Unique private IllagerEntityModel<IllusionerEntity> cataclysm$previous;
    @Unique private final Set<IllusionerEntity> cataclysm$finishing = Collections.newSetFromMap(new WeakHashMap<>());

    protected IllusionerLastStandModelMixin(EntityRendererFactory.Context context, IllagerEntityModel<IllusionerEntity> model, float shadow) {
        super(context, model, shadow);
    }

    @Inject(method="<init>", at=@At("RETURN"))
    private void cataclysm$makeKnees(EntityRendererFactory.Context context, CallbackInfo ci) {
        cataclysm$kneeling = new StarfallKneelingModel(context.getPart(EntityModelLayers.ILLUSIONER));
    }

    @Inject(method="render(Lnet/minecraft/entity/mob/IllusionerEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V", at=@At("HEAD"))
    private void cataclysm$lowerToKnees(IllusionerEntity e, float yaw, float delta, MatrixStack matrices, VertexConsumerProvider out, int light, CallbackInfo ci) {
        double age = StarfallLastStandVisuals.age(e.getId(), (ClientWorld)e.getWorld(), delta);
        if (age >= 0) cataclysm$finishing.add(e);
        else if (e.deathTime > 0 && cataclysm$finishing.contains(e)) age = StarfallLastStand.DEATH;
        else { cataclysm$finishing.remove(e); return; }
        cataclysm$previous = model;
        cataclysm$kneeling.castAge = (float)age;
        model = cataclysm$kneeling;
    }

    @Inject(method="render(Lnet/minecraft/entity/mob/IllusionerEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V", at=@At("RETURN"))
    private void cataclysm$restoreModel(IllusionerEntity e, float yaw, float delta, MatrixStack matrices, VertexConsumerProvider out, int light, CallbackInfo ci) {
        if (cataclysm$previous != null) { model = cataclysm$previous; cataclysm$previous = null; }
    }
}
