package parzival.cataclysm.character.build.power.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import parzival.cataclysm.character.build.domain.overlay.chaosgod.ChaosMorph;
import parzival.cataclysm.character.build.power.morphing.ShapeshiftAbility;
import parzival.cataclysm.character.build.power.PowerNetworking;
import parzival.cataclysm.character.build.power.morphing.client.screen.FormCatalog;
import parzival.cataclysm.character.build.power.morphing.client.screen.FormPickerScreen;

/**
 * The power keys, and the menus the server opens through them.
 *
 * <h2>Both keys are ours, and the spell is a second door onto the first</h2>
 * <p>Spell Engine hands the first spell on the bar to the <b>use key</b> and advertises that on the
 * icon. On a power slot that is the wrong key twice over: it takes right-click away from whatever
 * item is in the slot, and it only exists while the spell bar is up. So {@code X} drives the
 * primary directly, through our own packet, and works whether or not Spell Engine is showing
 * anything. Casting the spell reaches the same {@code onPrimary}, so the icon stays honest.</p>
 *
 * <p>{@code Z} drives the secondary — the action Spell Engine has no concept of, because it is not
 * a cast. Choosing a form is opening a menu; giving it a spell would give it a cooldown.</p>
 *
 * <p>Both default to keys vanilla leaves free and both are rebindable. {@code X} used to be the
 * morph-trait key; that moved to {@code V} rather than being shared, because what {@code X} does
 * must not depend on whether you are currently wearing a costume.</p>
 *
 * <p>The keys fire regardless of what is in the selected slot — a power is not an item, and holding
 * a sword should not silence one.</p>
 */
public final class PowerKeybindHandler {

    private static final String CATEGORY = "key.categories.cataclysm";

    private static KeyBinding primaryKey;
    private static KeyBinding secondaryKey;

    /** Whether the primary was down last tick, and how many ticks it has been down for. */
    private static boolean primaryDown;
    private static int primaryTicks;
    private static boolean secondaryDown;
    private static int secondaryTicks;

    private PowerKeybindHandler() {}

    public static void register() {
        primaryKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.cataclysm.power_primary",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_X,
                CATEGORY));

        secondaryKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.cataclysm.power_secondary",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_Z,
                CATEGORY));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null) return;

            // Drained in a loop rather than read once: wasPressed() reports queued presses, so a
            // press that landed between ticks would otherwise be swallowed.
            // Always ours. Rebinding the spell's hotbar slot away from right-click succeeds in
            // freeing that button, but Spell Engine then never fires the slot either — its input
            // pipeline groups slots by the key category they came from, and a slot carrying a
            // foreign keybinding falls outside every group it handles. So the binding change is
            // used for what it reliably does (stop right-click owning the power) and the firing
            // stays here, where it has always worked. The cast's sound and cooldown are reproduced
            // server-side in ShapeshiftAbility instead of being inherited from Spell Engine.
            // The primary fires on RELEASE, because how long it was held is the length of the
            // transformation it asks for. Both signals are needed and neither is enough alone:
            // isPressed says whether the key is down now, which is the only way to time a hold, and
            // wasPressed reports presses that queued between ticks — a tap that goes down and up
            // inside one tick is invisible to isPressed and would otherwise never fire at all.
            boolean down = primaryKey.isPressed();
            int queued = 0;
            while (primaryKey.wasPressed()) {
                queued++;
            }

            if (down) {
                if (primaryDown) {
                    primaryTicks++;
                } else {
                    primaryDown = true;
                    primaryTicks = 0;
                    // For a power that acts while held; the release below still says how long.
                    send(PowerNetworking.BUTTON_PRIMARY_DOWN, 0);
                }
            } else if (primaryDown) {
                primaryDown = false;
                send(PowerNetworking.BUTTON_PRIMARY, primaryTicks);
            } else if (queued > 0) {
                // Down and up again inside a single tick: the shortest hold there is.
                send(PowerNetworking.BUTTON_PRIMARY, 0);
            }

            // A fresh press only. Held down, the key repeats, and wasPressed() counts every repeat: held on
            // after the stun blast that started a clash, Z broke it straight off again (2026-10-20). A tap
            // inside one tick is still a press: it was not down last tick.
            int secondaryQueued = 0;
            while (secondaryKey.wasPressed()) {
                secondaryQueued++;
            }
            if (secondaryQueued > 0 && !secondaryDown) {
                send(PowerNetworking.BUTTON_SECONDARY, 0);
            }

            // The second key's release too, for a power held on it. A press and release inside one
            // tick is seen only as a press, so it is released straight away.
            if (secondaryKey.isPressed()) {
                if (secondaryDown) {
                    secondaryTicks++;
                } else {
                    secondaryDown = true;
                    secondaryTicks = 0;
                }
            } else if (secondaryDown || secondaryQueued > 0) {
                secondaryDown = false;
                send(PowerNetworking.BUTTON_SECONDARY_UP, secondaryTicks);
                secondaryTicks = 0;
            }
        });

        PowerMenus.register(ShapeshiftAbility.FORM_PICKER, FormPickerScreen::fromPayload);
        PowerMenus.register(ChaosMorph.PICKER,
                FormPickerScreen::chaosFromPayload);

        ClientPlayNetworking.registerGlobalReceiver(PowerNetworking.POWER_MENU,
                (client, handler, buf, responseSender) -> {
                    // Read on the network thread, in full: the buffer is released the moment this
                    // returns, so the payload cannot be carried into client.execute unparsed.
                    Identifier menu = buf.readIdentifier();
                    Screen screen = PowerMenus.build(menu, buf);
                    if (screen == null) return;

                    client.execute(() -> client.setScreen(screen));
                });

        // Preview entities belong to the world they were made in; a cached one pointing at an
        // unloaded ClientWorld lights and shadows itself against a world that is gone.
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> FormCatalog.clear());
    }

    /** The key that fires a power's primary action. Read by the spell-hotbar key hint. */
    public static KeyBinding primary() {
        return primaryKey;
    }

    /** The key that fires a power's secondary action. */
    public static KeyBinding secondary() {
        return secondaryKey;
    }

    /** Sends one key event for the power on the selected slot. Also used for right-click (Sorcery). */
    public static void send(byte button, int heldTicks) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeByte(button);
        buf.writeVarInt(Math.max(0, heldTicks));
        ClientPlayNetworking.send(PowerNetworking.POWER_USE, buf);
    }
}
