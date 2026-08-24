package parzival.cataclysm.morph;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import java.util.UUID;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;

/**
 * Server → client sync for morph state.
 *
 * <h2>Why this isn't tracked data</h2>
 * <p>The obvious implementation is {@code DataTracker.registerData(PlayerEntity.class, …)}, and it
 * is precisely the bug this pack already got bitten by. Those ids are <em>positional</em> — they
 * only agree when both sides load the same set of mods that register keys on that class, and this
 * client and server do not. Carry On stored its whole carry state that way and every update threw
 * {@code Invalid entity data item type}, silently breaking rendering for everyone. See
 * {@code fix.DataTrackerTypeMismatchMixin}. An explicit packet has no such ordering dependency.</p>
 */
public final class MorphNetworking {

    public static final Identifier MORPH_SYNC = Cataclysm.id("morph_sync");

    /**
     * C2S: "fire my form's activated trait". Carries no payload — the server already knows what the
     * player is morphed into, and trusting a client-supplied trait id would let anyone detonate
     * without being a creeper.
     */
    public static final Identifier MORPH_TRAIT_ACTIVATE = Cataclysm.id("morph_trait_activate");

    /**
     * S2C: an illusion started or stopped on somebody.
     *
     * <p>Only the creeper fuse needs it — the swell and flash are drawn from the client's proxy
     * creeper, so the client has to know the fuse is running. The fake fireball needs nothing here
     * because it is a real entity the client already sees.</p>
     */
    public static final Identifier MORPH_ILLUSION = Cataclysm.id("morph_illusion");

    /**
     * S2C: a transformation has begun on somebody.
     *
     * <p>Carries {@code (entityId, from, to, duration, elapsed)} <b>once</b> and nothing per tick —
     * see {@link #broadcastTransition}.</p>
     */
    public static final Identifier MORPH_TRANSITION = Cataclysm.id("morph_transition");

    /**
     * S2C: what a given player <em>looks</em> like they are wearing.
     *
     * <p>Keyed by the uuid of the person being imitated rather than by the imitator, because that
     * is what the appearance belongs to: two people wearing the same face wear the same kit, and a
     * transformation between two player forms needs both at once.</p>
     *
     * <p>Illusion only. Nothing the server does reads this back — it exists so a client can draw
     * somebody else's armour on a body, and morphing into a player in netherite does not make
     * anyone tougher.</p>
     */
    public static final Identifier MORPH_LOADOUT = Cataclysm.id("morph_loadout");

    public static final byte ILLUSION_FUSE = 0;
    public static final byte ILLUSION_SHEARED = 1;
    /** A ghast winding up: swaps the proxy to its shooting face. */
    public static final byte ILLUSION_SHOOTING = 2;
    /** A sniffer working: drives the proxy through sniff, dig and rise. */
    public static final byte ILLUSION_SNIFFING = 3;

    private MorphNetworking() {}

    public static void registerServerReceiver() {
        ServerPlayNetworking.registerGlobalReceiver(MORPH_TRAIT_ACTIVATE,
                (server, player, handler, buf, responseSender) ->
                        server.execute(() -> MorphTraits.activate(player)));
    }

    /**
     * Tells everyone who can see {@code player} — and {@code player} themselves — what form they
     * are now in.
     *
     * <p>{@code PlayerLookup.tracking} does not include the subject, which is why they are sent to
     * separately: without it Parzival would be the only person who can't see his own morph.</p>
     */
    public static void broadcast(ServerPlayerEntity player, MorphState state) {
        PacketByteBuf buf = encode(player, state);

        for (ServerPlayerEntity viewer : PlayerLookup.tracking(player)) {
            ServerPlayNetworking.send(viewer, MORPH_SYNC, PacketByteBufs.copy(buf));
        }

        ServerPlayNetworking.send(player, MORPH_SYNC, buf);
    }

    /**
     * Sends one player's current form to one viewer.
     *
     * <p>Used on {@code START_TRACKING}. Without it a morph is invisible to anyone who comes into
     * view after it was cast — the same gap that made Carry On's carried blocks vanish for players
     * who arrived late.</p>
     */
    public static void sendTo(ServerPlayerEntity viewer, ServerPlayerEntity subject, MorphState state) {
        ServerPlayNetworking.send(viewer, MORPH_SYNC, encode(subject, state));
    }

