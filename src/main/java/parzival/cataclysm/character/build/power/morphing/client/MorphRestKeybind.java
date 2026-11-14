package parzival.cataclysm.character.build.power.morphing.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.network.PacketByteBuf;
import org.lwjgl.glfw.GLFW;
import parzival.cataclysm.character.build.power.morphing.MorphNetworking;

/**
 * Hold alt to lie down — <b>without taking alt away from anything else.</b>
 *
 * <h2>Why this does not simply bind alt</h2>
 * <p>Vanilla's key system keeps <b>one binding per key</b>: {@code KeyBinding.KEY_TO_BINDINGS} is a map
 * from key to a single binding, so registering a second thing on left alt does not give you two things
 * on left alt — it gives you whichever was registered last, silently. Binding alt here therefore broke
 * the crawl mod, which is on the same key and is meant to be: lying down and crawling are one gesture.</p>
 *
 * <p>So the physical key is read directly and no binding claims it. The crawl mod keeps its binding,
 * this reads the same hardware state beside it, and both happen. Nothing is stolen because nothing is
 * registered.</p>
 *
 * <h2>Still rebindable, just not by default</h2>
 * <p>A binding is registered anyway, <em>unbound</em>. It is in the controls screen for anybody who
 * wants lying down somewhere other than alt, and while it is unbound it is in nobody's way. Either the
 * raw key or the binding will do.</p>
 *
 * <p>Only the changes are sent: the key is polled every tick, and a held key would otherwise be twenty
 * packets a second saying the same thing.</p>
 */
public final class MorphRestKeybind {

    private static final String CATEGORY = "key.categories.cataclysm";

    private static KeyBinding layKey;
    private static boolean lying;

    private MorphRestKeybind() {}

    public static void register() {
        layKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.cataclysm.morph_lay",
                InputUtil.Type.KEYSYM,
                InputUtil.UNKNOWN_KEY.getCode(),
                CATEGORY));

        ClientTickEvents.END_CLIENT_TICK.register(MorphRestKeybind::tick);
    }

    private static void tick(MinecraftClient client) {
        if (client.player == null) {
            lying = false;
            return;
        }

        boolean held = client.currentScreen == null && isHeld(client);
        if (held == lying) return;

        lying = held;
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeBoolean(held);
        ClientPlayNetworking.send(MorphNetworking.MORPH_LAY, buf);
    }

    private static boolean isHeld(MinecraftClient client) {
        // The hardware key, read beside whoever owns the binding rather than instead of them.
        if (InputUtil.isKeyPressed(client.getWindow().getHandle(), GLFW.GLFW_KEY_LEFT_ALT)) {
            return true;
        }

        return layKey != null && !layKey.isUnbound() && layKey.isPressed();
    }
}
