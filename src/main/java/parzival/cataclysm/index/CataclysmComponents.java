package parzival.cataclysm.index;

import dev.onyxstudios.cca.api.v3.component.ComponentKey;
import dev.onyxstudios.cca.api.v3.component.ComponentRegistryV3;
import dev.onyxstudios.cca.api.v3.entity.EntityComponentFactoryRegistry;
import dev.onyxstudios.cca.api.v3.entity.EntityComponentInitializer;
import dev.onyxstudios.cca.api.v3.entity.RespawnCopyStrategy;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import parzival.cataclysm.components.PlayerPowerComponent;
import parzival.cataclysm.components.PlayerPowerComponentImpl;

public class CataclysmComponents implements EntityComponentInitializer {

    public static final ComponentKey<PlayerPowerComponent> POWERS =
            ComponentRegistryV3.INSTANCE.getOrCreate(
                    new Identifier("cataclysm", "powers"),
                    PlayerPowerComponent.class
            );

    @Override
    public void registerEntityComponentFactories(EntityComponentFactoryRegistry registry) {
        registry.registerForPlayers(
                POWERS,
                player -> new PlayerPowerComponentImpl(),
                RespawnCopyStrategy.ALWAYS_COPY
        );
    }
}
