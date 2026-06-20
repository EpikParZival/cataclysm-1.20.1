package parzival.cataclysm.scythe.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import parzival.cataclysm.scythe.network.ScytheRecallNetworking;

public final class ScytheRecallClientNetworking {

    private ScytheRecallClientNetworking() {
    }

    public static void sendRecallToServer() {
        ClientPlayNetworking.send(ScytheRecallNetworking.RECALL_SCYTHE, PacketByteBufs.empty());
    }

    public static void sendPinnedJumpEscapeToServer() {
        ClientPlayNetworking.send(ScytheRecallNetworking.PINNED_JUMP_ESCAPE, PacketByteBufs.empty());
    }
}
