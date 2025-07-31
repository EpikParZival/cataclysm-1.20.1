package parzival.cataclysm.components;

import dev.onyxstudios.cca.api.v3.component.sync.AutoSyncedComponent;
import dev.onyxstudios.cca.api.v3.entity.PlayerComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;

public class RoleplayComponent implements PlayerComponent<RoleplayComponent>, AutoSyncedComponent {

    private final PlayerEntity player;
    private boolean inCharacter = false;

    public RoleplayComponent(PlayerEntity player) {
        this.player = player;
    }

    public boolean isInCharacter() {
        return inCharacter;
    }

    public void setInCharacter(boolean value) {
        this.inCharacter = value;
        // Sync to client
        // The ComponentKey.sync method is used externally
    }

    @Override
    public void readFromNbt(NbtCompound tag) {
        inCharacter = tag.getBoolean("InCharacter");
    }

    @Override
    public void writeToNbt(NbtCompound tag) {
        tag.putBoolean("InCharacter", inCharacter);
    }

    public PlayerEntity getEntity() {
        return player;
    }
}
