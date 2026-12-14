package parzival.cataclysm.character.build.power.sorcery;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.mob.HuskEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.EulerAngle;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.mixin.character.build.power.sorcery.MobEntityGoalsAccessor;

/**
 * Sparring echoes, for trying Sorcery alone (2026-10-20: a clash could not be tested without a second
 * player). Operators only. Invulnerable armour stands with arms, each in a palette no character has; to
 * {@link Sorcery} each is a caster like any other (its state, its clash, its strikes), except that it pays for
 * nothing and takes no damage: losing ends it, in light.
 *
 * <ul>
 *   <li>{@code /sorcery spar}: one ten blocks in front of you, facing you, throwing a stun blast at you every
 *       few seconds, and now and then its beam (2026-12-06): parry the beam, or answer it with your own (Z held,
 *       since 2026-12-12), and the two become a clash, which it fights with dice for its timing and slow swings of its aim;
 *       let a stun blast through and you are stunned.</li>
 *   <li>{@code /sorcery spar bolts}: the same, throwing bolts of any size instead, for parrying, the bubble
 *       and blasts meeting in the air.</li>
 *   <li>{@code /sorcery brawl [2-4]}: that many in a ring in front of you, already in a clash with each
 *       other; bring your beam into it (Z held) to join. With four, you are the fifth, and it goes off.</li>
 *   <li>{@code /sorcery dummy [1-3]}: sparring dummies to try the chain on (2026-10-21): husks with every
 *       goal taken away, standing still and fighting nobody, thrown, launched and kept in the air like any
 *       mob, never dying (whatever would kill one heals it), and showing over its head what each Sorcery hit
 *       did. They heal once left alone for a few seconds.</li>
 *   <li>{@code /sorcery dismiss}: yours, gone. Each also fades after two minutes (a dummy after five), or
 *       when you leave.</li>
 * </ul>
 *
 * <p>In a clash an echo plays the tug ({@link #aim}): winning, it leans its aim out to one side and now and
 * then swings across to the other; losing, it pulls back against wherever the meeting point has been
 * dragged, a moment late and never quite exactly.</p>
 */
final class SorceryEcho {

    /** The single sparring echo's colours, embers and gold; the brawlers' are these and three more. */
    static final Sorcery.Palette PALETTE = new Sorcery.Palette(0xFF7A3D, 0xFFE070);
    private static final Sorcery.Palette[] BRAWLERS = {
            PALETTE,
            new Sorcery.Palette(0x3DD6FF, 0xC8F4FF),   // ice
            new Sorcery.Palette(0xFF3DB4, 0xFFC0E8),   // rose
            new Sorcery.Palette(0x7DFF5A, 0xE4FFB0)    // moss
    };

    private static final int LIFE_TICKS = 2400;

    private enum Mode { STUN, BOLTS, BRAWL }

    private static final class Echo {
        final ArmorStandEntity body;
        final UUID caller;
        final int until;
        final Mode mode;
        final Sorcery.Palette palette;
        int nextShot;
        int nextStrike;
        /** How far off the meeting point it is aiming, in degrees, and where it is swinging to, and until when. */
        float yawOff;
        float pitchOff;
        float yawGoal;
        float pitchGoal;
        int swingUntil;
        /** A brawler whose clash is over fades a moment later. */
        int fadeAt = -1;
        /** What it aims at in a clash: the middle of the others' hands, followed slowly; and which clash. */
        Vec3d aimAt = Vec3d.ZERO;
        Sorcery.Clash aimClash;
        /** Winning: which side it leans to (1 or -1) and how far. Losing: where it last saw the point dragged. */
        int leanSide = 1;
        float leanGoal;
        float seenYaw;
        float seenPitch;

        Echo(ArmorStandEntity body, UUID caller, int until, Mode mode, Sorcery.Palette palette) {
            this.body = body;
            this.caller = caller;
            this.until = until;
            this.mode = mode;
            this.palette = palette;
        }
    }

