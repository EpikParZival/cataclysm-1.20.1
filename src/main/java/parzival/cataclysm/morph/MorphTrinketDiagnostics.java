package parzival.cataclysm.morph;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import parzival.cataclysm.Cataclysm;

/**
 * A bounded trace of what borrowed trinkets are actually asked and told.
 *
 * <h2>Why this is unconditional rather than behind a toggle</h2>
 * <p>These calls happen on the <b>server</b>, and the existing {@code /morphdebug} switch is a
 * client-side command — on a dedicated server it would never reach the code being traced, and on an
 * integrated one it would work by accident. A switch that only works in one of the two setups is worse
 * than none, because it produces empty logs that look like evidence.</p>
 *
 * <p>So it logs on its own, and stays quiet by <b>deduplicating</b>: each distinct line is printed once
 * per session. That is the same pattern the band diagnostic uses, and the reason it has been safe to
 * leave switched on for months — a per-tick call site that repeats the same answer costs one line, not
 * one line per tick.</p>
 */
public final class MorphTrinketDiagnostics {

    private static final Set<String> SEEN = Collections.synchronizedSet(new HashSet<>());

    private MorphTrinketDiagnostics() {
    }

    /** Prints once per distinct message, then never again. */
    public static void once(String message) {
        if (SEEN.add(message)) {
            Cataclysm.LOGGER.info("[MorphTrinket] {}", message);
        }
    }
}
