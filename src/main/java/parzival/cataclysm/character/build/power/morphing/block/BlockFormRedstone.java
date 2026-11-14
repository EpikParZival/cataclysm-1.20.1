package parzival.cataclysm.character.build.power.morphing.block;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.block.BellBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.DispenserBlock;
import net.minecraft.block.DropperBlock;
import net.minecraft.block.NoteBlock;
import net.minecraft.block.ObserverBlock;
import net.minecraft.block.TargetBlock;
import net.minecraft.block.TntBlock;
import net.minecraft.block.dispenser.DispenserBehavior;
import net.minecraft.block.dispenser.ItemDispenserBehavior;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.DispenserBlockEntity;
import net.minecraft.block.entity.HopperBlockEntity;
import net.minecraft.block.enums.Instrument;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPointer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.WorldEvents;
import net.minecraft.world.event.GameEvent;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.character.build.power.morphing.MorphManager;
import parzival.cataclysm.character.build.power.morphing.MorphNetworking;
import parzival.cataclysm.character.build.power.morphing.MorphState;

/**
 * The redstone parts that do something of their own, worn: what {@link BlockFormAnchors} leaves
 * once it has switched a block's state for its power.
 *
 * <ul>
 *   <li><b>TNT</b> lights when power reaches it, or when it is lit with flint and steel, a fire
 *       charge or something burning shot into it. It hisses and flashes for four seconds like primed
 *       TNT, then goes off: a real blast, which breaks blocks and hurts everyone in it, the wearer
 *       most of all, being at its middle. The wearer comes back out of it as from a broken block.</li>
 *   <li><b>A note block</b> plays its note when power arrives, and goes up a note and plays when
 *       somebody right-clicks it, with the instrument the block under it gives, as a real one.</li>
 *   <li><b>A bell</b> rings when power arrives or somebody right-clicks it.</li>
 *   <li><b>A dispenser or dropper</b> fires what it carries when power arrives, out of its front —
 *       the way its wearer looks while walking — with vanilla's own behaviour for each item: arrows
 *       fly, water pours, TNT is lit. A dropper drops, or passes one into a container in front.</li>
 *   <li><b>An observer</b> pulses out of its back for two ticks when the block in front of its face
 *       changes.</li>
 *   <li><b>A target</b> gives power when something shot hits it, more the nearer the middle: for a
 *       second for an arrow, less for anything thrown.</li>
 * </ul>
 *
 * <p>Walking or set down alike, since power reaches a walking form too.</p>
 */
public final class BlockFormRedstone {

    /** Vanilla's primed TNT: four seconds. */
    private static final int FUSE_TICKS = 80;

    /** How long an observer's pulse lasts, as vanilla's. */
    private static final int PULSE_TICKS = 2;

    /** A target's power after an arrow, and after anything else. */
    private static final int ARROW_TICKS = 20;
    private static final int THROWN_TICKS = 8;

    private static final DispenserBehavior DROP = new ItemDispenserBehavior();

    /** Lit TNT forms, and the ticks left on each fuse. */
    private static final Map<UUID, Integer> FUSES = new HashMap<>();

    /** Observer pulses and target hits, and the ticks until each goes back to nothing. */
    private static final Map<UUID, Integer> RESETS = new HashMap<>();

    /** What each observer form saw in front of it last tick, and from where. */
    private static final Map<UUID, Watch> WATCHES = new HashMap<>();

    private record Watch(BlockPos at, Direction facing, BlockState seen) {}

