package parzival.cataclysm.morph.client;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.minecraft.MinecraftSessionService;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.Cataclysm;

/**
 * Skins for borrowed faces.
 *
 * <h2>The profile must be filled in before vanilla can find a texture, and vanilla cannot do it</h2>
 * <p>A disguise arrives over the wire as a uuid and a name, so the client rebuilds a <b>bare</b>
 * {@link GameProfile} with no {@code textures} property on it. Vanilla's
 * {@code PlayerSkinProvider.loadSkin(profile, callback, requireSecure)} appears to handle that: when
 * it finds no textures it calls {@code sessionService.fillProfileProperties(profile, requireSecure)}
 * and asks for the textures again.</p>
 *
 * <p><b>It discards the return value and re-reads the profile it was given</b>, which works only
 * because authlib's {@code fillGameProfile} happens to write the properties back into the profile
 * handed to it. With {@code requireSecure = false} — the setting a looked-up profile requires — that
 * write does not happen:</p>
 *
 * <pre>
 * fillProfileProperties(profile, false)
 *     -&gt; insecureProfiles.getUnchecked(profile)      // Guava LoadingCache&lt;GameProfile, GameProfile&gt;
 *            miss -&gt; fillGameProfile(profile, false) // populates and caches THAT object
 *            hit  -&gt; returns the cached profile      // and never touches the one passed in
 * </pre>
 *
 * <p>{@code GameProfile.equals} is <b>id and name only</b> — properties are not part of it — so every
 * bare profile for the same person is a cache <em>hit</em> after the first. The first fetch in a
 * session populates the object it was given and works; every fetch after that is handed back a
 * populated profile that vanilla throws away, re-reads the still-empty original, finds nothing, and
 * <b>never fires the callback at all</b>. That cache holds for six hours.</p>
 *
 * <p>Which is why the symptom looked so incoherent. Nothing is logged, by vanilla or by authlib, so a
 * failure is indistinguishable from a slow download. It survived a relog because {@link #clear()}
 * drops our side while authlib's cache keeps its entry. And it did not reproduce in multiplayer,
 * because when the person being imitated is <em>online</em> vanilla has already loaded their skin for
 * their own entity — the texture is registered, {@code loadSkin} short-circuits on it and calls the
 * callback immediately, and the broken path is never reached. Standing next to somebody was hiding
 * the bug.</p>
 *
 * <h2>So the profile is resolved here, and the returned one is used</h2>
 * <p>One extra rule and the trap is gone: <b>use what {@code fillProfileProperties} returns</b>, never
 * the profile passed into it. Vanilla is then handed a profile that already carries its textures,
 * takes its first branch, and never reaches the code that cannot work.</p>
 *
 * <h2>Why {@code requireSecure} is false</h2>
 * <p>{@code PlayerListEntry.loadTextures()} asks with {@code requireSecure = true}, which is right for
 * a tab-list profile because that one arrives from the server with a <em>signed</em> textures property.
 * A profile looked up by uuid has no signature, and the session service rejects it with
 * {@code Signature is missing from Property textures}. Player heads have exactly this problem and
 * vanilla solves it exactly this way.</p>
 */
public final class MorphSkins {

    /** One borrowed appearance. Fields are filled in as the asynchronous fetch delivers them. */
    public static final class Look {
        private Identifier skin;
        private Identifier cape;
        private Identifier elytra;
        private String model = "default";

        /** When the current attempt was started, and how many have been made. */
        private long startedAt;
        private int attempts;

        /** Set while a resolve is in flight, so a per-frame caller cannot start a second one. */
        private volatile boolean fetching;

        public Identifier skin(UUID fallbackFor) {
            return skin != null ? skin : DefaultSkinHelper.getTexture(fallbackFor);
        }

        /** Null until it arrives, and null forever for somebody who has no cape. */
        @Nullable
        public Identifier cape() {
            return cape;
        }

        @Nullable
        public Identifier elytra() {
            return elytra;
        }

        public String model() {
            return model;
        }

        /** Whether the real skin has landed, as opposed to us still showing a placeholder. */
        public boolean loaded() {
            return skin != null;
        }
    }

    private static final Map<UUID, Look> LOOKS = new HashMap<>();

    /**
     * The resolved profile per person, so the session service is asked once rather than once per
     * transformation.
     *
     * <p>Concurrent because it is written from a worker thread and read from the render thread. It
     * earns its place: without it every morph rebuilt a bare profile and went back out to the network,
     * and authlib rate-limits profile lookups — so the retry meant to survive a flaky connection was
     * itself a way to get throttled.</p>
     */
    private static final Map<UUID, GameProfile> RESOLVED = new ConcurrentHashMap<>();

    private MorphSkins() {}

