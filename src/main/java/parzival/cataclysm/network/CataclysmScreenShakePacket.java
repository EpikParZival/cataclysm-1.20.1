package parzival.cataclysm.network;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

public final class CataclysmScreenShakePacket {

    private CataclysmScreenShakePacket() {}

    public static final Identifier ID = new Identifier("cataclysm", "screen_shake");

    public static void send(ServerWorld world, BlockPos center, float radius, float strength, int durationTicks) {
        int seed = world.getRandom().nextInt();

        for (ServerPlayerEntity player : PlayerLookup.around(world, Vec3d.ofCenter(center), radius + 64.0)) {
            PacketByteBuf buf = PacketByteBufs.create();
            buf.writeLong(center.asLong());
            buf.writeFloat(radius);
            buf.writeFloat(strength);
            buf.writeVarInt(durationTicks);
            buf.writeInt(seed);

            ServerPlayNetworking.send(player, ID, buf);
        }
    }
}
