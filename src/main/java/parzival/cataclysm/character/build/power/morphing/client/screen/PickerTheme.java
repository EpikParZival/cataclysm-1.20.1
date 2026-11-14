package parzival.cataclysm.character.build.power.morphing.client.screen;

import net.minecraft.client.gui.DrawContext;

/**
 * The palette and the raised/inset shapes the power menus are drawn from.
 *
 * <h2>Neutral by default, themeable later</h2>
 * <p>Every colour lives here rather than as constants in the screen, because a power belongs to a
 * <em>character</em> and characters are getting their own colours. The default is deliberately
 * hueless — slate greys — so it reads as the frame around whatever accent gets dropped into it
 * rather than competing with one. {@link #withAccent} is the whole extension point: swap one colour
 * and the selection border, the active tab and the highlights all follow.</p>
 *
 * <h2>Why bevels and not borders</h2>
 * <p>Minecraft's own widgets are not outlined boxes; they are surfaces with a one-pixel light edge
 * along the top and left and a one-pixel dark edge along the bottom and right, which reads as a
 * raised panel lit from the top-left. Inverting the two reads as a socket punched into the surface.
 * That single trick is most of what makes something look like it belongs in the game, and it costs
 * four {@code fill} calls — no texture, no nine-slice, nothing to keep in step with a resource
 * pack.</p>
 */
public record PickerTheme(
        int panel,
        int bevelLight,
        int bevelDark,
        int socket,
        int socketHover,
        int accent,
        int title,
        int label,
        int muted) {

    /** Hueless slate. The frame, not the picture. */
    public static final PickerTheme NEUTRAL = new PickerTheme(
            0xF01A1A1E,
            0xFF56565E,
            0xFF0A0A0C,
            0xFF26262B,
            0xFF3A3A42,
            0xFFB6B6C2,
            0xFFECECF2,
            0xFFB8B8C0,
            0xFF6A6A74);

    /** The same frame in somebody's colours. One value, because only one thing should be coloured. */
    public PickerTheme withAccent(int accent) {
        return new PickerTheme(panel, bevelLight, bevelDark, socket, socketHover,
                accent, title, label, muted);
    }

    // -------------------------------------------------------------------------
    // Shapes
    // -------------------------------------------------------------------------

    /** A surface standing proud of the background: light along the top and left. */
    public void raised(DrawContext context, int x, int y, int width, int height) {
        surface(context, x, y, width, height, panel, bevelLight, bevelDark);
    }

    /** A hollow punched into the surface: the same edges, the other way round. */
    public void inset(DrawContext context, int x, int y, int width, int height, int fill) {
        surface(context, x, y, width, height, fill, bevelDark, bevelLight);
    }

    private void surface(DrawContext context, int x, int y, int width, int height,
                         int fill, int topLeft, int bottomRight) {
        context.fill(x, y, x + width, y + height, fill);

        // Drawn as four one-pixel bars rather than a border, so the two corners that meet the light
        // and dark edges keep the light one — which is what stops the shape reading as an outline.
        context.fill(x, y, x + width - 1, y + 1, topLeft);
        context.fill(x, y, x + 1, y + height - 1, topLeft);
        context.fill(x + 1, y + height - 1, x + width, y + height, bottomRight);
        context.fill(x + width - 1, y, x + width, y + height - 1, bottomRight);
    }

    /** A one-pixel accent frame, for the thing that is currently chosen. */
    public void mark(DrawContext context, int x, int y, int width, int height) {
        context.fill(x, y, x + width, y + 1, accent);
        context.fill(x, y + height - 1, x + width, y + height, accent);
        context.fill(x, y, x + 1, y + height, accent);
        context.fill(x + width - 1, y, x + width, y + height, accent);
    }

    /** The accent at reduced strength, for hover states that should not shout. */
    public int accentSoft() {
        return (accent & 0x00FFFFFF) | 0x60000000;
    }
}
