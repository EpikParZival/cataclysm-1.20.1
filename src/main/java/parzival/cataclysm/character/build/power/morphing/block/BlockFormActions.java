package parzival.cataclysm.character.build.power.morphing.block;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.block.BlockState;
import net.minecraft.block.ButtonBlock;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.character.build.power.morphing.MorphManager;
import parzival.cataclysm.character.build.power.morphing.MorphState;

/**
 * A worn block changing state: by the wearer's sneak, somebody's hand, redstone, or a machine.
 *
 * <p>Every one of those goes through {@link #change}, so every one of them sounds like the real
 * block ({@link BlockFormSounds}) and a pressed button always comes back out — after thirty ticks for
 * wood and twenty for stone, as long as the real one stays in.</p>
 */
public final class BlockFormActions {

    /** Pressed buttons, and the ticks until each comes back out. */
    private static final Map<UUID, Integer> RELEASES = new HashMap<>();

    /** Pressure plate forms their wearer stepped on with sneak, and the ticks until it springs back. */
    private static final Map<UUID, Integer> STEPPED_ON = new HashMap<>();

    /** A wooden or stone plate's own: it springs back a second after the last thing steps off. */
    private static final int STEP_TICKS = 20;

    /** How long each walking form has been hanging from a ceiling, in ticks. */
    private static final Map<UUID, Integer> UNDER_CEILING = new HashMap<>();

    /**
     * How long a form hangs from a ceiling before it is mounted on it. Longer than a jump spends
     * against one, so a lever that bumps its head in a low tunnel stays a floor lever.
     */
    private static final int CEILING_TICKS = 4;

