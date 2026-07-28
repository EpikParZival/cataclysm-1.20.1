package parzival.cataclysm.egghunt;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroupEntries;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.impl.itemgroup.FabricItemGroup;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.egghunt.commands.EggHuntCommand;
import parzival.cataclysm.egghunt.commands.ResetEggHuntCommand;
import parzival.cataclysm.egghunt.events.DragonEggTracker;
import parzival.cataclysm.egghunt.events.DragonEggWhisperer;
import parzival.cataclysm.egghunt.events.EggHuntHandler;
import parzival.cataclysm.egghunt.item.EggTrackerItem;

import java.nio.file.Path;

public final class EggHunt {
    public static final Logger LOGGER = LoggerFactory.getLogger(Cataclysm.MOD_ID + "/egghunt");

    public static final Identifier EGG_TRACKER_ID = Cataclysm.id("egg_tracker/egg_tracker");
    public static final Item EGG_TRACKER = new EggTrackerItem(new Item.Settings().maxCount(1));

    private EggHunt() {
    }

    public static void register() {
        registerItems();

        DragonEggTracker.register();
        EggHuntHandler.register();
        DragonEggWhisperer.register();
        EggHuntCommand.register();
        ResetEggHuntCommand.register();
        RegisterEggHuntItems();

        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            EggHuntHandler.loadState(server);
            DragonEggTracker.loadState(server);

            Path configPath = Path.of("config", Cataclysm.MOD_ID, "egg_effects_blacklist.json");
            DragonEggWhisperer.generateDefaultConfig(configPath);
            DragonEggWhisperer.loadBlacklist(configPath);
        });

        // The tracker also saves itself on a debounce while running, so a shutdown that never
        // reaches SERVER_STOPPED — a crash, or another mod throwing out of MinecraftServer#shutdown
        // — costs at most the last few seconds of egg movement rather than the whole trail.
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            EggHuntHandler.saveState(server);
            DragonEggTracker.saveState(server);
            DragonEggTracker.clear();
        });

        LOGGER.info("Let there be Egg");
    }

    private static void RegisterEggHuntItems() {
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.TOOLS).register(EggHunt::ToolsTab);
    }

    private static void ToolsTab(FabricItemGroupEntries entries) {
        entries.addAfter(Items.RECOVERY_COMPASS, EGG_TRACKER);
    }

    private static void registerItems() {
        Registry.register(Registries.ITEM, EGG_TRACKER_ID, EGG_TRACKER);
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.TOOLS).register(entries -> entries.add(EGG_TRACKER));
    }
}
