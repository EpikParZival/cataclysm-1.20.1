package parzival.cataclysm.character.build.power.telekinesis;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import parzival.cataclysm.Cataclysm;

/** Telekinesis's entity: a block lifted out of the world ({@link LiftedBlockEntity}), sent every tick, as it is steered every tick. */
public final class TelekinesisEntities {

    public static final EntityType<LiftedBlockEntity> LIFTED_BLOCK = Registry.register(Registries.ENTITY_TYPE, Cataclysm.id("lifted_block"),
            FabricEntityTypeBuilder.<LiftedBlockEntity>create(SpawnGroup.MISC, LiftedBlockEntity::new)
                    .dimensions(EntityDimensions.fixed(0.98F, 0.98F))
                    .trackRangeBlocks(80)
                    .trackedUpdateRate(1)
                    .forceTrackedVelocityUpdates(true)
                    .build());

    private TelekinesisEntities() {
    }

    /** Loads the class, which registers it. */
    public static void register() {
    }
}
