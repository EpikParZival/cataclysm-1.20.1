package parzival.cataclysm.hurling.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import parzival.cataclysm.hurling.network.HurlingRecallNetworking;

public final class HurlingRecallClientNetworking {

    private HurlingRecallClientNetworking() {
    }

    public static void sendRecallToServer() {
        ClientPlayNetworking.send(HurlingRecallNetworking.RECALL_SCYTHE, PacketByteBufs.empty());
    }

    public static void sendPinnedJumpEscapeToServer() {
        ClientPlayNetworking.send(HurlingRecallNetworking.PINNED_JUMP_ESCAPE, PacketByteBufs.empty());
    }
}
