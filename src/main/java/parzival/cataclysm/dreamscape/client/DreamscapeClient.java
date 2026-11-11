package parzival.cataclysm.dreamscape.client;

import parzival.cataclysm.dreamscape.DreamScenes;

import java.util.List;

/** The client half of the scenes: what each one's sky holds. */
public final class DreamscapeClient {

    private DreamscapeClient() {
    }

    public static void register() {
        // #2, Berlin: two moons overhead, side by side. The full moon at the top of the sky, and beside it,
        // to its right and a little below as seen from the street looking up, a smaller, colder crescent.
        // No sun: the scene floats, and vanilla's would show through the void beneath it at midnight.
        DreamSky.register(DreamScenes.BERLIN_STREET.worldKey(), new DreamSky.Sky(false, true, List.of(
                DreamSky.Moon.of(0.0F, 0.0F, 20.0F, 0),
                new DreamSky.Moon(-8.0F, 10.0F, 15.0F, 5, 0.82F, 0.88F, 1.0F))));
    }
}
