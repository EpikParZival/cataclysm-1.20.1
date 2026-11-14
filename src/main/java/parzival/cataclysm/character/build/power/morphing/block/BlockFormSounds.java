package parzival.cataclysm.character.build.power.morphing.block;

import net.minecraft.block.AbstractCandleBlock;
import net.minecraft.block.BarrelBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ButtonBlock;
import net.minecraft.block.CampfireBlock;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.FenceGateBlock;
import net.minecraft.block.LeverBlock;
import net.minecraft.block.TrapdoorBlock;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.property.Properties;
import net.minecraft.state.property.Property;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * The sound a real block makes when it does what a block form just did.
 *
 * <p>A door form opening creaks like that door, for everyone in earshot, because a real one would:
 * the sound is part of passing for the block, not a giveaway. Each is vanilla's own event, volume
 * and pitch — the door's and trapdoor's from its material, the gate's from its wood, the button's
 * from its set, so an iron trapdoor clanks and a bamboo door knocks.</p>
 *
 * <p>Changes with no sound of their own in vanilla (a slab turned over, snow piling up, a crop
 * growing) get the block's place sound, played to the wearer alone — enough to confirm the press
 * without a block being "placed" out of thin air for anyone listening.</p>
 */
public final class BlockFormSounds {

    private BlockFormSounds() {}

    /**
     * Plays what going from {@code before} to {@code after} sounds like.
     *
     * @param confirm whether a change with no sound of its own still clicks for the wearer — true for
     *                a key press, false for redstone and machines, which change forms by themselves
     */
    public static void play(ServerPlayerEntity wearer, BlockState before, BlockState after, boolean confirm) {
        World world = wearer.getWorld();
        Random random = world.getRandom();
        Block block = after.getBlock();

        SoundEvent sound = null;
        float volume = 1.0F;
        float pitch = 1.0F;

        if (changed(before, after, Properties.OPEN)) {
            boolean open = after.get(Properties.OPEN);
            pitch = random.nextFloat() * 0.1F + 0.9F;
            if (block instanceof DoorBlock door) {
                sound = open ? door.getBlockSetType().doorOpen() : door.getBlockSetType().doorClose();
            } else if (block instanceof TrapdoorBlock trapdoor) {
                var set = trapdoor.blockSetType;
                sound = open ? set.trapdoorOpen() : set.trapdoorClose();
            } else if (block instanceof FenceGateBlock gate) {
                var wood = gate.type;
                sound = open ? wood.fenceGateOpen() : wood.fenceGateClose();
            } else if (block instanceof BarrelBlock) {
                sound = open ? SoundEvents.BLOCK_BARREL_OPEN : SoundEvents.BLOCK_BARREL_CLOSE;
                volume = 0.5F;
            }
        } else if (changed(before, after, Properties.POWERED)) {
            boolean powered = after.get(Properties.POWERED);
            if (block instanceof LeverBlock) {
                sound = SoundEvents.BLOCK_LEVER_CLICK;
                volume = 0.3F;
                pitch = powered ? 0.6F : 0.5F;
            } else if (block instanceof ButtonBlock button) {
                var set = button.blockSetType;
                sound = powered ? set.buttonClickOn() : set.buttonClickOff();
            } else if (block instanceof net.minecraft.block.AbstractPressurePlateBlock plate) {
                var set = plate.blockSetType;
                sound = powered ? set.pressurePlateClickOn() : set.pressurePlateClickOff();
                volume = 0.3F;
                pitch = powered ? 0.6F : 0.5F;
            }
        } else if (changed(before, after, Properties.POWER) && block instanceof net.minecraft.block.WeightedPressurePlateBlock plate
                && (before.get(Properties.POWER) == 0) != (after.get(Properties.POWER) == 0)) {
            boolean pressed = after.get(Properties.POWER) > 0;
            var set = plate.blockSetType;
            sound = pressed ? set.pressurePlateClickOn() : set.pressurePlateClickOff();
            volume = 0.3F;
            pitch = pressed ? 0.90000004F : 0.75F;
        } else if (changed(before, after, Properties.LIT)) {
            boolean lit = after.get(Properties.LIT);
            if (block instanceof AbstractCandleBlock || block instanceof CampfireBlock) {
                if (lit) {
                    sound = SoundEvents.ITEM_FLINTANDSTEEL_USE;
                    pitch = random.nextFloat() * 0.4F + 0.8F;
                } else if (block instanceof CampfireBlock) {
                    sound = SoundEvents.ENTITY_GENERIC_EXTINGUISH_FIRE;
                    volume = 0.5F;
                    pitch = 2.6F + (random.nextFloat() - random.nextFloat()) * 0.8F;
                } else {
                    sound = SoundEvents.BLOCK_CANDLE_EXTINGUISH;
                }
            }
        }

        if (sound != null) {
            world.playSound(null, wearer.getX(), wearer.getY() + 0.5D, wearer.getZ(), sound,
                    SoundCategory.BLOCKS, volume, pitch);
        } else if (confirm) {
            wearer.playSound(after.getSoundGroup().getPlaceSound(), SoundCategory.BLOCKS, 0.5F, 1.2F);
        }
    }

    /** A container's lid or door, for everyone nearby, at the wearer. */
    public static void playAt(ServerPlayerEntity wearer, @Nullable SoundEvent sound, float volume) {
        if (sound == null) return;
        World world = wearer.getWorld();
        world.playSound(null, wearer.getX(), wearer.getY() + 0.5D, wearer.getZ(), sound, SoundCategory.BLOCKS,
                volume, world.getRandom().nextFloat() * 0.1F + 0.9F);
    }

    private static boolean changed(BlockState before, BlockState after, Property<?> property) {
        return before.contains(property) && after.contains(property) && before.getBlock() == after.getBlock()
                && !before.get(property).equals(after.get(property));
    }
}