    private static PacketByteBuf encode(ServerPlayerEntity subject, MorphState state) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(subject.getId());
        state.write(buf);
        return buf;
    }

    // -------------------------------------------------------------------------
    // Transitions
    // -------------------------------------------------------------------------

    /**
     * Tells everyone watching — and the subject — that a transformation has begun.
     *
     * <p>Sent <b>once</b>, never per tick: both sides then count their own ticks, which is the same
     * reasoning the Bloodspark chain uses — a number both ends can derive is not worth twenty
     * packets per viewer to send. The elapsed count rides along only so a viewer who starts
     * tracking mid-dissolve joins it where it actually is instead of watching it restart.</p>
     *
     * <p>The form sync still fires when the swap lands at the midpoint, so a client that missed
     * this ends up in the right shape regardless. The transition is how it <em>looks</em>; the form
     * is what it <em>is</em>.</p>
     */
    public static void broadcastTransition(ServerPlayerEntity player, MorphTransition transition) {
        PacketByteBuf buf = encodeTransition(player, transition);

        for (ServerPlayerEntity viewer : PlayerLookup.tracking(player)) {
            ServerPlayNetworking.send(viewer, MORPH_TRANSITION, PacketByteBufs.copy(buf));
        }

        ServerPlayNetworking.send(player, MORPH_TRANSITION, buf);
    }

    /** Sends a running transformation to a single viewer, for {@code START_TRACKING}. */
    public static void sendTransitionTo(ServerPlayerEntity viewer, ServerPlayerEntity subject,
                                        MorphTransition transition) {
        ServerPlayNetworking.send(viewer, MORPH_TRANSITION, encodeTransition(subject, transition));
    }

    private static PacketByteBuf encodeTransition(ServerPlayerEntity subject, MorphTransition transition) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(subject.getId());
        transition.write(buf);
        return buf;
    }

    // -------------------------------------------------------------------------
    // Borrowed appearances
    // -------------------------------------------------------------------------

    /** Tells everyone tracking {@code subject} what {@code target} appears to be wearing. */
    public static void broadcastLoadout(ServerPlayerEntity subject, UUID target, MorphLoadout loadout) {
        PacketByteBuf buf = encodeLoadout(target, loadout);

        for (ServerPlayerEntity viewer : PlayerLookup.tracking(subject)) {
            ServerPlayNetworking.send(viewer, MORPH_LOADOUT, PacketByteBufs.copy(buf));
        }

        ServerPlayNetworking.send(subject, MORPH_LOADOUT, buf);
    }

    /** Sends one appearance to a single viewer, for {@code START_TRACKING}. */
    public static void sendLoadoutTo(ServerPlayerEntity viewer, UUID target, MorphLoadout loadout) {
        ServerPlayNetworking.send(viewer, MORPH_LOADOUT, encodeLoadout(target, loadout));
    }

    private static PacketByteBuf encodeLoadout(UUID target, MorphLoadout loadout) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeUuid(target);
        loadout.write(buf);
        return buf;
    }

    // -------------------------------------------------------------------------
    // Illusions
    // -------------------------------------------------------------------------

    /** Tells everyone watching — and the performer — that an illusion started or stopped. */
    public static void broadcastIllusion(ServerPlayerEntity player, byte illusion, boolean active) {
        PacketByteBuf buf = encodeIllusion(player, illusion, active);

        for (ServerPlayerEntity viewer : PlayerLookup.tracking(player)) {
            ServerPlayNetworking.send(viewer, MORPH_ILLUSION, PacketByteBufs.copy(buf));
        }

        ServerPlayNetworking.send(player, MORPH_ILLUSION, buf);
    }

    /** Sends one illusion's state to a single viewer, for {@code START_TRACKING}. */
    public static void sendIllusionTo(ServerPlayerEntity viewer, ServerPlayerEntity subject,
                                      byte illusion, boolean active) {
        ServerPlayNetworking.send(viewer, MORPH_ILLUSION, encodeIllusion(subject, illusion, active));
    }

    private static PacketByteBuf encodeIllusion(ServerPlayerEntity subject, byte illusion, boolean active) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(subject.getId());
        buf.writeByte(illusion);
        buf.writeBoolean(active);
        return buf;
    }
}
