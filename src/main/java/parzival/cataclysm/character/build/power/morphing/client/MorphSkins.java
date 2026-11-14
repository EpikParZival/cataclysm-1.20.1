package parzival.cataclysm.character.build.power.morphing.client;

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

        /** Essential's skin hash when this face was built, and when that was last checked. */
        @Nullable
        private String essentialHash;
        private long essentialCheckedAt;

        /**
         * Whether this face was built before Essential knew the player had a skin.
         *
         * <h2>Gaining a skin is a correction; changing one is a costume change</h2>
         * <p>Essential's data arrives asynchronously, so a client that resolves a face early gets
         * nothing and one that resolves it a moment later gets a skin — and the two then disagree
         * forever about the same player, with nothing to say which is right. That is worth undoing, and
         * it is the only reason this check exists.</p>
         *
         * <p>But re-asking in general also means a face <em>follows</em> its owner: change skin in
         * Essential and every disguise wearing you changes with it, mid-session, with no transformation
         * to explain it. A borrowed face is a photograph, the way the borrowed kit has always been.</p>
         *
         * <p>The two are distinguishable, so only one is acted on: <b>nothing to a skin</b> is a late
         * answer arriving and is taken, <b>one skin to another</b> is its owner redressing and is
         * ignored until the next transformation reads them again. A disguise that never had a skin to
         * begin with can still gain one, which is the case that was actually broken.</p>
         *
         * <p>Asked at most once a second per player: two reflective calls and a map lookup is cheap,
         * but {@code of} is called from a render path and cheap is not free.</p>
         */
        boolean essentialStale(UUID player) {
            if (essentialHash != null) return false;

            long now = System.currentTimeMillis();
            if (now - essentialCheckedAt < ESSENTIAL_RECHECK_MILLIS) return false;
            essentialCheckedAt = now;

            return parzival.cataclysm.compat.EssentialCompat.skinHash(player) != null;
        }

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

        // A face built on an Essential skin that has since changed — or on the absence of one that has
        // since arrived — is not a cache hit, it is a wrong answer that will never correct itself.
        // Two clients asking at different moments got different faces for the same player and both
        // kept them, which is precisely the desync. Throttled, because this runs on a render path.
        if (existing != null && existing.essentialStale(profile.getId())) {
            LOOKS.remove(profile.getId());
            RESOLVED.remove(profile.getId());
            existing = null;
        }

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
        // Asked before the cache and before the session service, because it is the only source that
        // can be right when the others are wrong. An Essential skin is not in the Mojang profile at
        // all, so a face that changed skin through Essential resolved to the one they changed away
        // from — correct-looking, cached, and silently stale.
        // Recorded whether or not Essential has one, because "it had none when this was built" is
        // exactly as much a fact to notice changing as "it had this one".
        look.essentialHash = parzival.cataclysm.compat.EssentialCompat.skinHash(profile.getId());
        look.essentialCheckedAt = System.currentTimeMillis();

        // A character's face first, because it is the one kind of face a session lookup can never answer:
        // the UUID on it is this mod's own and Mojang has never issued it. Its skin comes from the server,
        // saved from the account while that character was the one being played.
        GameProfile character = ClientCharacterFaces.of(profile.getId());
        if (character != null && hasTextures(character)) {
            report(profile, "start (a character's own saved skin)");
            RESOLVED.put(profile.getId(), character);
            download(character, look);
            return;
        }

        GameProfile known = RESOLVED.get(profile.getId());
        if (known != null) {
            report(profile, "start (profile already resolved)");
            download(known, look);
            return;
        }

        if (hasTextures(profile)) {
            report(profile, "start (profile arrived with textures)");
            GameProfile textured = essentialSkin(profile);
            RESOLVED.put(profile.getId(), textured);
            download(textured, look);
            return;
        }

        report(profile, "start (needs a session round trip)");

        MinecraftClient client = MinecraftClient.getInstance();
        MinecraftSessionService sessions = client.getSessionService();

        // A character nobody has been seen playing yet has no skin saved for it, and its own uuid is not
        // one Mojang can answer for. The account registered to play it is, so the lookup goes out under
        // that uuid: a character with nothing of its own wears the face of whoever plays it.
        UUID account = ClientCharacterFaces.accountOf(profile.getId());
        GameProfile request = account != null
                ? new GameProfile(account, profile.getName())
                : new GameProfile(profile.getId(), profile.getName());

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

            // Decorated here and not before: Essential rewrites an existing textures property, and
            // until this round trip finished there was none to rewrite.
            GameProfile finished = essentialSkin(resolved);
            RESOLVED.put(profile.getId(), finished);
            client.execute(() -> download(finished, look));
        });
    }

    /**
     * The profile with Essential's skin written over its textures, or unchanged if there is none.
     *
     * <h2>Why this happens after the profile is resolved and not before</h2>
     * <p>Essential's helper <b>rewrites an existing textures property</b>; read out of its class file,
     * it looks the property up, returns null if there is not one, and only then applies the overwrite.
     * The profile a morph starts from carries a name and a uuid and nothing else, so decorating first
     * asked it to rewrite something that was not there — it answered null for every borrowed face and
     * the skin quietly fell back to Mojang. It worked for exactly one player, the local one, because
     * theirs is the only profile that arrives with textures already on it.</p>
     *
     * <p>So the session round trip runs first and Essential's skin goes on top of the result. Null also
     * comes back when the overwrite is already present, which is why a null answer keeps the profile
     * rather than discarding it: "nothing to change" and "cannot change it" are both fine here.</p>
     */
    private static GameProfile essentialSkin(GameProfile resolved) {
        GameProfile decorated = parzival.cataclysm.compat.EssentialCompat.skinnedProfile(resolved);
        if (decorated == null) return resolved;

        report(resolved, "using Essential's skin");
        return decorated;
    }

    /** Hands a profile that already carries its textures to vanilla's downloader. */
    private static void download(GameProfile profile, Look look) {
        MinecraftClient.getInstance().getSkinProvider().loadSkin(profile, (type, id, texture) -> {
            switch (type) {
                case SKIN -> {
                    // The number that settles whether a flicker is a missing preload or simply a
                    // download slower than the change that needed it.
                    report(profile, "loaded after " + (System.currentTimeMillis() - look.startedAt) + "ms");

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

    /**
     * The life of one face's skin, once per distinct step.
     *
     * <p>Unconditional, like the trinket trace and for the same reason: this is a question about
     * timing across two clients, and a switch that has to be on before the interesting moment is a
     * switch that is off when it happens. Each line prints once per profile per step, so a session
     * costs a handful of lines however many times somebody transforms.</p>
     */
    private static void report(GameProfile profile, String what) {
        String line = profile.getName() + " " + what;
        if (REPORTED.add(line)) {
            Cataclysm.LOGGER.info("[MorphSkin] {}", line);
        }
    }

    private static final java.util.Set<String> REPORTED =
            java.util.Collections.synchronizedSet(new java.util.HashSet<>());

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

    /** How often a face re-asks Essential whether the skin it was built on still stands. */
    private static final long ESSENTIAL_RECHECK_MILLIS = 1_000L;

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
     * Starts fetching whatever face this form wears, if it wears one.
     *
     * <p>Called the moment a client hears that somebody is, or is about to be, wearing a face —
     * rather than when something first tries to draw it. Nothing here ever asked for a skin until a
     * renderer did, so the download began at the same instant the disguise appeared and everybody
     * watched the default face for as long as it took. Every viewer needs this, not only whoever
     * opened the menu: the menu is one client's, the transformation is everyone's.</p>
     *
     * <p>Free to call repeatedly and on anything — a mob or a block form has no profile and returns
     * immediately, and a profile already held or already being fetched is not fetched again.</p>
     */
    public static void warm(@Nullable parzival.cataclysm.character.build.power.morphing.MorphState state) {
        if (state == null || state.kind() != parzival.cataclysm.character.build.power.morphing.MorphState.Kind.PLAYER) return;

        GameProfile profile = state.profile();
        if (profile != null) of(profile);
    }

    /**
     * Warms a face that is about to be <em>put on</em>, reading it again if its owner has changed skin.
     *
     * <h2>The destination is re-photographed; the form being left is not</h2>
     * <p>The same asymmetry the borrowed kit has always had, and for the same reason. Deliberately
     * becoming somebody is exactly when their appearance should be read again. Deliberately leaving
     * them is exactly when it should not — re-reading there means the face you are shedding changes
     * skin <em>during</em> the change, flashing a skin it was never wearing while it dissolves.</p>
     *
     * <p>Applying this to both ends is what did that, and it is the third time this asymmetry has had
     * to be learned: the loadout carries the same note about a disguise showing what somebody
     * <em>used</em> to be wearing.</p>
     */
    public static void becoming(@Nullable parzival.cataclysm.character.build.power.morphing.MorphState state) {
        if (state == null || state.kind() != parzival.cataclysm.character.build.power.morphing.MorphState.Kind.PLAYER) return;

        GameProfile profile = state.profile();
        if (profile == null) return;

        reconsider(profile.getId());
        of(profile);
    }

    /**
     * Drops a cached face if Essential's answer for it has moved since it was built.
     *
     * <h2>Why this lives at the transformation and not on a timer</h2>
     * <p>These are two different questions wearing the same shape. <b>Has Essential told us anything
     * yet</b> is a race, answered late, and worth undoing whenever it resolves — {@code essentialStale}
     * does that continuously. <b>Has this person changed their skin</b> is not a race at all, and
     * acting on it continuously means a disguise silently redresses itself while somebody is wearing
     * it. So it is asked here, once, where a photograph is being taken anyway.</p>
     *
     * <p>Only when it has actually moved, which is what keeps the preload worth having: an unchanged
     * face keeps its texture and its head start, and re-morphing into the same person costs nothing.</p>
     */
    private static void reconsider(UUID player) {
        Look existing = LOOKS.get(player);
        if (existing == null || existing.fetching) return;

        String current = parzival.cataclysm.compat.EssentialCompat.skinHash(player);
        if (java.util.Objects.equals(existing.essentialHash, current)) return;

        Cataclysm.LOGGER.info("[MorphSkins] {} changed skin since this face was made, reading it again",
                player);

        LOOKS.remove(player);
        RESOLVED.remove(player);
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

    /**
     * Drops what is drawn for one face, so the next ask fetches it again.
     *
     * <p>For a character whose saved skin has changed. Nothing here could notice that on its own: the face
     * is the same UUID with the same name, and only the server knows the picture behind it is new.</p>
     */
    public static void forget(GameProfile face) {
        LOOKS.remove(face.getId());
        RESOLVED.remove(face.getId());
    }
}