    private BlockFormRedstone() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(BlockFormRedstone::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            UUID wearer = handler.getPlayer().getUuid();
            FUSES.remove(wearer);
            RESETS.remove(wearer);
            WATCHES.remove(wearer);
        });
    }

    /** Whether power reaching this block makes it act, with no switch of its own for the power to throw. */
    public static boolean actsOnPower(BlockState state) {
        return state.getBlock() instanceof TntBlock || state.getBlock() instanceof DispenserBlock;
    }

    /** Power has just arrived at a form standing in for its block at {@code at}. */
    static void powered(ServerPlayerEntity wearer, BlockState worn, BlockPos at) {
        Block block = worn.getBlock();
        if (block instanceof TntBlock) {
            light(wearer);
        } else if (block instanceof NoteBlock) {
            playNote(wearer, worn, at);
        } else if (block instanceof BellBlock) {
            ring(wearer);
        } else if (block instanceof DispenserBlock) {
            dispense(wearer, worn, at);
        }
    }

    // -------------------------------------------------------------------------
    // TNT
    // -------------------------------------------------------------------------

    /** Lights a TNT form's fuse, if it is not lit already. */
    public static void light(ServerPlayerEntity wearer) {
        if (FUSES.containsKey(wearer.getUuid())) return;
        FUSES.put(wearer.getUuid(), FUSE_TICKS);

        World world = wearer.getWorld();
        world.playSound(null, wearer.getX(), wearer.getY(), wearer.getZ(), SoundEvents.ENTITY_TNT_PRIMED,
                SoundCategory.BLOCKS, 1.0F, 1.0F);
        world.emitGameEvent(wearer, GameEvent.PRIME_FUSE, wearer.getPos());
        // The flashing is drawn by everyone watching (BlockFormRenderer).
        MorphNetworking.broadcastIllusion(wearer, MorphNetworking.ILLUSION_PRIMED, true);
    }

    /** Whether this TNT form's fuse is burning. */
    public static boolean isLit(UUID wearer) {
        return FUSES.containsKey(wearer);
    }

    private static void explode(ServerPlayerEntity wearer) {
        MorphNetworking.broadcastIllusion(wearer, MorphNetworking.ILLUSION_PRIMED, false);
        Box box = wearer.getBoundingBox();
        Vec3d middle = box.getCenter();
        // The TNT's own blast, from where primed TNT goes off, with nobody as its source: an
        // explosion spares its source, and the wearer, being the TNT, takes all of it.
        wearer.getWorld().createExplosion(null, middle.x, box.minY + box.getYLength() * 0.0625D, middle.z, 4.0F,
                World.ExplosionSourceType.TNT);
        // Spent: back out of it, rim and all, as from a broken block — or, if the blast killed them,
        // straight out, so they do not come back from death still a block of TNT.
        if (wearer.isAlive()) {
            MorphManager.eject(wearer);
        } else {
            MorphManager.clear(wearer);
        }
    }

    // -------------------------------------------------------------------------
    // Note block and bell
    // -------------------------------------------------------------------------

    /** Plays a note block form's note, as the placed block would at {@code at}. */
    public static void playNote(ServerPlayerEntity wearer, BlockState worn, BlockPos at) {
        ServerWorld world = wearer.getServerWorld();
        // A head on top decides the sound; otherwise the block underneath does.
        Instrument above = world.getBlockState(at.up()).getInstrument();
        Instrument instrument = above.isNotBaseBlock() && !above.hasCustomSound()
                ? above
                : world.getBlockState(at.down()).getInstrument();
        if (instrument.hasCustomSound()) return;

        int note = worn.contains(NoteBlock.NOTE) ? worn.get(NoteBlock.NOTE) : 0;
        Box box = wearer.getBoundingBox();
        Vec3d middle = box.getCenter();
        float pitch = 1.0F;
        if (instrument.shouldSpawnNoteParticles()) {
            pitch = NoteBlock.getNotePitch(note);
            // The note's colour rides on the particle's speed, as the client draws a placed block's.
            world.spawnParticles(ParticleTypes.NOTE, middle.x, box.minY + 1.2D, middle.z, 0, note / 24.0D, 0.0D, 0.0D, 1.0D);
        }
        world.playSound(null, middle.x, middle.y, middle.z, instrument.getSound(), SoundCategory.RECORDS, 3.0F, pitch,
                world.random.nextLong());
        world.emitGameEvent(wearer, GameEvent.NOTE_BLOCK_PLAY, at);
    }

    /** Rings a bell form: its sound for everyone, and its swing for everyone watching. */
    public static void ring(ServerPlayerEntity wearer) {
        World world = wearer.getWorld();
        Vec3d middle = wearer.getBoundingBox().getCenter();
        world.playSound(null, middle.x, middle.y, middle.z, SoundEvents.BLOCK_BELL_USE, SoundCategory.BLOCKS, 2.0F, 1.0F);
        world.emitGameEvent(wearer, GameEvent.BLOCK_CHANGE, wearer.getBlockPos());
        MorphNetworking.broadcastIllusion(wearer, MorphNetworking.ILLUSION_RUNG, true);
    }

    // -------------------------------------------------------------------------
    // Dispenser and dropper
    // -------------------------------------------------------------------------

    private static void dispense(ServerPlayerEntity wearer, BlockState worn, BlockPos at) {
        if (!(BlockFormContents.carried(wearer, worn) instanceof DispenserBlockEntity contents)) return;
        ServerWorld world = wearer.getServerWorld();

        // Set down, it fires the way it was set facing; walking, the way its wearer looks.
        boolean facesItself = BlockMorphHandler.isSnapped(wearer) && worn.contains(DispenserBlock.FACING);
        Direction facing = facesItself ? worn.get(DispenserBlock.FACING) : Direction.fromRotation(wearer.getYaw());
        BlockState aimed = worn.contains(DispenserBlock.FACING) ? worn.with(DispenserBlock.FACING, facing) : worn;
        BlockPointer pointer = new FormPointer(world, at, wearer.getBoundingBox().getCenter(), aimed, contents);

        int slot = contents.chooseNonEmptySlot(world.random);
        if (slot < 0) {
            world.syncWorldEvent(WorldEvents.DISPENSER_FAILS, at, 0);
            world.emitGameEvent(GameEvent.BLOCK_ACTIVATE, at, GameEvent.Emitter.of(aimed));
            return;
        }

        ItemStack stack = contents.getStack(slot);
        if (worn.getBlock() instanceof DropperBlock) {
            // Vanilla's dropper: into a container in front of it, one at a time, else out onto the ground.
            Inventory into = HopperBlockEntity.getInventoryAt(world, at.offset(facing));
            ItemStack left;
            if (into == null) {
                left = DROP.dispense(pointer, stack);
            } else {
                ItemStack moved = HopperBlockEntity.transfer(contents, into, stack.copy().split(1), facing.getOpposite());
                left = stack.copy();
                if (moved.isEmpty()) left.decrement(1);
            }
            contents.setStack(slot, left);
            return;
        }

        DispenserBehavior behavior = ((net.minecraft.block.DispenserBlock) worn.getBlock()).getBehaviorForItem(stack);
        if (behavior != DispenserBehavior.NOOP) contents.setStack(slot, behavior.dispense(pointer, stack));
    }

    /**
     * Where a dispenser form is, to the item behaviours: the middle of the form to fire from, the
     * block it stands in for things placed in front of it, and the form's state, turned to fire
     * where it faces.
     */
    private record FormPointer(ServerWorld world, BlockPos at, Vec3d middle, BlockState state, BlockEntity contents)
            implements BlockPointer {
        @Override public double getX() { return middle.x; }
        @Override public double getY() { return middle.y; }
        @Override public double getZ() { return middle.z; }
        @Override public BlockPos getPos() { return at; }
        @Override public BlockState getBlockState() { return state; }
        @Override public ServerWorld getWorld() { return world; }

        @Override
        @SuppressWarnings("unchecked")
        public <T extends BlockEntity> T getBlockEntity() {
            return (T) contents;
        }
    }

    // -------------------------------------------------------------------------
    // Target, and anything shot at TNT
    // -------------------------------------------------------------------------

    /** Something shot has hit a block form. */
    public static void onHitBy(ServerPlayerEntity wearer, ProjectileEntity projectile) {
        BlockState worn = wornBy(wearer);
        if (worn == null) return;
        if (worn.getBlock() instanceof TntBlock) {
            if (projectile.isOnFire()) light(wearer);
            return;
        }
        if (!(worn.getBlock() instanceof TargetBlock) || !worn.contains(Properties.POWER)) return;

        Box box = wearer.getBoundingBox();
        Vec3d from = projectile.getPos();
        Vec3d hit = box.raycast(from, from.add(projectile.getVelocity())).orElse(from);
        Vec3d middle = box.getCenter();
        // How far out from the middle, each way, as a share of the form: a half is its edge.
        double x = Math.abs(hit.x - middle.x) / Math.max(box.getXLength(), 1.0E-3D);
        double y = Math.abs(hit.y - middle.y) / Math.max(box.getYLength(), 1.0E-3D);
        double z = Math.abs(hit.z - middle.z) / Math.max(box.getZLength(), 1.0E-3D);
        // It came in through the face it is furthest out along; vanilla's rule is how far across that face.
        double across = x >= y && x >= z ? Math.max(y, z) : y >= z ? Math.max(x, z) : Math.max(x, y);
        int power = Math.max(1, MathHelper.ceil(15.0D * MathHelper.clamp((0.5D - across) / 0.5D, 0.0D, 1.0D)));

        BlockFormActions.change(wearer, worn.with(Properties.POWER, power), false);
        RESETS.put(wearer.getUuid(), projectile instanceof PersistentProjectileEntity ? ARROW_TICKS : THROWN_TICKS);
    }

    // -------------------------------------------------------------------------
    // Ticking
    // -------------------------------------------------------------------------

    private static void tick(MinecraftServer server) {
        List<ServerPlayerEntity> goingOff = new ArrayList<>();
        Iterator<Map.Entry<UUID, Integer>> fuses = FUSES.entrySet().iterator();
        while (fuses.hasNext()) {
            Map.Entry<UUID, Integer> fuse = fuses.next();
            ServerPlayerEntity wearer = server.getPlayerManager().getPlayer(fuse.getKey());
            BlockState worn = wearer == null ? null : wornBy(wearer);
            if (worn == null || !(worn.getBlock() instanceof TntBlock)) {
                // Stopped being TNT before it went off: the fuse goes with it.
                fuses.remove();
                if (wearer != null) MorphNetworking.broadcastIllusion(wearer, MorphNetworking.ILLUSION_PRIMED, false);
                continue;
            }
            int left = fuse.getValue() - 1;
            if (left > 0) {
                fuse.setValue(left);
            } else {
                fuses.remove();
                goingOff.add(wearer);
            }
        }
        goingOff.forEach(BlockFormRedstone::explode);

        Iterator<Map.Entry<UUID, Integer>> resets = RESETS.entrySet().iterator();
        while (resets.hasNext()) {
            Map.Entry<UUID, Integer> reset = resets.next();
            int left = reset.getValue() - 1;
            if (left > 0) {
                reset.setValue(left);
                continue;
            }
            resets.remove();
            ServerPlayerEntity wearer = server.getPlayerManager().getPlayer(reset.getKey());
            BlockState worn = wearer == null ? null : wornBy(wearer);
            if (worn == null) continue;
            if (worn.getBlock() instanceof ObserverBlock && worn.get(ObserverBlock.POWERED)) {
                BlockFormActions.change(wearer, worn.with(ObserverBlock.POWERED, false), false);
            } else if (worn.getBlock() instanceof TargetBlock && worn.contains(Properties.POWER)) {
                BlockFormActions.change(wearer, worn.with(Properties.POWER, 0), false);
            }
        }

        for (ServerPlayerEntity wearer : server.getPlayerManager().getPlayerList()) {
            BlockState worn = wornBy(wearer);
            if (worn != null && worn.getBlock() instanceof ObserverBlock && worn.contains(ObserverBlock.FACING)) {
                watch(wearer, worn);
            } else {
                WATCHES.remove(wearer.getUuid());
            }
        }
    }

    /** An observer form looking at what is in front of its face, and pulsing when it changes. */
    private static void watch(ServerPlayerEntity wearer, BlockState worn) {
        boolean setDown = BlockMorphHandler.isSnapped(wearer);
        Direction facing = setDown ? worn.get(ObserverBlock.FACING) : Direction.fromRotation(wearer.getYaw());
        if (!setDown && worn.get(ObserverBlock.FACING) != facing) {
            // Walking, its face is where its wearer looks, which puts its back, the side its pulse
            // comes out of, behind them.
            BlockFormActions.change(wearer, worn.with(ObserverBlock.FACING, facing), false);
            WATCHES.remove(wearer.getUuid());
            return;
        }

        BlockPos at = setDown ? wearer.getBlockPos() : BlockPos.ofFloored(wearer.getBoundingBox().getCenter());
        BlockState seen = wearer.getWorld().getBlockState(at.offset(facing));
        Watch before = WATCHES.put(wearer.getUuid(), new Watch(at, facing, seen));
        // Only a change in front of it, not the view changing because it moved or turned.
        if (before == null || !before.at().equals(at) || before.facing() != facing || before.seen() == seen) return;
        if (worn.get(ObserverBlock.POWERED)) return;

        if (BlockFormActions.change(wearer, worn.with(ObserverBlock.POWERED, true), false)) {
            RESETS.put(wearer.getUuid(), PULSE_TICKS);
        }
    }

    @Nullable
    private static BlockState wornBy(ServerPlayerEntity wearer) {
        MorphState worn = MorphManager.get(wearer.getUuid());
        return worn.kind() == MorphState.Kind.BLOCK ? worn.blockState() : null;
    }
}
