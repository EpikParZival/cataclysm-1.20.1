package parzival.cataclysm.character.build.power.illagerrts.raid;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.HuskEntity;
import net.minecraft.entity.mob.EvokerEntity;
import net.minecraft.entity.mob.PillagerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Difficulty;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.character.build.power.illagerrts.rts.RaidAftermath;
import parzival.cataclysm.character.build.power.illagerrts.rts.RtsActors;
import parzival.cataclysm.character.build.power.illagerrts.rts.RtsEngine;

final class CaptainEventCommand {
    private static final String DEMO = "cataclysm_event_captain";
    private static final String PROP = "cataclysm_event_prop";
    private static final String ORIGIN = "cataclysm_event_source_";
    private static final String DUELLIST = "cataclysm_event_duellist";
    private static final String EXPIRES = "cataclysm_event_until_";
    private static final int RANGE = 32;
    private static final Map<ServerWorld, Map<Entity, Long>> props = new WeakHashMap<>();

    private CaptainEventCommand() {}

    @FunctionalInterface
    interface Action {
        boolean play(ServerCommandSource source, RaiderEntity captain) throws CommandSyntaxException;
    }

    static final class Group {
        private final CaptainKind kind;
        private final Map<String, Action> events = new LinkedHashMap<>();
        Group(CaptainKind kind) { this.kind = kind; }
        void event(String id, Action action) {
            if (events.putIfAbsent(id, action) != null) throw new IllegalStateException("Duplicate captain event " + id);
        }

        LiteralArgumentBuilder<ServerCommandSource> node() {
            var node = CommandManager.literal(kind.id).executes(ctx -> {
                ctx.getSource().sendFeedback(() -> Text.literal(kind.title + " events: " + String.join(", ", events.keySet())), false);
                return 1;
            });
            events.forEach((id, action) -> node.then(CommandManager.literal(id)
                .executes(ctx -> play(ctx.getSource(), kind, id, action))));
            return node;
        }
    }

    static LiteralArgumentBuilder<ServerCommandSource> commands() {
        var root = CommandManager.literal("captain_event").requires(s -> s.hasPermissionLevel(2)
                || s.getEntity() instanceof ServerPlayerEntity p && RtsEngine.authorized(p))
            .executes(ctx -> {
                ctx.getSource().sendFeedback(() -> Text.literal("Choose beast_tamer, duskbinder or illusioner to list events. Use clear to remove your nearby event captains and practice actors."), false);
                return 1;
            });
        for (var kind : CaptainKind.values()) {
            var group = new Group(kind);
            switch (kind) {
                case BEAST_TAMER -> BeastTamerEvents.register(group);
                case DUSKBINDER -> DuskbinderEvents.register(group);
                case ILLUSIONER -> IllusionerEvents.register(group);
            }
            root.then(group.node());
        }
        return root.then(CommandManager.literal("clear").executes(ctx -> clear(ctx.getSource())));
    }

    private static String ownerTag(ServerCommandSource s) {
        return "cataclysm_event_owner_" + (s.getEntity() == null ? "server" : s.getEntity().getUuidAsString());
    }

    private static int play(ServerCommandSource s, CaptainKind kind, String id, Action action) throws CommandSyntaxException {
        var world = s.getWorld();
        if (world.getDifficulty() == Difficulty.PEACEFUL) {
            s.sendError(Text.literal("Captain events need Easy difficulty or higher."));
            return 0;
        }
        var owner = ownerTag(s);
        var pos = s.getPosition();
        var captain = world.getEntitiesByClass(RaiderEntity.class, Box.of(pos, RANGE * 2, RANGE * 2, RANGE * 2),
                e -> CaptainKind.of(e) == kind && e.isAlive() && (!e.isAiDisabled() || id.equals("last_stand")
                        && e instanceof net.minecraft.entity.mob.IllusionerEntity illusioner && StarfallLastStand.active(illusioner))
                    && e.squaredDistanceTo(pos) <= RANGE * RANGE
                    && (kind != CaptainKind.BEAST_TAMER || mounted((PillagerEntity)e))
                    && readyForShowcase(e, id)
                    && e.getRaid() == null && !RoyalGuards.isEscortMember(e) && !RaidAftermath.active(e)
                    && !StoppedRaids.get(world).shouldRemove(e)
                    && (!e.getCommandTags().contains(DEMO) || e.getCommandTags().contains(owner)))
            .stream().min(Comparator.comparingDouble(e -> e.squaredDistanceTo(pos))).orElse(null);
        boolean created = captain == null;
        if (created) {
            for (float offset : new float[]{0, -30, 30, -60, 60}) {
                var feet = placeNear(world, pos, s.getRotation().y + offset, 6);
                if (feet == null) continue;
                captain = RaidCaptains.create(kind, world, Vec3d.ofBottomCenter(feet));
                if (captain != null) break;
            }
            if (captain == null) {
                s.sendError(Text.literal("No room for " + kind.title + ". Stand near open ground and try again."));
                return 0;
            }
            mark(captain, owner);
            if (captain.hasVehicle()) mark(captain.getVehicle(), owner);
        }
        boolean started = false;
        try {
            started = action.play(s, captain);
            if (started) s.sendFeedback(() -> Text.literal("Playing " + kind.title + " event: " + id + "."), false);
            return started ? 1 : 0;
        } finally {
            if (created && !started) {
                var mount = captain.getVehicle();
                captain.discard();
                if (mount != null && mount.getCommandTags().contains(owner)) mount.discard();
            }
        }
    }

