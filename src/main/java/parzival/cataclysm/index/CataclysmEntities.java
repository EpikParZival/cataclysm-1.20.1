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
import parzival.cataclysm.entity.kingsraidentity.type.*;
import parzival.cataclysm.scythe.entity.ThrownScytheEntity;

public class CataclysmEntities {

    public static final EntityType<SpearOfDivinityEntity> SPEAR_OF_DIVINITY_ENTITY = Registry.register(
            Registries.ENTITY_TYPE,
            new Identifier(Cataclysm.MOD_ID, "spear_of_divinity_entity"),
            FabricEntityTypeBuilder.<SpearOfDivinityEntity>create(SpawnGroup.MISC, SpearOfDivinityEntity::new)
                    .dimensions(EntityDimensions.fixed(1.5f, 0.5f))
                    .trackRangeBlocks(64)
                    .trackedUpdateRate(10)
                    .build()
    );

    public static final EntityType<ThrownScytheEntity> THROWN_SCYTHE = Registry.register(
            Registries.ENTITY_TYPE,
            new Identifier(Cataclysm.MOD_ID, "thrown_scythe"),
            EntityType.Builder.<ThrownScytheEntity>create(ThrownScytheEntity::new, SpawnGroup.MISC)
                    .setDimensions(0.5f, 0.5f)
                    .maxTrackingRange(4)
                    .trackingTickInterval(10)
                    .build("thrown_scythe")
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

    public static final EntityType<RoyalPillagerGuardEntity> ROYAL_PILLAGER_GUARD = registerMonster(
            "royal_pillager_guard",
            RoyalPillagerGuardEntity::new,
            EntityType.PILLAGER.getDimensions()
    );

    public static final EntityType<PrincesGuardEntity> PRINCES_GUARD = registerMonster(
            "princes_guard",
            PrincesGuardEntity::new,
            EntityType.VINDICATOR.getDimensions()
    );

    public static final EntityType<RoyalAlchemistEntity> ROYAL_ALCHEMIST = registerMonster(
            "royal_alchemist",
            RoyalAlchemistEntity::new,
            EntityType.WITCH.getDimensions()
    );

    public static final EntityType<BlackpowderBreacherEntity> BLACKPOWDER_BREACHER = registerMonster(
            "blackpowder_breacher",
            BlackpowderBreacherEntity::new,
            EntityType.VINDICATOR.getDimensions()
    );

    public static final EntityType<AshenTorchbearerEntity> ASHEN_TORCHBEARER = registerMonster(
            "ashen_torchbearer",
            AshenTorchbearerEntity::new,
            EntityType.VINDICATOR.getDimensions()
    );

    public static final EntityType<KingsIllusionerEntity> KINGS_ILLUSIONER = registerMonster(
            "kings_illusioner",
            KingsIllusionerEntity::new,
            EntityType.ILLUSIONER.getDimensions()
    );

    public static final EntityType<PillagerPrinceEntity> PILLAGER_PRINCE = registerMonster(
            "pillager_prince",
            PillagerPrinceEntity::new,
            EntityType.PILLAGER.getDimensions()
    );

    public static final EntityType<DeadguardEntity> DEADGUARD = registerMonster(
            "deadguard",
            DeadguardEntity::new,
            EntityType.ZOMBIE.getDimensions()
    );

    public static final EntityType<BannerCaptainEntity> BANNER_CAPTAIN = registerMonster(
            "banner_captain",
            BannerCaptainEntity::new,
            EntityType.PILLAGER.getDimensions()
    );

    public static final EntityType<RoyalVexEntity> ROYAL_VEX = registerMonster(
            "royal_vex",
            RoyalVexEntity::new,
            EntityType.VEX.getDimensions()
    );

    private static <T extends MobEntity> EntityType<T> registerMonster(String name, EntityType.EntityFactory<T> factory, EntityDimensions dimensions) {
        return Registry.register(
                Registries.ENTITY_TYPE,
                Cataclysm.id(name),
                FabricEntityTypeBuilder.create(SpawnGroup.MONSTER, factory)
                        .dimensions(dimensions)
                        .trackRangeBlocks(10)
                        .trackedUpdateRate(3)
                        .build()
        );
    }

    public static void register() {
        FabricDefaultAttributeRegistry.register(ROYAL_PILLAGER_GUARD, RoyalPillagerGuardEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(PRINCES_GUARD, PrincesGuardEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(ROYAL_ALCHEMIST, RoyalAlchemistEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(BLACKPOWDER_BREACHER, BlackpowderBreacherEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(ASHEN_TORCHBEARER, AshenTorchbearerEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(KINGS_ILLUSIONER, KingsIllusionerEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(PILLAGER_PRINCE, PillagerPrinceEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(DEADGUARD, DeadguardEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(BANNER_CAPTAIN, BannerCaptainEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(ROYAL_VEX, RoyalVexEntity.createAttributes());
    }
}
