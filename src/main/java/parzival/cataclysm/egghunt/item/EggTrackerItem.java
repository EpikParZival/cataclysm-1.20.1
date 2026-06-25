package parzival.cataclysm.egghunt.item;

import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.GlobalPos;
import net.minecraft.world.World;
import parzival.cataclysm.egghunt.events.DragonEggTracker;

import java.util.List;
import java.util.Optional;

public class EggTrackerItem extends Item {
    private static final String LODESTONE_DIMENSION_KEY = "LodestoneDimension";
    private static final String LODESTONE_POS_KEY = "LodestonePos";
    private static final String LODESTONE_TRACKED_KEY = "LodestoneTracked";

    public EggTrackerItem(Settings settings) {
        super(settings);
    }

    @Override
    public void inventoryTick(ItemStack stack, World world, Entity entity, int slot, boolean selected) {
        if (!(world instanceof ServerWorld)) {
            return;
        }

        Optional<GlobalPos> target = DragonEggTracker.getCompassTarget();
        if (target.isPresent()) {
            GlobalPos globalPos = target.get();
            if (!readTarget(stack).equals(target)) {
                writeTarget(stack, globalPos);
            }
        } else if (readTarget(stack).isPresent()) {
            clearTarget(stack);
        }
    }

    @Override
    public boolean hasGlint(ItemStack stack) {
        return readTarget(stack).isPresent() || super.hasGlint(stack);
    }

    @Override
    public void appendTooltip(ItemStack stack, World world, List<Text> tooltip, TooltipContext context) {
        tooltip.add(Text.literal("Points to the Dragon Egg's last known location.").formatted(Formatting.GRAY));
    }

    public static Optional<GlobalPos> readTarget(ItemStack stack) {
        NbtCompound nbt = stack.getNbt();
        if (nbt == null
                || !nbt.contains(LODESTONE_DIMENSION_KEY, NbtElement.STRING_TYPE)
                || !nbt.contains(LODESTONE_POS_KEY, NbtElement.COMPOUND_TYPE)) {
            return Optional.empty();
        }

        Identifier dimensionId = Identifier.tryParse(nbt.getString(LODESTONE_DIMENSION_KEY));
        if (dimensionId == null) {
            return Optional.empty();
        }

        NbtCompound posNbt = nbt.getCompound(LODESTONE_POS_KEY);
        RegistryKey<World> dimension = RegistryKey.of(RegistryKeys.WORLD, dimensionId);
        BlockPos pos = new BlockPos(posNbt.getInt("X"), posNbt.getInt("Y"), posNbt.getInt("Z"));
        return Optional.of(GlobalPos.create(dimension, pos));
    }

    private static void writeTarget(ItemStack stack, GlobalPos target) {
        NbtCompound nbt = stack.getOrCreateNbt();
        NbtCompound posNbt = new NbtCompound();
        BlockPos pos = target.getPos();

        posNbt.putInt("X", pos.getX());
        posNbt.putInt("Y", pos.getY());
        posNbt.putInt("Z", pos.getZ());

        nbt.putString(LODESTONE_DIMENSION_KEY, target.getDimension().getValue().toString());
        nbt.put(LODESTONE_POS_KEY, posNbt);
        nbt.putBoolean(LODESTONE_TRACKED_KEY, false);
    }

    private static void clearTarget(ItemStack stack) {
        NbtCompound nbt = stack.getNbt();
        if (nbt == null) {
            return;
        }

        nbt.remove(LODESTONE_DIMENSION_KEY);
        nbt.remove(LODESTONE_POS_KEY);
        nbt.remove(LODESTONE_TRACKED_KEY);
    }
}
