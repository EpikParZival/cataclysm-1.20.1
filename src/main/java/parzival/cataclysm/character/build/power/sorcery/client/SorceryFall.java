package parzival.cataclysm.character.build.power.sorcery.client;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.sound.MovingSoundInstance;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.client.fx.CataclysmScreenShakeClient;
import parzival.cataclysm.compat.DoABarrelRollCompat;

/**
 * Fliers a stun knocked out of the air, as this client sees them and, for your own, feels them (2026-12-13: "make them
 * when theyere stunned plummet towards the ground in the time that their stunned, also do thsi for players flying with
 * an elytra for example, and even some do a barrel rol compat with that, it needs to feel and look dramatic for both
 * parties when a flyer crashes into the ground, or plummet"). The fall itself is the server's and the player's own
 * client's ({@code Sorcery.plummet}); this is what it looks, sounds and feels like.
 *
 * <ul>
 *   <li><b>Falling</b>, everyone sees the body tumble, rigid (the stun has locked its limbs), spinning faster and
 *   faster about its own length and turning over as it goes, a trail of its stunner's colours and torn cloud behind
 *   it, and hears the wind tear past it, louder the faster it falls.</li>
 *   <li><b>Your own fall</b>: the view barrel-rolls, faster and faster, the way the body spins, and is dragged round to
 *   look at the ground rushing up; the view shudders harder the faster you fall. With Do a Barrel Roll, the roll goes on
 *   from however far you were banked, the way you were banking, instead of snapping level first
 *   ({@link DoABarrelRollCompat}).</li>
 *   <li><b>The crash</b> ({@code Sorcery.EVENT_CRASH}): the ground thrown up round it, rings, a flash
 *   ({@link SorceryVisuals#crash}); for whoever fell, the screen white and shaking hard; for whoever stunned them, felt
 *   wherever they are, a boom from far off; for anyone near, the ground shaking.</li>
 * </ul>
 *
 * <p>A fall ends with its stun (the time running out, or a hit shattering it), on the ground, or in the crash. The
 * spin then eases back level in a few ticks.</p>
 */
public final class SorceryFall {

    /** The tumble's speed as it begins, in degrees a tick, and how much faster it gets each tick. */
    private static final float SPIN_START = 9.0F;
    private static final float SPIN_GROW = 0.8F;
    /** How much of the body's spin your own view turns with. */
    private static final float VIEW_SHARE = 0.75F;
    /** How long the spin takes to ease back level once the fall is over. */
    private static final float EASE_TICKS = 8.0F;
    /** How far down your own view is dragged while you fall, in degrees below level, and how fast. */
    private static final float PULL_PITCH = 70.0F;
    private static final float PULL = 0.08F;

    /** A body falling: when it began and ends, which way it spins, the roll it spun on from, its stunner's colours. */
    private static final class Fall {
        final int start;
        int until;
        /** The tick the fall ended, the spin easing back level from then; -1 still falling. */
        int ended = -1;
        final float spin;
        final float startRoll;
        final int colour;
        final int colour2;

        Fall(int start, int until, float spin, float startRoll, int colour, int colour2) {
            this.start = start;
            this.until = until;
            this.spin = spin;
            this.startRoll = startRoll;
            this.colour = colour;
            this.colour2 = colour2;
        }
    }

    /** Bodies falling, or easing back level, by entity id. */
    private static final Map<Integer, Fall> FALLS = new HashMap<>();

    private SorceryFall() {
    }

    // -------------------------------------------------------------------------
    // Told by the server
    // -------------------------------------------------------------------------

