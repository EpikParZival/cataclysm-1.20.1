package parzival.cataclysm.character.build.domain.overlay.vampire.threshold;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.World;
import parzival.cataclysm.Cataclysm;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * The curse as <b>solid things</b>, on both sides — so the client never shows a way in the server then takes
 * back.
 *
 * <p>Without this the server was the only one who knew: the client opened the door, broke the wall, fell into
 * the courtyard, and a moment later the server put it all back — a flicker, and a vampire snapped back through
 * the air. Now the server sends Scott's client the homes that bar him ({@link #send}), and both sides use them
 * the same way:</p>
 * <ul>
 *   <li><b>Collision</b> ({@code EntityThresholdBarrierMixin}). Each home's footprint is a solid column up to
 *       where the forbidden space ends, and each open threshold a solid doorway. He stops at an open door,
 *       and lands on — walks on — the air over a courtyard, rather than falling in and being put back.</li>
 *   <li><b>No predictions</b> ({@code ClientThresholds}, {@code BlockItemThresholdMixin}). His client does not
 *       swing a barred door open, start breaking a protected block, or place a block inside.</li>
 * </ul>
 *
 * <p>A shape the player already overlaps is left out, so someone who is inside — logged in there, invitation
 * revoked while visiting — can still move; the server puts him out as before.</p>
 */
public final class ThresholdBarriers {

    public static final Identifier PACKET = Cataclysm.id("threshold_barriers");

    private static Function<ServerPlayerEntity, List<Dwelling>> serverHomes = player -> List.of();
    private static volatile Function<PlayerEntity, List<Dwelling>> clientHomes = player -> List.of();

    private ThresholdBarriers() {
    }

    public static void setServerHomes(Function<ServerPlayerEntity, List<Dwelling>> homes) {
        serverHomes = homes;
    }

    /** Installed by the client entrypoint; answers only for the local player. */
    public static void setClientHomes(Function<PlayerEntity, List<Dwelling>> homes) {
        clientHomes = homes;
    }

    /** The homes that bar this player, on whichever side it lives. Empty for everyone but Scott. */
    public static List<Dwelling> homesFor(PlayerEntity player) {
        return player instanceof ServerPlayerEntity serverPlayer ? serverHomes.apply(serverPlayer) : clientHomes.apply(player);
    }

    /**
     * Solid boxes for every barred space the movement from {@code current} through {@code swept} could touch:
     * footprint columns up to their barrier, and thresholds that stand open.
     */
    public static List<VoxelShape> shapes(World world, List<Dwelling> homes, Box current, Box swept) {
        List<VoxelShape> shapes = null;
        int minX = MathHelper.floor(swept.minX);
        int maxX = MathHelper.floor(swept.maxX);
        int minZ = MathHelper.floor(swept.minZ);
        int maxZ = MathHelper.floor(swept.maxZ);

        for (Dwelling home : homes) {
            if (!home.bounds().intersects(swept)) continue;

            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    int barrier = home.barrierAt(x, z);
                    if (barrier == Integer.MIN_VALUE) continue;
                    shapes = add(shapes, new Box(x, home.minY(), z, x + 1, barrier, z + 1), current, swept);
                }
            }

            if (!home.cellsBar()) continue;
            for (long threshold : home.thresholds()) {
                int x = BlockPos.unpackLongX(threshold);
                int z = BlockPos.unpackLongZ(threshold);
                if (x < minX || x > maxX || z < minZ || z > maxZ) continue;

                BlockPos pos = BlockPos.fromLong(threshold);
                if (!DwellingScanner.isOpen(world.getBlockState(pos))) continue;  // a shut door is solid already
                int y = pos.getY();
                shapes = add(shapes, new Box(x, y, z, x + 1, y + home.thresholdHeight(threshold), z + 1), current, swept);
            }
        }
        return shapes == null ? List.of() : shapes;
    }

    private static List<VoxelShape> add(List<VoxelShape> shapes, Box cell, Box current, Box swept) {
        if (!cell.intersects(swept) || cell.intersects(current)) return shapes;
        if (shapes == null) shapes = new ArrayList<>(4);
        shapes.add(VoxelShapes.cuboid(cell));
        return shapes;
    }

    /** Whether breaking or building at this block would be breaking into, or building inside, one of these homes. */
    public static boolean covers(List<Dwelling> homes, BlockPos pos) {
        for (Dwelling home : homes) {
            if (home.coversBlock(pos)) return true;
        }
        return false;
    }

    /** The home a threshold keeps this player out of, among these, or null. */
    public static Dwelling barredBy(List<Dwelling> homes, BlockPos clicked, BlockState state) {
        long key = DwellingScanner.normalize(clicked, state).asLong();
        for (Dwelling home : homes) {
            if (home.thresholds().contains(key)) return home;
        }
        return null;
    }

    // -------------------------------------------------------------------------
    // The packet
    // -------------------------------------------------------------------------

    public static void send(ServerPlayerEntity player, RegistryKey<World> world, List<Dwelling> homes) {
        if (!ServerPlayNetworking.canSend(player, PACKET)) return;

        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeIdentifier(world.getValue());
        buf.writeVarInt(homes.size());
        for (Dwelling home : homes) {
            home.write(buf);
        }
        ServerPlayNetworking.send(player, PACKET, buf);
    }
}
