package parzival.cataclysm.power;

import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.components.PlayerPowerComponent;
import parzival.cataclysm.index.CataclysmComponents;

import java.util.HashSet;
import java.util.Set;

public final class PowerAssignmentSystem {
    private PowerAssignmentSystem() {
    }

    public static void register() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> assignPowers(handler.player));
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> assignPowers(newPlayer));
    }

    public static void assignPowers(ServerPlayerEntity player) {
        PlayerPowerComponent component = CataclysmComponents.POWERS.get(player);
        Set<String> previousPowers = new HashSet<>(component.getPowers());
        Set<String> newPowers = PowerBearerRegistry.getPowers(player.getUuid());

        for (String previousPowerId : previousPowers) {
            if (!newPowers.contains(previousPowerId)) {
                Power previousPower = PowerRegistry.get(previousPowerId);
                if (previousPower != null) {
                    previousPower.onRemoved(player);
                }
            }
        }

        component.getPowers().clear();

        for (String powerId : newPowers) {
            component.addPower(powerId);

            if (!previousPowers.contains(powerId)) {
                Power power = PowerRegistry.get(powerId);
                if (power != null) {
                    power.onAssigned(player);
                }
            }
        }
    }
}