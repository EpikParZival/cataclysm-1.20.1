package parzival.cataclysm.components;

import net.minecraft.nbt.NbtCompound;

import java.util.HashSet;
import java.util.Set;

public class PlayerPowerComponentImpl implements PlayerPowerComponent {
    private final Set<String> powers = new HashSet<>();

    @Override
    public Set<String> getPowers() { return powers; }

    @Override
    public void addPower(String id) { powers.add(id); }

    @Override
    public void removePower(String id) { powers.remove(id); }

    @Override
    public boolean hasPower(String id) { return powers.contains(id); }

    @Override
    public void readFromNbt(NbtCompound nbtCompound) {

    }

    @Override
    public void writeToNbt(NbtCompound nbtCompound) {

    }
}
