package parzival.cataclysm.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import parzival.cataclysm.network.CataclysmNetworking;
import team.lodestar.lodestone.handlers.ScreenshakeHandler;
import team.lodestar.lodestone.systems.screenshake.ScreenshakeInstance;

public class ClientNetworking {

    public static void registerClientReceivers() {
        ClientPlayNetworking.registerGlobalReceiver(CataclysmNetworking.SCREEN_SHAKE_PACKET_ID,
                (client, handler, buf, responseSender) -> {
                    int duration = buf.readInt();
                    client.execute(() -> {
                        ScreenshakeInstance instance = new ScreenshakeInstance(duration);
                        ScreenshakeHandler.INSTANCES.add(instance);
                    });
                });
    }
}
