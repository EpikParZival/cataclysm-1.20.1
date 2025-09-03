package parzival.cataclysm.index;

import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

public class CataclysmKeybinds {

    public static KeyBinding RECALL_SCYTHE;

    public static void registerKeybinds() {
        RECALL_SCYTHE = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.cataclysm.recall_scythe", // translation key
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_GRAVE_ACCENT,    // ` key
                "category.cataclysm"
        ));
    }
}
