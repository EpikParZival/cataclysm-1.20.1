package parzival.cataclysm.character.build.power.illagerrts.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.mob.RavagerEntity;
import net.minecraft.network.PacketByteBuf;
import parzival.cataclysm.character.build.power.illagerrts.ability.RavagerMountControl;
import parzival.cataclysm.character.build.power.illagerrts.ability.RavagerRiding;

public final class RavagerRidingClient {
    private static RavagerEntity previousMount;
    private static boolean waitForUseRelease;

    private RavagerRidingClient() {}

    public static void register() {
        var chargeKey = net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.registerKeyBinding(
                new net.minecraft.client.option.KeyBinding("key.cataclysm.ravager_charge",
                        org.lwjgl.glfw.GLFW.GLFW_KEY_V, "category.cataclysm.rts"));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            RavagerShockwave.tick(client);
            while (chargeKey.wasPressed()) consumeClick(client, RavagerRiding.CHARGE);
            RavagerEntity mount = isRiding(client) ? (RavagerEntity) client.player.getVehicle() : null;
            if (mount != previousMount) {
                previousMount = mount;
                // Holding the right-click used to mount must not immediately trigger a roar.
                waitForUseRelease = mount != null && client.options.useKey.isPressed();
            }
            if (!client.options.useKey.isPressed()) waitForUseRelease = false;
        });
        ClientPlayNetworking.registerGlobalReceiver(RavagerRiding.ROAR_ANIMATION_PACKET,
                (client, handler, buf, sender) -> {
                    int entityId = buf.readVarInt();
                    float radius=buf.readableBytes()>=4?buf.readFloat():10;
                    boolean chargeWindup=buf.isReadable()?buf.readBoolean():radius<4;
                    client.execute(() -> {
                        if (client.world != null && client.world.getEntityById(entityId) instanceof RavagerEntity ravager) {
                            ((RavagerMountControl) ravager).cataclysm$animateRoar();
                            if(chargeWindup) RavagerShockwave.start(client.world,ravager.getPos(),radius);
                            else BeastTamerVisuals.startBellow(ravager,radius);
                        }
                    });
                });
    }

    public static boolean isRiding(MinecraftClient client) {
        return client.player != null && client.player.getVehicle() instanceof RavagerEntity ravager
                && RavagerRiding.getRider(ravager) == client.player;
    }

    /** True consumes the vanilla click, so it cannot mine, place, use items or hit the mount. */
    public static boolean consumeClick(MinecraftClient client, byte action) {
        if (!isRiding(client)) return false;
        if (client.currentScreen != null || !client.isWindowFocused()
                || (action == RavagerRiding.ROAR && waitForUseRelease)
                || !ClientPlayNetworking.canSend(RavagerRiding.ACTION_PACKET)) return true;
        PacketByteBuf packet = PacketByteBufs.create();
        packet.writeByte(action);
        ClientPlayNetworking.send(RavagerRiding.ACTION_PACKET, packet);
        return true;
    }
}
