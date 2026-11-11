package parzival.cataclysm;

import net.fabricmc.api.ModInitializer;
import parzival.cataclysm.morph.block.BlockFormPanelScreenHandler;
import parzival.cataclysm.morph.block.BlockMorphHandler;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.util.Identifier;

import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.morph.MorphManager;
import parzival.cataclysm.morph.MorphNetworking;
import parzival.cataclysm.morph.MorphRiding;
import parzival.cataclysm.morph.MorphTraits;
import parzival.cataclysm.morph.MorphVariantDefinitions;
import parzival.cataclysm.morph.block.BlockFormActions;
import parzival.cataclysm.morph.block.BlockFormAnchors;
import parzival.cataclysm.morph.block.BlockFormContents;
import parzival.cataclysm.morph.block.BlockFormCrafting;
import parzival.cataclysm.morph.block.BlockFormUse;
import parzival.cataclysm.morph.command.MorphCommand;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import parzival.cataclysm.character.CharacterSelectionManager;
import parzival.cataclysm.character.CharacterSpellBookAssigner;
import parzival.cataclysm.character.ability.ShapeshiftSelection;
import parzival.cataclysm.character.command.CharacterCommand;
import parzival.cataclysm.character.power.PowerNetworking;
import parzival.cataclysm.character.power.PowerSpellCasting;
import parzival.cataclysm.character.power.PowerSync;
import parzival.cataclysm.egghunt.EggHunt;
import parzival.cataclysm.egghunt.events.DragonEggWhisperer;
import parzival.cataclysm.explosion.cataclysmexplosion.CataclysmExplosion;
import parzival.cataclysm.index.*;
import parzival.cataclysm.index.CataclysmItemGroups;
import parzival.cataclysm.loyalty.LoyaltyDeathHandler;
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
        LOGGER.info(">> Initializing Cataclysm...");

        ServerTickEvents.END_WORLD_TICK.register(CataclysmExplosion::tickEntitySmokeTrail);

        CataclysmBlockEntities.register(
                CataclysmBlocks.DEFAULT_CATACLYSM_BLOCK
        );

        CataclysmSpellBooks.register();
        CataclysmItemGroups.registerModItemGroups();
        VillagerFoodSharing.register();
        CataclysmItems.registerCataclysmItems();
        CataclysmEnchants.registerEnchants();
        CataclysmEntities.register();
        CataclysmParticles.register();
        CataclysmEffects.registerCataclysmEffects();
        parzival.cataclysm.character.sorcery.SorceryEffects.register();
        DragonEggWhisperer.register();
        EggHunt.register();
        CataclysmSounds.init();
        CataclysmBlocks.registerModBlocks();
        HurlingRecallNetworking.registerServerReceiver();
        HurlingDeathHandler.register();
        LoyaltyDeathHandler.register();

        MorphManager.register();
        BlockMorphHandler.register();
        BlockFormActions.register();
        BlockFormUse.register();
        BlockFormContents.register();
        BlockFormAnchors.register();
        parzival.cataclysm.morph.block.BlockFormRedstone.register();
        parzival.cataclysm.morph.block.BlockFormEnchanting.register();
        parzival.cataclysm.morph.block.BlockMorphHandler.registerHands();
        BlockFormCrafting.register();
        BlockFormPanelScreenHandler.registerOpening();
        MorphTraits.register();
        // Datapack-defined mob variants, for mobs whose variants cannot be derived.
        MorphVariantDefinitions.register();
        // Before riding, so milking or shearing a rideable morph can't also mount it.
        MorphRiding.register();
        MorphNetworking.registerServerReceiver();
        MorphCommand.register();
        EntityTrackingEvents.START_TRACKING.register((trackedEntity, viewer) -> {
            if (trackedEntity instanceof ServerPlayerEntity subject) {
                MorphManager.onStartTracking(subject, viewer);
            }
        });

        CharacterSpellBookAssigner.register();
        CharacterCommand.register();

        // Hotbar-slot powers. The slot assignments themselves are declared by each character in
        // its own register(), which CharacterSpellBookAssigner.register() above has already run.
        PowerNetworking.registerServerReceiver();
        // Casting a power's spell is what fires its primary action, and this is where ownership is
        // actually checked — Spell Engine's own cast path never verifies it.
        PowerSpellCasting.register();
        parzival.cataclysm.character.power.PowerSpellSource.register();
        // Tells each client which of their slots casts what, so the spell hotbar can be built from
        // the selected slot instead of the held item.
        PowerSync.register();
        ShapeshiftSelection.register();
        parzival.cataclysm.combat.kinetic.KineticBlocks.register();
        parzival.cataclysm.combat.kinetic.KineticSounds.register();
        parzival.cataclysm.combat.kinetic.Kinetics.register();
        parzival.cataclysm.combat.Combo.register();
        parzival.cataclysm.character.telekinesis.Telekinesis.register();
        parzival.cataclysm.character.sorcery.Sorcery.register();
        ServerLifecycleEvents.SERVER_STARTED.register(CharacterSelectionManager::load);
        ServerLifecycleEvents.SERVER_STOPPED.register(CharacterSelectionManager::save);
        // Keeps the look of each character — what it wore, and the skin it wore it with — so the one an
        // account is not playing can still be worn as a face. See CharacterAppearances.
        parzival.cataclysm.character.CharacterAppearances.register();
        parzival.cataclysm.dreamscape.Dreamscape.register();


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