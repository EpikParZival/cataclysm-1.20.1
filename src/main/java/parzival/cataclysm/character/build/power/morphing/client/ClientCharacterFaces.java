package parzival.cataclysm.character.build.power.morphing.client;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.character.build.power.morphing.MorphNetworking;

/**
 * The characters as this client can draw them: each face's own UUID, its name, and the skin to use.
 *
 * <h2>Why the skin has to be sent rather than fetched</h2>
 * <p>Every other face is a real account, so a client with the UUID can ask Mojang for the skin. A character
 * has a UUID of this mod's making — that is what lets Grand and Katya be two faces rather than one account
 * (see {@code CharacterFaces}) — and Mojang has never issued it. So the server sends the textures it saved
 * for that character, and {@link MorphSkins} draws from these rather than from a lookup that would only ever
 * come back empty.</p>
 *
 * <p>Sent on join and again whenever a character's saved look changes, which is at most once every few
 * minutes.</p>
 */
public final class ClientCharacterFaces {

    private static final Map<UUID, GameProfile> FACES = new HashMap<>();

    /** Character face to the account registered to play it, for a character with no skin of its own yet. */
    private static final Map<UUID, UUID> ACCOUNTS = new HashMap<>();

    /** Account to the name of the character whose book that player wears — their name on every client. */
    private static final Map<UUID, String> PLAYING = new HashMap<>();

    private ClientCharacterFaces() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(MorphNetworking.MORPH_CHARACTERS,
                (client, handler, buf, sender) -> {
                    int count = buf.readVarInt();
                    Map<UUID, GameProfile> received = new HashMap<>(count);
                    Map<UUID, UUID> accounts = new HashMap<>(count);
                    Map<UUID, String> playing = new HashMap<>(count);

                    for (int i = 0; i < count; i++) {
                        parzival.cataclysm.character.CharacterFaces.Listing listing =
                                parzival.cataclysm.character.CharacterFaces.Listing.read(buf);

                        accounts.put(listing.face(), listing.account());

                        GameProfile profile = new GameProfile(listing.face(), listing.name());
                        if (buf.readBoolean()) {
                            String value = buf.readString(32767);
                            String signature = buf.readString(32767);
                            profile.getProperties().put("textures",
                                    new Property("textures", value, signature.isEmpty() ? null : signature));
                        }

                        received.put(listing.face(), profile);
                    }

                    // Who each player online is shown as: the character whose book they wear.
                    for (int i = 0, shown = buf.readVarInt(); i < shown; i++) playing.put(buf.readUuid(), buf.readString(32));

                    client.execute(() -> {
                        // Replaced wholesale: the server sends the whole set, so anything missing from it
                        // is a character that no longer exists rather than one left unmentioned.
                        FACES.clear();
                        FACES.putAll(received);
                        ACCOUNTS.clear();
                        ACCOUNTS.putAll(accounts);
                        PLAYING.clear();
                        PLAYING.putAll(playing);

                        // A face whose skin has just changed must not keep the one already drawn for it.
                        received.values().forEach(MorphSkins::forget);
                    });
                });
    }

    /** The face for a character's UUID, with its skin, or null when this is an ordinary player. */
    @Nullable
    public static GameProfile of(UUID face) {
        return FACES.get(face);
    }

    public static boolean isCharacter(UUID face) {
        return FACES.containsKey(face);
    }

    /** The account registered to play this character, or null when the uuid is not a character's. */
    @Nullable
    public static UUID accountOf(UUID face) {
        return ACCOUNTS.get(face);
    }

    /**
     * The name {@code account} goes by with no face on: the character they play, or null if they play
     * none and are shown as their own account.
     */
    @Nullable
    public static String playedCharacterName(UUID account) {
        return PLAYING.get(account);
    }

    public static void clear() {
        FACES.clear();
        ACCOUNTS.clear();
        PLAYING.clear();
    }
}
