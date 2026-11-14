package parzival.cataclysm.compat;

import com.mojang.authlib.GameProfile;
import java.lang.reflect.Method;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.morphing.MorphDisguise;
import parzival.cataclysm.character.build.power.morphing.MorphFaceProfiles;

/**
 * A grave dug for a disguised player shows the face they died wearing: "Grave of KoekieDennis", KoekieDennis'
 * skin on the grave's player model, and the same on the decorative grave left once it has been emptied.
 *
 * <h2>Shown, not owned</h2>
 * <p>Universal Graves keeps one {@code GameProfile} on a grave and uses it for two unrelated things: what the
 * grave looks like, and whose it is — who may take from it while it is protected, and which player's
 * {@code /graves} list it belongs to. Replacing that profile would lock the wearer out of their own grave and
 * hand it to the person they imitated. So the grave keeps its real owner, and carries the face beside it
 * ({@link DisguisedGrave}); only the reads that <em>display</em> it are answered with the face.</p>
 *
 * <p>The face is saved with the grave, so a grave dug in disguise still shows the disguise after a restart.
 * The death message on the grave needs nothing: Graves copies the one the game built, which already names the
 * face.</p>
 *
 * <p>Reflective where it has to reach into Graves, which is not a compile dependency. Anything missing leaves
 * the grave exactly as Graves made it.</p>
 */
public final class GravesCompat {

    /** Where the face is saved inside a grave's own NBT. */
    public static final String NBT_KEY = "cataclysm_disguise";

    /** Added to Graves' {@code Grave} by {@code GravesGraveDisguiseMixin}. */
    public interface DisguisedGrave {
        @Nullable
        GameProfile cataclysm$face();

        void cataclysm$setFace(@Nullable GameProfile face);
    }

    @Nullable
    private static Method getProfile, updateDisplay;
    private static boolean resolved;

    private GravesCompat() {
    }

    /** The face {@code grave} was dug under, or null for an ordinary grave. */
    @Nullable
    public static GameProfile faceOf(Object grave) {
        return grave instanceof DisguisedGrave disguised ? disguised.cataclysm$face() : null;
    }

    /** Graves' own answer for whose grave this is. */
    @Nullable
    public static GameProfile ownerOf(Object grave) {
        resolve(grave);
        try {
            return getProfile == null ? null : (GameProfile) getProfile.invoke(grave);
        } catch (ReflectiveOperationException | RuntimeException failed) {
            return null;
        }
    }

    /**
     * Called as Graves creates a grave for {@code player}: remembers the face they are wearing, if any.
     *
     * <p>The skin is normally already known — disguising starts the lookup — and when it is not the grave
     * shows the face with a default skin until it arrives, then redraws.</p>
     */
    public static void onGraveCreated(ServerPlayerEntity player, Object grave) {
        if (!(grave instanceof DisguisedGrave disguised)) return;

        GameProfile face = MorphDisguise.of(player);
        MinecraftServer server = player.getServer();
        if (face == null || server == null) return;

        disguised.cataclysm$setFace(MorphFaceProfiles.current(server, face));
        redraw(grave);

        if (!MorphFaceProfiles.hasTextures(disguised.cataclysm$face())) {
            MorphFaceProfiles.whenFilled(server, face, filled -> {
                GameProfile shown = disguised.cataclysm$face();
                if (shown != null && shown.getId().equals(filled.getId())) {
                    disguised.cataclysm$setFace(filled);
                    redraw(grave);
                }
            });
        }
    }

    /** Graves' {@code updateDisplay}, which rebuilds what the grave shows. */
    private static void redraw(Object grave) {
        resolve(grave);
        if (updateDisplay == null) return;

        try {
            updateDisplay.invoke(grave);
        } catch (ReflectiveOperationException | RuntimeException failed) {
            Cataclysm.LOGGER.debug("[GravesCompat] could not redraw a grave", failed);
        }
    }

    private static void resolve(Object grave) {
        if (resolved) return;
        resolved = true;

        try {
            getProfile = grave.getClass().getMethod("getProfile");
            updateDisplay = grave.getClass().getMethod("updateDisplay");
        } catch (ReflectiveOperationException | RuntimeException failed) {
            Cataclysm.LOGGER.warn("[GravesCompat] Universal Graves has changed shape; disguised graves show their owner",
                    failed);
        }
    }
}
