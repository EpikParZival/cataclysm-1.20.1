package parzival.cataclysm.index;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.entity.*;
import parzival.cataclysm.entity.cataclysmentity.CataclysmEntity;
import parzival.cataclysm.entity.cataclysmentity.type.DefaultCataclysmEntity;
import parzival.cataclysm.hurling.entity.HurledWeaponEntity;

public class CataclysmEntities {

    // The scythe flies a curved, steered path, so unlike straight-flying
    // vanilla projectiles it needs per-tick position AND velocity sync:
    // with sparse updates the client extrapolates a straight line and every
    // correction packet visibly snaps the scythe sideways.
    public static final EntityType<HurledWeaponEntity> HURLED_WEAPON = Registry.register(
            Registries.ENTITY_TYPE,
            new Identifier(Cataclysm.MOD_ID, "hurled_weapon"),
            FabricEntityTypeBuilder.<HurledWeaponEntity>create(SpawnGroup.MISC, HurledWeaponEntity::new)
                    .dimensions(EntityDimensions.fixed(0.5f, 0.5f))
                    .trackRangeBlocks(128)
                    .trackedUpdateRate(1)
                    .forceTrackedVelocityUpdates(true)
                    .build()
    );

    public static final EntityType<CataclysmEntity> CATACLYSM_ENTITY = Registry.register(
            Registries.ENTITY_TYPE,
            Cataclysm.id("cataclysm_entity"),
            FabricEntityTypeBuilder.create(SpawnGroup.MISC, (EntityType<CataclysmEntity> type, World world) -> new CataclysmEntity(type, world, CataclysmBlocks.DEFAULT_CATACLYSM_BLOCK.getDefaultState()))
                    .dimensions(EntityType.TNT.getDimensions())
                    .trackRangeBlocks(64)
                    .trackedUpdateRate(10)
                    .build()
    );

    public static final EntityType<DefaultCataclysmEntity> DEFAULT_CATACLYSM_ENTITY = Registry.register(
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
            new Identifier(Cataclysm.MOD_ID, "falling_spinning_block"),
            FabricEntityTypeBuilder.<FallingSpinningBlockEntity>create(SpawnGroup.MISC, FallingSpinningBlockEntity::new)
                    .dimensions(EntityDimensions.fixed(1.0f, 1.0f))
                    .trackRangeBlocks(255)
                    .trackedUpdateRate(10)
                    .build()
    );



    /**
     * Sorcery's bolt: fast, and curving (its velocity changes every tick), so position and velocity go to
     * the clients every tick.
     */
    public static final EntityType<parzival.cataclysm.character.build.power.sorcery.EnergyBoltEntity> ENERGY_BOLT = Registry.register(
            Registries.ENTITY_TYPE,
            new Identifier(Cataclysm.MOD_ID, "energy_bolt"),
            FabricEntityTypeBuilder.<parzival.cataclysm.character.build.power.sorcery.EnergyBoltEntity>create(SpawnGroup.MISC,
                            parzival.cataclysm.character.build.power.sorcery.EnergyBoltEntity::new)
                    .dimensions(EntityDimensions.fixed(0.3f, 0.3f))
                    .trackRangeBlocks(96)
                    .trackedUpdateRate(1)
                    .forceTrackedVelocityUpdates(true)
                    .build()
    );

    public static final EntityType<parzival.cataclysm.character.build.power.illagerrts.raid.CaptainArrowEntity> CAPTAIN_ARROW =
            Registry.register(Registries.ENTITY_TYPE, new Identifier(Cataclysm.MOD_ID, "captain_arrow"),
                    FabricEntityTypeBuilder.create(SpawnGroup.MISC,
                                    parzival.cataclysm.character.build.power.illagerrts.raid.CaptainArrowEntity::new)
                            .dimensions(EntityDimensions.fixed(0.25F, 0.25F))
                            .trackRangeBlocks(96).trackedUpdateRate(1).forceTrackedVelocityUpdates(true).build());

    public static void register() {
    }
}
