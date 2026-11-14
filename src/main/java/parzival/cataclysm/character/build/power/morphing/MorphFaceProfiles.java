package parzival.cataclysm.character.build.power.morphing;

import com.mojang.authlib.GameProfile;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.block.entity.SkullBlockEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.Cataclysm;

/**
 * A borrowed face as the server can show it to other mods: the profile with its skin textures.
 *
 * <p>A morph remembers a face by UUID and name only; the client works out the skin. Mods that run on the
 * server and draw or link a face — a grave's player model, a Discord avatar — need the skin in the profile
 * itself, which is the part a bare {@code (id, name)} does not have.</p>
 *
 * <p>If the imitated player is online, their own profile carries it. If not, it is looked up once in the
 * background, through the same lookup a player head uses, and kept. Disguising starts that lookup, so by the
 * time anything needs the skin it is normally already here. Never blocks: a caller that asks too early gets
 * the bare face and can wait for {@link #whenFilled}.</p>
 */
public final class MorphFaceProfiles {

    private static final Map<UUID, GameProfile> FILLED = new ConcurrentHashMap<>();
    private static final Set<UUID> LOOKING_UP = ConcurrentHashMap.newKeySet();

    private MorphFaceProfiles() {
    }

    /** {@code face} with its skin if that is known right now, or a bare copy of it. */
    public static GameProfile current(MinecraftServer server, GameProfile face) {
        // A character's face carries a UUID of this mod's own making, so neither the cache below nor
        // Mojang can answer for it: its skin is the one saved for that character, or its account's while
        // that character is the one being played. See CharacterAppearances.
        GameProfile character = parzival.cataclysm.character.CharacterFaces.withSkin(server, face.getId());
        if (character != null) return character;

        GameProfile filled = FILLED.get(face.getId());
        if (filled != null) return filled;

        ServerPlayerEntity online = server.getPlayerManager().getPlayer(face.getId());
        if (online != null && hasTextures(online.getGameProfile())) {
            GameProfile copy = copyOf(online.getGameProfile(), face.getName());
            FILLED.put(face.getId(), copy);
            return copy;
        }

        return new GameProfile(face.getId(), face.getName());
    }

    /** Calls back with {@code face} and its skin, now if it is known, on the server thread once it is. */
    public static void whenFilled(MinecraftServer server, GameProfile face, Consumer<GameProfile> then) {
        GameProfile now = current(server, face);
        if (hasTextures(now)) {
            then.accept(now);
            return;
        }

        // A character's name is not a username, and the lookup below resolves names: asking it about
        // "Grand" answers with whichever stranger owns that account. Its skin comes from its own account
        // instead (see CharacterAppearances), and until that lands there is nothing to wait for here.
        if (parzival.cataclysm.character.CharacterFaces.isFace(face.getId())) return;

        try {
            SkullBlockEntity.loadProperties(new GameProfile(face.getId(), face.getName()), filled -> {
                if (filled == null || !hasTextures(filled)) return;

                GameProfile copy = copyOf(filled, face.getName());
                FILLED.put(face.getId(), copy);
                then.accept(copy);
            });
        } catch (RuntimeException failed) {
            Cataclysm.LOGGER.debug("[Morph] skin lookup for {} failed", face.getName(), failed);
        }
    }

    /** Starts the lookup for {@code face} if nobody has yet. */
    public static void prefetch(MinecraftServer server, GameProfile face) {
        // A character's skin is here already or nowhere; asking Mojang about a UUID it never issued is a
        // round trip that can only fail.
        if (parzival.cataclysm.character.CharacterFaces.isFace(face.getId())) return;

        if (FILLED.containsKey(face.getId()) || !LOOKING_UP.add(face.getId())) return;
        whenFilled(server, face, filled -> {
        });
    }

    public static boolean hasTextures(GameProfile profile) {
        return profile != null && profile.getProperties().containsKey("textures");
    }

    public static void forget() {
        FILLED.clear();
        LOOKING_UP.clear();
    }

    /** Under the name the morph recorded, which is the name the face was put on with. */
    private static GameProfile copyOf(GameProfile source, String name) {
        GameProfile copy = new GameProfile(source.getId(), name);
        copy.getProperties().putAll(source.getProperties());
        return copy;
    }
}