    private static final Map<UUID, Echo> ECHOES = new HashMap<>();

    /** A sparring dummy: who called it, and until when it stays. */
    private record Dummy(HuskEntity body, UUID caller, int until) {
    }

    private static final Map<UUID, Dummy> DUMMIES = new HashMap<>();
    private static final float DUMMY_HEALTH = 100.0F;
    private static final int DUMMY_LIFE_TICKS = 6000;

    private SorceryEcho() {
    }

    static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> dispatcher.register(
                CommandManager.literal("sorcery")
                        .requires(source -> source.hasPermissionLevel(2))
                        .then(CommandManager.literal("spar")
                                .executes(context -> spar(context.getSource(), Mode.STUN))
                                .then(CommandManager.literal("stun").executes(context -> spar(context.getSource(), Mode.STUN)))
                                .then(CommandManager.literal("bolts").executes(context -> spar(context.getSource(), Mode.BOLTS))))
                        .then(CommandManager.literal("brawl")
                                .executes(context -> brawl(context.getSource(), 4))
                                .then(CommandManager.argument("echoes", IntegerArgumentType.integer(2, 4))
                                        .executes(context -> brawl(context.getSource(),
                                                IntegerArgumentType.getInteger(context, "echoes")))))
                        .then(CommandManager.literal("dummy")
                                .executes(context -> dummy(context.getSource(), 1))
                                .then(CommandManager.argument("count", IntegerArgumentType.integer(1, 3))
                                        .executes(context -> dummy(context.getSource(),
                                                IntegerArgumentType.getInteger(context, "count")))))
                        .then(CommandManager.literal("dismiss").executes(context -> dismissAll(context.getSource())))));
        // A dummy never dies: whatever would kill it heals it, with a flash.
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
            if (!DUMMIES.containsKey(entity.getUuid())) return true;
            entity.setHealth(entity.getMaxHealth());
            Sorcery.event(entity, Sorcery.EVENT_DUMMY_HIT, entity.getEyePos().add(0.0D, 0.7D, 0.0D), Vec3d.ZERO, -1, -1.0F,
                    0xFFFFFF, 0xFFFFFF);
            Sorcery.play(entity, SoundEvents.ITEM_TOTEM_USE, 0.4F, 1.6F);
            return false;
        });
    }

    /** Sends away every dummy {@code player} called; whether there were any. */
    private static boolean dismissDummiesOf(ServerPlayerEntity player) {
        boolean had = false;
        for (Iterator<Dummy> it = DUMMIES.values().iterator(); it.hasNext(); ) {
            Dummy dummy = it.next();
            if (!dummy.caller().equals(player.getUuid())) continue;
            it.remove();
            dummy.body().discard();
            had = true;
        }
        return had;
    }

    /** Sends away every echo {@code player} called; whether there were any. */
    private static boolean dismissOf(ServerPlayerEntity player) {
        boolean had = false;
        for (Iterator<Echo> it = ECHOES.values().iterator(); it.hasNext(); ) {
            Echo echo = it.next();
            if (!echo.caller.equals(player.getUuid())) continue;
            it.remove();
            dismiss(echo.body);
            had = true;
        }
        return had;
    }

    private static int dismissAll(ServerCommandSource source) throws CommandSyntaxException {
        dismissOf(source.getPlayerOrThrow());
        dismissDummiesOf(source.getPlayerOrThrow());
        source.sendFeedback(() -> Text.translatable("command.cataclysm.sorcery.spar.gone"), false);
        return 1;
    }

    private static int spar(ServerCommandSource source, Mode mode) throws CommandSyntaxException {
        ServerPlayerEntity player = source.getPlayerOrThrow();
        if (dismissOf(player)) {
            source.sendFeedback(() -> Text.translatable("command.cataclysm.sorcery.spar.gone"), false);
            return 1;
        }
        ServerWorld world = player.getServerWorld();
        Vec3d at = player.getPos().add(ahead(player).multiply(10.0D));
        ArmorStandEntity body = stand(world, at, player.getY());
        face(body, player.getEyePos());
        Echo echo = new Echo(body, player.getUuid(), Sorcery.now + LIFE_TICKS, mode, PALETTE);
        echo.nextShot = Sorcery.now + 40;
        ECHOES.put(body.getUuid(), echo);
        Sorcery.casterOf(body);
        Sorcery.play(body, SoundEvents.ENTITY_ILLUSIONER_PREPARE_MIRROR, 1.0F, 1.2F);
        source.sendFeedback(() -> Text.translatable(mode == Mode.BOLTS ? "command.cataclysm.sorcery.spar.bolts"
                : "command.cataclysm.sorcery.spar.called"), false);
        return 1;
    }

    /** {@code count} echoes in a ring ten blocks in front of you, already clashing with each other. */
    private static int brawl(ServerCommandSource source, int count) throws CommandSyntaxException {
        ServerPlayerEntity player = source.getPlayerOrThrow();
        dismissOf(player);
        ServerWorld world = player.getServerWorld();
        Vec3d forward = ahead(player);
        Vec3d middle = player.getPos().add(forward.multiply(10.0D));
        List<LivingEntity> bodies = new ArrayList<>();
        // The ring is turned so none of them stands between you and the middle.
        double start = Math.atan2(forward.z, forward.x) + Math.PI / count;
        for (int i = 0; i < count; i++) {
            double angle = start + i * Math.PI * 2.0D / count;
            Vec3d at = middle.add(Math.cos(angle) * 6.0D, 0.0D, Math.sin(angle) * 6.0D);
            Sorcery.Palette palette = BRAWLERS[i % BRAWLERS.length];
            ArmorStandEntity body = stand(world, at, player.getY());
            Echo echo = new Echo(body, player.getUuid(), Sorcery.now + LIFE_TICKS, Mode.BRAWL, palette);
            echo.nextStrike = Sorcery.now + 20 + world.random.nextInt(20);
            ECHOES.put(body.getUuid(), echo);
            Sorcery.casterOf(body);
            bodies.add(body);
        }
        // Where their beams meet: the middle of their hands.
        Vec3d point = Vec3d.ZERO;
        for (LivingEntity body : bodies) {
            face(body, middle.add(0.0D, 1.4D, 0.0D));
            point = point.add(Sorcery.handOf(body));
        }
        point = point.multiply(1.0D / bodies.size());
        Sorcery.startClash(world, bodies, point, false);
        Sorcery.play(player, SoundEvents.ENTITY_ILLUSIONER_PREPARE_MIRROR, 1.0F, 0.9F);
        source.sendFeedback(() -> Text.translatable("command.cataclysm.sorcery.brawl.called", count, count + 1), false);
        return 1;
    }

    /** {@code count} sparring dummies in a row four blocks in front of you, facing you. */
    private static int dummy(ServerCommandSource source, int count) throws CommandSyntaxException {
        ServerPlayerEntity player = source.getPlayerOrThrow();
        dismissDummiesOf(player);
        ServerWorld world = player.getServerWorld();
        Vec3d forward = ahead(player);
        Vec3d side = new Vec3d(-forward.z, 0.0D, forward.x);
        for (int i = 0; i < count; i++) {
            Vec3d at = player.getPos().add(forward.multiply(4.0D)).add(side.multiply((i - (count - 1) * 0.5D) * 2.5D));
            HuskEntity body = EntityType.HUSK.create(world);
            if (body == null) continue;
            BlockPos ground = ground(world, at, player.getY());
            body.refreshPositionAndAngles(at.x, ground.getY(), at.z, 0.0F, 0.0F);
            face(body, player.getEyePos());
            body.setPersistent();
            body.setSilent(true);
            body.setCanPickUpLoot(false);
            body.setCustomName(Text.translatable("entity.cataclysm.sorcery_dummy"));
            body.setCustomNameVisible(true);
            body.equipStack(EquipmentSlot.HEAD, new ItemStack(Items.CARVED_PUMPKIN));
            body.setEquipmentDropChance(EquipmentSlot.HEAD, 0.0F);
            EntityAttributeInstance health = body.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH);
            if (health != null) health.setBaseValue(DUMMY_HEALTH);
            body.setHealth(DUMMY_HEALTH);
            ((MobEntityGoalsAccessor) body).cataclysm$goals().clear(goal -> true);
            ((MobEntityGoalsAccessor) body).cataclysm$targets().clear(goal -> true);
            world.spawnEntity(body);
            DUMMIES.put(body.getUuid(), new Dummy(body, player.getUuid(), Sorcery.now + DUMMY_LIFE_TICKS));
        }
        Sorcery.play(player, SoundEvents.ENTITY_ILLUSIONER_PREPARE_MIRROR, 1.0F, 1.4F);
        source.sendFeedback(() -> Text.translatable("command.cataclysm.sorcery.dummy.called", count), false);
        return 1;
    }

    static boolean isDummy(LivingEntity entity) {
        return DUMMIES.containsKey(entity.getUuid());
    }

    /**
     * Each tick, the dummies: gone once their caller is, or their time is up; otherwise going nowhere of
     * their own accord, facing their caller while they stand, and whole again once left alone a while.
     */
    private static void dummies(MinecraftServer server) {
        for (Iterator<Dummy> it = DUMMIES.values().iterator(); it.hasNext(); ) {
            Dummy dummy = it.next();
            HuskEntity body = dummy.body();
            ServerPlayerEntity caller = server.getPlayerManager().getPlayer(dummy.caller());
            if (body.isRemoved() || caller == null || caller.getWorld() != body.getWorld() || Sorcery.now > dummy.until()) {
                it.remove();
                body.discard();
                continue;
            }
            body.getNavigation().stop();
            body.setTarget(null);
            if (body.isOnGround() && body.getVelocity().horizontalLengthSquared() < 1.0E-3D) {
                Vec3d to = caller.getEyePos().subtract(body.getEyePos());
                float yaw = (float) (MathHelper.atan2(to.z, to.x) * MathHelper.DEGREES_PER_RADIAN) - 90.0F;
                body.setYaw(yaw);
                body.setHeadYaw(yaw);
                body.setBodyYaw(yaw);
            }
            if (body.getHealth() < body.getMaxHealth() && body.age - body.getLastAttackedTime() > 80) body.setHealth(body.getMaxHealth());
        }
    }

    private static Vec3d ahead(ServerPlayerEntity player) {
        Vec3d ahead = player.getRotationVec(1.0F).multiply(1.0D, 0.0D, 1.0D);
        return ahead.lengthSquared() < 1.0E-4D ? new Vec3d(0.0D, 0.0D, 1.0D) : ahead.normalize();
    }

    /** The free block standing on whatever ground is at {@code at}, near {@code height}. */
    private static BlockPos ground(ServerWorld world, Vec3d at, double height) {
        BlockPos pos = BlockPos.ofFloored(at.x, height + 4.0D, at.z);
        for (int i = 0; i < 12 && world.getBlockState(pos.down()).getCollisionShape(world, pos.down()).isEmpty(); i++) {
            pos = pos.down();
        }
        for (int i = 0; i < 8 && !world.getBlockState(pos).getCollisionShape(world, pos).isEmpty(); i++) {
            pos = pos.up();
        }
        return pos;
    }

    /** An echo's body, stood on whatever ground is at {@code at}, near {@code height}. */
    private static ArmorStandEntity stand(ServerWorld world, Vec3d at, double height) {
        BlockPos pos = ground(world, at, height);
        ArmorStandEntity body = new ArmorStandEntity(world, at.x, pos.getY(), at.z);
        body.setShowArms(true);
        body.setInvulnerable(true);
        body.setCustomName(Text.translatable("entity.cataclysm.sorcery_echo"));
        body.setCustomNameVisible(true);
        world.spawnEntity(body);
        return body;
    }

    static boolean isEcho(LivingEntity entity) {
        return ECHOES.containsKey(entity.getUuid());
    }

    /** An echo's own colours, or null for anything that is not one. */
    @Nullable
    static Sorcery.Palette paletteOf(LivingEntity entity) {
        Echo echo = ECHOES.get(entity.getUuid());
        return echo == null ? null : echo.palette;
    }

    /** Beaten in a clash, or caught in one going off: it goes up in light, and is gone. */
    static void defeated(LivingEntity echo, @Nullable LivingEntity by) {
        Echo gone = ECHOES.get(echo.getUuid());
        Sorcery.Palette palette = gone != null ? gone.palette : PALETTE;
        Sorcery.event(echo, Sorcery.EVENT_OBLITERATED, echo.getBoundingBox().getCenter(), echo.getBoundingBox().getCenter(),
                by != null ? by.getId() : -1, 1.0F, palette.primary(), palette.secondary());
        ECHOES.remove(echo.getUuid());
        if (gone != null) dismiss(gone.body);
    }

    private static void dismiss(ArmorStandEntity body) {
        Sorcery.end(body);
        body.discard();
    }

    /**
     * Each tick. In a clash: it plays the tug ({@link #aim}) and strikes by dice. Out of one, sparring: it
     * faces its caller and throws at them now and then. A brawler whose clash is over fades.
     */
    static void tick(MinecraftServer server) {
        Sorcery.Config config = Sorcery.config();
        dummies(server);
        for (Echo echo : new ArrayList<>(ECHOES.values())) {
            ArmorStandEntity body = echo.body;
            if (!ECHOES.containsKey(body.getUuid())) continue;
            ServerPlayerEntity caller = server.getPlayerManager().getPlayer(echo.caller);
            if (body.isRemoved() || caller == null || caller.getWorld() != body.getWorld() || Sorcery.now > echo.until
                    || (echo.fadeAt >= 0 && Sorcery.now >= echo.fadeAt)) {
                ECHOES.remove(body.getUuid());
                dismiss(body);
                continue;
            }
            Sorcery.Caster caster = Sorcery.casterOf(body);
            if (caster.clash != null) {
                // Its own beam, met by nobody yet: kept on its caller. In a clash, the tug.
                if (caster.clash.solo) {
                    face(body, caller.getEyePos());
                } else {
                    aim(echo, caster.clash);
                }
                if (Sorcery.now >= echo.nextStrike) {
                    float roll = body.getRandom().nextFloat();
                    Sorcery.strike(body, roll < 0.22F ? 0 : roll < 0.62F ? 1 : roll < 0.82F ? 2 : 3);
                    echo.nextStrike = Sorcery.now + 9 + body.getRandom().nextInt(8);
                }
                arm(body, true);
            } else if (echo.mode == Mode.BRAWL) {
                if (echo.fadeAt < 0) echo.fadeAt = Sorcery.now + 60;
                arm(body, false);
            } else {
                face(body, caller.getEyePos());
                arm(body, false);
                if (Sorcery.now >= echo.nextShot && caller.isAlive() && !caller.isSpectator()) {
                    shoot(echo, body, config);
                }
            }
            Sorcery.syncEcho(body);
        }
    }

    /** A stun blast, or a bolt of any size and speed, at its caller. */
    private static void shoot(Echo echo, ArmorStandEntity body, Sorcery.Config config) {
        arm(body, true);
        if (echo.mode == Mode.BOLTS) {
            float charge = body.getRandom().nextFloat();
            float swing = body.getRandom().nextFloat() * 0.6F;
            float speed = MathHelper.lerp(swing, config.blastSpeed, config.swungBlastSpeed);
            EnergyBoltEntity.fire(body, EnergyBoltEntity.KIND_BOLT, charge, swing, echo.palette,
                    MathHelper.lerp(charge, config.blastDamage, config.chargedBlastDamage),
                    charge >= 0.5F ? config.chargedBlastRadius * charge : 0.0F, swing * config.swungKnockback, speed,
                    Math.max(10, Math.round(config.blastRange / speed)), 2.0F);
            Sorcery.play(body, SoundEvents.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 0.8F + 0.4F * charge, 1.3F - 0.5F * charge);
            Sorcery.play(body, SoundEvents.ENTITY_ILLUSIONER_CAST_SPELL, 0.6F, 1.6F);
            echo.nextShot = Sorcery.now + 35 + body.getRandom().nextInt(30);
        } else if (body.getRandom().nextInt(3) == 0 && Sorcery.echoBeam(body)) {
            // Now and then its beam (2026-12-06): parry it (right-click) into a clash, or answer it with your own.
            echo.nextShot = Sorcery.now + config.echoBeamTicks + 40 + body.getRandom().nextInt(30);
        } else {
            EnergyBoltEntity.fire(body, EnergyBoltEntity.KIND_STUN, 0.0F, 0.0F, echo.palette, config.stunDamage, 0.0F, 0.0F,
                    config.stunSpeed, config.stunLifeTicks, 3.0F);
            Sorcery.play(body, SoundEvents.ENTITY_SHULKER_SHOOT, 0.9F, 1.4F);
            Sorcery.play(body, SoundEvents.BLOCK_BEACON_DEACTIVATE, 0.6F, 1.8F);
            echo.nextShot = Sorcery.now + 50 + body.getRandom().nextInt(30);
        }
    }

    /**
     * In a clash, the tug ({@code Sorcery.step}): it looks along the line at whoever it is up against (the
     * middle of the others' hands, followed slowly, never snapping after them), off that by its lean, which
     * moves a degree a tick at most, heavily, as a player's view does.
     *
     * <ul>
     *   <li>Winning (the meeting point nearer them): it leans out to one side, twelve to twenty-eight
     *       degrees, and every second and a half to four now and then swings across to the other side, to
     *       drag the point out of line and bend their beam.</li>
     *   <li>Losing: it pulls back the other way from wherever it last saw the point dragged, seen a moment
     *       late and pulled a little more or less than enough, so a quick swing across beats it.</li>
     *   <li>Neither: a small wander.</li>
     * </ul>
     */
    private static void aim(Echo echo, Sorcery.Clash clash) {
        ArmorStandEntity body = echo.body;
        Vec3d hand = Sorcery.handOf(body);
        Vec3d against = Vec3d.ZERO;
        double theirs = 0.0D;
        int others = 0;
        for (LivingEntity member : clash.members) {
            if (member == body) continue;
            Vec3d theirHand = Sorcery.handOf(member);
            against = against.add(theirHand);
            theirs += theirHand.distanceTo(clash.point);
            others++;
        }
        if (others == 0) return;
        against = against.multiply(1.0D / others);
        theirs /= others;
        if (echo.aimClash != clash) {
            echo.aimAt = against;
            echo.aimClash = clash;
            echo.leanSide = body.getRandom().nextBoolean() ? 1 : -1;
            echo.seenYaw = 0.0F;
            echo.seenPitch = 0.0F;
        } else {
            echo.aimAt = echo.aimAt.lerp(against, 0.05D);
        }
        double mine = hand.distanceTo(clash.point);
        float standing = (float) ((mine - theirs) / Math.max(0.01D, mine + theirs));

        // Where the point has been dragged, seen from its hand, as yaw and pitch off the line.
        Vec3d line = echo.aimAt.subtract(hand);
        Vec3d to = clash.point.subtract(hand);
        float offYaw = MathHelper.wrapDegrees(yawOf(to) - yawOf(line));
        float offPitch = pitchOf(to) - pitchOf(line);
        echo.seenYaw += (offYaw - echo.seenYaw) * 0.12F;
        echo.seenPitch += (offPitch - echo.seenPitch) * 0.12F;

        if (standing > 0.08F) {
            if (Sorcery.now >= echo.swingUntil) {
                if (body.getRandom().nextFloat() < 0.45F) echo.leanSide = -echo.leanSide;
                echo.leanGoal = 12.0F + body.getRandom().nextFloat() * 16.0F;
                echo.swingUntil = Sorcery.now + 30 + body.getRandom().nextInt(50);
            }
            echo.yawGoal = echo.leanSide * echo.leanGoal;
            echo.pitchGoal = (body.getRandom().nextFloat() - 0.5F) * 4.0F;
        } else if (standing < -0.08F) {
            float pull = 1.0F + 0.5F * body.getRandom().nextFloat();
            echo.yawGoal = MathHelper.clamp(-echo.seenYaw * pull * 2.2F, -30.0F, 30.0F);
            echo.pitchGoal = MathHelper.clamp(-echo.seenPitch * pull * 2.2F, -20.0F, 20.0F);
        } else if (Sorcery.now >= echo.swingUntil) {
            echo.yawGoal = (body.getRandom().nextFloat() * 2.0F - 1.0F) * 6.0F;
            echo.pitchGoal = (body.getRandom().nextFloat() * 2.0F - 1.0F) * 2.0F;
            echo.swingUntil = Sorcery.now + 20 + body.getRandom().nextInt(30);
        }
        float reach = echo.mode == Mode.BRAWL ? 20.0F : 30.0F;
        echo.yawGoal = MathHelper.clamp(echo.yawGoal, -reach, reach);
        echo.yawOff += MathHelper.clamp(echo.yawGoal - echo.yawOff, -1.0F, 1.0F);
        echo.pitchOff += MathHelper.clamp(echo.pitchGoal - echo.pitchOff, -0.6F, 0.6F);
        face(body, echo.aimAt);
        body.setYaw(body.getYaw() + echo.yawOff);
        body.setHeadYaw(body.getYaw());
        body.setBodyYaw(body.getYaw());
        body.setPitch(MathHelper.clamp(body.getPitch() + echo.pitchOff, -80.0F, 80.0F));
    }

    /** Its casting arm out along its look while it casts, down by its side otherwise. */
    private static void arm(ArmorStandEntity body, boolean casting) {
        body.setRightArmRotation(casting ? new EulerAngle(body.getPitch() - 90.0F, 0.0F, 0.0F) : new EulerAngle(-10.0F, 0.0F, 10.0F));
    }

    /** The yaw and pitch, in degrees, of looking along {@code direction}. */
    private static float yawOf(Vec3d direction) {
        return (float) (MathHelper.atan2(direction.z, direction.x) * MathHelper.DEGREES_PER_RADIAN) - 90.0F;
    }

    private static float pitchOf(Vec3d direction) {
        double flat = Math.sqrt(direction.x * direction.x + direction.z * direction.z);
        return (float) -(MathHelper.atan2(direction.y, flat) * MathHelper.DEGREES_PER_RADIAN);
    }

    /** Turns it to look at {@code target}, head and body. */
    private static void face(LivingEntity body, Vec3d target) {
        Vec3d to = target.subtract(body.getEyePos());
        double flat = Math.sqrt(to.x * to.x + to.z * to.z);
        float yaw = (float) (MathHelper.atan2(to.z, to.x) * MathHelper.DEGREES_PER_RADIAN) - 90.0F;
        float pitch = (float) -(MathHelper.atan2(to.y, flat) * MathHelper.DEGREES_PER_RADIAN);
        body.setYaw(yaw);
        body.setHeadYaw(yaw);
        body.setBodyYaw(yaw);
        body.setPitch(pitch);
    }
}
