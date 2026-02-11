package parzival.cataclysm.index;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.entity.*;
import parzival.cataclysm.entity.cataclysmentity.CataclysmEntity;
import parzival.cataclysm.entity.cataclysmentity.type.DefaultCataclysmEntity;

public class CataclysmEntities {

    public static final EntityType<SpearOfDivinityEntity> SPEAR_OF_DIVINITY_ENTITY = Registry.register(
            Registries.ENTITY_TYPE,
            new Identifier(Cataclysm.MOD_ID, "spear_of_divinity_entity"),
            FabricEntityTypeBuilder.<SpearOfDivinityEntity>create(SpawnGroup.MISC, SpearOfDivinityEntity::new)
                    .dimensions(EntityDimensions.fixed(1.5f, 0.5f)) // Adjust size if needed
                    .trackRangeBlocks(64)
                    .trackedUpdateRate(10)
                    .build()
    );

    public static final EntityType<ThrownScytheEntity> THROWN_SCYTHE = Registry.register(
            Registries.ENTITY_TYPE,
            new Identifier("cataclysm", "thrown_scythe"),
            EntityType.Builder.<ThrownScytheEntity>create(ThrownScytheEntity::new, SpawnGroup.MISC)
                    .setDimensions(0.5f, 0.5f)
                    .maxTrackingRange(4)
                    .trackingTickInterval(10)
                    .build("thrown_scythe")
    );
   public static final EntityType<CataclysmEntity> CATACLYSM_ENTITY =
            Registry.register(
                    Registries.ENTITY_TYPE,
                    Cataclysm.id("cataclysm_entity"),
                    FabricEntityTypeBuilder.create(SpawnGroup.MISC, (EntityType<CataclysmEntity> type, World world) -> new CataclysmEntity(type, world, CataclysmBlocks.DEFAULT_CATACLYSM_BLOCK.getDefaultState()))
                            .dimensions(EntityType.TNT.getDimensions())
                            .trackRangeBlocks(64)
                            .trackedUpdateRate(10)
                            .build()
            );

    public static final EntityType<DefaultCataclysmEntity> DEFAULT_CATACLYSM_ENTITY =
            Registry.register(
                    Registries.ENTITY_TYPE,
                    Cataclysm.id("default_cataclysm_entity"),
                    FabricEntityTypeBuilder.create(SpawnGroup.MISC, DefaultCataclysmEntity::new)
                            .dimensions(EntityType.TNT.getDimensions())
                            .trackRangeBlocks(64)
                            .trackedUpdateRate(10)
                            .build()
            );

    public static final EntityType<FallingSpinningBlockEntity> FALLING_SPINNING_BLOCK = Registry.register(
            Registries.ENTITY_TYPE,
            new Identifier("cataclysm", "falling_spinning_block"),
            FabricEntityTypeBuilder.<FallingSpinningBlockEntity>create(SpawnGroup.MISC, FallingSpinningBlockEntity::new)
                    .dimensions(EntityDimensions.fixed(1.0f, 1.0f)) // block size
                    .trackRangeBlocks(255)
                    .trackedUpdateRate(10)
                    .build()
    );

/*    public static final EntityType<EarthCataclysmEntity> EARTH_CATACLYSM_ENTITY =
            Registry.register(
                    Registries.ENTITY_TYPE,
                    Cataclysm.id("earth_cataclysm_entity"),
                    FabricEntityTypeBuilder.create(SpawnGroup.MISC, EarthCataclysmEntity::new)
                            .dimensions(EntityType.TNT.getDimensions())
                            .trackRangeBlocks(255)
                            .trackedUpdateRate(10)
                            .build()
            ); */

    public static void register() {
        // This method can be called in your mod initializer to ensure class is loaded
    }
}
