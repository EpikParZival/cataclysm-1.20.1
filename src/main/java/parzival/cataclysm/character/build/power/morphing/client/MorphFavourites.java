package parzival.cataclysm.character.build.power.morphing.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtList;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.morphing.MorphState;

/**
 * The forms somebody has starred, in the order they starred them.
 *
 * <h2>Why this lives on the client</h2>
 * <p>A favourite decides nothing. It does not grant a form, it does not bypass a check, and the server
 * still refuses anything it would have refused before — it is a shortcut through a menu, and a menu is
 * the client's. Keeping it here means it works on every server without one of them having to agree, and
 * it costs no packet.</p>
 *
 * <p>The consequence, stated plainly: favourites follow the <em>installation</em> rather than the
 * account or the world. Somebody playing on two machines stars twice.</p>
 *
 * <h2>Players are stored by name, not by form</h2>
 * <p>Everything else is a {@link MorphState} and round-trips through its own NBT. A player form cannot
 * be, because the client is never allowed to decide which profile a name belongs to — the picker sends
 * a <em>name</em> and the server answers with a face (see {@code FormCatalog.Entry}). So a starred
 * player keeps the same pair the picker uses, and is offered back the same way.</p>
 */
public final class MorphFavourites {

    /**
     * One starred form.
     *
     * @param form   the form itself, or {@link MorphState#NONE} for a player
     * @param player the name of a starred player, or null for anything else
     * @param id     that player's uuid when it is known, which is what lets their face be fetched
     */
    public record Favourite(MorphState form, @Nullable String player, @Nullable UUID id) {

        public static Favourite of(MorphState form) {
            return new Favourite(form, null, null);
        }

        public static Favourite ofPlayer(String player, @Nullable UUID id) {
            return new Favourite(MorphState.NONE, player, id);
        }

        public boolean isPlayer() {
            return this.player != null;
        }

        /**
         * Whether two stars mean the same thing.
         *
         * <p>Players match on <b>name</b> rather than uuid: the same person starred once from the
         * roster and once by typing their name would otherwise sit in the tab twice, and the uuid is
         * the half that is sometimes missing.</p>
         */
        public boolean sameAs(Favourite other) {
            if (this.isPlayer() != other.isPlayer()) return false;

            return this.isPlayer()
                    ? this.player.equalsIgnoreCase(other.player)
                    : this.form.equals(other.form);
        }

        NbtCompound toNbt() {
            NbtCompound nbt = new NbtCompound();
            if (this.isPlayer()) {
                nbt.putString("Player", this.player);
                if (this.id != null) nbt.putUuid("Id", this.id);
            } else {
                nbt.put("Form", this.form.toNbt());
            }
            return nbt;
        }

        static @Nullable Favourite fromNbt(NbtCompound nbt) {
            if (nbt.contains("Player")) {
                return ofPlayer(nbt.getString("Player"),
                        nbt.containsUuid("Id") ? nbt.getUuid("Id") : null);
            }

            MorphState form = MorphState.fromNbt(nbt.getCompound("Form"));
            return form.isActive() ? of(form) : null;
        }
    }

    private static final String FILE = "cataclysm-morph-favourites.dat";
    private static final String LIST = "Favourites";

    private static final List<Favourite> STARRED = new ArrayList<>();
    private static boolean loaded;

    private MorphFavourites() {}

    /** In the order they were starred, which is the order the tab shows them in. */
    public static List<Favourite> all() {
        load();
        return List.copyOf(STARRED);
    }

    public static boolean isStarred(Favourite candidate) {
        load();
        return STARRED.stream().anyMatch(candidate::sameAs);
    }

    /** Stars an unstarred form or unstars a starred one, and says which it did. */
    public static boolean toggle(Favourite candidate) {
        load();

        boolean removed = STARRED.removeIf(candidate::sameAs);
        if (!removed) {
            STARRED.add(candidate);
        }

        save();
        return !removed;
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve(FILE);
    }

    /**
     * Read once per session, and a bad file costs the favourites rather than the menu.
     *
     * <p>Nothing here is worth a crash: the worst case is somebody stars their forms again, which is a
     * few seconds, against a menu that will not open, which is the feature gone.</p>
     */
    private static void load() {
        if (loaded) return;
        loaded = true;

        Path path = file();
        if (!Files.isRegularFile(path)) return;

        try {
            NbtCompound root = NbtIo.readCompressed(path.toFile());
            NbtList list = root.getList(LIST, NbtElement.COMPOUND_TYPE);

            for (int i = 0; i < list.size(); i++) {
                Favourite favourite = Favourite.fromNbt(list.getCompound(i));
                if (favourite != null) STARRED.add(favourite);
            }
        } catch (Exception unreadable) {
            Cataclysm.LOGGER.warn("[Shapeshift] Could not read the favourites; starting empty",
                    unreadable);
            STARRED.clear();
        }
    }

    private static void save() {
        NbtList list = new NbtList();
        for (Favourite favourite : STARRED) list.add(favourite.toNbt());

        NbtCompound root = new NbtCompound();
        root.put(LIST, list);

        try {
            Files.createDirectories(file().getParent());
            NbtIo.writeCompressed(root, file().toFile());
        } catch (IOException unwritable) {
            Cataclysm.LOGGER.warn("[Shapeshift] Could not save the favourites", unwritable);
        }
    }
}
