package parzival.cataclysm.character;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.WorldSavePath;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.morphing.MorphLoadout;
import parzival.cataclysm.character.build.power.morphing.MorphLoadouts;

/**
 * The last look each character was seen in: what they were wearing, and the skin they were wearing it with.
 *
 * <h2>Why a copy has to exist at all</h2>
 * <p>A character is read from its account's player file, the same as any other player — but only one
 * character of an account can be in that file at a time. The moment somebody switches from Grand to Katya,
 * the file is Katya's, and every reading of Grand from then on would answer with Katya's kit and Katya's
 * skin. So the character being left is copied first, and anybody wearing Grand's face afterwards is shown
 * that copy. The character actually being played is never read from here: the player file is live and this
 * is not. See {@link CharacterFaces#loadoutFor}.</p>
 *
 * <h2>When a copy is taken</h2>
 * <ul>
 *   <li><b>Switching away</b> — {@code /character} copies the character being left while it is still the
 *       active one.</li>
 *   <li><b>Logging out, and the server stopping</b> — the last state of a session is the one worth keeping.</li>
 *   <li><b>Every five minutes of play</b>, so a crash loses minutes rather than a session.</li>
 * </ul>
 *
 * <p>The skin is the account's game profile as the server received it at login — the signed textures Mojang
 * sent, which is what a client needs to draw it without asking Mojang who this UUID is (it is a character's
 * own UUID, which Mojang has never heard of). A skin worn only through Essential is not in that profile and
 * cannot be captured here; the Mojang skin of the moment is what gets kept.</p>
 */
public final class CharacterAppearances {

    private static final String DATA_FILE = "cataclysm/character_appearances.dat";
    private static final String ROOT_KEY = "Characters";
    private static final String TEXTURES = "textures";

    /** Five minutes. Long enough to cost nothing, short enough that a crash is not a lost session. */
    private static final int CAPTURE_INTERVAL_TICKS = 20 * 60 * 5;

    /** One character's saved look. */
    private record Saved(UUID account, String name, MorphLoadout loadout,
                         @Nullable String texturesValue, @Nullable String texturesSignature, long savedAt) {
    }

    /** Lower-cased character key to its saved look. */
    private static final Map<String, Saved> SAVED = new HashMap<>();

    private static boolean dirty;
    private static int sinceCapture;

