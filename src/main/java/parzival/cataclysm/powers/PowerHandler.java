/* package parzival.cataclysm.powers;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.world.ServerWorld;
import parzival.cataclysm.index.CataclysmComponents;
import parzival.cataclysm.components.PlayerPowerComponent;

public class PowerHandler {

    public static void tickPowers(ServerWorld world, PlayerEntity player) {
        PlayerPowerComponent comp = CataclysmComponents.POWERS.get(player);
        for (String id : comp.getPowers()) {
            GodPower power = PowerRegistry.get(id);
            if (power != null) power.tick(player);
        }
    }

    public static void activatePower(ServerWorld world, PlayerEntity player, String id) {
        GodPower power = PowerRegistry.get(id);
        if (power != null) power.activate(world, player);
    }
} */
