package parzival.cataclysm.client.fx;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleFactory;
import net.minecraft.client.particle.ParticleTextureSheet;
import net.minecraft.client.particle.SpriteBillboardParticle;
import net.minecraft.client.particle.SpriteProvider;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.DefaultParticleType;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.math.BlockPos;

/**
 * Grand's cough gunk — black "dust" that sails out of his mouth and settles.
 *
 * <p>Two things vanilla particles can't do on their own, both fixed here:</p>
 * <ul>
 *   <li><b>Real launch velocity.</b> The base {@code Particle(world, x,y,z, vx,vy,vz)}
 *       constructor re-normalises whatever velocity you pass to a tiny fixed
 *       magnitude — which is why spraying anything just dropped it at the feet. We
 *       call the position-only {@code super} and assign {@link #velocityX} etc.
 *       ourselves, so the throw speed we're handed survives. Gravity + world
 *       collision then arc it out and let it land.</li>
 *   <li><b>A long dwell.</b> {@link #maxAge} is set to {@link #GROUND_LIFETIME_TICKS}
 *       (10 s) so the gunk lingers on the ground before fading, instead of the
 *       one-second flash a vanilla dust/redstone particle gives.</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public class BlackSludgeParticle extends SpriteBillboardParticle {

    private static final int GROUND_LIFETIME_TICKS = 20 * 120;  // ~120 s on the ground
    private static final int FADE_TICKS = 20 * 20;                  // ease out over the last 20 s

    // --- Configurable particle size ---------------------------------------
    // Each speck is BASE_SIZE plus up to SIZE_JITTER of random variance, so a cough
    // is a mix of sizes. Bump BASE_SIZE for chunkier gunk, drop it for a fine mist;
    // set SIZE_JITTER to 0 for uniform specks. (In-world render size is proportional
    // to these — vanilla dust sits around ~0.1.)
    public static final float BASE_SIZE = 0.25F;
    public static final float SIZE_JITTER = 0.10F;

    // --- Buoyancy on water -----------------------------------------------
    // Water isn't a collision surface for particles, so without help the gunk sinks
    // straight through to the lakebed. While submerged we add an upward nudge and damp
    // the vertical velocity, so specks rise and bob around the surface — floating on
    // the water rather than sinking or resting rigidly on top — while keeping a little
    // horizontal drift.
    private static final float WATER_BUOYANCY = 0.05F;        // upward accel while submerged
    private static final float WATER_VERTICAL_DRAG = 0.80F;   // settle the bob
    private static final float WATER_HORIZONTAL_DRAG = 0.94F; // gentle surface drift

    /** Full size at spawn, so the end-of-life fade can shrink back toward it. */
    private final float baseScale;

    protected BlackSludgeParticle(ClientWorld world, double x, double y, double z,
                                  double velocityX, double velocityY, double velocityZ,
                                  SpriteProvider sprites) {
        super(world, x, y, z);          // position-only: keeps our velocity intact
        this.setSprite(sprites.getSprite(this.random));

        this.velocityX = velocityX;
        this.velocityY = velocityY;
        this.velocityZ = velocityZ;

        this.gravityStrength = 0.9F;    // arcs and falls
        this.velocityMultiplier = 0.96F;// air drag; settles once it hits ground
        this.collidesWithWorld = true;  // stops on the ground instead of clipping through
        this.maxAge = GROUND_LIFETIME_TICKS;
        this.scale = BASE_SIZE + this.random.nextFloat() * SIZE_JITTER;
        this.baseScale = this.scale;

        // Near-black gunk.
        this.red = 0.06F;
        this.green = 0.05F;
        this.blue = 0.05F;
        this.alpha = 1.0F;
    }

    @Override
    public ParticleTextureSheet getType() {
        // OPAQUE, not TRANSLUCENT: this is the sheet vanilla uses for its underwater
        // particles (bubbles, suspended specks), and the reason they show through the
        // water surface from above while translucent particles don't. It doesn't
        // alpha-blend, so the end-of-life fade shrinks the speck instead (see tick).
        return ParticleTextureSheet.PARTICLE_SHEET_OPAQUE;
    }

    @Override
    public void tick() {
        if (isSubmerged()) {
            this.velocityY += WATER_BUOYANCY;
            this.velocityX *= WATER_HORIZONTAL_DRAG;
            this.velocityY *= WATER_VERTICAL_DRAG;
            this.velocityZ *= WATER_HORIZONTAL_DRAG;
        }
        super.tick();
        int remaining = this.maxAge - this.age;
        if (remaining < FADE_TICKS) {
            // Shrink out rather than fade alpha (the opaque sheet won't blend alpha).
            this.scale = this.baseScale * Math.max(0.0F, (float) remaining / FADE_TICKS);
        }
    }

    /** True while this speck's centre is inside a water block. */
    private boolean isSubmerged() {
        return this.world.getFluidState(BlockPos.ofFloored(this.x, this.y, this.z)).isIn(FluidTags.WATER);
    }

    @Environment(EnvType.CLIENT)
    public static class Factory implements ParticleFactory<DefaultParticleType> {
        private final SpriteProvider sprites;

        public Factory(SpriteProvider sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(DefaultParticleType type, ClientWorld world,
                                       double x, double y, double z,
                                       double velocityX, double velocityY, double velocityZ) {
            return new BlackSludgeParticle(world, x, y, z, velocityX, velocityY, velocityZ, this.sprites);
        }
    }
}
