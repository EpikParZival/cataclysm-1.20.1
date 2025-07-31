package parzival.cataclysm;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import parzival.cataclysm.client.render.SpearOfDivinityEntityRenderer;
import parzival.cataclysm.commands.RoleplayCommands;
import parzival.cataclysm.entity.SpearOfDivinityEntity;
import parzival.cataclysm.events.ChatHandler;
import parzival.cataclysm.explosion.DefaultCataclysmExplosion;
import parzival.cataclysm.index.CataclysmBlocks;
import parzival.cataclysm.index.CataclysmEffects;
import parzival.cataclysm.item.CataclysmItemGroups;
import parzival.cataclysm.index.CataclysmItems;
import parzival.cataclysm.spin.SpinKnockbackHandler;
import parzival.cataclysm.system.DragonEggWhisperer;


public class Cataclysm implements ModInitializer {
	public static final String MOD_ID = "cataclysm";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);


	public static Identifier id(String path) {
		return new Identifier(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		LOGGER.info(">> Initializing Cataclysm...");

		CataclysmItemGroups.registerModItemGroups();
		SpinKnockbackHandler.register();
		CataclysmItems.registerCataclysmItems();
		CataclysmEffects.registerCataclysmEffects();
		DragonEggWhisperer.register();
		CataclysmBlocks.registerModBlocks();


		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
			RoleplayCommands.register(dispatcher);
		});

		// Register proximity chat handler
		ChatHandler.register();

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
