package parzival.cataclysm.dreamscape;

import it.unimi.dsi.fastutil.ints.IntSet;
import org.jetbrains.annotations.Nullable;

/** Put on {@code ServerPlayerEntity} by {@code ServerPlayerEntityDreamMixin}, and saved with it. */
public interface DreamHolder {

    @Nullable
    Dream cataclysm$getDream();

    void cataclysm$setDream(@Nullable Dream dream);

    /** Numbers of every scene this player has dreamt. */
    IntSet cataclysm$getDreamsVisited();
}
