package parzival.cataclysm.powers;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.world.ServerWorld;

/**
 * Base class for all god powers.
 */
public abstract class GodPower {

    private final String id;
    private final String displayName;
    private final int cooldown;

    public GodPower(String id, String displayName, int cooldown) {
        this.id = id;
        this.displayName = displayName;
        this.cooldown = cooldown;
    }

    public String getId() { return id; }
    public String getDisplayName() { return displayName; }
    public int getCooldown() { return cooldown; }

    /** Called every tick if player has this power */
    public void tick(PlayerEntity player) {}

    /** Called when activated manually (e.g. right-click, keybind) */
    public void activate(ServerWorld world, PlayerEntity player) {}

    /** Called when power is unlocked */
    public void onUnlock(PlayerEntity player) {}
}
