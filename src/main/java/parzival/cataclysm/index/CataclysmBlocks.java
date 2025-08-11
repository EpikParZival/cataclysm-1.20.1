package parzival.cataclysm.index;

import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.fabricmc.fabric.api.object.builder.v1.block.FabricBlockSettings;
import net.minecraft.block.*;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.util.Identifier;
//import parzival.cataclysm.block.DefaultCataclysmBlock;
import parzival.cataclysm.Cataclysm;
//import parzival.cataclysm.block.EarthCataclysmBlock;

public class CataclysmBlocks {
   /* public static final Block MALIGILDED_DEEPSLATE = registerBlock("maligilded_deepslate",
            new PillarBlock(FabricBlockSettings.copyOf(Blocks.DEEPSLATE).sounds(BlockSoundGroup.LODESTONE).strength(30)));
    public static final Block COBBLED_MALIGILDED_DEEPSLATE = registerBlock("cobbled_maligilded_deepslate",
            new Block(FabricBlockSettings.copyOf(Blocks.COBBLED_DEEPSLATE).sounds(BlockSoundGroup.LODESTONE).strength(30)));
    public static final Block POLISHED_MALIGILDED_DEEPSLATE = registerBlock("polished_maligilded_deepslate",
            new Block(FabricBlockSettings.copyOf(Blocks.POLISHED_DEEPSLATE).sounds(BlockSoundGroup.LODESTONE).strength(30)));
    public static final Block MALIGILDED_DEEPSLATE_BRICKS = registerBlock("maligilded_deepslate_bricks",
            new Block(FabricBlockSettings.copyOf(Blocks.DEEPSLATE_BRICKS).sounds(BlockSoundGroup.LODESTONE).strength(30)));
    public static final Block MALIGILDED_DEEPSLATE_TILES = registerBlock("maligilded_deepslate_tiles",
            new Block(FabricBlockSettings.copyOf(Blocks.DEEPSLATE_TILES).sounds(BlockSoundGroup.LODESTONE).strength(30)));
    public static final Block CHISELED_MALIGILDED_DEEPSLATE = registerBlock("chiseled_maligilded_deepslate",
            new Block(FabricBlockSettings.copyOf(Blocks.CHISELED_DEEPSLATE).sounds(BlockSoundGroup.LODESTONE).strength(30)));
    public static final Block REINFORCED_MALIGILDED_DEEPSLATE = registerBlock("reinforced_maligilded_deepslate",
            new PillarBlock(FabricBlockSettings.copyOf(Blocks.REINFORCED_DEEPSLATE).sounds(BlockSoundGroup.LODESTONE).strength(30)));
    public static final Block CRACKED_MALIGILDED_DEEPSLATE_BRICKS = registerBlock("cracked_maligilded_deepslate_bricks",
            new Block(FabricBlockSettings.copyOf(Blocks.CRACKED_DEEPSLATE_BRICKS).sounds(BlockSoundGroup.LODESTONE).strength(30)));
    public static final Block CRACKED_MALIGILDED_DEEPSLATE_TILES = registerBlock("cracked_maligilded_deepslate_tiles",
            new Block(FabricBlockSettings.copyOf(Blocks.CRACKED_DEEPSLATE_TILES).sounds(BlockSoundGroup.LODESTONE).strength(30))); */

    public static final Block MYRTLES_FOLLY = registerBlock("myrtles_folly",
            new FlowerBlock(StatusEffects.HEALTH_BOOST, 10,
                    FabricBlockSettings.copyOf(Blocks.POPPY).nonOpaque().noCollision()));
    public static final Block POTTED_MYRTLES_FOLLY = Registry.register(Registries.BLOCK, new Identifier(Cataclysm.MOD_ID, "potted_myrtles_folly"),
            new FlowerPotBlock(MYRTLES_FOLLY,FabricBlockSettings.copyOf(Blocks.POTTED_POPPY).nonOpaque()));


  /*  public static final Block DEFAULT_CATACLYSM_BLOCK = registerBlock("default_cataclysm_block",
            new DefaultCataclysmBlock(Block.Settings.copy(Blocks.SPAWNER).sounds(BlockSoundGroup.STONE), CataclysmEntities.DEFAULT_CATACLYSM_ENTITY));
    public static final Block EARTH_CATACLYSM_BLOCK = registerBlock("earth_cataclysm_block",
            new EarthCataclysmBlock(Block.Settings.copy(Blocks.SPAWNER).sounds(BlockSoundGroup.STONE), CataclysmEntities.EARTH_CATACLYSM_ENTITY)); */


/*    public static final Block CURSED_AMETHYST_BLOCK = registerBlock(
            "cursed_amethyst_block",
            new Block(FabricBlockSettings.copyOf(Blocks.AMETHYST_BLOCK)));
    public static final Block BUDDING_CURSED_AMETHYST = registerBlock(
            "budding_cursed_amethyst",
            new AmethystBlock(FabricBlockSettings.copyOf(Blocks.BUDDING_AMETHYST)));
    public static final Block SMALL_CURSED_AMETHYST_BUD = registerBlock(
            "small_cursed_amethyst_bud",
            new AmethystClusterBlock(3, 4,
                    FabricBlockSettings.copyOf(Blocks.SMALL_AMETHYST_BUD)));
    public static final Block MEDIUM_CURSED_AMETHYST_BUD = registerBlock(
            "medium_cursed_amethyst_bud",
            new AmethystClusterBlock(4, 3,
                    FabricBlockSettings.copyOf(Blocks.MEDIUM_AMETHYST_BUD)));
    public static final Block LARGE_CURSED_AMETHYST_BUD = registerBlock(
            "large_cursed_amethyst_bud",
            new AmethystClusterBlock(5, 3,
                    FabricBlockSettings.copyOf(Blocks.LARGE_AMETHYST_BUD)));
    public static final Block CURSED_AMETHYST_CLUSTER = registerBlock(
            "cursed_amethyst_cluster",
            new AmethystClusterBlock(7, 3,
                    FabricBlockSettings.copyOf(Blocks.AMETHYST_CLUSTER))); */



    private static Block registerBlock(String name, Block block) {
        registerBlockItem(name, block);
        return Registry.register(Registries.BLOCK, new Identifier(Cataclysm.MOD_ID, name), block);
    }

    private static Item registerBlockItem(String name, Block block) {
        return Registry.register(Registries.ITEM, new Identifier(Cataclysm.MOD_ID, name),
                new BlockItem(block, new FabricItemSettings()));
    }

    public static void registerModBlocks() {

    }
}