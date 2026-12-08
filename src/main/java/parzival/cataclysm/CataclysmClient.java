package parzival.cataclysm;

import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.api.ClientModInitializer;

import parzival.cataclysm.character.build.power.morphing.client.ClientMorphs;
import parzival.cataclysm.character.build.power.morphing.client.MorphDebugCommand;
import parzival.cataclysm.character.build.power.morphing.client.MorphRestKeybind;
import parzival.cataclysm.character.build.power.morphing.client.MorphWings;
import parzival.cataclysm.character.build.power.morphing.client.render.MorphTransitionRenderer;
import parzival.cataclysm.character.build.power.morphing.client.screen.PlayerFormPreview;
import parzival.cataclysm.character.build.power.client.ClientPowerSlots;
import parzival.cataclysm.character.build.domain.vampire.threshold.client.ClientThresholds;
import parzival.cataclysm.character.build.power.client.PowerKeybindHandler;

import parzival.cataclysm.hurling.client.render.HurlingTrailManager;

import net.minecraft.client.render.block.entity.BlockEntityRendererFactories;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.entity.*;

import parzival.cataclysm.client.render.cataclysmblockentityrender.types.DefaultCataclysmBlockEntityRenderer;
import parzival.cataclysm.client.render.cataclysmentityrender.type.DefaultCataclysmEntityRenderer;
import parzival.cataclysm.egghunt.EggHuntClient;
import parzival.cataclysm.explosion.cataclysmexplosion.CataclysmExplosion;
import parzival.cataclysm.hurling.client.render.HurledWeaponRenderer;
import parzival.cataclysm.client.fx.BloodsparkLightningRenderer;
import parzival.cataclysm.client.fx.BloodsparkShockTracker;
import parzival.cataclysm.client.fx.BlackSludgeParticle;
import parzival.cataclysm.client.fx.StarfallSoulParticle;
import parzival.cataclysm.client.fx.CataclysmScreenShakeClient;
import parzival.cataclysm.character.build.power.scorchedearth.client.ScorchedEarthChargeVfx;
import parzival.cataclysm.index.CataclysmParticles;
import parzival.cataclysm.hurling.client.HurlingKeybindHandler;
import parzival.cataclysm.index.CataclysmBlockEntities;
import parzival.cataclysm.index.CataclysmEntities;
import parzival.cataclysm.index.CataclysmBlocks;
import parzival.cataclysm.client.render.*;
import parzival.cataclysm.client.render.GerolsteinHelmRenderer;
import parzival.cataclysm.fix.ItemBordersConfigFix;

