package parzival.cataclysm.datagen;

public class CataclysmModelGen {} /* extends FabricModelProvider {

    public CataclysmModelGen(FabricDataOutput output) {
        super(output);
    }

    @Override
    public void generateBlockStateModels(BlockStateModelGenerator blockStateModelGenerator) {
        // no blocks for now
    }

    @Override
    public void generateItemModels(ItemModelGenerator itemModelGenerator) {
        itemModelGenerator.register(CataclysmItems.CATACLYSMIC_CORE, Models.GENERATED);
        itemModelGenerator.register(CataclysmItems.MALIGOLD_INGOT, Models.GENERATED);

        registerBigWeapon(itemModelGenerator, CataclysmItems.POLLUM, "pollum");
        registerBigWeapon(itemModelGenerator, CataclysmItems.MALIGOLD_SCYTHE, "maligold_scythe");
        registerBigWeapon(itemModelGenerator, CataclysmItems.SPEAR_OF_DIVINITY, "spear_of_divinity");
    }

    private void registerBigWeapon(ItemModelGenerator itemModelGenerator, Item item, String name) {
        itemModelGenerator.register(item, Models.GENERATED);

        itemModelGenerator.writer.accept(
                new Identifier("cataclysm", "item/" + name + "_handheld"),
                ArsenalModelGen.BIG_WEAPON_IN_HAND(item)
        );
    }
}
*/