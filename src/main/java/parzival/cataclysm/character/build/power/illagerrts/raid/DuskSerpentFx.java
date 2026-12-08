package parzival.cataclysm.character.build.power.illagerrts.raid;

import java.util.function.Consumer;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

/** A serpent is a temporary spell, identified by caster and brood slot. No per-tick networked bones. */
public final class DuskSerpentFx {
    public static final Identifier PACKET = new Identifier("cataclysm", "dusk_serpent");
    public static final int EMERGE = 12, BITE = 24, RETRACT = 42, END = 54;
    public static final int START = 0, GRIP = 1, WITHDRAW = 2, CLEAR = 3, CONTACT = 4;

    public static void start(ServerWorld w, int ownerId, int slot, Vec3d anchor, Direction normal,
                             int targetId, Vec3d bitePoint) {
        send(w, ownerId, slot, anchor, START, buf -> {
            writePoint(buf, anchor);
            buf.writeEnumConstant(normal);
            buf.writeVarInt(targetId);
            writePoint(buf, bitePoint);
        });
    }

    /** A landed hit is visible even on an unsupported roof, where the prey cannot be buried. */
    public static void contact(ServerWorld w, int ownerId, int slot, Vec3d anchor, Vec3d point,
                               Vec3d offsetFromFeet, boolean buried) {
        send(w, ownerId, slot, anchor, CONTACT, buf -> {
            writePoint(buf, point);
            buf.writeFloat((float) offsetFromFeet.x);
            buf.writeFloat((float) offsetFromFeet.y);
            buf.writeFloat((float) offsetFromFeet.z);
            buf.writeBoolean(buried);
        });
    }

    public static void retract(ServerWorld w, int ownerId, int slot, Vec3d anchor) {
        send(w, ownerId, slot, anchor, WITHDRAW, buf -> {});
    }

    public static void clear(ServerWorld w, int ownerId, Vec3d origin) {
        send(w, ownerId, 0, origin, CLEAR, buf -> {});
    }

    private static void send(ServerWorld w, int owner, int slot, Vec3d origin, int op,
                             Consumer<PacketByteBuf> payload) {
        for (var player : w.getPlayers()) {
            if (player.networkHandler == null || player.squaredDistanceTo(origin) > 80 * 80
                    || !ServerPlayNetworking.canSend(player, PACKET)) continue;
            var buf = PacketByteBufs.create();
            buf.writeByte(op);
            buf.writeVarInt(owner);
            buf.writeVarInt(slot);
            buf.writeLong(w.getTime());
            payload.accept(buf);
            ServerPlayNetworking.send(player, PACKET, buf);
        }
    }

    private static void writePoint(PacketByteBuf buf, Vec3d v) {
        buf.writeDouble(v.x);
        buf.writeDouble(v.y);
        buf.writeDouble(v.z);
    }

    private DuskSerpentFx() {}
}