    private static boolean readyForShowcase(RaiderEntity captain, String event) {
        if (!(captain instanceof EvokerEntity evoker)) return true;
        return switch (event) {
            case "overload_with_totem" -> !Duskbinder.wardShattered(evoker) && Duskbinder.wardTotemEnabled(evoker);
            case "overload_without_totem" -> !Duskbinder.wardShattered(evoker);
            default -> true;
        };
    }

    private static boolean mounted(PillagerEntity rider) {
        var beast = BeastTamer.mount(rider);
        return beast != null && beast.isAlive() && !beast.isAiDisabled() && !RaidAftermath.active(beast);
    }

    private static void mark(Entity e, String owner) {
        e.addCommandTag(DEMO);
        e.addCommandTag(owner);
    }

    private static int clear(ServerCommandSource s) {
        var pos = s.getPosition();
        var owner = ownerTag(s);
        var found = s.getWorld().getEntitiesByClass(Entity.class, Box.of(pos, 128, 128, 128),
            e -> e.squaredDistanceTo(pos) <= 64 * 64 && (e.getCommandTags().contains(DEMO) || e.getCommandTags().contains(PROP)) && e.getCommandTags().contains(owner));
        found.forEach(Entity::discard);
        s.sendFeedback(() -> Text.literal("Removed " + found.size() + " of your event actors within 64 blocks."), false);
        return found.size();
    }

    static @Nullable BlockPos placeNear(ServerWorld world, Vec3d pos, float yaw, double distance) {
        return RtsActors.standingPosition(world, BlockPos.ofFloored(pos.add(Vec3d.fromPolar(0, yaw).multiply(distance))).down());
    }

    static @Nullable LivingEntity target(ServerCommandSource s, RaiderEntity captain, double range) {
        var current = captain.getTarget();
        if (usableTarget(captain, current, range)) return current;
        var world = s.getWorld();
        var nearest = world.getEntitiesByClass(LivingEntity.class, captain.getBoundingBox().expand(range),
            e -> usableTarget(captain, e, range)).stream()
            .min(Comparator.comparingDouble(captain::squaredDistanceTo)).orElse(null);
        return nearest != null ? nearest : dummy(s, captain, range);
    }

    static @Nullable HuskEntity dummy(ServerCommandSource s, RaiderEntity captain) {
        var opponent = dummy(s, captain, 16);
        if (opponent != null) opponent.addCommandTag(DUELLIST);
        return opponent;
    }

    private static @Nullable HuskEntity dummy(ServerCommandSource s, RaiderEntity captain, double range) {
        var world = s.getWorld();
        // An undead target keeps an empty test arena independent of village counts and raid rewards.
        for (float offset : new float[]{0, 40, -40, 90, -90, 180}) {
            var pos = placeNear(world, captain.getPos(), s.getRotation().y + offset, Math.min(8, range - 1));
            if (pos == null) continue;
            var dummy = EntityType.HUSK.create(world);
            if (dummy == null) break;
            dummy.refreshPositionAndAngles(pos, s.getRotation().y + 180, 0);
            if (!world.isSpaceEmpty(dummy) || !usableTarget(captain, dummy, range)) continue;
            temporary(dummy, s, captain);
            dummy.setAiDisabled(true);
            dummy.setSilent(true);
            dummy.setCustomName(Text.literal("Practice Target"));
            if (world.spawnEntity(dummy)) return dummy;
        }
        return null;
    }

    private static boolean usableTarget(RaiderEntity captain, @Nullable LivingEntity e, double range) {
        return e != null && !(e instanceof PlayerEntity) && captain.squaredDistanceTo(e) <= range * range
            && RaidCaptains.canAttack(captain, e) && captain.canSee(e);
    }

    static boolean allowsPracticeTarget(RaiderEntity caster, Entity target) {
        if (!target.getCommandTags().contains(PROP)) return true;
        if (target.getCommandTags().contains(DUELLIST)) return false;
        Entity director = caster instanceof WarbeastEntity && caster.getFirstPassenger() instanceof PillagerEntity p ? p : caster;
        return target.getCommandTags().contains(ORIGIN + director.getUuidAsString());
    }

    /** Mark before spawning. The deadline survives saving and unloading chunks. */
    static void temporary(Entity entity, ServerCommandSource source, RaiderEntity captain) {
        entity.addCommandTag(PROP);
        entity.addCommandTag(ownerTag(source));
        entity.addCommandTag(ORIGIN + captain.getUuidAsString());
        entity.addCommandTag(EXPIRES + (entity.getWorld().getTime() + 700));
        if (entity instanceof MobEntity mob) {
            var nbt = new NbtCompound();
            mob.writeCustomDataToNbt(nbt);
            nbt.putString("DeathLootTable", "minecraft:empty");
            mob.readCustomDataFromNbt(nbt);
            mob.setCanPickUpLoot(false);
            mob.disableExperienceDropping();
        }
    }

    static void trackProps() {
        ServerEntityEvents.ENTITY_LOAD.register((e, w) -> {
            for (String tag : e.getCommandTags()) if (tag.startsWith(EXPIRES)) {
                try {
                    props.computeIfAbsent(w, k -> new LinkedHashMap<>()).put(e, Long.parseLong(tag.substring(EXPIRES.length())));
                } catch (NumberFormatException ignored) {}
                break;
            }
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((e, w) -> {
            var expiries = props.get(w);
            if (expiries != null) expiries.remove(e);
        });
        ServerTickEvents.END_WORLD_TICK.register(w -> {
            var expiries = props.get(w);
            if (expiries == null || expiries.isEmpty() || w.getTime() % 10 != 0) return;
            var due = new ArrayList<Entity>();
            expiries.forEach((e, until) -> { if (w.getTime() >= until) due.add(e); });
            due.forEach(Entity::discard);
        });
        ServerWorldEvents.UNLOAD.register((s, w) -> props.remove(w));
    }
}
