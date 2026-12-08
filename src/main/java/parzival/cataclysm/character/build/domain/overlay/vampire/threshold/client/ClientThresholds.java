package parzival.cataclysm.character.build.domain.overlay.vampire.threshold.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.character.build.domain.overlay.vampire.threshold.Dwelling;
import parzival.cataclysm.character.build.domain.overlay.vampire.threshold.DwellingScanner;
import parzival.cataclysm.character.build.domain.overlay.vampire.threshold.ThresholdBarriers;

import java.util.ArrayList;
import java.util.List;

/**
 * Scott's client's copy of the homes that bar him — so it stops predicting ways in.
 *
 * <p>Vanilla's client acts first and lets the server correct it: the door swings open, the wall block vanishes,
 * the player falls into the courtyard, and a moment later all of it snaps back. Knowing the homes, the client
 * does not start any of that:</p>
 * <ul>
 *   <li><b>A barred door</b> is not swung open here. The click still goes to the server (the callback answers
 *       {@code SUCCESS}, which Fabric turns into "send it, do nothing locally"), so the server still slams it,
 *       knocks and offers to ask.</li>
 *   <li><b>A protected block</b> is not even started on ({@code FAIL}: no packet, no crack, no flicker).</li>
 *   <li><b>Movement</b> meets the homes as solid shapes — {@link ThresholdBarriers}.</li>
 * </ul>
 *
 * <p>Empty for everyone who is not Scott: the server sends nothing else, and an empty list on the way out.</p>
 */
public final class ClientThresholds {

    private static final long MESSAGE_INTERVAL_MILLIS = 1500L;

    private static volatile List<Dwelling> homes = List.of();
    @Nullable
    private static volatile RegistryKey<World> homesWorld;
    private static long nextMessageMillis;

    private ClientThresholds() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(ThresholdBarriers.PACKET, (client, handler, buf, responseSender) -> {
            // Decoded on the network thread; the buffer does not survive this callback.
            Identifier worldId = buf.readIdentifier();
            int count = buf.readVarInt();
            List<Dwelling> received = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                received.add(Dwelling.read(buf));
            }
            RegistryKey<World> world = RegistryKey.of(RegistryKeys.WORLD, worldId);
            client.execute(() -> {
                homesWorld = world;
                homes = List.copyOf(received);
            });
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            homes = List.of();
            homesWorld = null;
        });

        ThresholdBarriers.setClientHomes(ClientThresholds::homesFor);
        UseBlockCallback.EVENT.register(ClientThresholds::onUseBlock);
        AttackBlockCallback.EVENT.register(ClientThresholds::onAttackBlock);
    }

    /** The homes that bar the local player in the world it is in; empty for anyone else. */
    private static List<Dwelling> homesFor(PlayerEntity player) {
        List<Dwelling> current = homes;
        if (current.isEmpty() || !player.isMainPlayer()) return List.of();
        return player.getWorld().getRegistryKey().equals(homesWorld) ? current : List.of();
    }

    private static ActionResult onUseBlock(PlayerEntity player, World world, Hand hand, BlockHitResult hit) {
        if (!world.isClient()) return ActionResult.PASS;
        List<Dwelling> barring = homesFor(player);
        if (barring.isEmpty()) return ActionResult.PASS;

        BlockState state = world.getBlockState(hit.getBlockPos());
        if (!DwellingScanner.isThreshold(state)) return ActionResult.PASS;
        // Sneaking with something in hand uses the item against the door and never opens it.
        if (player.shouldCancelInteraction()
                && !(player.getMainHandStack().isEmpty() && player.getOffHandStack().isEmpty())) {
            return ActionResult.PASS;
        }
        return ThresholdBarriers.barredBy(barring, hit.getBlockPos(), state) != null
                ? ActionResult.SUCCESS
                : ActionResult.PASS;
    }

    private static ActionResult onAttackBlock(PlayerEntity player, World world, Hand hand, BlockPos pos, Direction direction) {
        if (!world.isClient()) return ActionResult.PASS;
        List<Dwelling> barring = homesFor(player);
        if (barring.isEmpty()) return ActionResult.PASS;

        BlockState state = world.getBlockState(pos);
        boolean protectedBlock = ThresholdBarriers.covers(barring, pos)
                || (DwellingScanner.isThreshold(state) && ThresholdBarriers.barredBy(barring, pos, state) != null);
        if (!protectedBlock) return ActionResult.PASS;

        // Held attack asks every tick; say it once in a while, not every tick.
        long now = System.currentTimeMillis();
        if (now >= nextMessageMillis) {
            nextMessageMillis = now + MESSAGE_INTERVAL_MILLIS;
            player.sendMessage(Text.literal("This home is not yours to break into.").formatted(Formatting.DARK_RED), true);
        }
        return ActionResult.FAIL;
    }
}
