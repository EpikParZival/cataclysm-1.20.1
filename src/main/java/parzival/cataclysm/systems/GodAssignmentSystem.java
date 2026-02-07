/* package parzival.cataclysm.systems;

import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.index.CataclysmComponents;
import parzival.cataclysm.components.PlayerPowerComponent;
import parzival.cataclysm.powers.gods.MischiefGodPowers;
import parzival.cataclysm.powers.gods.WarGodPowers;
import parzival.cataclysm.util.UUIDRegistry;

public class GodAssignmentSystem {

    public static void register() {
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) ->
                assignGodPowers(newPlayer)
        );

        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) ->
                assignGodPowers(newPlayer)
        );

        // Optional: also assign on first join
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) ->
                assignGodPowers(newPlayer)
        );
    }

    public static void assignGodPowers(ServerPlayerEntity player) {
        PlayerPowerComponent comp = CataclysmComponents.POWERS.get(player);
        comp.getPowers().clear(); // Remove old powers

        if (UUIDRegistry.isGodOfMischief(player.getUuid())) {
            comp.addPower(MischiefGodPowers.INVISIBILITY_TRICK.getId());
            // Add more Mischief powers here
        } else if (UUIDRegistry.isGodOfWar(player.getUuid())) {
            comp.addPower(WarGodPowers.BLADE_STORM.getId());
        }
    }
} */
