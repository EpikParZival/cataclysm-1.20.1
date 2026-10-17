package parzival.cataclysm.compat;

import com.mojang.authlib.GameProfile;
import java.lang.reflect.Method;
import java.util.UUID;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.Cataclysm;

/**
 * Resolves a borrowed face's Essential skin, so a disguise shows the skin its owner actually wears.
 *
 * <h2>The problem this solves</h2>
 * <p>An Essential skin is not in the Mojang profile. It lives on Essential's own servers and the
 * session service knows nothing about it — so a face that had changed skin through Essential resolved
 * to the one they changed <em>away</em> from: plausible, cached, and silently stale. Essential's own
 * player-list mixin solves this by running the profile through
 * {@code GameProfileManager.handleGameProfile}, and this calls the identical helper, so the two agree
 * by construction rather than by imitation.</p>
 *
 * <h2>Which manager, and why it matters</h2>
 * <p>Essential has two. {@code getEquippedOutfitsManager(networkHandler)} returns the <b>Ingame</b> one,
 * which holds only what the current server has pushed about players in it — and a face you are
 * borrowing is usually offline, so it has never heard of them. That is why the first attempt resolved
 * the local player and nobody else. The <b>infra</b> manager is the server-backed one, reached the long
 * way round through the connection manager, and it is what Essential itself falls back to for exactly
 * this reason. Asked first, with the session manager behind it.</p>
 *
 * <h2>The answer changes, so it cannot be cached as though it does not</h2>
 * <p>Essential's data arrives asynchronously. A client that asks early gets nothing and one that asks a
 * moment later gets a skin, so a face resolved once and kept forever ends up differing between two
 * clients watching the same player, with nothing to say which is right. {@link #skinHash} exists so
 * {@code MorphSkins} can notice its answer has moved — a hash rather than a yes or no, because that
 * also catches somebody changing their skin mid-session.</p>
 *
 * <h2>Reflection, with no stub package</h2>
 * <p>ETF, Artifacts and LambDynamicLights each needed compile-time stubs because the code calls into
 * them from inside a class hierarchy. Nothing here does — every call is a static or a no-argument
 * method on an object already in hand — so plain reflection covers it and there is no fourth stub tree
 * to keep in step with somebody else's releases. Checked against two Essential builds a version apart,
 * 1.3.10 and 1.4.1, where every name used here is identical.</p>
 *
 * <h2>Cosmetics were tried, and removed</h2>
 * <p>Pointing a disguise at the face's cosmetics worked; everything around it did not. The skin mask a
 * cosmetic cuts out of the body is shared by both walks of a transformation, so a helmet that replaces
 * a head took the head off the form still being worn. The rim landed inside models rather than around
 * them. And dissolving both forms' cosmetics at once is not possible at all, because
 * {@code WearablesManager.updateState} rebuilds a texture atlas whenever the set changes — an atlas
 * stitch each way, per frame, for the whole change. Several rounds went into a feature nobody had asked
 * for while the skin, which people actually use, stayed broken. Cut deliberately rather than left
 * half-working.</p>
 */
public final class EssentialCompat {

    @Nullable
    private static final Handles HANDLES = resolve();

    private EssentialCompat() {
    }

    public static boolean isPresent() {
        return HANDLES != null;
    }

    /**
     * Says at start-up whether borrowed faces will use Essential skins.
     *
     * <p>Resolution happens in a static initialiser, so it does not happen until something first calls
     * in — and nothing does until somebody transforms. Without this, "no line in the log" meant either
     * "Essential is absent" or "nobody has morphed yet", which are not the same thing and cannot be
     * told apart afterwards.</p>
     */
    public static void report() {
        Cataclysm.LOGGER.info(HANDLES == null
                ? "[MorphEssential] absent, borrowed faces use Mojang skins only"
                : "[MorphEssential] present, borrowed faces will use Essential skins");
    }

    /**
     * The profile as Essential would draw it, or null when Essential has no skin for that player.
     *
     * <p>Null rather than the profile back, so the caller can tell "Essential has a skin for this
     * person" from "nothing changed" without comparing textures. {@code getSkin} is a plain map lookup
     * on their side and answers null for anyone it has never heard of, which is what makes the
     * distinction safe — there is no default skin to mistake for a real one.</p>
     */
    @Nullable
    public static GameProfile skinnedProfile(GameProfile profile) {
        if (HANDLES == null || profile.getId() == null) return null;

        try {
            Object manager = manager();
            if (manager == null) return null;

            Object skin = HANDLES.getSkin.invoke(manager, profile.getId());
            if (skin == null) return null;

            String cape = (String) HANDLES.getCapeHash.invoke(manager, profile.getId());
            Object decorated = HANDLES.handleGameProfile.invoke(null, profile, skin, cape);

            // Reported either way. A lookup that succeeds while the face still resolves through Mojang
            // means the failure is here rather than in the lookup, and "returned nothing" and "returned
            // something unusable" are different bugs that look identical from outside.
            if (!(decorated instanceof GameProfile result)) {
                reportOnce("profile for " + profile.getName() + " came back as "
                        + (decorated == null ? "null" : decorated.getClass().getName())
                        + ", so Essential's skin cannot be applied");
                return null;
            }

            reportOnce("profile for " + profile.getName() + " decorated, textures="
                    + result.getProperties().get("textures").size());
            return result;
        } catch (ReflectiveOperationException | RuntimeException unusable) {
            reportOnce("skin could not be read: " + unusable);
            return null;
        }
    }