    private CharacterAppearances() {
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(CharacterAppearances::load);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            captureAll(server);
            save(server);
            SAVED.clear();
            dirty = false;
        });

        // The last state of a session, taken while the player is still here to be read.
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            capture(handler.getPlayer());
            save(server);
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (++sinceCapture < CAPTURE_INTERVAL_TICKS) return;
            sinceCapture = 0;
            captureAll(server);
            save(server);
        });
    }

    /**
     * Copies what {@code player} looks like right now onto the character they are: the one whose book they wear
     * ({@link CharacterSpellBookAssigner#characterOf}).
     *
     * <p>Does nothing for a player who has no character, which is most of them.</p>
     */
    public static void capture(@Nullable ServerPlayerEntity player) {
        if (player == null) return;
        CharacterSpellBookAssigner.characterOf(player).ifPresent(key -> capture(player, key));
    }

    /** Copies what {@code player} looks like right now onto {@code key}, if it is theirs to set. */
    public static void capture(@Nullable ServerPlayerEntity player, @Nullable String key) {
        if (player == null || player.getServer() == null || key == null) return;
        // A dreamer's kit is in the dream's stash; what they wear in there is not their character's look.
        if (parzival.cataclysm.dreamscape.Dreamscape.isDreaming(player)) return;

        // Only the account the character belongs to sets its look. Anyone else wearing its book (an operator who
        // borrowed it, a book handed on) would leave their own skin and kit on it, for everybody who wears its face.
        if (!CharacterSpellBookRegistry.canPlay(player.getUuid(), key)) return;
        MorphLoadout worn = MorphLoadouts.of(player.getServer(), player.getUuid());
        Property textures = texturesOf(player.getGameProfile());
        Saved before = SAVED.get(key.toLowerCase(Locale.ROOT));

        SAVED.put(key.toLowerCase(Locale.ROOT), new Saved(player.getUuid(), key, worn,
                textures == null ? null : textures.getValue(),
                textures == null ? null : textures.getSignature(),
                System.currentTimeMillis()));

        // Only worth a write when it says something new; this runs on a timer.
        if (before == null || !sameLook(before, SAVED.get(key.toLowerCase(Locale.ROOT)))) {
            dirty = true;
        }
    }

    public static void captureAll(MinecraftServer server) {
        if (server == null) return;
        server.getPlayerManager().getPlayerList().forEach(CharacterAppearances::capture);
    }

    /** What {@code characterKey} was last wearing, or {@link MorphLoadout#NONE} if nobody has been seen in it. */
    public static MorphLoadout loadoutOf(String characterKey) {
        Saved saved = SAVED.get(characterKey.toLowerCase(Locale.ROOT));
        return saved == null ? MorphLoadout.NONE : saved.loadout();
    }

    /**
     * The character's face with a skin on it: the saved one, or — while its own account wears its book — that
     * account's own, live.
     */
    public static GameProfile profileOf(MinecraftServer server, String characterKey) {
        GameProfile face = CharacterFaces.profile(characterKey);

        Property live = CharacterFaces.isBeingPlayed(server, characterKey)
                ? CharacterFaces.accountOf(characterKey)
                        .map(account -> server == null ? null : server.getPlayerManager().getPlayer(account))
                        .map(player -> texturesOf(player.getGameProfile()))
                        .orElse(null)
                : null;

        if (live != null) {
            face.getProperties().put(TEXTURES, live);
            return face;
        }

        Saved saved = SAVED.get(characterKey.toLowerCase(Locale.ROOT));
        if (saved != null && saved.texturesValue() != null) {
            face.getProperties().put(TEXTURES,
                    new Property(TEXTURES, saved.texturesValue(), saved.texturesSignature()));
            return face;
        }

        // Nothing saved for this character yet — nobody has been seen playing it. The account registered
        // to play it is a real Mojang account, so its skin is the honest answer until the character has
        // one of its own.
        //
        // Under the ACCOUNT'S OWN NAME, never the character's. The lookup behind this resolves a *name*
        // against Mojang, so asking it about "Grand" or "Katya" returns whichever stranger owns that
        // username — which is exactly what happened on the live server: every character wore somebody
        // else's skin, except the one whose character name is also its account's name.
        GameProfile owner = ownerOf(server, characterKey);
        if (owner == null) return face;

        Property fallback = texturesOf(parzival.cataclysm.character.build.power.morphing.MorphFaceProfiles.current(server, owner));
        if (fallback != null) {
            face.getProperties().put(TEXTURES, fallback);
        } else {
            // Nothing to send this time; the client resolves it from the account's uuid meanwhile, and
            // this fills in for the next ask.
            parzival.cataclysm.character.build.power.morphing.MorphFaceProfiles.prefetch(server, owner);
        }

        return face;
    }

    /**
     * The profile of the account registered to play {@code characterKey}, with the name that account
     * really has — online if they are here, from the server's user cache if they are not.
     */
    @Nullable
    private static GameProfile ownerOf(MinecraftServer server, String characterKey) {
        if (server == null) return null;

        Optional<UUID> account = CharacterFaces.accountOf(characterKey);
        if (account.isEmpty()) return null;

        ServerPlayerEntity online = server.getPlayerManager().getPlayer(account.get());
        if (online != null) return online.getGameProfile();

        return server.getUserCache() == null
                ? null
                : server.getUserCache().getByUuid(account.get()).orElse(null);
    }

    @Nullable
    private static Property texturesOf(GameProfile profile) {
        return profile.getProperties().get(TEXTURES).stream().findFirst().orElse(null);
    }

    private static boolean sameLook(Saved before, Saved now) {
        return java.util.Objects.equals(before.texturesValue(), now.texturesValue())
                && before.loadout().toNbt().equals(now.loadout().toNbt());
    }

    // -------------------------------------------------------------------------
    // Persistence — the same sparse .dat pattern as the character selections
    // -------------------------------------------------------------------------

    public static void save(MinecraftServer server) {
        if (!dirty || server == null) return;

        NbtCompound characters = new NbtCompound();
        SAVED.forEach((key, saved) -> {
            NbtCompound entry = new NbtCompound();
            entry.putUuid("Account", saved.account());
            entry.putString("Name", saved.name());
            entry.put("Loadout", saved.loadout().toNbt());
            entry.putLong("SavedAt", saved.savedAt());
            if (saved.texturesValue() != null) {
                entry.putString("Textures", saved.texturesValue());
                if (saved.texturesSignature() != null) {
                    entry.putString("TexturesSignature", saved.texturesSignature());
                }
            }
            characters.put(key, entry);
        });

        NbtCompound root = new NbtCompound();
        root.put(ROOT_KEY, characters);

        Path path = server.getSavePath(WorldSavePath.ROOT).resolve(DATA_FILE);
        try {
            Files.createDirectories(path.getParent());
            NbtIo.write(root, path.toFile());
            dirty = false;

            // The clients draw these faces, so a look that has just changed has to reach them; nothing
            // else would tell them, since a character's UUID is not one Mojang can be asked about.
            parzival.cataclysm.character.build.power.morphing.MorphNetworking.broadcastCharacters(server);
        } catch (Exception failed) {
            Cataclysm.LOGGER.error("[Character] Could not save character appearances", failed);
        }
    }

    public static void load(MinecraftServer server) {
        SAVED.clear();
        dirty = false;

        Path path = server.getSavePath(WorldSavePath.ROOT).resolve(DATA_FILE);
        if (!Files.exists(path)) return;

        try {
            NbtCompound root = NbtIo.read(path.toFile());
            if (root == null) return;

            NbtCompound characters = root.getCompound(ROOT_KEY);
            for (String key : characters.getKeys()) {
                NbtCompound entry = characters.getCompound(key);
                SAVED.put(key, new Saved(
                        entry.getUuid("Account"),
                        entry.getString("Name"),
                        MorphLoadout.fromNbt(entry.getCompound("Loadout")),
                        entry.contains("Textures") ? entry.getString("Textures") : null,
                        entry.contains("TexturesSignature") ? entry.getString("TexturesSignature") : null,
                        entry.getLong("SavedAt")));
            }

            Cataclysm.LOGGER.info("[Character] Restored the look of {} character(s)", SAVED.size());
        } catch (Exception unreadable) {
            Cataclysm.LOGGER.error("[Character] Could not read character appearances; "
                    + "characters will be read from their accounts until they are seen again", unreadable);
        }
    }
}
