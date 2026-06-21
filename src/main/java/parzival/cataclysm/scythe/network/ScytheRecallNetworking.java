package parzival.cataclysm.scythe.network;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.scythe.ScythePinning;
import parzival.cataclysm.scythe.entity.ThrownScytheEntity;

public final class ScytheRecallNetworking {
    public static final Identifier RECALL_SCYTHE = new Identifier(Cataclysm.MOD_ID, "recall_scythe");
    public static final Identifier PINNED_JUMP_ESCAPE = new Identifier(Cataclysm.MOD_ID, "pinned_jump_escape");

    private ScytheRecallNetworking() {
    }

    public static void registerServerReceiver() {
        ServerPlayNetworking.registerGlobalReceiver(RECALL_SCYTHE, (server, player, handler, buf, responseSender) -> {
            server.execute(() -> recallOwnedScythes(player));
        });

        ServerPlayNetworking.registerGlobalReceiver(PINNED_JUMP_ESCAPE, (server, player, handler, buf, responseSender) -> {
            server.execute(() -> ScythePinning.recordPinnedJumpEscape(player));
        });
    }

    public static boolean recallOwnedScythes(PlayerEntity player) {
        if (!(player instanceof ServerPlayerEntity serverPlayer)) {
            return false;
        }

        boolean recalledAny = false;
        Box searchBox = serverPlayer.getBoundingBox().expand(128.0D);
        for (ThrownScytheEntity scythe : serverPlayer.getWorld().getEntitiesByClass(
                ThrownScytheEntity.class,
                searchBox,
                entity -> entity.isAlive() && entity.isOwnedBy(serverPlayer)
        )) {
            if (!scythe.isRecalling()) {
                scythe.startRecall();
                recalledAny = true;
            }
        }
        return recalledAny;
    }
}
