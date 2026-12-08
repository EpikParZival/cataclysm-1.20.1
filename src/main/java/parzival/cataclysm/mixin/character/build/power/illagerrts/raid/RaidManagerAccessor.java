package parzival.cataclysm.mixin.character.build.power.illagerrts.raid;

import java.util.Map;
import net.minecraft.village.raid.Raid;
import net.minecraft.village.raid.RaidManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(RaidManager.class)
public interface RaidManagerAccessor {
    @Accessor("raids") Map<Integer, Raid> cataclysm$getRaids();
    @Invoker("nextId") int cataclysm$nextRaidId();
}
