/* package parzival.cataclysm.powers;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.components.PlayerPowerComponent;
import parzival.cataclysm.index.CataclysmComponents;
import parzival.cataclysm.powers.gods.MischiefGodPowers;

public class PowerEvents {

    public static void register() {
        ServerTickEvents.START_SERVER_TICK.register(server -> {
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                PlayerPowerComponent comp = CataclysmComponents.POWERS.get(player);

                if (comp.hasPower(MischiefGodPowers.INVISIBILITY_TRICK.getId())) {
                    // Example: Activate when sneaking every 10 seconds
                    if (player.isSneaking() && player.age % 200 == 0) {
                        MischiefGodPowers.INVISIBILITY_TRICK.activate(player.getServerWorld(), player);
                    }
                }
            }
        });
    }
} */