public class CataclysmClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        parzival.cataclysm.character.build.power.illagerrts.rts.client.RtsClient.register();
        parzival.cataclysm.character.build.power.illagerrts.rts.client.SettlementHatFeature.register();
        parzival.cataclysm.character.build.power.illagerrts.client.IllusionerCaptainVisuals.register();
        parzival.cataclysm.character.build.power.illagerrts.client.StarfallSoulSink.register();
        parzival.cataclysm.character.build.power.illagerrts.client.BeastTamerVisuals.init();
        parzival.cataclysm.character.build.power.illagerrts.client.BeastRoarTerrainClient.init();
        parzival.cataclysm.character.build.power.illagerrts.client.RavagerStunVisuals.init();
        parzival.cataclysm.character.build.power.illagerrts.client.DuskbinderVisuals.init();
        parzival.cataclysm.character.build.power.illagerrts.client.IncendiaryArrowVisuals.register();
        EntityRendererRegistry.register(parzival.cataclysm.character.build.power.illagerrts.raid.WardTotemEntity.TYPE,
                parzival.cataclysm.character.build.power.illagerrts.client.WardTotemRenderer::new);
        parzival.cataclysm.character.build.power.illagerrts.client.RavagerRidingClient.register();
        ClientMorphs.register();
        parzival.cataclysm.character.build.power.morphing.client.render.BlockFormRenderer.register();
        net.minecraft.client.gui.screen.ingame.HandledScreens.register(
                parzival.cataclysm.character.build.power.morphing.block.BlockFormPanelScreenHandler.TYPE,
                parzival.cataclysm.character.build.power.morphing.client.screen.BlockFormPanelScreen::new);
        MorphRestKeybind.register();
        MorphWings.register();
        MorphTransitionRenderer.installProfiler();
        parzival.cataclysm.compat.EssentialCompat.report();
        parzival.cataclysm.character.build.power.morphing.client.render.MorphRenderWarmup.run();
        MorphDebugCommand.register();
        parzival.cataclysm.character.build.domain.chaosgod.client.ChaosWaveEffect.register();

        // The power keys, plus the menus the server opens through them.
        PowerKeybindHandler.register();
        parzival.cataclysm.character.build.power.client.CharacterBookTooltip.register();
        // Feeds SpellContainerSlotPowerMixin, which puts the selected slot's spell on Spell
        // Engine's hotbar in place of whatever the held item would have offered.
        ClientPowerSlots.register();
        // Everyone's power style, from what the server says (2026-12-07): what each power's visuals ask
        // before drawing.
        parzival.cataclysm.character.build.style.client.ClientPowerStyles.register();
        // Answers "what does this username look like?" for the picker's Players tab.
        PlayerFormPreview.register();
        // Scott's client learns the homes that bar him, so it stops predicting ways into them.
        ClientThresholds.register();

        // Ends ItemBorders' permanent config-rewrite loop (see the class javadoc).
        // No-op when ItemBorders is absent or its config is already sound.
        ItemBordersConfigFix.register();

        EntityRendererRegistry.register(CataclysmEntities.HURLED_WEAPON, HurledWeaponRenderer::new);
        EntityRendererRegistry.register(CataclysmEntities.ENERGY_BOLT,
                parzival.cataclysm.character.build.power.sorcery.client.SorceryVisuals.BoltRenderer::new);
        parzival.cataclysm.character.build.power.sorcery.client.SorceryClient.register();
        parzival.cataclysm.combat.client.ComboClient.register();
        // Telekinesis: what it lifts, and the walls it is thrown into, crooked.
        EntityRendererRegistry.register(parzival.cataclysm.character.build.power.telekinesis.TelekinesisEntities.LIFTED_BLOCK,
                parzival.cataclysm.character.build.power.telekinesis.client.LiftedBlockRenderer::new);
        BlockEntityRendererFactories.register(parzival.cataclysm.combat.kinetic.KineticBlocks.CROOKED_ENTITY,
                context -> new parzival.cataclysm.combat.kinetic.client.CrookedBlockRenderer());
        parzival.cataclysm.character.build.power.telekinesis.client.TelekinesisClient.register();
        parzival.cataclysm.dreamscape.client.DreamscapeClient.register();

        // The tip trail is sampled during the entity pass but DRAWN here, after
        // translucent water and clouds, so it renders in front of them instead of
        // behind. It's a plain vanilla RenderLayer through the world's immediate
        // buffer — no Lodestone deferred-buffer registration needed.
        //
        // Not the context's own buffer, though, which a shader pack swaps for one that ignores a draw of a
        // single layer; and under Fabulous the depth has to be put back first. See LateWorldDraw.
        parzival.cataclysm.client.render.LateWorldDraw.register();
        WorldRenderEvents.LAST.register(context ->
                HurlingTrailManager.renderQueued(context.matrixStack(), context.camera().getPos(),
                        parzival.cataclysm.client.render.LateWorldDraw.consumers()));

        // The transformation band used to be drawn here, in a world-render pass of its own. It is
        // now emitted by the crossfade's own walk of the body — see FormClipVertexConsumer#band —
        // which removed a whole extra render of the player from every frame of every change.
        //
        // It is still DRAWN late, though, with the plate and rays: recorded during the entity pass and
        // drawn at LAST, for the same reason as the trail above — clouds and water go down after
        // entities and were painting over a glow that writes no depth.
        parzival.cataclysm.character.build.power.morphing.client.render.MorphLateGlow.register();
        // Royal Illagers


        // BlockRenderLayerMap.INSTANCE.putBlock(CataclysmBlocks.SMALL_CURSED_AMETHYST_BUD, RenderLayer.getCutout());
        // BlockRenderLayerMap.INSTANCE.putBlock(CataclysmBlocks.MEDIUM_CURSED_AMETHYST_BUD, RenderLayer.getCutout());
        // BlockRenderLayerMap.INSTANCE.putBlock(CataclysmBlocks.LARGE_CURSED_AMETHYST_BUD, RenderLayer.getCutout());
        // BlockRenderLayerMap.INSTANCE.putBlock(CataclysmBlocks.CURSED_AMETHYST_CLUSTER, RenderLayer.getCutout());


        // Cataclysm Explosives
        EntityRendererRegistry.register(CataclysmEntities.FALLING_SPINNING_BLOCK, FallingSpinningBlockRenderer::new);

        BlockRenderLayerMap.INSTANCE.putBlock(CataclysmBlocks.DEFAULT_CATACLYSM_BLOCK, RenderLayer.getCutout());
        // BlockRenderLayerMap.INSTANCE.putBlock(CataclysmBlocks.EARTH_CATACLYSM_BLOCK, RenderLayer.getCutout());

        EntityRendererRegistry.register(CataclysmEntities.DEFAULT_CATACLYSM_ENTITY, DefaultCataclysmEntityRenderer::new);
        // EntityRendererRegistry.register(CataclysmEntities.EARTH_CATACLYSM_ENTITY, EarthCataclysmEntityRenderer::new);


        HurlingKeybindHandler.register();

        EggHuntClient.register();

        BloodsparkLightningRenderer.init();
        BloodsparkShockTracker.init();
        CataclysmScreenShakeClient.init();

        // Reads Spell Engine's cast state off each visible player rather than waiting on a
        // cast event — SPELL_CAST only ever reports RELEASE, so there is no CHANNEL tick to
        // drive a charge effect from. See the class javadoc.
        ScorchedEarthChargeVfx.init();

        // Takes over armour rendering for the helms so their Blockbench models are drawn
        // instead of a (nonexistent) armour layer texture.
        GerolsteinHelmRenderer.register();

        // Grand's cough gunk: our own dust particle so we control velocity + a 10 s dwell.
        ParticleFactoryRegistry.getInstance().register(
                CataclysmParticles.BLACK_SLUDGE, BlackSludgeParticle.Factory::new);
        ParticleFactoryRegistry.getInstance().register(
                CataclysmParticles.STARFALL_SOUL, StarfallSoulParticle.Factory::new);

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.world != null) {
                CataclysmExplosion.tickEntitySmokeTrail(client.world);
            }
            // Drains trails whose weapon was caught/recalled so they finish instead
            // of vanishing with the entity; also clears them on leaving a world.
            HurlingTrailManager.tickTrails(client.world != null);
        });

        BlockEntityRendererFactories.register(
                CataclysmBlockEntities.DEFAULT_CATACLYSM_BLOCK_ENTITY,
                DefaultCataclysmBlockEntityRenderer::new
        );
    }
}
