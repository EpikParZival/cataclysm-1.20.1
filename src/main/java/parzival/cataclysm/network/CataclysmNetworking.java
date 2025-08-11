package parzival.cataclysm.network;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import team.lodestar.lodestone.handlers.ScreenshakeHandler;
import team.lodestar.lodestone.systems.screenshake.ScreenshakeInstance;

public class CataclysmNetworking {
    public static final Identifier SCREEN_SHAKE_PACKET_ID =
            new Identifier("cataclysm", "screenshake");

    public static void sendScreenShakePacketToPlayers(ServerWorld world, BlockPos pos, int duration) {
        var players = world.getPlayers(player ->
                player.getPos().isInRange(Vec3d.ofCenter(pos), 50));

        for (var player : players) {
            PacketByteBuf buf = PacketByteBufs.create();
            buf.writeInt(duration);
            ServerPlayNetworking.send(player, SCREEN_SHAKE_PACKET_ID, buf);
        }
    }
}