    /**
     * {@code entity} knocked out of the air by a stun blast flying along {@code from}, for {@code ticks}: it begins to
     * fall, or, falling already, falls on longer.
     */
    static void started(MinecraftClient client, Entity entity, Vec3d from, int ticks, int colour, int colour2) {
        int now = SorceryClient.ticks;
        Fall fall = FALLS.get(entity.getId());
        if (fall != null && fall.ended < 0) {
            fall.until = Math.max(fall.until, now + ticks);
            return;
        }
        boolean own = entity == client.player;
        // Banked already (Do a Barrel Roll): the roll goes on from there, the way it was banking.
        float startRoll = own ? DoABarrelRollCompat.cameraRoll() : 0.0F;
        float spin;
        if (Math.abs(startRoll) > 5.0F) {
            spin = Math.signum(startRoll);
        } else {
            // Away from the side the blast came from.
            Vec3d facing = Vec3d.fromPolar(0.0F, entity.getYaw());
            double side = facing.x * from.z - facing.z * from.x;
            spin = side < 0.0D ? -1.0F : 1.0F;
        }
        FALLS.put(entity.getId(), new Fall(now, now + ticks, spin, startRoll, colour, colour2));
        client.getSoundManager().play(new Wind(entity, own));
        if (own && client.player != null) {
            SorceryClashGame.flash(0.25F, 6.0F);
            CataclysmScreenShakeClient.addShake(client.player.getEyePos(), 1.2F, 3.0F, 8);
        }
    }

