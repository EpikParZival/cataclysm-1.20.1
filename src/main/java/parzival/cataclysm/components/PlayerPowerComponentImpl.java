package parzival.cataclysm.components;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;

import java.util.HashSet;
import java.util.Set;

public class PlayerPowerComponentImpl implements PlayerPowerComponent {
    private static final String POWERS_KEY = "Powers";

    private final Set<String> powers = new HashSet<>();

    @Override
    public Set<String> getPowers() {
        return powers;
    }

    @Override
    public void addPower(String id) {
        powers.add(id);
    }

    @Override
    public void removePower(String id) {
        powers.remove(id);
    }

    @Override
    public boolean hasPower(String id) {
        return powers.contains(id);
    }

    @Override
    public void readFromNbt(NbtCompound nbtCompound) {
        powers.clear();

        if (!nbtCompound.contains(POWERS_KEY, NbtElement.LIST_TYPE)) {
            return;
        }

        NbtList list = nbtCompound.getList(POWERS_KEY, NbtElement.STRING_TYPE);
        for (int i = 0; i < list.size(); i++) {
            powers.add(list.getString(i));
        }
    }

    @Override
    public void writeToNbt(NbtCompound nbtCompound) {
        NbtList list = new NbtList();
        for (String powerId : powers) {
            list.add(NbtString.of(powerId));
        }
        nbtCompound.put(POWERS_KEY, list);
    }
}