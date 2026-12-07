package parzival.cataclysm.client.fx;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleFactory;
import net.minecraft.client.particle.ParticleTextureSheet;
import net.minecraft.client.particle.SpriteBillboardParticle;
import net.minecraft.client.particle.SpriteProvider;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.DefaultParticleType;
import net.minecraft.util.math.MathHelper;

/** A blue spirit at a victim's feet, using the particle atlas so nearby souls draw together. */
public final class StarfallSoulParticle extends SpriteBillboardParticle {
    private final SpriteProvider frames;

    private StarfallSoulParticle(ClientWorld world, double x, double y, double z,
                                 double vx, double vy, double vz, SpriteProvider frames) {
        super(world,x,y,z);
        this.frames=frames;
        setVelocity(vx,vy,vz);
        velocityMultiplier=.95F;
        collidesWithWorld=false;
        maxAge=12;
        scale=.15F+random.nextFloat()*.025F;
        setSpriteForAge(frames);
    }

    @Override public ParticleTextureSheet getType() { return ParticleTextureSheet.PARTICLE_SHEET_TRANSLUCENT; }
    @Override protected int getBrightness(float delta) { return LightmapTextureManager.MAX_LIGHT_COORDINATE; }

    @Override public void tick() {
        super.tick();
        if (!isAlive()) return;
        // The last atlas frame is fully visible for a moment before the soul sinks through the floor.
        setSprite(frames.getSprite(Math.min(age + 1,maxAge-2), Math.max(1,maxAge-2)));
        setAlpha(MathHelper.clamp((maxAge-age)/4F,0,1));
    }

    public record Factory(SpriteProvider frames) implements ParticleFactory<DefaultParticleType> {
        @Override public Particle createParticle(DefaultParticleType type, ClientWorld world, double x, double y,
                                                 double z, double vx, double vy, double vz) {
            return new StarfallSoulParticle(world,x,y,z,vx,vy,vz,frames);
        }
    }
}