    /**
     * The appearance for this profile, starting the fetch on first ask.
     *
     * <p>Never blocks and never returns null: an unfinished look answers with the default skin, and
     * swaps itself the moment the download lands. Callers therefore have to read it every frame
     * rather than snapshotting it — the trap that made the picker show Steve permanently.</p>
     */
    public static Look of(GameProfile profile) {
        Look existing = LOOKS.get(profile.getId());

        if (existing != null && (existing.loaded() || existing.fetching || !shouldRetry(existing))) {
            return existing;
        }

        Look look = existing != null ? existing : new Look();
        LOOKS.put(profile.getId(), look);

        look.startedAt = System.currentTimeMillis();
        look.attempts++;
        look.fetching = true;

        fetch(profile, look);
        return look;
    }

    /**
     * Resolves the profile off-thread, then hands the <b>resolved</b> one to vanilla.
     *
     * <p>A profile that already carries its textures — one that came from the tab list, or one we
     * resolved earlier — skips straight to the download.</p>
     */
    private static void fetch(GameProfile profile, Look look) {
        GameProfile known = RESOLVED.get(profile.getId());
        if (known != null) {
            download(known, look);
            return;
        }

        if (hasTextures(profile)) {
            RESOLVED.put(profile.getId(), profile);
            download(profile, look);
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        MinecraftSessionService sessions = client.getSessionService();
        GameProfile request = new GameProfile(profile.getId(), profile.getName());

        Util.getMainWorkerExecutor().execute(() -> {
            GameProfile resolved;
            try {
                // The return value, not the argument. See the class comment — this is the whole bug.
                resolved = sessions.fillProfileProperties(request, false);
            } catch (Exception failed) {
                // Nothing in this path reports failure on its own, so an unresolvable profile would
                // otherwise stay silent for the rest of the session.
                Cataclysm.LOGGER.warn("[MorphSkins] could not resolve profile {} ({}): {}",
                        profile.getName(), profile.getId(), failed.toString());
                look.fetching = false;
                return;
            }

            if (!hasTextures(resolved)) {
                Cataclysm.LOGGER.warn("[MorphSkins] {} ({}) resolved with no textures (attempt {} of {})",
                        profile.getName(), profile.getId(), look.attempts, MAX_ATTEMPTS);
                look.fetching = false;
                return;
            }

            RESOLVED.put(profile.getId(), resolved);
            client.execute(() -> download(resolved, look));
        });
    }

    /** Hands a profile that already carries its textures to vanilla's downloader. */
    private static void download(GameProfile profile, Look look) {
        MinecraftClient.getInstance().getSkinProvider().loadSkin(profile, (type, id, texture) -> {
            switch (type) {
                case SKIN -> {
                    look.skin = id;
                    // "slim" or absent; absent means the classic model.
                    String declared = texture == null ? null : texture.getMetadata("model");
                    look.model = declared == null ? "default" : declared;
                    look.fetching = false;
                }
                case CAPE -> look.cape = id;
                case ELYTRA -> look.elytra = id;
            }
        }, false);
    }

    private static boolean hasTextures(GameProfile profile) {
        return !profile.getProperties().get("textures").isEmpty();
    }

    /**
     * Whether a fetch that has not delivered is worth starting again.
     *
     * <p>One failure used to be permanent: the look was cached on the first ask and never revisited,
     * so a fetch that failed left {@code skin} null forever and every later frame answered with the
     * default face. That was a real defect, but it was <b>not</b> why borrowed skins kept defaulting —
     * retrying an unusable code path only ran it again. See the class comment.</p>
     *
     * <p>Bounded, because a player genuinely using the default Minecraft skin has no texture to
     * deliver and would otherwise be retried for the rest of the session. After the last attempt the
     * default stands, which for that player is the correct answer anyway.</p>
     */
    private static boolean shouldRetry(Look look) {
        if (look.attempts >= MAX_ATTEMPTS) return false;

        // Backs off, so a server that is refusing does not get hammered once per menu open.
        long wait = RETRY_DELAY_MILLIS * look.attempts;
        return System.currentTimeMillis() - look.startedAt > wait;
    }

    private static final int MAX_ATTEMPTS = 4;
    private static final long RETRY_DELAY_MILLIS = 2_000L;

    /** Convenience for callers that only want the face. */
    public static Identifier skinOf(GameProfile profile) {
        return of(profile).skin(profile.getId());
    }

    public static boolean isLoaded(GameProfile profile) {
        return of(profile).loaded();
    }

    /**
     * Textures survive a world change, but not a disconnect.
     *
     * <p>Resolved profiles are dropped with them, so somebody who has changed their skin is not shown
     * the old one until the game is restarted.</p>
     */
    public static void clear() {
        LOOKS.clear();
        RESOLVED.clear();
    }
}
