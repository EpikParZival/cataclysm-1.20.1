package parzival.cataclysm.character;

import com.mojang.authlib.GameProfile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.character.build.power.morphing.MorphLoadout;
import parzival.cataclysm.character.build.power.morphing.MorphLoadouts;

/**
 * A character as something a disguise can be worn as: Grand and Katya rather than the one account that
 * plays them both.
 *
 * <h2>A character needs an identity of its own</h2>
 * <p>Everything about a worn face hangs off the profile it was put on with — the skin the client fetches,
 * the head in the tab list, the grave's model, the name in chat. Two characters on one account share that
 * account's UUID, so a face built from it could only ever be one of them: pick Katya, get whatever Grand
 * happens to be wearing, because the game has no way to tell those two apart.</p>
 *
 * <p>So a character face carries a UUID of its own, derived from the character's name and always the same
 * for it ({@link #faceUuid}). The account behind it is looked up when it is actually needed — which is
 * server-side only, for the kit and the skin — and never leaves the server as part of the face.</p>
 *
 * <h2>Where the kit and the skin come from</h2>
 * <p>A character is read from the account's player file, exactly like any other player, <b>while that is the
 * character the account is playing</b>. When it is not — the account is playing the other one — there is
 * nothing live to read, so the last copy taken of that character is used instead
 * ({@link CharacterAppearances}). Switching with {@code /character}, logging out and playing on all keep
 * that copy fresh.</p>
 */
public final class CharacterFaces {

    /**
     * What a character's own UUID is built from.
     *
     * <p>A name, not a number, so it survives a restart, a re-registration, and this file being deleted:
     * the face a morph was saved under has to still mean the same character next week.</p>
     */
    private static final String NAMESPACE = "cataclysm:character/";

    /** Character UUID to its registered spelling, rebuilt when the registry has changed size. */
    private static final Map<UUID, String> BY_FACE = new HashMap<>();
    private static int knownCharacters = -1;

    /**
     * One character, as the form picker and the clients need it.
     *
     * @param active whether its own account is wearing its book, so the live skin is the character's
     */
    public record Listing(UUID face, String name, UUID account, boolean active) {

        public void write(PacketByteBuf buf) {
            buf.writeUuid(face);
            buf.writeString(name, 32);
            buf.writeUuid(account);
            buf.writeBoolean(active);
        }

        public static Listing read(PacketByteBuf buf) {
            return new Listing(buf.readUuid(), buf.readString(32), buf.readUuid(), buf.readBoolean());
        }
    }

    private CharacterFaces() {
    }

    /** The UUID of {@code characterKey}'s face. Case does not matter; the same name always answers the same. */
    public static UUID faceUuid(String characterKey) {
        return UUID.nameUUIDFromBytes(
                (NAMESPACE + characterKey.toLowerCase(Locale.ROOT)).getBytes(StandardCharsets.UTF_8));
    }

    /** The character this face belongs to, or null when the UUID is an ordinary player's. */
    @Nullable
    public static String keyOf(UUID face) {
        refresh();
        return BY_FACE.get(face);
    }

    public static boolean isFace(UUID uuid) {
        return keyOf(uuid) != null;
    }

    public static boolean isFace(@Nullable GameProfile profile) {
        return profile != null && profile.getId() != null && isFace(profile.getId());
    }

    /**
     * The registry's own spelling of a character named {@code name}, whoever plays it. Empty if
     * nobody does.
     *
     * <p>Either spelling is accepted — the key or the username — and the <b>key</b> comes back,
     * because that is what every file and every lookup downstream is under. See
     * {@link CharacterSpellBookRegistry} for why a character has two names at all.</p>
     */
    public static Optional<String> canonicalKey(@Nullable String name) {
        if (name == null || name.isBlank()) return Optional.empty();

        return CharacterSpellBookRegistry.getUuidForCharacter(name)
                .flatMap(account -> CharacterSpellBookRegistry.resolveKey(account, name));
    }

