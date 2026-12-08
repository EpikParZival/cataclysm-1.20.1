package parzival.cataclysm.mixin.character.build.power.illagerrts.raid;

import net.minecraft.entity.Entity;
import net.minecraft.entity.TntEntity;
import net.minecraft.world.World;
import net.minecraft.world.explosion.Explosion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import parzival.cataclysm.character.build.power.illagerrts.raid.SeekHornRaid;

@Mixin(TntEntity.class)
public abstract class RaidTntFireMixin {
    @Redirect(method = "explode", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/World;createExplosion(Lnet/minecraft/entity/Entity;DDDFLnet/minecraft/world/World$ExplosionSourceType;)Lnet/minecraft/world/explosion/Explosion;"))
    private Explosion cataclysm$ignitePillagerBlast(World world, Entity source, double x, double y,
                                                   double z, float power, World.ExplosionSourceType type) {
        if (SeekHornRaid.isRaidTnt((TntEntity) (Object) this)) {
            // Keep vanilla TNT power, attribution and destruction; add its native fire generation.
            Explosion explosion = world.createExplosion(source, x, y, z, power, true, type);
            if(world instanceof net.minecraft.server.world.ServerWorld serverWorld){
                int raidId=parzival.cataclysm.character.build.power.illagerrts.rts.RtsVillageRewards.raidId(source);
                for(var pos:explosion.getAffectedBlocks())if(world.getBlockState(pos).isOf(net.minecraft.block.Blocks.FIRE))
                    parzival.cataclysm.character.build.power.illagerrts.rts.RtsVillageRewards.noteFire(serverWorld,pos,raidId);
            }
            return explosion;
        }
        return world.createExplosion(source, x, y, z, power, type);
    }
}
