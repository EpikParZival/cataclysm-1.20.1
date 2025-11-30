package parzival.cataclysm.events;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.entity.player.PlayerEntity;
import parzival.cataclysm.entity.ThrownScytheEntity;
import parzival.cataclysm.index.CataclysmKeybinds;

public class KeybindHandler {

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null) return;

            // Check if recall key was pressed
            if (CataclysmKeybinds.RECALL_SCYTHE.wasPressed()) {
                PlayerEntity player = client.player;

                // Recall all scythes owned by the player
                for (ThrownScytheEntity scythe : player.getWorld().getEntitiesByClass(
                        ThrownScytheEntity.class,
                        player.getBoundingBox().expand(128),
                        e -> e.getOwner() == player
                )) {
                    // Only trigger recall once per scythe
                    if (!scythe.isRecalling()) {
                        scythe.releasePinned();   // Unpin any entities
                        scythe.startRecall();     // Begin recall
                    }
                }
            }
        });
    }
}
