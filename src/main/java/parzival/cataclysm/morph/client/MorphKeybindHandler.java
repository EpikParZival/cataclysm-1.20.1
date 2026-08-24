package parzival.cataclysm.morph.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;
import parzival.cataclysm.morph.MorphNetworking;

/**
 * The key that fires a morph's activated trait.
 *
 * <p>It needs to be its own binding rather than a modifier on an existing one: sneak was the obvious
 * free candidate and is unusable, because half the forms that would want an activated trait fly, and
 * sneak is descend. Players can rebind it in the vanilla controls screen, so the default only has to
 * avoid colliding with something common.</p>
 *
 * <p><b>Moved from X to V</b> when the hotbar-power keys took X and Z. This one belongs to the
 * <em>form</em> — what it does depends on being a creeper — while X belongs to the <em>power</em>
 * and means the same thing whether or not you are morphed. Sharing a key between the two would make
 * its meaning depend on state the player cannot see.</p>
 */
public final class MorphKeybindHandler {

    private static final String CATEGORY = "key.categories.cataclysm";

    private static KeyBinding activateKey;

    private MorphKeybindHandler() {}

    public static void register() {
        activateKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.cataclysm.morph_activate",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_V,
                CATEGORY));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null) return;

            // Drained in a loop rather than read once: wasPressed() reports queued presses, so a
            // press that landed between ticks would otherwise be swallowed.
            while (activateKey.wasPressed()) {
                ClientPlayNetworking.send(MorphNetworking.MORPH_TRAIT_ACTIVATE, PacketByteBufs.empty());
            }
        });
    }
}
