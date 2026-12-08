package parzival.cataclysm.character.build.power.morphing;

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
     * S2C: who is shown as whom, for every online player — not only the ones in view.
     *
     * <p>The tab list lists everybody, and draws each head from the skin the client already has for that
     * entry. A borrowed face is not in the entry and a vanilla update cannot put it there, so the client is
     * told separately. Entries are {@code (wearer, present, [face id, face name])}; an absent face means
     * shown as themselves. See {@link MorphDisguise}.</p>
     */
    public static final Identifier MORPH_DISGUISES = Cataclysm.id("morph_disguises");

    /**
     * S2C: every character's face, with the skin to draw it with.
     *
     * <p>A character's UUID is this mod's own (see {@code CharacterFaces}), so a client cannot ask Mojang
     * who it is the way it can for a player: the textures have to be sent. Entries are
     * {@code (face id, name, account, present, [textures, signature])}. Sent on join and again whenever a
     * character's saved look changes, which is at most once every few minutes.</p>
     */
    public static final Identifier MORPH_CHARACTERS = Cataclysm.id("morph_characters");

    /**
     * S2C: an illusion started or stopped on somebody.
     *
     * <p>Only the creeper fuse needs it — the swell and flash are drawn from the client's proxy
     * creeper, so the client has to know the fuse is running. The fake fireball needs nothing here
     * because it is a real entity the client already sees.</p>
     */
    /**
     * The pack-defined mob variants, because a datapack does not reach a client on its own.
     *
     * <p>Sent on join and again after a {@code /reload}. See {@code MorphVariantDefinitions.write}.</p>
     */
    public static final Identifier MORPH_VARIANTS = Cataclysm.id("morph_variants");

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

    /**
     * "Somebody has chosen this face" — sent when a form is selected, not when it is worn.
     *
     * <h2>Why the flicker needed a packet and not a better cache</h2>
     * <p>A borrowed skin is fetched from Mojang, and the fetch takes between 80 and 460 ms of
     * measured round trip. Every client that can see the change has to make it, and until one
     * completes that client draws the wearer's own face — which is the flicker. Warming when the
     * transformation packet arrives, which is what happens today, starts the fetch at the same
     * instant the change begins: the right thing to do and still a race, because it leaves nothing
     * to fetch <em>during</em>.</p>
     *
     * <p>Selection happens seconds earlier, in a menu, and the server already hears about it — that
     * interval is the whole fix. This tells the viewers too, so their downloads run while the menu
     * is still open rather than after the key is pressed.</p>
     *
     * <p>It carries a face and nothing else: no promise the change will happen, no effect if it does
     * not. A client that misses it is exactly as correct as before, only slower.</p>
     *
     * <h2>Who is told</h2>
     * <p>The players already tracking the selector, which is the same audience that would watch the
     * transformation anyway — so it tells them a few seconds earlier what they were going to be
     * shown regardless, and tells nobody who was not going to see it. Broadcasting a selection more
     * widely than that would hand out intent to people with no view of the person forming it.</p>
     */
    public static final Identifier MORPH_PRELOAD = Cataclysm.id("morph_preload");

    /** Lying down: the pose that sneak could not carry, because sneak is already taken. */
    public static final byte ILLUSION_LYING = 4;
    /** Somebody is looking inside a chest form: its lid lifts. */
    public static final byte ILLUSION_LID_OPEN = 5;
    /** A TNT form's fuse is burning: it flashes and swells, as primed TNT does. */
    public static final byte ILLUSION_PRIMED = 6;
    /** A bell form has just been rung: it swings. Only ever sent as on. */
    public static final byte ILLUSION_RUNG = 7;

    /**
     * Held, not pressed: the client sends one packet when the key goes down and one when it comes up.
     *
     * <p>No payload beyond the boolean, and none needed — the server knows what the sender is wearing,
     * and a form with nothing to do lying down simply crouches instead.</p>
     */
    public static final Identifier MORPH_LAY = Cataclysm.id("morph_lay");

    private MorphNetworking() {}

    /** One player's face, to everyone online. */
    public static void broadcastDisguise(net.minecraft.server.MinecraftServer server, UUID wearer,
                                         @org.jetbrains.annotations.Nullable com.mojang.authlib.GameProfile face) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(1);
        writeDisguise(buf, wearer, face);

        for (ServerPlayerEntity viewer : server.getPlayerManager().getPlayerList()) {
            ServerPlayNetworking.send(viewer, MORPH_DISGUISES, PacketByteBufs.copy(buf));
        }
    }

    /** Every current face, to one player who has just joined. */
    public static void sendDisguisesTo(ServerPlayerEntity viewer,
                                       java.util.Map<UUID, com.mojang.authlib.GameProfile> faces) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(faces.size());
        faces.forEach((wearer, face) -> writeDisguise(buf, wearer, face));
        ServerPlayNetworking.send(viewer, MORPH_DISGUISES, buf);
    }

    /** Every pack-defined variant, to one player who has just joined. */
    public static void sendVariantsTo(ServerPlayerEntity viewer) {
        ServerPlayNetworking.send(viewer, MORPH_VARIANTS,
                parzival.cataclysm.character.build.power.morphing.MorphVariantDefinitions.write());
    }

    /** And to everybody, after a reload may have changed them. */
    public static void broadcastVariants(net.minecraft.server.MinecraftServer server) {
        if (server == null) return;

        PacketByteBuf buf = parzival.cataclysm.character.build.power.morphing.MorphVariantDefinitions.write();
        for (ServerPlayerEntity viewer : server.getPlayerManager().getPlayerList()) {
            if (!viewer.networkHandler.connection.isOpen()) continue;

            ServerPlayNetworking.send(viewer, MORPH_VARIANTS, PacketByteBufs.copy(buf));
        }
    }

    /** Every character's face and skin, for one viewer or for everybody. */
    public static void sendCharactersTo(ServerPlayerEntity viewer) {
        ServerPlayNetworking.send(viewer, MORPH_CHARACTERS, characters(viewer.getServer()));
    }

    public static void broadcastCharacters(net.minecraft.server.MinecraftServer server) {
        if (server == null) return;

        PacketByteBuf buf = characters(server);
        for (ServerPlayerEntity viewer : server.getPlayerManager().getPlayerList()) {
            // A look is captured as somebody leaves, and they are still on this list while their
            // connection is closing.
            if (!viewer.networkHandler.connection.isOpen()) continue;

            ServerPlayNetworking.send(viewer, MORPH_CHARACTERS, PacketByteBufs.copy(buf));
        }
    }

    private static PacketByteBuf characters(net.minecraft.server.MinecraftServer server) {
        java.util.List<parzival.cataclysm.character.CharacterFaces.Listing> listing =
                parzival.cataclysm.character.CharacterFaces.listing(server);

        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(listing.size());

        for (parzival.cataclysm.character.CharacterFaces.Listing character : listing) {
            character.write(buf);

            com.mojang.authlib.GameProfile face =
                    parzival.cataclysm.character.CharacterAppearances.profileOf(server, character.name());
            com.mojang.authlib.properties.Property textures =
                    face.getProperties().get("textures").stream().findFirst().orElse(null);

            buf.writeBoolean(textures != null);
            if (textures != null) {
                buf.writeString(textures.getValue(), 32767);
                buf.writeString(textures.getSignature() == null ? "" : textures.getSignature(), 32767);
            }
        }

        // Who everybody online is shown as: whoever wears a character's book is that character, whoever it was
        // stamped for (2026-12-08), so this is per player and not per character's account.
        java.util.List<ServerPlayerEntity> shown = new java.util.ArrayList<>();
        java.util.List<String> names = new java.util.ArrayList<>();
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            parzival.cataclysm.character.CharacterSpellBookAssigner.shownAs(player).ifPresent(key -> {
                shown.add(player);
                names.add(parzival.cataclysm.character.CharacterSpellBookRegistry.displayName(key));
            });
        }
        buf.writeVarInt(shown.size());
        for (int i = 0; i < shown.size(); i++) {
            buf.writeUuid(shown.get(i).getUuid());
            buf.writeString(names.get(i), 32);
        }

        return buf;
    }

    private static void writeDisguise(PacketByteBuf buf, UUID wearer,
                                      @org.jetbrains.annotations.Nullable com.mojang.authlib.GameProfile face) {
        buf.writeUuid(wearer);
        buf.writeBoolean(face != null);
        if (face != null) {
            buf.writeUuid(face.getId());
            buf.writeString(face.getName());
        }
    }

    /**
     * The one thing a client tells the server about its form: whether it is lying down. (The
     * activated-trait packet that used to be here went with the fake attacks it fired; a client on an
     * old build that still sends it is simply ignored, as any unhandled payload is.)
     */
    public static void registerServerReceiver() {
        ServerPlayNetworking.registerGlobalReceiver(MORPH_LAY,
                (server, player, handler, buf, responseSender) -> {
                    boolean lying = buf.readBoolean();
                    server.execute(() -> MorphResting.setLying(player, lying));
                });

        // A key held at the moment somebody disconnects is never released, so the state would
        // outlive the session that set it and greet them lying down on the way back in.
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register(
                (handler, server) -> MorphResting.clear(handler.player));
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

    /**
     * Tells everyone who can see {@code player} which face they have just chosen, so the skin can be
     * fetched before it is needed. See {@link #MORPH_PRELOAD}.
     *
     * <p>Only player forms are worth sending: everything else is drawn from resources that are
     * already loaded, and there is nothing to fetch.</p>
     */
    public static void broadcastPreload(ServerPlayerEntity player, MorphState state) {
        if (state.kind() != MorphState.Kind.PLAYER) return;

        PacketByteBuf buf = encode(player, state);

        for (ServerPlayerEntity viewer : PlayerLookup.tracking(player)) {
            ServerPlayNetworking.send(viewer, MORPH_PRELOAD, PacketByteBufs.copy(buf));
        }

        ServerPlayNetworking.send(player, MORPH_PRELOAD, buf);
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
