package parzival.cataclysm.character.build.power.sorcery.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.input.Input;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ElytraItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.character.build.power.client.ClientPowerSlots;
import parzival.cataclysm.character.build.power.sorcery.Sorcery;
import parzival.cataclysm.character.build.power.sorcery.SorceryEffects;

/**
 * The step on the air (2026-10-20, user's request): for whoever has Sorcery, on any slot, jump again in
 * the air and you take a step on it, twice before you land. No boost: on the way you are walking, no
 * faster than you were going (a walking pace, from standing still); but a whole jump's lift, as if off a
 * block (2026-10-21: half a block "felt like hopping"), a square of light under your foot where it pushed
 * off the air, and the sound of a footstep on something hard. It counts as a jump (the server's statistic, so it helps break a hold, and
 * hunger), and forgets the fall so far, as standing on something would.
 *
 * <h2>It goes first</h2>
 * <p>Cloud in a Bottle (Artifacts) and Gale (Enchancement) jump on the jump key in the air too: Artifacts
 * at the end of each client tick from the input's {@code jumping}, once it has been let go since leaving
 * the ground; Gale from the player's {@code jumping}, which is the input's, whenever it is held and Gale
 * is ready. So while steps are left, and while the key is still held from the last of them, the jump is
 * ours: the input's {@code jumping} is cleared here, after the keys are read and before anything else
 * looks, and neither sees a press until both steps are taken. Then theirs work as ever. On the ground, in
 * water, on a ladder, riding, flying or gliding, nothing is touched. In creative the input is left alone,
 * so a quick double tap still starts flying.</p>
 *
 * <p>Movement is the client's, so the step is taken here; the server is told ({@link Sorcery#STEP}) to
 * charge for it (2026-10-21: a step costs like a cast, experience, then hunger, then health), count it (the
 * kicks and bolts after a step are the double- and triple-jump ones) and show it to everyone else. Burnt
 * out, or with nothing left to pay with, there is no step; nor while diving in a smash down, when the jump
 * key is nobody's.</p>
 */
public final class SorceryStep {

    private static final int STEPS = 2;
    /** Upward speed a step gives, in blocks a tick: a jump's (0.42, a block and a quarter), and Jump Boost's on top. */
    private static final double LIFT = 0.42D;
    /** From standing still, a step goes this far a tick along the way you are walking. */
    private static final double PACE = 0.12D;

    private static int used;
    private static int airTicks;
    private static boolean rawWas;
    private static boolean heldSinceStep;

    private SorceryStep() {
    }

    /** From {@code SorceryClient.lockInput}, each tick, the keys just read. */
    static void input(MinecraftClient client, ClientPlayerEntity player, Input input) {
        boolean raw = input.jumping;
        boolean pressed = raw && !rawWas;
        rawWas = raw;
        if (player.isOnGround() || player.isTouchingWater() || player.isInLava() || player.isClimbing() || player.hasVehicle()
                || player.getAbilities().flying || player.isFallFlying()) {
            used = 0;
            airTicks = 0;
            heldSinceStep = false;
            return;
        }
        airTicks++;
        if (!raw) heldSinceStep = false;
        if (!ClientPowerSlots.isPowerSpell(Sorcery.SPELL_ID) || player.hasStatusEffect(SorceryEffects.STUNNED) || gliding(player)) return;
        SorceryClient.Seen own = SorceryClient.SEEN.get(player.getId());
        int flags = own != null ? own.flags : 0;
        if ((flags & Sorcery.SMASHING) != 0) {
            used = STEPS;
            if (!player.getAbilities().allowFlying) input.jumping = false;
            return;
        }

        // Unable to pay for one, the jump is left to whatever else wants it.
        boolean able = (flags & Sorcery.BURNT) == 0 && Sorcery.canAfford(player);
        if (pressed && used < STEPS && airTicks >= 2 && able) {
            step(client, player, input);
            used++;
            heldSinceStep = true;
        }
        if (!player.getAbilities().allowFlying && ((able && used < STEPS) || heldSinceStep)) input.jumping = false;
    }

    /** An elytra that can be opened gets the jump in the air instead. */
    private static boolean gliding(ClientPlayerEntity player) {
        ItemStack chest = player.getEquippedStack(EquipmentSlot.CHEST);
        return chest.isOf(Items.ELYTRA) && ElytraItem.isUsable(chest);
    }

    private static void step(MinecraftClient client, ClientPlayerEntity player, Input input) {
        Vec3d velocity = player.getVelocity();
        Vec3d flat = new Vec3d(velocity.x, 0.0D, velocity.z);
        float forward = input.movementForward;
        float sideways = input.movementSideways;
        if (forward != 0.0F || sideways != 0.0F) {
            // Where you are walking, at the pace you were going: a step turns you, it does not push you.
            float yaw = player.getYaw() * MathHelper.RADIANS_PER_DEGREE;
            Vec3d way = new Vec3d(sideways * MathHelper.cos(yaw) - forward * MathHelper.sin(yaw), 0.0D,
                    forward * MathHelper.cos(yaw) + sideways * MathHelper.sin(yaw));
            if (way.lengthSquared() > 1.0E-6D) {
                flat = flat.lerp(way.normalize().multiply(Math.max(flat.length(), PACE)), 0.6D);
            }
        }
        double lift = LIFT;
        net.minecraft.entity.effect.StatusEffectInstance boost = player.getStatusEffect(net.minecraft.entity.effect.StatusEffects.JUMP_BOOST);
        if (boost != null) lift += 0.1D * (boost.getAmplifier() + 1);
        player.setVelocity(flat.x, Math.max(velocity.y, lift), flat.z);
        player.fallDistance = 0.0F;
        ClientPlayNetworking.send(Sorcery.STEP, PacketByteBufs.create());

        SorceryClient.Seen own = SorceryClient.SEEN.get(player.getId());
        // A foot each time, left then right, as walking.
        SorceryVisuals.airStep(player.getPos(), player.getYaw(), used % 2 == 0 ? 1 : -1, own != null ? own.colour : 0xB48CFF,
                own != null ? own.colour2 : 0xE0C8FF);
        if (client.world != null) {
            client.world.playSound(player.getX(), player.getY(), player.getZ(), SoundEvents.BLOCK_GLASS_STEP,
                    SoundCategory.PLAYERS, 0.9F, 0.9F + 0.1F * used, false);
            client.world.playSound(player.getX(), player.getY(), player.getZ(), SoundEvents.BLOCK_AMETHYST_BLOCK_STEP,
                    SoundCategory.PLAYERS, 0.8F, 1.1F + 0.15F * used, false);
            client.world.playSound(player.getX(), player.getY(), player.getZ(), SoundEvents.BLOCK_STONE_STEP,
                    SoundCategory.PLAYERS, 0.5F, 1.3F, false);
        }
    }
}
