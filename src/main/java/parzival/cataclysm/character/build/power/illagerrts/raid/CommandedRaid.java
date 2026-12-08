package parzival.cataclysm.character.build.power.illagerrts.raid;

import java.util.UUID;
import org.jetbrains.annotations.Nullable;

/** State is saved on the vanilla raid, so waves also work after a server restart. */
public interface CommandedRaid {
    @Nullable UUID cataclysm$getCommander();
    void cataclysm$setCommander(UUID commander);
    boolean cataclysm$isDefensive();
    void cataclysm$setDefensive(boolean defensive);
}
