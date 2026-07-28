package parzival.cataclysm;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.util.Identifier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import parzival.cataclysm.character.CharacterSelectionManager;
import parzival.cataclysm.character.CharacterSpellBookAssigner;
import parzival.cataclysm.character.command.CharacterCommand;
import parzival.cataclysm.character.type.rafiu.pillager_king.commands.StartKingsRaidCommand;
import parzival.cataclysm.egghunt.EggHunt;
import parzival.cataclysm.egghunt.events.DragonEggWhisperer;
import parzival.cataclysm.explosion.cataclysmexplosion.CataclysmExplosion;
import parzival.cataclysm.index.*;
import parzival.cataclysm.index.CataclysmItemGroups;
import parzival.cataclysm.character.type.rafiu.pillager_king.PillagerKingPower;
import parzival.cataclysm.character.type.rafiu.pillager_king.RoyalRaidManager;
import parzival.cataclysm.loyalty.LoyaltyDeathHandler;
import parzival.cataclysm.quirks.SpinKnockbackHandler;
import parzival.cataclysm.fix.villager.VillagerFoodSharing;
import parzival.cataclysm.hurling.HurlingDeathHandler;
import parzival.cataclysm.hurling.network.HurlingRecallNetworking;

public class Cataclysm implements ModInitializer {
    public static final String MOD_ID = "cataclysm";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static Identifier id(String path) {
        return new Identifier(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        LOGGER.info(">> Initializing Slavery...");

        ServerTickEvents.END_WORLD_TICK.register(CataclysmExplosion::tickEntitySmokeTrail);

        CataclysmBlockEntities.register(
                CataclysmBlocks.DEFAULT_CATACLYSM_BLOCK
        );

        CataclysmSpellBooks.register();
        CataclysmItemGroups.registerModItemGroups();
        SpinKnockbackHandler.register();
        VillagerFoodSharing.register();
        CataclysmItems.registerCataclysmItems();
        CataclysmEnchants.registerEnchants();
        CataclysmEntities.register();
        CataclysmParticles.register();
        CataclysmEffects.registerCataclysmEffects();
        DragonEggWhisperer.register();
        EggHunt.register();
        CataclysmSounds.init();
        CataclysmBlocks.registerModBlocks();
        HurlingRecallNetworking.registerServerReceiver();
        HurlingDeathHandler.register();
        LoyaltyDeathHandler.register();

        CharacterSpellBookAssigner.register();
        CharacterCommand.register();
        ServerLifecycleEvents.SERVER_STARTED.register(CharacterSelectionManager::load);
        ServerLifecycleEvents.SERVER_STOPPED.register(CharacterSelectionManager::save);

        RoyalRaidManager.register();
        PillagerKingPower.register();
        StartKingsRaidCommand.register();

	/*	EggHuntHandler.register();
		EggHuntCommand.register();
		ResetEggHuntCommand.register();

		ServerLifecycleEvents.SERVER_STARTED.register(EggHuntHandler::onServerStart);

		ServerLifecycleEvents.SERVER_STARTED.register((MinecraftServer server) -> {
			EggHuntHandler.loadState(server);
			System.out.println("[EggHunt] Loaded egg hunt completion state.");
		});

		Path configPath = Paths.get("config/dragon_egg_blacklist.json");
		generateDefaultConfig(configPath);
		loadBlacklist(configPath);

		ServerLifecycleEvents.SERVER_STOPPED.register((MinecraftServer server) -> {
			EggHuntHandler.saveState(server);
			System.out.println("[EggHunt] Saved egg hunt completion state.");
		});
        */

        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            if (oldPlayer.hasStatusEffect(CataclysmEffects.CURSED_PHOENIX)) {
                StatusEffectInstance effect = oldPlayer.getStatusEffect(CataclysmEffects.CURSED_PHOENIX);
                assert effect != null;
                newPlayer.addStatusEffect(new StatusEffectInstance(
                        CataclysmEffects.CURSED_PHOENIX,
                        effect.getDuration(),
                        effect.getAmplifier(),
                        false,
                        false,
                        true
                ));
            }
        });
    }
}