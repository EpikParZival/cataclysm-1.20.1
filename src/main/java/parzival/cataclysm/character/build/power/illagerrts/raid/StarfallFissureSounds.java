package parzival.cataclysm.character.build.power.illagerrts.raid;

import net.minecraft.network.packet.s2c.play.PlaySoundS2CPacket;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

final class StarfallFissureSounds {
    private record Layer(SoundEvent sound, float volume, float pitch) {}

    // The tearing and the eruption are the Illager RTS's own (IllagerSounds, 2026-12-08), over a vanilla layer each.
    private static final Layer[] FRACTURE = {
        new Layer(parzival.cataclysm.character.build.power.illagerrts.IllagerSounds.FISSURE_CRACK, 2.0F, 1.0F),
        new Layer(SoundEvents.BLOCK_DEEPSLATE_BREAK, 1.2F, 0.58F)
    };
    private static final Layer[] INRUSH = {new Layer(SoundEvents.ENTITY_PHANTOM_SWOOP, 1.10F, 1.40F)};
    private static final Layer[] ERUPTION = {
        new Layer(parzival.cataclysm.character.build.power.illagerrts.IllagerSounds.FISSURE_ERUPT, 2.2F, 1.0F),
        new Layer(SoundEvents.BLOCK_RESPAWN_ANCHOR_DEPLETE.value(), 1.0F, 0.92F)
    };

    private StarfallFissureSounds() {}

    static void tick(ServerWorld world, StarfallFissures.Path path, Box bounds, int age) {
        Layer[] layers;
        if (age == path.warning()) layers = FRACTURE;
        else if (age == path.erupt() - 7) layers = INRUSH;
        else if (age == path.erupt()) layers = ERUPTION;
        else return;

        double maxRange = 0;
        for (Layer layer : layers) maxRange = Math.max(maxRange, layer.sound().getDistanceToTravel(layer.volume()));
        long seed = world.getRandom().nextLong();
        for (var player : world.getPlayers()) {
            if (player.networkHandler == null) continue;
            Vec3d ear = player.getEyePos();
            if (bounds.squaredMagnitude(ear) > maxRange * maxRange) continue;

            // A continuous tear has many emitters. Send the nearest audible point to each
            // listener so reaching either end feels the same without stacking 49 sounds.
            double nearest = Double.POSITIVE_INFINITY;
            Vec3d source = null;
            for (var vent : path.vents()) {
                double d = vent.foot().squaredDistanceTo(ear);
                if (d < nearest) {
                    source = vent.foot();
                    nearest = d;
                }
            }
            if (source == null) continue;
            for (int i = 0; i < layers.length; i++) {
                Layer layer = layers[i];
                float range = layer.sound().getDistanceToTravel(layer.volume());
                if (nearest > range * range) continue;
                player.networkHandler.sendPacket(new PlaySoundS2CPacket(Registries.SOUND_EVENT.getEntry(layer.sound()),
                    SoundCategory.HOSTILE, source.x, source.y, source.z, layer.volume(), layer.pitch(), seed + i));
            }
        }
    }
}