    /**
     * {@code entity} (null: out of sight) crashed at {@code at} into a face looking along {@code normal}, at
     * {@code speed} blocks a tick, stunned by {@code by} (an entity id, -1 nobody).
     */
    static void crashed(MinecraftClient client, @Nullable Entity entity, Vec3d at, Vec3d normal, float speed, int by,
                        int colour, int colour2) {
        if (entity != null) {
            Fall fall = FALLS.get(entity.getId());
            if (fall != null && fall.ended < 0) fall.ended = SorceryClient.ticks;
        }
        SorceryVisuals.crash(client, at, normal, speed, colour, colour2);
        ClientPlayerEntity player = client.player;
        if (player == null) return;
        float heavy = MathHelper.clamp(speed / 2.0F, 0.3F, 1.0F);
        double distance = player.getPos().distanceTo(at);
        if (entity == player) {
            // You: the ground, all at once.
            CataclysmScreenShakeClient.addShake(player.getEyePos(), 2.0F + 1.5F * heavy, 3.0F, 16);
            SorceryClashGame.flash(0.45F + 0.35F * heavy, 12.0F);
            client.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.ENTITY_PLAYER_BIG_FALL, 0.6F, 1.0F));
            client.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, 0.5F, 0.8F));
        } else if (player.getId() == by) {
            // Whoever stunned them: felt from wherever they are, and heard from far off.
            float felt = (float) Math.max(0.5D, (0.8D + 0.8D * heavy) * (1.0D - distance / 96.0D));
            CataclysmScreenShakeClient.addShake(player.getEyePos(), felt, 3.0F, 10);
            SorceryClashGame.flash(0.1F + 0.1F * heavy, 5.0F);
            if (distance > 24.0D) {
                client.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.ENTITY_GENERIC_EXPLODE, 0.55F, 0.35F));
            }
        } else {
            double reach = 6.0D + 10.0D * heavy;
            if (distance < reach) {
                CataclysmScreenShakeClient.addShake(player.getEyePos(), (float) (1.0D - distance / reach) * (0.6F + heavy), 3.0F, 8);
            }
        }
    }

    // -------------------------------------------------------------------------
    // Every tick
    // -------------------------------------------------------------------------

    static void tick(MinecraftClient client) {
        if (FALLS.isEmpty()) return;
        if (client.world == null) {
            FALLS.clear();
            return;
        }
        int now = SorceryClient.ticks;
        for (Iterator<Map.Entry<Integer, Fall>> it = FALLS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Fall> entry = it.next();
            Fall fall = entry.getValue();
            Entity entity = client.world.getEntityById(entry.getKey());
            if (entity == null) {
                it.remove();
                continue;
            }
            if (fall.ended < 0 && (now > fall.until || !SorceryVisuals.stunnedNow(entity.getId()) || entity.isOnGround()
                    || entity.isTouchingWater())) {
                fall.ended = now;
            }
            if (fall.ended >= 0) {
                if (now - fall.ended > EASE_TICKS) it.remove();
                continue;
            }
            float speed = (float) entity.getPos().subtract(entity.prevX, entity.prevY, entity.prevZ).length();
            SorceryVisuals.plummetTrail(entity, fall.colour, fall.colour2, speed);
            if (entity == client.player) {
                ClientPlayerEntity player = client.player;
                // Dragged round to look at the ground coming up, and shaking harder the faster it does.
                player.setPitch(player.getPitch() + (PULL_PITCH - player.getPitch()) * PULL);
                CataclysmScreenShakeClient.addShake(player.getEyePos(), 0.15F + 0.3F * Math.min(1.0F, speed / 2.0F), 2.0F, 2);
            }
        }
    }

    static void clear() {
        FALLS.clear();
    }

    // -------------------------------------------------------------------------
    // Drawn
    // -------------------------------------------------------------------------

    /**
     * From {@code GameRendererSorceryMixin}, as the world's view is tilted the way a hurt tilts it: your own view rolled
     * with your fall. Do a Barrel Roll rolls the view as well, by the same turn about the same axis, so whatever it
     * rolls is taken off again here: while you fall, the roll is this one alone.
     */
    public static void tiltView(MatrixStack matrices, float tickDelta) {
        if (FALLS.isEmpty()) return;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;
        Fall fall = FALLS.get(client.player.getId());
        if (fall == null) return;
        float roll = angle(fall, tickDelta, VIEW_SHARE) - DoABarrelRollCompat.cameraRoll();
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(roll));
    }

    /**
     * From {@code LivingEntityRendererSorceryMixin}, the body turned its way and about to be drawn: a falling body
     * spinning about its own length and turning over, about its middle.
     */
    public static void tumble(LivingEntity entity, MatrixStack matrices, float tickDelta) {
        if (FALLS.isEmpty()) return;
        Fall fall = FALLS.get(entity.getId());
        if (fall == null) return;
        float angle = angle(fall, tickDelta, 1.0F);
        float half = entity.getHeight() * 0.5F;
        matrices.translate(0.0F, half, 0.0F);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(angle));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(angle * 0.35F));
        matrices.translate(0.0F, -half, 0.0F);
    }

    /** How far round a fall has spun by now, {@code share} of the body's spin; once over, easing back level. */
    private static float angle(Fall fall, float tickDelta, float share) {
        int now = SorceryClient.ticks;
        if (fall.ended < 0) return spun(fall, now - fall.start + tickDelta, share);
        float from = spun(fall, fall.ended - fall.start, share);
        float to = Math.round(from / 360.0F) * 360.0F;
        float t = MathHelper.clamp((now - fall.ended + tickDelta) / EASE_TICKS, 0.0F, 1.0F);
        float eased = 1.0F - (1.0F - t) * (1.0F - t) * (1.0F - t);
        return MathHelper.lerp(eased, from, to);
    }

    private static float spun(Fall fall, float age, float share) {
        return fall.startRoll + fall.spin * share * (SPIN_START * age + 0.5F * SPIN_GROW * age * age);
    }

    /** The wind tearing past something falling, at it, louder and higher the faster it falls; over as the fall is. */
    private static final class Wind extends MovingSoundInstance {
        private final Entity entity;
        private final boolean own;

        Wind(Entity entity, boolean own) {
            super(SoundEvents.ITEM_ELYTRA_FLYING, SoundCategory.PLAYERS, SoundInstance.createRandom());
            this.entity = entity;
            this.own = own;
            this.repeat = true;
            this.repeatDelay = 0;
            this.volume = 0.1F;
            this.pitch = 0.7F;
            this.x = entity.getX();
            this.y = entity.getY();
            this.z = entity.getZ();
        }

        @Override
        public void tick() {
            Fall fall = FALLS.get(entity.getId());
            if (entity.isRemoved() || fall == null || fall.ended >= 0) {
                setDone();
                return;
            }
            this.x = entity.getX();
            this.y = entity.getY();
            this.z = entity.getZ();
            float speed = (float) entity.getPos().subtract(entity.prevX, entity.prevY, entity.prevZ).length();
            this.volume = MathHelper.clamp(speed / 2.0F, 0.15F, 1.0F) * (own ? 1.0F : 0.8F);
            this.pitch = 0.6F + 0.4F * MathHelper.clamp(speed / 2.0F, 0.0F, 1.0F);
        }

        @Override
        public boolean shouldAlwaysPlay() {
            return true;
        }
    }
}
