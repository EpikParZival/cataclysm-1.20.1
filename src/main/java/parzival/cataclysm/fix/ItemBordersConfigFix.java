package parzival.cataclysm.fix;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import parzival.cataclysm.Cataclysm;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Breaks ItemBorders' infinite config-rewrite loop.
 *
 * <h2>The bug</h2>
 * <p>ItemBorders 1.2.2 declares its manual-border table as</p>
 * <pre>build.comment(&lt;long comment&gt;).define("manual_borders", Config.of(TomlFormat.instance()), v -&gt; true)</pre>
 * <p>— an entry carrying a <em>comment</em> whose default value is an <em>empty</em> sub-config.
 * Forge Config API Port's {@code ForgeConfigSpec} treats the missing value itself as
 * acceptable, but it still insists the entry carry its spec comment. So on every load:</p>
 * <ol>
 *   <li>{@code isCorrect()} returns false, because {@code client.options.manual_borders}
 *       has no comment attached.</li>
 *   <li>{@code correct()} sets that comment on the in-memory config — but reports
 *       <em>zero</em> value corrections, because it never materialises the value.</li>
 *   <li>The TOML writer can only emit a comment attached to a real entry. With no value
 *       at that path there is nothing to anchor it to, so the comment is silently dropped
 *       on write.</li>
 *   <li>The file changes, the config FileWatcher wakes, reloads — and we are back at (1).</li>
 * </ol>
 * <p>The result is a permanent load/correct/write/watch cycle. In the log this shows up as
 * {@code "Configuration file ...itemborders-common.toml is not correct. Correcting"} at
 * roughly two per second, forever, each one a disk write plus a watcher wakeup.</p>
 *
 * <h2>The fix</h2>
 * <p>Give the comment something to attach to. Once {@code manual_borders = {}} exists in the
 * file, the spec comment is written, survives the reload, {@code isCorrect()} returns true
 * and the cycle stops. Verified against the real config with the actual ForgeConfigSpec:
 * without the entry the cycle never reaches a fixed point; with it, it settles in two passes.</p>
 *
 * <p>This is deliberately <b>not</b> a mixin. The bug is data, not behaviour — the only
 * mixin target that would fix the root cause is {@code ForgeConfigSpec.correct()} itself,
 * which would change config correction for every mod in the pack to fix one mod's config.
 * Adding the missing line is the narrower and safer fix, and it keeps working if ItemBorders
 * or the config port update.</p>
 *
 * <p>Purely additive: one line is inserted, nothing existing is rewritten or reordered, and
 * the whole thing is a no-op once the entry is present (including when a player has written
 * their own real {@code [client.options.manual_borders]} table).</p>
 */
public final class ItemBordersConfigFix {

    private static final String ITEM_BORDERS_MOD_ID = "itemborders";
    private static final String CONFIG_FILE_NAME = "itemborders-common.toml";

    /** The table the entry belongs to, as written by the config port. */
    private static final String SECTION_HEADER = "[client.options]";
    private static final String ENTRY_KEY = "manual_borders";

    /** Matches the port's tab indentation for a key inside {@code [client.options]}. */
    private static final String ENTRY_LINE = "\t\t" + ENTRY_KEY + " = {}";

    /**
     * On a fresh install the config may not exist yet when we first look, and mod init
     * order relative to ItemBorders is not guaranteed — so the check is retried for a
     * bounded window before giving up.
     */
    private static final int MAX_ATTEMPTS = 200;

    private static boolean done = false;
    private static int attempts = 0;

    private ItemBordersConfigFix() {
    }

    /** Call once from client init. */
    public static void register() {
        if (!FabricLoader.getInstance().isModLoaded(ITEM_BORDERS_MOD_ID)) {
            done = true;
            return;
        }

        tryEnsureEntry();

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (done) return;
            if (attempts++ >= MAX_ATTEMPTS) {
                done = true;
                return;
            }
            tryEnsureEntry();
        });
    }

    private static void tryEnsureEntry() {
        Path configPath = FabricLoader.getInstance().getConfigDir().resolve(CONFIG_FILE_NAME);

        // Not written yet — ItemBorders hasn't registered its config. Retry later.
        if (!Files.exists(configPath)) return;

        try {
            String raw = Files.readString(configPath);
            List<String> lines = raw.lines().toList();

            if (hasManualBordersEntry(lines)) {
                done = true;
                return;
            }

            int sectionIndex = indexOfSectionHeader(lines);
            if (sectionIndex < 0) {
                // Unrecognised layout — leave it alone rather than guess at where the
                // entry belongs. ItemBorders still works; it just keeps re-correcting.
                Cataclysm.LOGGER.warn(
                        "[ItemBorders compat] '{}' has no '{}' section, so the manual_borders "
                                + "entry could not be placed. The config-rewrite loop will continue.",
                        configPath, SECTION_HEADER);
                done = true;
                return;
            }

            List<String> patched = new ArrayList<>(lines.size() + 1);
            patched.addAll(lines.subList(0, sectionIndex + 1));
            patched.add(ENTRY_LINE);
            patched.addAll(lines.subList(sectionIndex + 1, lines.size()));

            String lineSeparator = raw.contains("\r\n") ? "\r\n" : "\n";
            Files.writeString(configPath, String.join(lineSeparator, patched) + lineSeparator);

            done = true;
            Cataclysm.LOGGER.info(
                    "[ItemBorders compat] Added the missing '{}' entry to {}. This anchors the "
                            + "comment ItemBorders' config spec requires, ending the roughly "
                            + "twice-a-second 'is not correct. Correcting' rewrite loop.",
                    ENTRY_KEY, configPath);
        } catch (IOException e) {
            // Not fatal — the loop is a performance problem, not a functional one.
            done = true;
            Cataclysm.LOGGER.warn("[ItemBorders compat] Could not patch {}", configPath, e);
        }
    }

    /**
     * True if the file already defines {@code manual_borders}, either as a key or as its
     * own table. Commented-out lines don't count — ItemBorders ships a commented sample
     * of exactly this table in the file header, and that sample is what makes a naive
     * substring search wrong.
     */
    private static boolean hasManualBordersEntry(List<String> lines) {
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.startsWith("#")) continue;

            if (trimmed.startsWith(ENTRY_KEY)) {
                // A key assignment: "manual_borders = ..."
                String rest = trimmed.substring(ENTRY_KEY.length()).trim();
                if (rest.startsWith("=")) return true;
            }

            if (trimmed.equals("[client.options." + ENTRY_KEY + "]")) return true;
        }
        return false;
    }

    private static int indexOfSectionHeader(List<String> lines) {
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).trim().equals(SECTION_HEADER)) return i;
        }
        return -1;
    }
}
