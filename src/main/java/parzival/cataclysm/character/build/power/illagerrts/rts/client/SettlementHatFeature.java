package parzival.cataclysm.character.build.power.illagerrts.rts.client;

import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.render.*;
import net.minecraft.client.render.entity.PillagerEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.model.IllagerEntityModel;
import net.minecraft.client.render.entity.model.VillagerResemblingModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.mob.PillagerEntity;
import net.minecraft.item.Items;
import net.minecraft.util.Identifier;
import parzival.cataclysm.character.build.power.illagerrts.rts.RtsTrades;

/** Reuse the vanilla farmer's straw hat over a settlement pillager's normal head. */
public final class SettlementHatFeature extends FeatureRenderer<PillagerEntity, IllagerEntityModel<PillagerEntity>> {
    private static final Identifier TEXTURE=new Identifier("minecraft","textures/entity/villager/profession/farmer.png");
    private final ModelPart hat=TexturedModelData.of(VillagerResemblingModel.getModelData(),64,64).createModel().getChild("head").getChild("hat");
    private SettlementHatFeature(PillagerEntityRenderer renderer){super(renderer);}
    public static void register(){
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type,renderer,helper,context)->{
            if(renderer instanceof PillagerEntityRenderer pillager)helper.register(new SettlementHatFeature(pillager));
        });
    }
    @Override public void render(MatrixStack matrices,VertexConsumerProvider consumers,int light,PillagerEntity mob,
            float limbAngle,float limbDistance,float delta,float animation,float headYaw,float headPitch){
        if(mob.isInvisible()||!((RtsTrades.Holder)mob).cataclysm$isSettlementTrader()||((RtsTrades.Holder)mob).cataclysm$profession()!=parzival.cataclysm.character.build.power.illagerrts.rts.RtsJobs.Job.FARMER.ordinal()+1)return;
        matrices.push();getContextModel().getHead().rotate(matrices);
        hat.render(matrices,consumers.getBuffer(RenderLayer.getEntityCutoutNoCull(TEXTURE)),light,OverlayTexture.DEFAULT_UV);
        matrices.pop();
    }
}
