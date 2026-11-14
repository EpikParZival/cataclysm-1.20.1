package parzival.cataclysm.character.build.power.morphing.client;

import com.mojang.authlib.GameProfile;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.character.build.power.morphing.MorphNetworking;
import parzival.cataclysm.character.build.power.morphing.MorphState;

/**
 * Which online player is shown as whom, for everybody on the server rather than only the players in view.
 *
 * <p>Exists for the tab list, which lists everyone and draws each head from the skin its own entry holds.
 * The forms this client tracks through {@link ClientMorphs} only cover players it can see, so a disguised
 * player on the other side of the world would keep their real head beside the borrowed name. The server
 * sends every face on join and each change as it happens.</p>
 */
public final class ClientDisguises {

    private static final Map<UUID, GameProfile> FACES = new HashMap<>();

    private ClientDisguises() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(MorphNetworking.MORPH_DISGUISES, (client, handler, buf, sender) -> {
            int count = buf.readVarInt();
            Map<UUID, GameProfile> updates = new HashMap<>(count);

            for (int i = 0; i < count; i++) {
                UUID wearer = buf.readUuid();
                updates.put(wearer, buf.readBoolean() ? new GameProfile(buf.readUuid(), buf.readString()) : null);
            }

            client.execute(() -> updates.forEach((wearer, face) -> {
                if (face == null) {
                    FACES.remove(wearer);
                } else {
                    FACES.put(wearer, face);
                    // Starts the download now, so the head is right by the time anybody opens the list.
                    MorphSkins.warm(MorphState.ofPlayer(face));
                }
            }));
        });
    }

    /** The face {@code wearer} is shown as, or null when they are shown as themselves. */
    @Nullable
    public static GameProfile of(UUID wearer) {
        return FACES.get(wearer);
    }

    public static void clear() {
        FACES.clear();
    }
}
