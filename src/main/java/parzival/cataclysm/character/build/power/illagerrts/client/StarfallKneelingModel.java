package parzival.cataclysm.character.build.power.illagerrts.client;

import java.util.HashMap;
import net.minecraft.client.model.*;
import net.minecraft.client.render.entity.model.IllagerEntityModel;
import net.minecraft.entity.mob.IllusionerEntity;
import net.minecraft.util.math.MathHelper;
import static parzival.cataclysm.character.build.power.illagerrts.raid.StarfallLastStand.*;

/** Uses the regular illusioner skin. Split its two boot meshes at the knee for the last cast. */
public final class StarfallKneelingModel extends IllagerEntityModel<IllusionerEntity> {
    private final ModelPart body, head, rightArm, leftArm, rightLeg, leftLeg, rightShin, leftShin;
    public float castAge;

    public StarfallKneelingModel(ModelPart freshIllusionerRoot) {
        super(withKnees(freshIllusionerRoot));
        ModelPart root = getPart();
        body = root.getChild("body");
        head = getHead();
        leftArm = root.getChild("left_arm");
        rightArm = root.getChild("right_arm");
        leftLeg = root.getChild("left_leg");
        rightLeg = root.getChild("right_leg");
        leftShin = leftLeg.getChild("shin");
        rightShin = rightLeg.getChild("shin");
        getHat().visible = true;
    }

    private static ModelPart withKnees(ModelPart base) {
        ModelData data = new ModelData();
        for (boolean left : new boolean[]{true, false}) {
            ModelPartBuilder thigh = ModelPartBuilder.create().uv(0, 22);
            ModelPartBuilder shin = ModelPartBuilder.create().uv(0, 28);
            if (left) { thigh.mirrored(); shin.mirrored(); }
            ModelPartData leg = data.getRoot().addChild(left ? "left_leg" : "right_leg",
                    thigh.cuboid(-2, 0, -2, 4, 6, 4), ModelTransform.pivot(left ? 2 : -2, 12, 0));
            leg.addChild("shin", shin.cuboid(-2, 0, -2, 4, 6, 4), ModelTransform.pivot(0, 6, 0));
        }
        var children = new HashMap<>(base.children);
        children.putAll(TexturedModelData.of(data, 64, 64).createModel().children);
        return new ModelPart(base.cuboids, children);
    }

    private static float ease(float n) {
        n = MathHelper.clamp(n, 0, 1);
        return n*n*(3-2*n);
    }

    @Override public void setAngles(IllusionerEntity e, float walk, float stride, float time, float yaw, float pitch) {
        super.setAngles(e, 0, 0, time, yaw, pitch);
        float k = ease(castAge / 26F), invocation = ease((castAge - BARRAGE + 28) / 35F);
        float lift = ease((castAge - STACK) / (IMPACT - STACK - 12));
        float strike = ease((castAge - IMPACT + 8) / 13F);
        float spent = ease((castAge - IMPACT - 8) / (DEATH - IMPACT - 16F));
        float breath = MathHelper.sin(castAge * .10F) * (.023F + .017F * lift) * k;
        float volley = invocation * (1 - ease((castAge - STACK + 18) / 22F));
        float gesture = volley * MathHelper.sin((castAge - BARRAGE) * .072F);
        // Head and hand features use their own pivots. Moving the root alone leaves the banner floating.
        float drop = 6.7F * k;
        body.pivotY = body.getDefaultTransform().pivotY + drop;
        head.pivotY = head.getDefaultTransform().pivotY + drop;
        leftArm.pivotY = leftArm.getDefaultTransform().pivotY + drop;
        rightArm.pivotY = rightArm.getDefaultTransform().pivotY + drop;
        leftLeg.pivotY = leftLeg.getDefaultTransform().pivotY + drop;
        rightLeg.pivotY = rightLeg.getDefaultTransform().pivotY + drop;
        rightLeg.pitch = -.99F * k;
        leftLeg.pitch = -.91F * k;
        rightShin.pitch = 2.64F * k;
        leftShin.pitch = 2.61F * k;
        leftLeg.yaw = .07F * k;
        rightLeg.yaw = -.07F * k;
        body.pitch = (.31F - .28F * lift + .38F * spent) * k + breath;
        head.pivotZ = -2.0F * k;
        head.pitch = (.56F - .35F * invocation - .70F * lift + .33F * strike + .83F * spent) * k + breath;
        head.yaw = MathHelper.clamp(yaw, -18, 18) * MathHelper.RADIANS_PER_DEGREE + gesture * .14F;
        getPart().getChild("arms").visible = false;
        leftArm.visible = rightArm.visible = true;
        float reach = (-.78F - .49F * invocation - 1.22F * lift + .94F * strike + 1.14F * spent) * k;
        leftArm.pitch = reach + breath - .18F * gesture;
        rightArm.pitch = reach - .10F * k - breath + .18F * gesture;
        float spread = (.14F + .59F * invocation - .40F * lift - .18F * spent) * k;
        leftArm.roll = -spread;
        rightArm.roll = spread;
        leftArm.yaw = -.10F * k + .20F * gesture;
        rightArm.yaw = .10F * k + .20F * gesture;
    }
}
