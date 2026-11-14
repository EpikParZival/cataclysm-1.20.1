package parzival.cataclysm.compat;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.morphing.MorphDisguise;
import parzival.cataclysm.character.build.power.morphing.MorphFaceProfiles;

/**
 * The Discord avatar for a disguised player: the server's own {@code avatarApi} template, filled in from the
 * borrowed face instead of the wearer.
 *
 * <h2>Following the template rather than replacing it</h2>
 * <p>Discord-MC-Chat's template has three placeholders — {@code {player_uuid}}, {@code {player_name}} and
 * {@code {player_textures}} (the skin's texture hash) — and the server picks whichever its avatar service
 * wants. The default is {@code https://mc-heads.net/avatar/{player_uuid}.png}. The template is read live
 * from Discord-MC-Chat's config, so a server that edits it gets the borrowed face through whatever service
 * it chose.</p>
 *
 * <h2>The texture hash</h2>
 * <p>The only placeholder a borrowed face cannot answer from its UUID and name alone. When the imitated
 * player is online their live profile carries it. When they are not, it is looked up in the background
 * ({@link MorphFaceProfiles}, which disguising already started) and until that lands the borrowed UUID stands
 * in; mc-heads, the default service, accepts either. An Essential skin is not in the Mojang profile, so the
 * avatar shows the Mojang skin: nothing server-side can know the other.</p>
 *
 * <p>Reflective, because Discord-MC-Chat is server-only and not a compile dependency. Anything missing
 * answers null, and its own avatar code runs unchanged.</p>
 */
public final class DiscordMcChatCompat {

    private static final String TEXTURE_PREFIX = "http://textures.minecraft.net/texture/";

    @Nullable
    private static Field config, generic, avatarApi;
    private static boolean resolved, failed;

    private DiscordMcChatCompat() {
    }

    /** The avatar URL for {@code player}'s borrowed face, or null to leave Discord-MC-Chat's own. */
    @Nullable
    public static String avatarUrl(PlayerEntity player) {
        if (!(player instanceof ServerPlayerEntity serverPlayer)) return null;

        GameProfile face = MorphDisguise.of(serverPlayer);
        if (face == null) return null;

        String template = template();
        if (template == null) return null;

        String url = template;
        if (url.contains("{player_textures}")) {
            String hash = textureHash(serverPlayer, face);

            // No skin to point at. Leaving Discord-MC-Chat's own avatar shows the wearer rather than the
            // face, which is wrong but is a picture; a made-up hash is a broken link, and Discord answers
            // a broken link with its own grey default — no skin at all, for anybody looking.
            if (hash == null) {
                Cataclysm.LOGGER.warn("[DiscordMcChatCompat] no skin known for {}; leaving the avatar alone",
                        face.getName());
                return null;
            }

            url = url.replace("{player_textures}", hash);
        }

        return url.replace("{player_uuid}", avatarUuid(face).toString())
                .replace("{player_name}", face.getName());
    }

    /**
     * The UUID to ask an avatar service about.
     *
     * <p>A face's own, except for a <b>character</b>: that one is this mod's ({@code CharacterFaces}) and
     * no avatar service has heard of it, so every character came out as a default skin while ordinary
     * players were fine. The account registered to play it is a real Mojang account, so it is the one that
     * can be looked up — which also means an inactive character is shown with its account's current skin
     * rather than its own saved one. A server whose {@code avatarApi} uses {@code player_textures} gets the
     * character's exact skin instead; this is the fallback for the uuid template, which is the default.</p>
     */
    private static java.util.UUID avatarUuid(GameProfile face) {
        String character = parzival.cataclysm.character.CharacterFaces.keyOf(face.getId());
        if (character == null) return face.getId();

        return parzival.cataclysm.character.CharacterFaces.accountOf(character).orElse(face.getId());
    }

    /**
     * The skin hash to draw {@code face} with, or null when none is known yet.
     *
     * <p>The face's own skin first. For a character with none saved yet, the account registered to play it
     * — a real account, online here, carrying the textures the server was given at its login. Null rather
     * than a stand-in: a hash is a hash, and the uuid that used to be returned here is not one.</p>
     */
    @Nullable
    private static String textureHash(ServerPlayerEntity wearer, GameProfile face) {
        if (wearer.getServer() == null) return null;

        String hash = hashOf(MorphFaceProfiles.current(wearer.getServer(), face));
        if (hash != null) return hash;

        String character = parzival.cataclysm.character.CharacterFaces.keyOf(face.getId());
        if (character != null) {
            ServerPlayerEntity owner = parzival.cataclysm.character.CharacterFaces.accountOf(character)
                    .map(account -> wearer.getServer().getPlayerManager().getPlayer(account))
                    .orElse(null);

            if (owner != null) {
                String theirs = hashOf(owner.getGameProfile());
                if (theirs != null) return theirs;
            }
        }

        MorphFaceProfiles.prefetch(wearer.getServer(), face);
        return null;
    }

    @Nullable
    private static String hashOf(GameProfile profile) {
        for (Property property : profile.getProperties().get("textures")) {
            try {
                JsonObject textures = JsonParser.parseString(new String(
                                Base64.getDecoder().decode(property.getValue()), StandardCharsets.UTF_8))
                        .getAsJsonObject().getAsJsonObject("textures");
                if (textures == null || !textures.has("SKIN")) continue;

                String url = textures.getAsJsonObject("SKIN").get("url").getAsString();
                return url.replace(TEXTURE_PREFIX, "").replace("https://textures.minecraft.net/texture/", "");
            } catch (RuntimeException malformed) {
                // A property that is not what it claims to be; try the next, or fall back to the UUID.
            }
        }
        return null;
    }

    /** Discord-MC-Chat's {@code avatarApi}, read live so an edited config is followed. */
    @Nullable
    private static String template() {
        if (failed) return null;

        try {
            if (!resolved) {
                resolved = true;
                config = Class.forName("com.xujiayao.discord_mc_chat.Main").getField("CONFIG");
                generic = Class.forName("com.xujiayao.discord_mc_chat.Config").getField("generic");
                avatarApi = Class.forName("com.xujiayao.discord_mc_chat.Config$Generic").getField("avatarApi");
            }

            Object loaded = config.get(null);
            if (loaded == null) return null;

            Object section = generic.get(loaded);
            return section == null ? null : (String) avatarApi.get(section);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unreachable) {
            failed = true;
            Cataclysm.LOGGER.warn("[DiscordMcChatCompat] could not read Discord-MC-Chat's avatarApi; "
                    + "disguised players keep their own avatar", unreachable);
            return null;
        }
    }
}
