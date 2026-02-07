/* package parzival.cataclysm.powers.gods;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import parzival.cataclysm.powers.GodPower;
import parzival.cataclysm.powers.PowerRegistry;

public class MischiefGodPowers {

    public static final GodPower INVISIBILITY_TRICK = new GodPower("mischief_invisibility", "Invisibility Trick", 200) {
        @Override
        public void activate(ServerWorld world, PlayerEntity player) {
            player.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(
                    net.minecraft.entity.effect.StatusEffects.INVISIBILITY, 200, 0, false, false));

            world.playSound(null, player.getBlockPos(), SoundEvents.ENTITY_ENDERMAN_TELEPORT,
                    SoundCategory.PLAYERS, 1f, 1.2f);
            world.spawnParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 1, player.getZ(), 50, 0.5, 1, 0.5, 0.1);
        }
    };

    public static void register() {
        PowerRegistry.register(INVISIBILITY_TRICK);
    }
} */
