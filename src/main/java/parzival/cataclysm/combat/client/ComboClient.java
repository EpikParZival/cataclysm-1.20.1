package parzival.cataclysm.combat.client;

import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.SwordItem;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import parzival.cataclysm.character.build.power.sorcery.client.SorceryClient;
import parzival.cataclysm.character.build.power.sorcery.client.SorceryCooldowns;
import parzival.cataclysm.character.build.power.telekinesis.client.TelekinesisClient;
import parzival.cataclysm.combat.Combo;

/**
 * The regular combos on the client ({@link Combo}): a sword held up to parry, the old way (2026-10-21: "use
 * the old sword blocking mechanic, the look of it during the parry, so the sword swings and goes into the old
 * sword blocking"). As the parry begins the sword swings, then comes up across the body as it was blocked with
 * before 1.9, for the parry's moment and a little after, and goes back down. In first person the item's own
 * turn ({@link #swordUp}), on the body the arm's ({@link #pose}). Your own starts on the click; everyone's,
 * yours too, as the server tells it ({@link Combo#BLOCKING}). The chain's HUD and waits are Sorcery's
 * ({@code SorceryCombo}, {@code SorceryCooldowns}), shown to everyone.
 */
public final class ComboClient {

    /** How long the sword takes to come up and to go down, ticks. */
    private static final float RISE_TICKS = 2.5F;

    /** Who holds a sword up: from when, until when (client ticks). */
    private static final Map<Integer, float[]> BLOCKING = new HashMap<>();
    private static int ticks;

    private ComboClient() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            ticks++;
            BLOCKING.values().removeIf(span -> ticks > span[1] + RISE_TICKS + 1.0F);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> BLOCKING.clear());
        ClientPlayNetworking.registerGlobalReceiver(Combo.BLOCKING, (client, handler, buf, sender) -> {
            int id = buf.readVarInt();
            int length = buf.readVarInt();
            client.execute(() -> up(id, length));
        });
        // Your own, at once on the click, as the server will take it (not on the Sorcery slot, whose
        // right-click is its own parry, nor telekinesis's, its barrier, nor while the last one's wait runs).
        UseItemCallback.EVENT.register((player, world, hand) -> {
            ItemStack stack = player.getStackInHand(hand);
            if (world.isClient() && hand == Hand.MAIN_HAND && stack.getItem() instanceof SwordItem
                    && !SorceryClient.onSorcerySlot(MinecraftClient.getInstance()) && !TelekinesisClient.onSlot(MinecraftClient.getInstance())
                    && !SorceryCooldowns.comboWaiting(Combo.WAIT_PARRY) && !blocking(player.getId())) {
                Combo.Config config = Combo.config();
                up(player.getId(), config.parryTicks + config.parryHoldShownTicks);
            }
            return TypedActionResult.pass(stack);
        });
    }

    /** {@code id} holds a sword up for {@code length} ticks from now; held already, for longer. */
    private static void up(int id, int length) {
        float[] span = BLOCKING.get(id);
        if (span != null && ticks <= span[1]) {
            span[1] = Math.max(span[1], ticks + length);
            return;
        }
        BLOCKING.put(id, new float[] {ticks, ticks + length});
    }

    private static boolean blocking(int id) {
        float[] span = BLOCKING.get(id);
        return span != null && ticks <= span[1];
    }

    /** How far up {@code id}'s sword is, 0 to 1: coming up just after the swing begins, going down at the end. */
    private static float raised(int id, float tickDelta) {
        float[] span = BLOCKING.get(id);
        if (span == null) return 0.0F;
        float time = ticks + tickDelta;
        float in = MathHelper.clamp((time - span[0] - 1.0F) / RISE_TICKS, 0.0F, 1.0F);
        float out = MathHelper.clamp((span[1] + RISE_TICKS - time) / RISE_TICKS, 0.0F, 1.0F);
        float up = Math.min(in, out);
        return up * up * (3.0F - 2.0F * up);
    }

    /**
     * From {@code HeldItemRendererComboMixin}, about to draw a first-person item: a sword in the main hand,
     * held up, turned as 1.8 turned it to block (the equip offset already done, as there).
     */
    public static void swordUp(PlayerEntity player, Hand hand, ItemStack stack, MatrixStack matrices, float tickDelta) {
        if (hand != Hand.MAIN_HAND || !(stack.getItem() instanceof SwordItem)) return;
        float up = raised(player.getId(), tickDelta);
        if (up <= 0.0F) return;
        float side = player.getMainArm() == Arm.RIGHT ? 1.0F : -1.0F;
        matrices.translate(side * -0.14142136F * up, 0.08F * up, 0.14142136F * up);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-102.25F * up));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * 13.365F * up));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * 78.05F * up));
    }

    /** From {@code BipedEntityModelSorceryMixin}, after the body is posed: the sword arm held up across the body, as a shield's is. */
    public static void pose(LivingEntity entity, BipedEntityModel<?> model) {
        if (!(entity instanceof PlayerEntity player) || !(player.getMainHandStack().getItem() instanceof SwordItem)) return;
        float up = raised(player.getId(), MinecraftClient.getInstance().getTickDelta());
        if (up <= 0.0F) return;
        boolean right = player.getMainArm() == Arm.RIGHT;
        var arm = right ? model.rightArm : model.leftArm;
        arm.pitch = MathHelper.lerp(up, arm.pitch, arm.pitch * 0.5F - 0.9424779F);
        arm.yaw = MathHelper.lerp(up, arm.yaw, (right ? -1.0F : 1.0F) * 0.5235988F);
    }
}
