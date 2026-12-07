package parzival.cataclysm.index;

import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.particle.DefaultParticleType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import parzival.cataclysm.Cataclysm;

/**
 * Custom (pure-vanilla, no Lodestone) particle types for the mod.
 *
 * <p>{@link #BLACK_SLUDGE} is Grand's cough gunk — see
 * {@code parzival.cataclysm.client.fx.BlackSludgeParticle}. It's registered as a
 * plain {@link SimpleParticleType} so the server can spawn it with
 * {@code ServerWorld.spawnParticles(...)}; the client factory (registered in
 * {@code CataclysmClient}) decides how it looks and moves.</p>
 */
public final class CataclysmParticles {

    /** Black cough gunk: arcs out, falls under gravity, and rests on the ground. */
    public static final DefaultParticleType BLACK_SLUDGE = FabricParticleTypes.simple();
    public static final DefaultParticleType STARFALL_SOUL = FabricParticleTypes.simple();

    private CataclysmParticles() {
    }

    public static void register() {
        Registry.register(Registries.PARTICLE_TYPE, Cataclysm.id("black_sludge"), BLACK_SLUDGE);
        Registry.register(Registries.PARTICLE_TYPE, Cataclysm.id("starfall_soul"), STARFALL_SOUL);
    }
}