    /** The account registered to play {@code characterKey}. */
    public static Optional<UUID> accountOf(String characterKey) {
        return CharacterSpellBookRegistry.getUuidForCharacter(characterKey);
    }

    /**
     * The bare face for a character: its own UUID, wearing the name people know it by.
     *
     * <p>The two halves come from different places on purpose. The UUID is hashed from the
     * <b>key</b>, so a character's identity — its saved skin, its saved kit, the face a morph was
     * stored under — survives being renamed. The name is the <b>display name</b>, so renaming
     * somebody is what it looks like it is: they are called something else, and nothing else
     * moves.</p>
     */
    public static GameProfile profile(String characterKey) {
        return new GameProfile(faceUuid(characterKey),
                CharacterSpellBookRegistry.displayName(characterKey));
    }

    /** Every character, with the account behind each, in registration order. */
    public static List<Listing> listing(net.minecraft.server.MinecraftServer server) {
        List<Listing> listing = new ArrayList<>();

        for (String key : CharacterSpellBookRegistry.allCharacterNames()) {
            accountOf(key).ifPresent(account -> listing.add(new Listing(
                    faceUuid(key),
                    CharacterSpellBookRegistry.displayName(key),
                    account,
                    isBeingPlayed(server, key))));
        }

        return List.copyOf(listing);
    }

    /**
     * The face of the character {@code player} is, the one whose book they wear
     * ({@link CharacterSpellBookAssigner#shownAs}), or empty when they wear none.
     *
     * <p>What makes a character's name the name everybody sees: a player with a character is shown as that
     * character whether or not they are morphed into anything. See {@code MorphDisguise}.</p>
     */
    public static Optional<GameProfile> activeFace(net.minecraft.server.network.ServerPlayerEntity player) {
        return CharacterSpellBookAssigner.shownAs(player).map(CharacterFaces::profile);
    }

    /**
     * Whether {@code characterKey}'s own account is wearing its book right now, so its live skin and kit are the
     * character's. Anyone else in its book is shown with its saved look.
     */
    public static boolean isBeingPlayed(@Nullable net.minecraft.server.MinecraftServer server, String characterKey) {
        if (server == null) return false;
        return accountOf(characterKey)
                .map(account -> server.getPlayerManager().getPlayer(account))
                .flatMap(CharacterSpellBookAssigner::shownAs)
                .filter(active -> active.equalsIgnoreCase(characterKey))
                .isPresent();
    }

    /**
     * What a face is wearing: the player file for anything that is not a character, the player file again
     * for a character its account is playing, and the last saved copy for one it is not.
     *
     * <p>A character nobody has saved a copy of yet falls back to its account's file. That is wrong for the
     * character not being played — it shows the other one's kit — but it is the only reading that exists
     * before the first copy is taken, and it is what a character was before any of this.</p>
     */
    public static MorphLoadout loadoutFor(MinecraftServer server, UUID face) {
        String key = keyOf(face);
        if (key == null) return MorphLoadouts.of(server, face);

        Optional<UUID> account = accountOf(key);
        if (account.isEmpty()) return MorphLoadout.NONE;

        if (isBeingPlayed(server, key)) return MorphLoadouts.of(server, account.get());

        MorphLoadout saved = CharacterAppearances.loadoutOf(key);
        return saved.isEmpty() ? MorphLoadouts.of(server, account.get()) : saved;
    }

    /** The face with the skin it should be shown with, or null when this is not a character. */
    @Nullable
    public static GameProfile withSkin(MinecraftServer server, UUID face) {
        String key = keyOf(face);
        return key == null ? null : CharacterAppearances.profileOf(server, key);
    }

    private static synchronized void refresh() {
        List<String> names = CharacterSpellBookRegistry.allCharacterNames();
        if (names.size() == knownCharacters) return;

        BY_FACE.clear();
        names.forEach(name -> BY_FACE.put(faceUuid(name), name));
        knownCharacters = names.size();
    }
}
