package parzival.cataclysm.combat.kinetic;

import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import parzival.cataclysm.Cataclysm;

/** The crooked block and its block entity ({@link CrookedBlock}). No item: it is only ever made by a throw. */
public final class KineticBlocks {

    public static final Block CROOKED = Registry.register(Registries.BLOCK, Cataclysm.id("crooked_block"), new CrookedBlock());

    public static final BlockEntityType<CrookedBlockEntity> CROOKED_ENTITY = Registry.register(Registries.BLOCK_ENTITY_TYPE,
            Cataclysm.id("crooked_block"), FabricBlockEntityTypeBuilder.create(CrookedBlockEntity::new, CROOKED).build());

    private KineticBlocks() {
    }

    /** Loads the class, which registers them. */
    public static void register() {
    }
}
