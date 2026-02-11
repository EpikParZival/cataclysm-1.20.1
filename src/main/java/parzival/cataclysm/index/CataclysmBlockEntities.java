package parzival.cataclysm.index;

import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.block.entity.cataclysmblockentity.type.DefaultCataclysmBlockEntity;

public final class CataclysmBlockEntities {

    public static BlockEntityType<DefaultCataclysmBlockEntity> DEFAULT_CATACLYSM_BLOCK_ENTITY;

    private CataclysmBlockEntities() {}

    public static void register(Block... blocksThatUseDefaultBE) {
        if (DEFAULT_CATACLYSM_BLOCK_ENTITY != null) return;

        DEFAULT_CATACLYSM_BLOCK_ENTITY = Registry.register(
                Registries.BLOCK_ENTITY_TYPE,
                Cataclysm.id("default_cataclysm_block_entity"),
                FabricBlockEntityTypeBuilder.create(DefaultCataclysmBlockEntity::new, blocksThatUseDefaultBE).build()
        );
    }
}
