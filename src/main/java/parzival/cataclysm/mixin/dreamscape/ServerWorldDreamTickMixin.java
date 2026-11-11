package parzival.cataclysm.mixin.dreamscape;

import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import parzival.cataclysm.dreamscape.Dreamscape;

/**
 * No random ticks in a dream: the {@code randomTickSpeed} gamerule is the whole server's, so a dream world
 * reads it as zero. A scene's leaves are not persistent — they were placed in a build, not grown — and
 * decayed into sticks on the street within minutes; grass, crops, copper and ice would all drift the same way.
 */
@Mixin(ServerWorld.class)
public abstract class ServerWorldDreamTickMixin {

    @ModifyVariable(method = "tickChunk", at = @At("HEAD"), argsOnly = true)
    private int cataclysm$noRandomTicks(int randomTickSpeed) {
        return Dreamscape.isDreamWorld((ServerWorld) (Object) this) ? 0 : randomTickSpeed;
    }
}