    /**
     * The hash of Essential's skin for a player, or null if it has none for them.
     *
     * <p>What a cached face compares itself against to notice it has gone stale. See the note on the
     * class about why an answer that changes cannot be cached as though it cannot.</p>
     */
    @Nullable
    public static String skinHash(UUID player) {
        if (HANDLES == null) return null;

        try {
            Object manager = manager();
            if (manager == null) return null;

            Object skin = HANDLES.getSkin.invoke(manager, player);
            if (skin == null) return null;

            Object hash = HANDLES.skinHash.invoke(skin);
            return hash instanceof String text ? text : null;
        } catch (ReflectiveOperationException | RuntimeException unusable) {
            return null;
        }
    }

    // -------------------------------------------------------------------------
    // Wiring
    // -------------------------------------------------------------------------

    /** The infra manager if it can be reached, and the session one if it cannot. */
    @Nullable
    private static Object manager() throws ReflectiveOperationException {
        if (HANDLES == null) return null;

        Object infra = infraManager();
        if (infra != null) return infra;

        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayNetworkHandler handler = client.getNetworkHandler();
        if (handler == null) return null;

        return HANDLES.managerFromHandler.invoke(null, handler);
    }

    /**
     * Essential's server-backed outfits manager, which knows about players beyond this session.
     *
     * <p>Reached the long way round — instance, connection manager, cosmetics manager — because that is
     * the only route Essential exposes, and it is the same one their own code walks.</p>
     */
    @Nullable
    private static Object infraManager() {
        if (HANDLES == null || HANDLES.infra == null) return null;

        try {
            Object essential = HANDLES.essentialInstance.invoke(null);
            if (essential == null) return null;

            Object connection = HANDLES.connectionManager.invoke(essential);
            if (connection == null) return null;

            Object cosmetics = HANDLES.cosmeticsManager.invoke(connection);
            if (cosmetics == null) return null;

            return HANDLES.infra.invoke(cosmetics);
        } catch (ReflectiveOperationException | RuntimeException unusable) {
            return null;
        }
    }

    private record Handles(Method managerFromHandler,
                           Method getSkin,
                           Method getCapeHash,
                           Method handleGameProfile,
                           Method skinHash,
                           @Nullable Method essentialInstance,
                           @Nullable Method connectionManager,
                           @Nullable Method cosmeticsManager,
                           @Nullable Method infra) {
    }

    @Nullable
    private static Handles resolve() {
        try {
            Class<?> managers = Class.forName("gg.essential.cosmetics.EquippedOutfitsManagerMcKt");
            Class<?> manager =
                    Class.forName("gg.essential.network.connectionmanager.cosmetics.EquippedOutfitsManager");
            Class<?> skin = Class.forName("gg.essential.mod.Skin");
            Class<?> profiles = Class.forName("gg.essential.handlers.GameProfileManager");

            return new Handles(
                    managers.getMethod("getEquippedOutfitsManager", ClientPlayNetworkHandler.class),
                    manager.getMethod("getSkin", UUID.class),
                    manager.getMethod("getCapeHash", UUID.class),
                    profiles.getMethod("handleGameProfile", GameProfile.class, skin, String.class),
                    skin.getMethod("getHash"),
                    infraStep("gg.essential.Essential", "getInstance"),
                    infraStep("gg.essential.Essential", "getConnectionManager"),
                    infraStep("gg.essential.network.connectionmanager.ConnectionManager", "getCosmeticsManager"),
                    infraStep("gg.essential.network.connectionmanager.cosmetics.CosmeticsManager",
                            "getInfraEquippedOutfitsManager"));
        } catch (ClassNotFoundException absent) {
            // Essential simply is not installed, which is not worth a line in anybody's log.
            return null;
        } catch (ReflectiveOperationException | RuntimeException changed) {
            Cataclysm.LOGGER.warn("[MorphEssential] installed but its API has moved, so borrowed faces "
                    + "will use Mojang skins: {}", changed.toString());
            return null;
        }
    }

    /**
     * One step of the walk to the infra manager, or null if that walk is not available.
     *
     * <p>Separately optional from the rest: the session manager still answers for players in this
     * server, so a change on this route costs reach rather than the whole feature.</p>
     */
    @Nullable
    private static Method infraStep(String owner, String name) {
        try {
            return Class.forName(owner).getMethod(name);
        } catch (ReflectiveOperationException | RuntimeException absent) {
            return null;
        }
    }

    private static final java.util.Set<String> REPORTED = new java.util.HashSet<>();

    private static void reportOnce(String what) {
        if (REPORTED.add(what)) {
            Cataclysm.LOGGER.info("[MorphEssential] {}", what);
        }
    }
}
