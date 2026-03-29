package parzival.cataclysm.power;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;

public abstract class Power {
    private final String id;
    private final String displayName;

    protected Power(String id, String displayName) {
        this.id = id;
        this.displayName = displayName;
    }

    public String getId() {
        return id;
    }

    public String getDisplayName() {
        return displayName;
    }

    public boolean canUse(PlayerEntity player) {
        return true;
    }

    public void onAssigned(ServerPlayerEntity player) {
    }

    public void onRemoved(ServerPlayerEntity player) {
    }
}