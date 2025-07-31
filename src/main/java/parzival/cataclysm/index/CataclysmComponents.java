package parzival.cataclysm.index;

import dev.onyxstudios.cca.api.v3.component.ComponentKey;
import dev.onyxstudios.cca.api.v3.component.ComponentRegistryV3;
import dev.onyxstudios.cca.api.v3.entity.EntityComponentFactoryRegistry;
import dev.onyxstudios.cca.api.v3.entity.EntityComponentInitializer;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.components.RoleplayComponent;

public class CataclysmComponents implements EntityComponentInitializer {

    public static final ComponentKey<RoleplayComponent> ROLEPLAY =
            ComponentRegistryV3.INSTANCE.getOrCreate(
                    new Identifier(Cataclysm.MOD_ID, "roleplay"),
                    RoleplayComponent.class
            );

    @Override
    public void registerEntityComponentFactories(EntityComponentFactoryRegistry registry) {
        registry.<RoleplayComponent>registerForPlayers(ROLEPLAY, RoleplayComponent::new);
    }
}
