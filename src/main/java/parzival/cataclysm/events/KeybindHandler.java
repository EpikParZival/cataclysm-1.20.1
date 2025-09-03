package parzival.cataclysm.events;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.entity.player.PlayerEntity;
import parzival.cataclysm.entity.ThrownScytheEntity;
import parzival.cataclysm.index.CataclysmKeybinds;

public class KeybindHandler {

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (CataclysmKeybinds.RECALL_SCYTHE.wasPressed()) {
                PlayerEntity player = client.player;
                if (player == null) continue;

                // Recall all scythes owned by the player
                for (ThrownScytheEntity scythe : player.getWorld().getEntitiesByClass(
                        ThrownScytheEntity.class,
                        player.getBoundingBox().expand(128),
                        e -> e.getOwner() == player
                )) {
                    // First unpin any entities
                    if (scythe.hasPinnedEntities()) {
                        scythe.releasePinned();
                    }

                    // Force recall
                    scythe.startRecall();
                }
            }
        });
    }
}
