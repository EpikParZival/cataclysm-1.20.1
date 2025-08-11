package parzival.cataclysm;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.world.GameRules;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import parzival.cataclysm.commands.EggHuntCommand;
import parzival.cataclysm.commands.ResetEggHuntCommand;
import parzival.cataclysm.commands.RoleplayCommands;
import parzival.cataclysm.events.EggHuntHandler;
import parzival.cataclysm.events.ProximityChatHandler;
import parzival.cataclysm.events.ProximityDeathHandler;
import parzival.cataclysm.explosion.CataclysmExplosion;
import parzival.cataclysm.index.*;
import parzival.cataclysm.index.CataclysmItemGroups;
import parzival.cataclysm.spin.SpinKnockbackHandler;
import parzival.cataclysm.events.DragonEggWhisperer;

import java.nio.file.Path;
import java.nio.file.Paths;

import static parzival.cataclysm.events.DragonEggWhisperer.generateDefaultConfig;
import static parzival.cataclysm.events.DragonEggWhisperer.loadBlacklist;

public class Cataclysm implements ModInitializer {
	public static final String MOD_ID = "cataclysm";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static Identifier id(String path) {
		return new Identifier(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		LOGGER.info(">> Initializing Cataclysm...");

		ServerTickEvents.END_WORLD_TICK.register(CataclysmExplosion::tickEntitySmokeTrail);

		CataclysmItemGroups.registerModItemGroups();
		SpinKnockbackHandler.register();
		CataclysmItems.registerCataclysmItems();
		CataclysmEffects.registerCataclysmEffects();
		DragonEggWhisperer.register();
		CataclysmSounds.init();
		CataclysmBlocks.registerModBlocks();

		EggHuntHandler.register();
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

		RoleplayCommands.register();
		ServerMessageEvents.ALLOW_CHAT_MESSAGE.register(new ProximityChatHandler());
		ProximityDeathHandler.register();


		ServerLifecycleEvents.SERVER_STARTED.register(minecraftServer -> {
			minecraftServer.getGameRules()
					.get(GameRules.SHOW_DEATH_MESSAGES)
					.set(false, minecraftServer);
		});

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

		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
				if (player.getUuid().equals(CataclysmConstants.NOSWIM_UUID)) {
					NoSwimHandler.applyTo(player);
				}
			}
		});
	}
}
