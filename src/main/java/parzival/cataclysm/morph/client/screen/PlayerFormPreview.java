package parzival.cataclysm.morph.client.screen;

import com.mojang.authlib.GameProfile;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.character.ability.ShapeshiftSelection;
import parzival.cataclysm.morph.client.MorphSkins;

/**
 * Resolves a typed-in username to a face, so the picker can show who you are about to become.
 *
 * <h2>Why this needs the server at all</h2>
 * <p>A skin is fetched by <b>uuid</b>, and a name is not a uuid. Turning one into the other is a
 * Mojang API call, and the client has no business making it — it has no session service configured
 * for arbitrary lookups, and doing it per keystroke would be a request storm against Mojang from
 * every client in the game. The server already performs exactly this lookup when a name is picked
 * ({@code ShapeshiftSelection.selectPlayerByName}), so this asks it to do the same thing without
 * committing to it, and caches the answer.</p>
 *
 * <p>Once the uuid is known the client can do the rest by itself: a {@link PlayerListEntry} built
 * from {@code (uuid, name)} loads the skin through the session service the same way it does for the
 * morph proxy, so the face in the menu and the face on the disguise come from one path.</p>
 */
public final class PlayerFormPreview {

    /** S2C: the answer to one preview request. */
    public static final Identifier PREVIEW_RESULT =
            new Identifier("cataclysm", "shapeshift_preview_result");

    private static final Map<String, GameProfile> RESOLVED = new HashMap<>();

    /** Names already asked about, so a name is looked up once however long you stare at it. */
    private static final Set<String> ASKED = new HashSet<>();

    private PlayerFormPreview() {}

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(PREVIEW_RESULT,
                (client, handler, buf, responseSender) -> {
                    String name = buf.readString(16);
                    boolean found = buf.readBoolean();
                    UUID id = found ? buf.readUuid() : null;

                    if (!found) return;

                    client.execute(() -> RESOLVED.put(key(name), new GameProfile(id, name)));
                });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            RESOLVED.clear();
            ASKED.clear();
        });
    }

    /** Asks the server about a name, at most once per name per session. */
    public static void request(String name) {
        String key = key(name);
        if (key.isEmpty() || !ASKED.add(key)) return;

        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeString(name);
        ClientPlayNetworking.send(ShapeshiftSelection.SHAPESHIFT_PREVIEW_PLAYER, buf);
    }

    /** The face for this name, or null while it is unknown or still being looked up. */
    @Nullable
    public static Identifier skinFor(String name) {
        GameProfile profile = RESOLVED.get(key(name));
        if (profile == null) return null;

        // Only once the real texture has landed. Reporting the placeholder here would end the
        // spinner early and show a default skin as if it were the answer.
        return MorphSkins.isLoaded(profile) ? MorphSkins.skinOf(profile) : null;
    }

    private static String key(String name) {
        return name.trim().toLowerCase(Locale.ROOT);
    }
}