    private BlockFormActions() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(BlockFormActions::tickReleases);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            RELEASES.remove(handler.getPlayer().getUuid());
            STEPPED_ON.remove(handler.getPlayer().getUuid());
            UNDER_CEILING.remove(handler.getPlayer().getUuid());
        });
    }

    /**
     * Sneak on a set-down form: its main switch ({@link BlockFormToggles}) — or, for a lever, button
     * or pressure plate, working it. Where one of those is mounted follows where it is, floor, wall or
     * ceiling, which leaves sneak free to do what the block is for: the lever flicks, the button goes
     * in, the plate is stepped on.
     */
    public static void onSneak(ServerPlayerEntity wearer) {
        BlockState worn = wornBy(wearer);
        if (worn == null) return;
        net.minecraft.block.Block block = worn.getBlock();
        if (block instanceof net.minecraft.block.LeverBlock || block instanceof ButtonBlock) {
            BlockState worked = BlockFormToggles.byHand(worn);
            if (worked != null) change(wearer, worked, true);
            return;
        }
        if (block instanceof net.minecraft.block.AbstractPressurePlateBlock) {
            STEPPED_ON.put(wearer.getUuid(), STEP_TICKS);
            return;
        }
        BlockState next = BlockFormToggles.next(worn,
                new BlockFormToggles.Place(wearer.getWorld(), wearer.getBlockPos(), wearer.getYaw()));
        if (next != worn) change(wearer, next, true);
    }

    /**
     * Puts {@code next} on the wearer in place of the block they wear, with its sound.
     *
     * @param confirm whether a change with no sound of its own still clicks for the wearer
     * @return whether it changed
     */
    public static boolean change(ServerPlayerEntity wearer, BlockState next, boolean confirm) {
        BlockState before = wornBy(wearer);
        if (before == null || before == next) return false;
        // Mid-transformation the form is on its way in or out; a switch now would be sent over it.
        if (((parzival.cataclysm.character.build.power.morphing.MorphHolder) wearer).cataclysm$getTransition().isRunning()) return false;
        if (!MorphManager.switchBlock(wearer, next)) return false;

        BlockFormSounds.play(wearer, before, next, confirm);
        if (BlockFormToggles.isPressedButton(next) && !BlockFormToggles.isPressedButton(before)) {
            RELEASES.put(wearer.getUuid(), pressTicksOf(next));
        }
        return true;
    }

    /**
     * What a block form does by itself each tick, wherever it is.
     *
     * <ul>
     *   <li><b>Water stays where it is.</b> A form set down in water is waterlogged, as a placed block
     *       would be. Once it moves off, the water does not come with it, so a walking form is never
     *       waterlogged — bar a sea pickle, whose water is what keeps it alive. A lit campfire under
     *       water goes out, set down or not.</li>
     *   <li><b>Hung on the wall it touches.</b> A lever, button, torch, sign or banner walked up
     *       against a wall goes onto that wall, facing out from it, flush against it
     *       ({@link #hang}); off the wall again, it goes back down onto the floor, rather than
     *       floating along on a wall that is not there.</li>
     *   <li><b>Hung from the ceiling it crawls along</b> ({@link BlockFormClimbing}): a lever or
     *       button becomes that ceiling's, and drops back to the floor's when it lets go.</li>
     * </ul>
     */
    public static void keepUp(ServerPlayerEntity wearer) {
        BlockState worn = wornBy(wearer);
        if (worn == null) return;

        World world = wearer.getWorld();
        BlockPos at = wearer.getBlockPos();
        boolean snapped = BlockMorphHandler.isSnapped(wearer);
        boolean underwater = world.getFluidState(at).isIn(net.minecraft.registry.tag.FluidTags.WATER);
        int hanging = BlockFormClimbing.isOnCeiling(wearer) ? UNDER_CEILING.merge(wearer.getUuid(), 1, Integer::sum) : 0;
        if (hanging == 0) UNDER_CEILING.remove(wearer.getUuid());

        if (worn.contains(Properties.WATERLOGGED)) {
            boolean wet = worn.get(Properties.WATERLOGGED);
            if (snapped && underwater && !wet) {
                change(wearer, putOut(worn.with(Properties.WATERLOGGED, true)), false);
                return;
            }
            if (!snapped && wet && !(worn.getBlock() instanceof net.minecraft.block.SeaPickleBlock)) {
                change(wearer, worn.with(Properties.WATERLOGGED, false), false);
                return;
            }
        }
        if (underwater && putOut(worn) != worn) {
            change(wearer, putOut(worn), false);
            return;
        }
        BlockState sensed = sensed(wearer, worn);
        if (sensed != worn) {
            change(wearer, sensed, false);
            return;
        }
        if (snapped) return;

        Direction wall = BlockFormClimbing.wallOf(wearer, wearer.getHorizontalFacing());
        if (wall != null) {
            var facing = BlockFormToggles.facingOf(worn);
            if (BlockFormToggles.isWallVariant(worn) && facing != null && worn.get(facing) == wall.getOpposite()) return;
            if (hang(wearer, worn, wall)) return;
        }
        if (hanging >= CEILING_TICKS) {
            if (BlockFormToggles.isCeilingVariant(worn)) return;
            // The cell the top of the form is in, which is the one under the ceiling.
            BlockPos under = BlockPos.ofFloored(wearer.getX(), wearer.getBoundingBox().maxY - 0.5D, wearer.getZ());
            BlockState hung = BlockFormToggles.hangUnder(worn, new BlockFormToggles.Place(world, under, wearer.getYaw()));
            if (hung != null) {
                change(wearer, hung, false);
                return;
            }
        }
        if (wearer.isOnGround() || BlockFormToggles.isWallVariant(worn) || BlockFormToggles.isCeilingVariant(worn)) {
            BlockState grounded = BlockFormToggles.grounded(worn, new BlockFormToggles.Place(world, at, wearer.getYaw()));
            if (grounded != worn) change(wearer, grounded, false);
        }
    }

    /**
     * What a sensing block form feels where it is, set down or walking — and, being a power source,
     * passes on to whatever it is against ({@code BlockFormAnchors}):
     *
     * <ul>
     *   <li><b>A pressure plate</b> is pressed by anything standing on it, and for a second after its
     *       wearer's sneak. A weighted one gives power by how many, as the real one counts them:
     *       fifteen for full power on gold, a hundred and fifty on iron.</li>
     *   <li><b>A daylight detector</b> reads the sky over it once a second, as the real one does:
     *       brightest at noon, or, inverted, at night.</li>
     * </ul>
     */
    private static BlockState sensed(ServerPlayerEntity wearer, BlockState worn) {
        net.minecraft.block.Block block = worn.getBlock();
        World world = wearer.getWorld();

        if (block instanceof net.minecraft.block.AbstractPressurePlateBlock) {
            int standing = world.getOtherEntities(wearer, wearer.getBoundingBox().stretch(0.0D, 0.25D, 0.0D),
                    entity -> !entity.isSpectator() && !entity.canAvoidTraps()).size();
            // Its wearer stepping on it themselves, with sneak.
            if (STEPPED_ON.containsKey(wearer.getUuid())) standing++;
            if (block instanceof net.minecraft.block.WeightedPressurePlateBlock weighted && worn.contains(Properties.POWER)) {
                int weight = weighted.weight;
                int counted = Math.min(standing, weight);
                int power = counted > 0 ? net.minecraft.util.math.MathHelper.ceil((float) counted / weight * 15.0F) : 0;
                return worn.with(Properties.POWER, power);
            }
            if (worn.contains(Properties.POWERED)) return worn.with(Properties.POWERED, standing > 0);
            return worn;
        }

        if (block instanceof net.minecraft.block.DaylightDetectorBlock && worn.contains(Properties.POWER)
                && worn.contains(Properties.INVERTED) && world.getTime() % 20L == 0L
                && world.getDimension().hasSkyLight()) {
            BlockPos at = BlockPos.ofFloored(wearer.getBoundingBox().getCenter());
            int light = world.getLightLevel(net.minecraft.world.LightType.SKY, at) - world.getAmbientDarkness();
            float angle = world.getSkyAngleRadians(1.0F);
            if (worn.get(Properties.INVERTED)) {
                light = 15 - light;
            } else if (light > 0) {
                float toward = angle < (float) Math.PI ? 0.0F : (float) Math.PI * 2.0F;
                angle += (toward - angle) * 0.2F;
                light = Math.round(light * net.minecraft.util.math.MathHelper.cos(angle));
            }
            return worn.with(Properties.POWER, net.minecraft.util.math.MathHelper.clamp(light, 0, 15));
        }
        return worn;
    }

    /** {@code state} with any campfire in it put out. */
    private static BlockState putOut(BlockState state) {
        return state.getBlock() instanceof net.minecraft.block.CampfireBlock && state.contains(Properties.LIT)
                ? state.with(Properties.LIT, false)
                : state;
    }

    /**
     * Hangs a walking form on the wall its box is pressed against: the form's wall placement facing
     * out from that wall ({@link BlockFormToggles#hangOn}), moved so its back is flat against the
     * wall's face. A floor button pressed against a wall touches it with its middle, half a block
     * out from where a wall button's back would be, so the wearer is moved that far in with it.
     *
     * @return whether it hung
     */
    private static boolean hang(ServerPlayerEntity wearer, BlockState worn, Direction wall) {
        net.minecraft.util.math.Box box = wearer.getBoundingBox();
        // The wall's face is on the grid; the box only touches it to within floating point.
        double face = Math.round(switch (wall) {
            case WEST -> box.minX;
            case EAST -> box.maxX;
            case NORTH -> box.minZ;
            default -> box.maxZ;
        });
        double y = wearer.getY();
        double x = wearer.getX();
        double z = wearer.getZ();
        // A wall placement's back is at the edge of its block space, half a block from its middle.
        double reach = 0.5D;
        switch (wall) {
            case WEST -> x = face + reach;
            case EAST -> x = face - reach;
            case NORTH -> z = face + reach;
            default -> z = face - reach;
        }

        World world = wearer.getWorld();
        BlockPos cell = BlockPos.ofFloored(x, y + 1.0E-3D, z);
        BlockState hung = BlockFormToggles.hangOn(worn, wall, new BlockFormToggles.Place(world, cell, wearer.getYaw()));
        if (hung == null) return false;

        net.minecraft.util.math.Box body = BlockFormShape.bodyOf(hung);
        switch (wall) {
            case WEST -> x = face - body.minX;
            case EAST -> x = face - body.maxX;
            case NORTH -> z = face - body.minZ;
            default -> z = face - body.maxZ;
        }
        if (!world.isSpaceEmpty(wearer, body.offset(x, y, z))) return false;
        if (((parzival.cataclysm.character.build.power.morphing.MorphHolder) wearer).cataclysm$getTransition().isRunning()) return false;

        // Flush first, then onto the wall. Changing first was refused every time: whether a form
        // fits is asked where its wearer stands, and a floor button's wearer stands where the wall
        // button would be half buried in the wall.
        double fromX = wearer.getX(), fromZ = wearer.getZ();
        wearer.requestTeleport(x, y, z);
        if (change(wearer, hung, false)) return true;
        wearer.requestTeleport(fromX, y, fromZ);
        return false;
    }

    @Nullable
    private static BlockState wornBy(ServerPlayerEntity wearer) {
        MorphState worn = MorphManager.get(wearer.getUuid());
        return worn.kind() == MorphState.Kind.BLOCK ? worn.blockState() : null;
    }

    private static int pressTicksOf(BlockState button) {
        return button.getBlock() instanceof ButtonBlock block
                ? block.pressTicks
                : 20;
    }

    private static void tickReleases(MinecraftServer server) {
        STEPPED_ON.replaceAll((wearer, left) -> left - 1);
        STEPPED_ON.values().removeIf(left -> left <= 0);
        if (RELEASES.isEmpty()) return;
        Iterator<Map.Entry<UUID, Integer>> it = RELEASES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Integer> entry = it.next();
            int left = entry.getValue() - 1;
            if (left > 0) {
                entry.setValue(left);
                continue;
            }
            it.remove();

            ServerPlayerEntity wearer = server.getPlayerManager().getPlayer(entry.getKey());
            BlockState worn = wearer == null ? null : wornBy(wearer);
            if (worn != null && BlockFormToggles.isPressedButton(worn)) {
                change(wearer, worn.with(Properties.POWERED, false), false);
            }
        }
    }
}
