package parzival.cataclysm.character.build.power.morphing;

import com.mojang.authlib.GameProfile;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.packet.s2c.play.PlayerListS2CPacket;
import net.minecraft.scoreboard.Team;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.Cataclysm;

/**
 * Who a player is shown as to everybody else: the name in chat, in death, join and leave messages, in the
 * tab list — and, through those, in anything another mod builds from them.
 *
 * <h2>The earlier rule, and why it changed</h2>
 * <p>A worn face used to change only the label drawn over the body. The reasoning was that a disguise has
 * no business rewriting the record of who did what, and it held while the face was only something to
 * look at. It stopped holding once the face stayed on through death: a player everybody saw as
 * KoekieDennis fell, and the chat said EpikParZival died. Every name the game prints about a player now
 * follows the face they wear.</p>
 *
 * <h2>What deliberately does not change</h2>
 * <ul>
 *   <li><b>The profile name</b> — {@code getName}, {@code getEntityName}, the game profile. Commands,
 *       selectors, scoreboards, teams, whitelists and permission checks all resolve players by it, and
 *       a disguise that could be targeted as the person it imitates would let {@code /msg KoekieDennis}
 *       reach the wrong one.</li>
 *   <li><b>The server log.</b> Each change of face is written there with both names, so what was said
 *       under a borrowed one can always be traced back.</li>
 *   <li><b>The click on a name in chat.</b> Vanilla suggests {@code /tell} with the real name, which would
 *       unmask the wearer. Under a borrowed name there is no click at all rather than one to the person
 *       being imitated.</li>
 * </ul>
 *
 * <p>Read from {@link MorphManager}'s own map rather than from the player entity, because the join
 * message is built before the join handler has put the form back on the new entity.</p>
 */
public final class MorphDisguise {

    /** The name each online player was last announced under, so only a real change is sent and logged. */
    private static final Map<UUID, String> ANNOUNCED = new HashMap<>();

    private MorphDisguise() {
    }

    /**
     * The face {@code player} is shown as, or null when they are shown as their own account.
     *
     * <h2>A character is a name of its own, worn or not</h2>
     * <p>Somebody who plays a character is shown as that character always — in chat, in death messages, in
     * the tab list — not only while morphed into somebody. It is the name that person has on this server,
     * so it is the name everything prints, the way a nickname would be if a nickname could be trusted. A
     * morph on top of it wins while it lasts, and taking the morph off returns them to their character
     * rather than to their account.</p>
     *
     * <p>Server players only. In single player the client's copy of the same person shares this JVM and
     * would otherwise answer too.</p>
     */
    @Nullable
    public static GameProfile of(PlayerEntity player) {
        if (!(player instanceof ServerPlayerEntity)) return null;

        MorphState state = MorphManager.get(player.getUuid());
        GameProfile face = state.kind() == MorphState.Kind.PLAYER ? state.profile() : null;

        if (face != null && face.getId() != null && face.getName() != null && !face.getName().isEmpty()
                && !face.getId().equals(player.getUuid())) {
            return face;
        }

        // Not wearing anybody else's face — wearing their own name, which is their character's if they
        // have one. Nothing for everyone else, who are shown as their account.
        return parzival.cataclysm.character.CharacterFaces.activeFace((ServerPlayerEntity) player).orElse(null);
    }

    /** The borrowed name alone, or null. For mods that print a bare name string. */
    @Nullable
    public static String shownName(PlayerEntity player) {
        GameProfile face = of(player);
        return face == null ? null : face.getName();
    }

    /**
     * What {@code getDisplayName} answers under a borrowed face: the name in the wearer's own team
     * colours, hovering as the imitated player, with no click.
     */
    @Nullable
    public static Text displayName(ServerPlayerEntity player) {
        GameProfile face = of(player);
        if (face == null) return null;

        String name = face.getName();
        return Team.decorateName(player.getScoreboardTeam(), Text.literal(name)).styled(style -> style
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_ENTITY,
                        new HoverEvent.EntityContent(EntityType.PLAYER, face.getId(), Text.literal(name))))
                .withInsertion(name));
    }

    /**
     * The tab list's name under a borrowed face.
     *
     * <p>A tab entry with no name of its own is coloured by the client from the team, but one with a name
     * is shown exactly as sent, so the team colour is put on here.</p>
     */
    @Nullable
    public static Text playerListName(ServerPlayerEntity player) {
        GameProfile face = of(player);
        return face == null ? null : Team.decorateName(player.getScoreboardTeam(), Text.literal(face.getName()));
    }

    /**
     * Sends a change of face to everybody, if the name shown has changed.
     *
     * <p>Called wherever the form settles. The tab name travels in vanilla's own update, which is all the
     * name needs; the face itself goes in {@link MorphNetworking#broadcastDisguise} so each client can draw
     * the borrowed head in the tab list, which a vanilla update cannot carry.</p>
     */
    public static void refresh(ServerPlayerEntity player) {
        GameProfile face = of(player);
        String shown = face == null ? null : face.getName();
        String before = shown == null ? ANNOUNCED.remove(player.getUuid()) : ANNOUNCED.put(player.getUuid(), shown);

        if (Objects.equals(before, shown)) return;

        if (shown != null) {
            Cataclysm.LOGGER.info("[Morph] {} ({}) is now shown to everyone as {}",
                    player.getGameProfile().getName(), player.getUuid(), shown);
            // Anything server-side that draws the face — a grave, a Discord avatar — wants its skin, and a
            // lookup started now is finished long before it is needed.
            if (player.getServer() != null) MorphFaceProfiles.prefetch(player.getServer(), face);
        } else {
            Cataclysm.LOGGER.info("[Morph] {} ({}) is shown as themselves again",
                    player.getGameProfile().getName(), player.getUuid());
        }

        announce(player, face);
    }

    /**
     * Brings a player who has just joined up to date, and tells everybody else how they are shown.
     *
     * <p>Sent whether or not anything changed. A player who left in a disguise and came back without one
     * would otherwise stay drawn with the borrowed head by everyone who saw them leave.</p>
     */
    public static void onJoin(ServerPlayerEntity player) {
        MinecraftServer server = player.getServer();
        if (server == null) return;

        Map<UUID, GameProfile> faces = new HashMap<>();
        for (ServerPlayerEntity online : server.getPlayerManager().getPlayerList()) {
            GameProfile face = of(online);
            if (face != null) faces.put(online.getUuid(), face);
        }
        MorphNetworking.sendDisguisesTo(player, faces);

        // The characters as well: their faces carry a skin this client has no way to look up, since the
        // UUID on them is this mod's rather than Mojang's.
        MorphNetworking.sendCharactersTo(player);

        GameProfile face = of(player);
        if (face != null) {
            ANNOUNCED.put(player.getUuid(), face.getName());
            Cataclysm.LOGGER.info("[Morph] {} ({}) joined shown to everyone as {}",
                    player.getGameProfile().getName(), player.getUuid(), face.getName());
        } else {
            ANNOUNCED.remove(player.getUuid());
        }

        announce(player, face);
    }

    public static void onLeave(UUID player) {
        ANNOUNCED.remove(player);
    }

    public static void forgetAll() {
        ANNOUNCED.clear();
    }

    private static void announce(ServerPlayerEntity player, @Nullable GameProfile face) {
        MinecraftServer server = player.getServer();
        if (server == null) return;

        server.getPlayerManager().sendToAll(new PlayerListS2CPacket(
                EnumSet.of(PlayerListS2CPacket.Action.UPDATE_DISPLAY_NAME), List.of(player)));
        MorphNetworking.broadcastDisguise(server, player.getUuid(), face);
    }
}
