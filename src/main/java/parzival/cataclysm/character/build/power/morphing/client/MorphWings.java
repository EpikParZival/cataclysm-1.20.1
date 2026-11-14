package parzival.cataclysm.character.build.power.morphing.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.character.build.power.morphing.MorphTraits;

/**
 * A winged form flies where it is looking.
 *
 * <p>Vanilla's creative flight is flat: forward goes wherever your feet would have gone, and height is
 * two extra keys. Nothing in the game flies like that, and being asked to fly a bat by holding space is
 * the part that reads as a cheat rather than as wings. So the keys stay where they are and the
 * <em>pitch</em> is added to them: look up and hold forward and you climb, look down and hold forward
 * and you dive, and the two vertical keys become a nudge nobody needs.</p>
 *
 * <h2>Why the vertical is added rather than the whole thing replaced</h2>
 * <p>Vanilla already sends you along your yaw. Only the up-and-down is missing, so only the up-and-down
 * is supplied — which leaves collisions, drag, sprinting, the flight-speed setting and every other
 * mod's opinion about flying exactly as they were. Replacing the movement outright would have meant
 * owning all of that.</p>
 *
 * <h2>The numbers are vanilla's own</h2>
 * <p>Holding space in creative adds {@code flySpeed × 3} to the vertical each tick, and flight decays
 * what is left by 0.6 — so looking straight up with forward held climbs at exactly the rate the key it
 * replaces did, and sprinting doubles it exactly as sprinting doubles the horizontal. Nothing here was
 * picked by feel.</p>
 *
 * <p>Client-side, and it does not need to be anything else: a player's own client decides where they
 * move and tells the server, which is why this is velocity rather than a packet. Everybody watching
 * sees the result, because a position is a position.</p>
 */
public final class MorphWings {

    /** Vanilla's own vertical rate for the jump key, which this takes over from. */
    private static final double CLIMB_PER_FLY_SPEED = 3.0D;

    /** A safety rail against a modded flight speed, not a design decision. */
    private static final double MAX_CLIMB_PER_TICK = 0.5D;

    private MorphWings() {}

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(MorphWings::tick);
    }

    private static void tick(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null || player.isSpectator()) return;

        // A creative operator keeps vanilla's flight exactly as it is: it is theirs, it is not a
        // costume, and changing it under them would be a surprise rather than a feature.
        if (!player.getAbilities().flying || player.getAbilities().creativeMode) return;
        if (!MorphTraits.has(player, MorphTraits.Trait.FLIGHT)) return;

        float forward = player.input.movementForward;
        if (forward == 0.0F) return;

        // The sine of the look pitch is exactly how much of "forward" is upward.
        double pitch = Math.toRadians(player.getPitch());
        double rate = player.getAbilities().getFlySpeed() * CLIMB_PER_FLY_SPEED
                * (player.isSprinting() ? 2.0D : 1.0D);

        double climb = MathHelper.clamp(-Math.sin(pitch) * forward * rate,
                -MAX_CLIMB_PER_TICK, MAX_CLIMB_PER_TICK);

        Vec3d velocity = player.getVelocity();
        player.setVelocity(velocity.x, velocity.y + climb, velocity.z);
    }
}
