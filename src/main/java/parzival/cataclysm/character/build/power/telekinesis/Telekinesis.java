package parzival.cataclysm.character.build.power.telekinesis;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.FallingBlockEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.TntEntity;
import net.minecraft.entity.boss.WitherEntity;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ExplosiveProjectileEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.entity.vehicle.AbstractMinecartEntity;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.packet.s2c.play.ExperienceBarUpdateS2CPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.CharacterPower;
import parzival.cataclysm.character.build.power.PowerSlots;
import parzival.cataclysm.character.build.power.sorcery.EnergyBoltEntity;
import parzival.cataclysm.character.build.power.sorcery.Sorcery;
import parzival.cataclysm.character.build.power.sorcery.SorcerySounds;
import parzival.cataclysm.combat.Combo;
import parzival.cataclysm.combat.kinetic.CrookedBlock;
import parzival.cataclysm.combat.kinetic.CrookedBlockEntity;
import parzival.cataclysm.combat.kinetic.KineticSounds;
import parzival.cataclysm.combat.kinetic.Kinetics;

/**
 * Telekinesis (2026-10-22: "lift entities and blocks... offensive and defensive... you could pull the thing closer
 * with the scroll wheel, or push it further away... it needs to feel powerful"), Parzival's and Kjenta's, on
 * their second hotbar slot; beside Sorcery, and on its chain ({@link Combo}): every throw, slam and crash a link,
 * every hurt by them as much harder as the chain is, and what it holds up counts as in the air for everyone's
 * juggles.
 *
 * <table>
 *   <tr><th>Input</th><th>Does</th></tr>
 *   <tr><td>hold X</td><td>takes hold of what you look at, within {@code reach}: anything living, an item, a
 *       block (out of the world, {@link LiftedBlockEntity}), and holds it where you look, as far off as it
 *       was; let go, and it goes on as it was going (2026-10-23: swept round and let go, it flies on as fast)</td></tr>
 *   <tr><td>the wheel, holding</td><td>closer, or further away</td></tr>
 *   <tr><td>Z, holding</td><td>hurled, hard, the way you look</td></tr>
 *   <tr><td>middle mouse, holding</td><td>slammed into the ground under it</td></tr>
 *   <tr><td>Z</td><td>the push: everything in front of you thrown away, projectiles turned back</td></tr>
 *   <tr><td>hold right-click</td><td>the barrier: projectiles coming at you stop dead in the air in front of you
 *       and anything rushing you is slowed; let go, and everything it stopped is flung back the way you
 *       look</td></tr>
 * </table>
 *
 * <h2>With Sorcery (2026-10-23: "having both powers simultaneously activates extra abilities or combos")</h2>
 * <p>What you hold stays held a while off the slot, so Sorcery can be turned on it ({@link #fuse}): a bolt into it
 * fills it with your power (<b>INFUSE</b>, up to three times), and it goes off the next time it strikes anything
 * (<b>DETONATE</b>); a stun blast into it leaves it hanging in the air where it is (<b>SUSPEND</b>); any other
 * Sorcery hit on it knocks it out of your grip, far (<b>HOME RUN</b>). A bolt into a block lying loose does the
 * same to it ({@link #boltStruck}). And they are links of the chain, for its combos made of combos.</p>
 *
 * <p>Lifting blocks is set aside for now ({@code liftBlocks}, off: 2026-11-06, "the block telekinesis still feels
 * very wonky"; to be built again on the Sable backport the user is making); what is written for blocks here
 * stays for then, and for the blocks a wall broken through throws.</p>
 *
 * <p>Anything thrown is sent flying ({@link Kinetics}): a wall it meets hurts it, dents, or gives. Someone held
 * struggles ({@code TelekinesisStruggle} on their own screen: the keys it shows, quickly, before the hold wears
 * them down), and is let go after {@code playerHoldTicks} anyway. Held while you change slot (to Sorcery, say),
 * it stays held for {@code offSlotTicks}. Paid in experience, smoothly, a share of the bar however high your
 * level, then hunger.</p>
 */
public final class Telekinesis implements CharacterPower {

    public static final Telekinesis INSTANCE = new Telekinesis();
    public static final Identifier SPELL_ID = Cataclysm.id("telekinesis");
    /** S2C: what someone's telekinesis is doing (flags), on what, in which colours; to them and everyone who sees them. */
    public static final Identifier STATE = Cataclysm.id("telekinesis_state");
    /** S2C: a moment of it (a push, a hurl, a slam...), for the clients to draw. */
    public static final Identifier EVENT = Cataclysm.id("telekinesis_event");
    /** S2C: something filled with power or hung in the air, for how long (0: no more), in whose colours. */
    public static final Identifier MARK = Cataclysm.id("telekinesis_mark");
    /** C2S: someone held pressed the key their struggle asked for. */
    public static final Identifier STRUGGLE = Cataclysm.id("telekinesis_struggle");

    public static final int HOLDING = 1;
    public static final int BARRIER = 2;

    public static final byte EVENT_GRAB = 0;
    public static final byte EVENT_THROW = 1;
    public static final byte EVENT_HURL = 2;
    public static final byte EVENT_SLAM = 3;
    public static final byte EVENT_PUSH = 4;
    public static final byte EVENT_FLING = 5;
    public static final byte EVENT_INFUSE = 6;
    public static final byte EVENT_DETONATE = 7;
    public static final byte EVENT_SUSPEND = 8;
    public static final byte EVENT_BATTER = 9;
    public static final byte EVENT_ESCAPE = 10;

    public static final byte MARK_INFUSED = 0;
    public static final byte MARK_SUSPENDED = 1;

    /** One player's telekinesis. */
    private static final class Grip {
        @Nullable Entity held;
        double distance;
        int since;
        int offSlotSince = -1;
        /** A held player's struggle: how far along, and their last key. */
        float struggle;
        int lastStruggle = -1000;
        boolean barrier;
        final List<Caught> caught = new ArrayList<>();
        int pushReadyAt;
        int grabReadyAt;
        int sentFlags = -1;
        int sentTarget = -2;
        final Map<UUID, Integer> swung = new HashMap<>();
    }

    /** A projectile the barrier stopped: whether it had gravity, and a fireball's push. */
    private record Caught(ProjectileEntity projectile, boolean gravity, @Nullable Vec3d power) {
    }

    /** Something filled with someone's power: whose, until when, how many times over, in their colours. */
    private record Infusion(@Nullable UUID by, int until, int charges, Sorcery.Palette palette) {
    }

    /** Something hung in the air: by whom, until when. */
    private record Suspension(@Nullable UUID by, int until) {
    }

    private static final Map<UUID, Grip> GRIPS = new HashMap<>();
    private static final Map<Entity, Infusion> INFUSED = new IdentityHashMap<>();
    private static final Map<Entity, Suspension> SUSPENDED = new IdentityHashMap<>();
    private static int now;

    private Telekinesis() {
    }

    public static void register() {
        load();
        TelekinesisEntities.register();
        ServerTickEvents.END_SERVER_TICK.register(Telekinesis::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            Grip grip = GRIPS.remove(handler.player.getUuid());
            if (grip != null) letGo(handler.player, grip, Vec3d.ZERO, false);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            GRIPS.clear();
            INFUSED.clear();
            SUSPENDED.clear();
        });
        ServerPlayNetworking.registerGlobalReceiver(STRUGGLE, (server, player, handler, buf, sender) -> server.execute(() -> struggled(player)));
    }

    @Override
    public Text name() {
        return Text.translatable("power.cataclysm.telekinesis");
    }

    @Override
    public Identifier spellId() {
        return SPELL_ID;
    }

    /** Spell Engine's own cast of the icon's spell. Everything here runs off the keys instead. */
    @Override
    public void onPrimary(ServerPlayerEntity player) {
    }

    private static Grip gripOf(ServerPlayerEntity player) {
        return GRIPS.computeIfAbsent(player.getUuid(), id -> new Grip());
    }

    /** Whether anyone's telekinesis is holding {@code entity}: in the air, for everyone's juggles. */
    public static boolean held(Entity entity) {
        for (Grip grip : GRIPS.values()) if (grip.held == entity) return true;
        return false;
    }

    /** Whether {@code entity} hangs in the air where a stun blast left it ({@link #fuse}). */
    public static boolean suspended(Entity entity) {
        return SUSPENDED.containsKey(entity);
    }

    // -------------------------------------------------------------------------
    // The keys
    // -------------------------------------------------------------------------

    /** X down: take hold of what you look at. */
    @Override
    public void onPrimaryDown(ServerPlayerEntity player) {
        Grip grip = gripOf(player);
        if (grip.held != null || grip.barrier || now < grip.grabReadyAt) return;
        Config config = config();
        ServerWorld world = player.getServerWorld();
        Vec3d eye = player.getEyePos();
        Vec3d look = player.getRotationVec(1.0F);
        Vec3d end = eye.add(look.multiply(config.reach));
        BlockHitResult block = world.raycast(new RaycastContext(eye, end, RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, player));
        double blockDistance = block.getType() == HitResult.Type.MISS ? config.reach : block.getPos().distanceTo(eye);
        EntityHitResult entityHit = ProjectileUtil.raycast(player, eye, eye.add(look.multiply(blockDistance)),
                player.getBoundingBox().stretch(look.multiply(blockDistance)).expand(1.0D),
                entity -> entity != player && grabbable(entity), blockDistance * blockDistance);
        if (!canPay(player)) {
            sound(player, SoundEvents.BLOCK_REDSTONE_TORCH_BURNOUT, 0.6F, 1.4F);
            return;
        }
        Entity target = null;
        if (entityHit != null) {
            target = entityHit.getEntity();
        } else if (block.getType() == HitResult.Type.BLOCK) {
            // Blocks set aside (2026-11-06: "the block telekinesis still feels very wonky"), to be done again on Sable.
            if (config.liftBlocks) target = liftBlock(world, player, block.getBlockPos());
        }
        if (target == null) return;
        pay(player, config.grabCost);
        grip.held = target;
        grip.distance = MathHelper.clamp(target.getBoundingBox().getCenter().distanceTo(eye), config.minDistance, config.reach);
        grip.since = now;
        grip.offSlotSince = -1;
        grip.struggle = 0.0F;
        grip.swung.clear();
        unsuspend(target);
        if (target instanceof LiftedBlockEntity lifted) lifted.hold(true, player);
        if (target instanceof MobEntity mob) mob.getNavigation().stop();
        sound(target, KineticSounds.GRAB, 1.0F, 1.0F);
        event(player, EVENT_GRAB, target.getBoundingBox().getCenter(), look, 0);
    }

    /**
     * X up: let go, and it goes on as it was going (2026-10-23: "keep the velocity... so you can just sweep to the
     * side and they still go at the same speed"): swept round fast, it flies on as fast, through a wall if fast
     * enough; held still, it drops.
     */
    @Override
    public void onPrimary(ServerPlayerEntity player, int heldTicks) {
        Grip grip = GRIPS.get(player.getUuid());
        if (grip == null || grip.held == null) return;
        Config config = config();
        Entity held = grip.held;
        Vec3d velocity = held.getVelocity();
        boolean thrown = velocity.length() >= config.releaseMin;
        letGo(player, grip, velocity, thrown);
        if (thrown) {
            sound(held, KineticSounds.THROW, (float) Math.min(1.4D, 0.5D + velocity.length() * 0.35D), 1.2F);
            event(player, EVENT_THROW, held.getBoundingBox().getCenter(), velocity.normalize(), 0);
            link(player, Sorcery.MOVE_TK_THROW, held);
        }
    }

    /** Z: holding, hurled the way you look; not, the push. */
    @Override
    public void onSecondary(ServerPlayerEntity player) {
        Grip grip = gripOf(player);
        Config config = config();
        if (grip.held != null) {
            if (!canPay(player)) return;
            pay(player, config.hurlCost);
            Entity held = grip.held;
            Vec3d look = player.getRotationVec(1.0F);
            double speed = held instanceof LiftedBlockEntity ? config.hurlBlockSpeed : config.hurlSpeed / Math.sqrt(weight(held));
            letGo(player, grip, look.multiply(speed).add(0.0D, 0.1D, 0.0D), true);
            sound(held, KineticSounds.THROW, 1.3F, 0.85F);
            sound(held, SoundEvents.ITEM_TRIDENT_RIPTIDE_3, 0.7F, 1.2F);
            event(player, EVENT_HURL, held.getBoundingBox().getCenter(), look, 0);
            link(player, Sorcery.MOVE_TK_HURL, held);
            return;
        }
        if (grip.barrier || now < grip.pushReadyAt || !canPay(player)) return;
        pay(player, config.pushCost);
        grip.pushReadyAt = now + config.pushCooldownTicks;
        push(player, config);
    }

    /** Middle mouse, holding: slammed into the ground under it. */
    @Override
    public void onMiddle(ServerPlayerEntity player, boolean down) {
        Grip grip = GRIPS.get(player.getUuid());
        if (!down || grip == null || grip.held == null || !canPay(player)) return;
        Config config = config();
        pay(player, config.slamCost);
        Entity held = grip.held;
        Vec3d ahead = player.getRotationVec(1.0F);
        letGo(player, grip, new Vec3d(ahead.x * 0.2D, -config.slamSpeed, ahead.z * 0.2D), true);
        sound(held, KineticSounds.THROW, 1.2F, 0.7F);
        event(player, EVENT_SLAM, held.getBoundingBox().getCenter(), new Vec3d(0.0D, -1.0D, 0.0D), 0);
        link(player, Sorcery.MOVE_TK_SLAM, held);
    }

    /** The wheel, holding: closer, or further away. */
    @Override
    public void onScroll(ServerPlayerEntity player, int steps) {
        Grip grip = GRIPS.get(player.getUuid());
        if (grip == null || grip.held == null || steps == 0) return;
        Config config = config();
        grip.distance = MathHelper.clamp(grip.distance + steps * config.scrollStep, config.minDistance, config.reach);
        player.getServerWorld().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME,
                SoundCategory.PLAYERS, 0.4F, steps > 0 ? 0.7F : 1.3F);
    }

    /** Right-click on the slot: the barrier up while it is held; let go, everything it stopped flung back. */
    @Override
    public void onUse(ServerPlayerEntity player, boolean down) {
        Grip grip = gripOf(player);
        if (down) {
            if (grip.held != null || grip.barrier || !canPay(player)) return;
            pay(player, config().barrierCost);
            grip.barrier = true;
            sound(player, SoundEvents.BLOCK_BEACON_ACTIVATE, 0.6F, 1.6F);
            return;
        }
        if (grip.barrier) dropBarrier(player, grip, true);
    }

    // -------------------------------------------------------------------------
    // Every tick
    // -------------------------------------------------------------------------

    private static void tick(MinecraftServer server) {
        now = server.getTicks();
        Config config = config();
        for (Iterator<Map.Entry<UUID, Grip>> it = GRIPS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Grip> entry = it.next();
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(entry.getKey());
            Grip grip = entry.getValue();
            if (player == null) {
                it.remove();
                continue;
            }
            boolean owns = PowerSlots.owns(player, INSTANCE) && player.isAlive() && !player.isSpectator();
            if (!owns) {
                if (grip.held != null) letGo(player, grip, Vec3d.ZERO, false);
                if (grip.barrier) dropBarrier(player, grip, false);
            }
            boolean onSlot = PowerSlots.resolve(player).orElse(null) == INSTANCE;
            if (grip.held != null) holding(player, grip, onSlot, config);
            if (grip.barrier) barrier(player, grip, onSlot, config);
            sendState(player, grip);
        }
        infusions(server);
        suspensions(config);
    }

    /** Holding something: where you look, as far off as it is held, struggling, paid for as it goes. */
    private static void holding(ServerPlayerEntity player, Grip grip, boolean onSlot, Config config) {
        Entity held = grip.held;
        if (held == null) return;
        if (held.isRemoved() || !held.isAlive() || held.getWorld() != player.getWorld()) {
            grip.held = null;
            return;
        }
        // Off the slot (to Sorcery, say): still held, a while.
        if (!onSlot) {
            if (grip.offSlotSince < 0) grip.offSlotSince = now;
            if (now - grip.offSlotSince > config.offSlotTicks) {
                letGo(player, grip, held.getVelocity().multiply(0.3D), false);
                return;
            }
        } else {
            grip.offSlotSince = -1;
        }
        // A player held fights it ({@link #struggled}), worn down as they go; and is let go of in the end anyway.
        if (held instanceof ServerPlayerEntity victim) {
            grip.struggle = Math.max(0.0F, grip.struggle - config.struggleDecayPerSecond / 20.0F);
            if (grip.struggle >= config.struggleNeeded || now - grip.since > config.playerHoldTicks) {
                sound(victim, SoundEvents.BLOCK_CHAIN_BREAK, 1.0F, 1.2F);
                sound(victim, SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK, 0.8F, 1.3F);
                event(player, EVENT_ESCAPE, victim.getBoundingBox().getCenter(), new Vec3d(0.0D, 1.0D, 0.0D), 0);
                letGo(player, grip, held.getVelocity().multiply(0.3D).add(0.0D, 0.3D, 0.0D), false);
                return;
            }
        }
        // Paid as it is held, a little every tick.
        if (!canPay(player)) {
            sound(player, SoundEvents.BLOCK_REDSTONE_TORCH_BURNOUT, 0.6F, 1.4F);
            letGo(player, grip, held.getVelocity().multiply(0.3D), false);
            return;
        }
        pay(player, config.holdCostPerSecond / 20.0F);

        Vec3d point = player.getEyePos().add(player.getRotationVec(1.0F).multiply(grip.distance));
        Vec3d centre = held.getBoundingBox().getCenter();
        double weight = weight(held);
        Vec3d want = point.subtract(centre).multiply(config.spring);
        // Lighter things faster, up to a third again (a chicken is not swung at five blocks a tick).
        double fastest = Math.min(config.followSpeed * 1.3D, config.followSpeed / Math.sqrt(weight));
        if (want.length() > fastest) want = want.normalize().multiply(fastest);
        Vec3d velocity = held.getVelocity().multiply(0.35D).add(want.multiply(0.65D));
        // Things with weight of their own fall a little between ticks; held, they do not.
        if (!(held instanceof LiftedBlockEntity) && !held.hasNoGravity()) velocity = velocity.add(0.0D, 0.04D, 0.0D);
        held.setVelocity(velocity);
        held.velocityModified = true;
        held.fallDistance = 0.0F;
        if (held instanceof MobEntity mob) mob.getNavigation().stop();
        if (held instanceof LivingEntity living) Kinetics.launched(living, player, true);

        // Swung fast into anyone else: they are struck by it.
        double speed = velocity.length();
        if (speed >= config.swingHitSpeed) {
            for (LivingEntity hit : player.getServerWorld().getEntitiesByClass(LivingEntity.class, held.getBoundingBox().expand(0.3D),
                    entity -> entity != held && entity != player && entity.isAlive() && !entity.isSpectator())) {
                Integer last = grip.swung.get(hit.getUuid());
                if (last != null && now - last < 10) continue;
                grip.swung.put(hit.getUuid(), now);
                crash(player, hit, held, velocity, speed, config.swingHitDamage);
            }
        }
    }

    /** {@code hit} struck by {@code with}, something you swing: hurt (kinetic) as hard as it was going, thrown on; a link. */
    private static void crash(ServerPlayerEntity player, LivingEntity hit, Entity with, Vec3d velocity, double speed, double perSpeed) {
        Combo.Chain chain = Combo.chainOf(player);
        float hurt = (float) (speed * perSpeed) * Combo.multiplier(chain, Combo.most(chain));
        boolean landed = hit.damage(Kinetics.source(player.getWorld(), player), Math.max(1.0F, hurt));
        hit.setVelocity(velocity.multiply(0.8D).add(0.0D, 0.25D, 0.0D));
        hit.velocityModified = true;
        Kinetics.launched(hit, player, true);
        sound(hit, SoundEvents.ENTITY_PLAYER_ATTACK_STRONG, 1.0F, 0.7F);
        sound(hit, KineticSounds.IMPACT, 0.6F, 1.3F);
        if (landed && Combo.link(chain, Sorcery.MOVE_TK_CRASH, hit)) Combo.told(player, chain, Combo.CHAIN_LINK, Sorcery.MOVE_TK_CRASH, hurt);
        // Filled with your power, it goes off on them.
        impacted(with);
    }

    /** Let go of what is held, with {@code velocity}; {@code thrown} sends it flying (walls hurt it). */
    private static void letGo(ServerPlayerEntity player, Grip grip, Vec3d velocity, boolean thrown) {
        Entity held = grip.held;
        grip.held = null;
        grip.grabReadyAt = now + config().grabCooldownTicks;
        if (held == null || held.isRemoved()) return;
        held.setVelocity(velocity);
        held.velocityModified = true;
        if (held instanceof LiftedBlockEntity lifted) lifted.hold(false, player);
        if (held instanceof LivingEntity living) Kinetics.launched(living, player, thrown);
    }

    // -------------------------------------------------------------------------
    // The struggle
    // -------------------------------------------------------------------------

    /**
     * {@link #STRUGGLE}: someone held pressed the key their struggle showed (their own client keeps the keys and
     * the misses: a wrong key costs them a moment). A step toward breaking free, no faster than {@code
     * struggleMinTicks} apart.
     */
    private static void struggled(ServerPlayerEntity victim) {
        Config config = config();
        for (Grip grip : GRIPS.values()) {
            if (grip.held != victim || now - grip.lastStruggle < config.struggleMinTicks) continue;
            grip.lastStruggle = now;
            grip.struggle += 1.0F;
            sound(victim, SoundEvents.BLOCK_CHAIN_STEP, 0.7F, 0.8F + 0.6F * grip.struggle / config.struggleNeeded);
        }
    }

    // -------------------------------------------------------------------------
    // With Sorcery
    // -------------------------------------------------------------------------

    /**
     * From {@code Sorcery.landed}: one of {@code by}'s Sorcery hits landing on {@code victim}, which their own
     * telekinesis holds or hangs in the air. A bolt fills it with power ({@code MOVE_TKS_INFUSE}); a stun blast
     * hangs it in the air where it is ({@code MOVE_TKS_SUSPEND}); any other hit knocks it out of the grip, far,
     * the way they look ({@code MOVE_TKS_BATTER}). The move it became, or -1 for none of these.
     */
    public static byte fuse(ServerPlayerEntity by, LivingEntity victim, byte move, boolean energy, boolean stun) {
        Grip grip = GRIPS.get(by.getUuid());
        boolean holding = grip != null && grip.held == victim;
        Suspension hung = SUSPENDED.get(victim);
        boolean hanging = hung != null && by.getUuid().equals(hung.by());
        if (!holding && !hanging) return -1;
        Config config = config();
        Vec3d look = by.getRotationVec(1.0F);
        if (energy) {
            infuse(victim, by);
            return Sorcery.MOVE_TKS_INFUSE;
        }
        if (stun) {
            if (holding) letGo(by, grip, Vec3d.ZERO, false);
            suspend(victim, by, config.suspendTicks);
            return Sorcery.MOVE_TKS_SUSPEND;
        }
        // Anything else: out of the grip (or out of the air), far.
        if (holding) letGo(by, grip, Vec3d.ZERO, true);
        unsuspend(victim);
        Vec3d fly = look.multiply(config.batterSpeed / Math.sqrt(weight(victim))).add(0.0D, 0.25D, 0.0D);
        Sorcery.shove(victim, fly, 2);
        Kinetics.launched(victim, by, true);
        sound(victim, SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1.2F, 0.6F);
        sound(victim, KineticSounds.THROW, 1.4F, 0.7F);
        sound(victim, SoundEvents.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 1.0F, 0.9F);
        event(by, EVENT_BATTER, victim.getBoundingBox().getCenter(), look, 0);
        return Sorcery.MOVE_TKS_BATTER;
    }

    /**
     * From {@code EnergyBoltEntity}: a bolt or stun blast flown into a lifted block. Filled with its caster's power,
     * or hung in the air, as {@link #fuse}; knocked along its flight either way, if nobody holds it. Its caster's
     * chain links.
     */
    public static void boltStruck(LiftedBlockEntity lifted, EnergyBoltEntity bolt) {
        if (!(lifted.getWorld() instanceof ServerWorld)) return;
        LivingEntity caster = bolt.getOwner() instanceof LivingEntity owner ? owner : null;
        boolean stun = bolt.kind() == EnergyBoltEntity.KIND_STUN;
        if (!lifted.held()) {
            lifted.knock(bolt.getVelocity().multiply(stun ? 0.1D : 0.45D).add(0.0D, 0.15D, 0.0D), caster);
        }
        byte move;
        if (stun) {
            for (Grip grip : GRIPS.values()) if (grip.held == lifted && caster instanceof ServerPlayerEntity player) letGo(player, grip, Vec3d.ZERO, false);
            suspend(lifted, caster, config().suspendTicks);
            move = Sorcery.MOVE_TKS_SUSPEND;
        } else {
            infuse(lifted, caster);
            move = Sorcery.MOVE_TKS_INFUSE;
        }
        if (caster instanceof ServerPlayerEntity player) link(player, move, lifted);
    }

    /** {@code entity} filled with {@code by}'s power, once more (up to {@code maxCharges}), for {@code infuseTicks}. */
    private static void infuse(Entity entity, @Nullable LivingEntity by) {
        Config config = config();
        Infusion was = INFUSED.get(entity);
        int charges = Math.min(config.maxCharges, was != null ? was.charges() + 1 : 1);
        Sorcery.Palette palette = by != null ? Sorcery.paletteOf(by) : new Sorcery.Palette(0xB48CFF, 0xE0C8FF);
        INFUSED.put(entity, new Infusion(by != null ? by.getUuid() : null, now + config.infuseTicks, charges, palette));
        mark(entity, MARK_INFUSED, config.infuseTicks, charges, palette);
        sound(entity, SoundEvents.BLOCK_BEACON_POWER_SELECT, 0.8F, 1.2F + 0.2F * charges);
        sound(entity, SorcerySounds.IMPACT, 0.6F, 1.6F);
        if (by instanceof ServerPlayerEntity player) event(player, EVENT_INFUSE, entity.getBoundingBox().getCenter(), new Vec3d(0.0D, 1.0D, 0.0D), charges);
    }

    /**
     * Something struck something ({@code Kinetics.impact}, a crash, a lifted block's blow or wall): if it is
     * filled with power, it goes off. Whether it did.
     */
    public static boolean impacted(Entity entity) {
        Infusion infusion = INFUSED.remove(entity);
        if (infusion == null || !(entity.getWorld() instanceof ServerWorld world)) return false;
        detonate(world, entity, infusion);
        return true;
    }

    /**
     * Gone off: a burst round it, as much harder as it was filled more and as the infuser's chain is, everything
     * close hurt and thrown out and up (its infuser spared); a lifted block thrown up by it, whole.
     */
    private static void detonate(ServerWorld world, Entity entity, Infusion infusion) {
        Config config = config();
        Vec3d at = entity.getBoundingBox().getCenter();
        Entity owner = infusion.by() != null ? world.getEntity(infusion.by()) : null;
        Combo.Chain chain = owner instanceof ServerPlayerEntity player ? Combo.chainOf(player) : null;
        float times = 1.0F + 0.5F * (infusion.charges() - 1);
        float dealt = config.detonateDamage * times * (chain != null ? Combo.multiplier(chain, Combo.most(chain)) : 1.0F);
        double radius = config.detonateRadius * (0.85D + 0.15D * infusion.charges());
        for (LivingEntity near : world.getEntitiesByClass(LivingEntity.class, new Box(at, at).expand(radius),
                living -> living != owner && living.isAlive() && !living.isSpectator())) {
            double distance = near.getBoundingBox().getCenter().distanceTo(at);
            if (distance > radius) continue;
            float share = 1.0F - 0.6F * (float) (distance / radius);
            near.damage(Kinetics.source(world, owner), dealt * share);
            Vec3d out = near.getBoundingBox().getCenter().subtract(at);
            out = out.lengthSquared() < 1.0E-4D ? new Vec3d(0.0D, 1.0D, 0.0D) : out.normalize();
            near.setVelocity(near.getVelocity().add(out.multiply(1.1D * share)).add(0.0D, 0.35D * share, 0.0D));
            near.velocityModified = true;
            Kinetics.launched(near, owner, true);
        }
        if (entity instanceof LiftedBlockEntity lifted && !lifted.held()) lifted.knock(new Vec3d(0.0D, 0.5D, 0.0D), null);
        world.playSound(null, at.x, at.y, at.z, SoundEvents.ENTITY_GENERIC_EXPLODE, SoundCategory.PLAYERS, 1.0F + 0.2F * infusion.charges(), 1.1F);
        world.playSound(null, at.x, at.y, at.z, SoundEvents.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, SoundCategory.PLAYERS, 1.2F, 0.8F);
        world.playSound(null, at.x, at.y, at.z, SorcerySounds.IMPACT, SoundCategory.PLAYERS, 1.4F, 0.6F);
        if (infusion.charges() >= 3) world.playSound(null, at.x, at.y, at.z, SoundEvents.ENTITY_WARDEN_SONIC_BOOM, SoundCategory.PLAYERS, 0.6F, 1.4F);
        mark(entity, MARK_INFUSED, 0, 0, infusion.palette());
        eventAt(world, owner != null ? owner.getId() : -1, EVENT_DETONATE, at, new Vec3d(0.0D, 1.0D, 0.0D), infusion.charges(), infusion.palette());
        if (owner instanceof ServerPlayerEntity player) link(player, Sorcery.MOVE_TKS_DETONATE, entity);
    }

    /** Filled things that struck nothing in time: the power goes out of them. */
    private static void infusions(MinecraftServer server) {
        for (Iterator<Map.Entry<Entity, Infusion>> it = INFUSED.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Entity, Infusion> entry = it.next();
            // Read before anything is removed: an IdentityHashMap's entry is gone with it (2026-10-23, the server
            // crashed on a filled thing whose time ran out).
            Entity entity = entry.getKey();
            Infusion infusion = entry.getValue();
            if (entity.isRemoved() || !entity.isAlive()) {
                it.remove();
                continue;
            }
            if (now > infusion.until()) {
                it.remove();
                sound(entity, SoundEvents.BLOCK_BEACON_DEACTIVATE, 0.6F, 1.6F);
                mark(entity, MARK_INFUSED, 0, 0, infusion.palette());
            }
        }
    }

    /** {@code entity} hung in the air where it is, for {@code ticks}, by {@code by}. */
    private static void suspend(Entity entity, @Nullable LivingEntity by, int ticks) {
        SUSPENDED.put(entity, new Suspension(by != null ? by.getUuid() : null, now + ticks));
        if (entity instanceof LiftedBlockEntity lifted) lifted.suspend(true);
        entity.setVelocity(Vec3d.ZERO);
        entity.velocityModified = true;
        Sorcery.Palette palette = by != null ? Sorcery.paletteOf(by) : new Sorcery.Palette(0xB48CFF, 0xE0C8FF);
        mark(entity, MARK_SUSPENDED, ticks, 1, palette);
        sound(entity, SoundEvents.BLOCK_RESPAWN_ANCHOR_CHARGE, 0.7F, 1.6F);
        sound(entity, SoundEvents.ENTITY_PLAYER_HURT_FREEZE, 0.8F, 1.2F);
        if (by instanceof ServerPlayerEntity player) event(player, EVENT_SUSPEND, entity.getBoundingBox().getCenter(), new Vec3d(0.0D, 1.0D, 0.0D), 0);
    }

    /** No longer hung in the air: taken hold of, knocked out of it, or its time up. */
    private static void unsuspend(Entity entity) {
        Suspension was = SUSPENDED.remove(entity);
        if (was == null) return;
        if (entity instanceof LiftedBlockEntity lifted) lifted.suspend(false);
        mark(entity, MARK_SUSPENDED, 0, 0, new Sorcery.Palette(0, 0));
    }

    /** Everything hung in the air, kept there, bobbing a little, until its time is up. */
    private static void suspensions(Config config) {
        for (Iterator<Map.Entry<Entity, Suspension>> it = SUSPENDED.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Entity, Suspension> entry = it.next();
            Entity entity = entry.getKey();
            if (entity.isRemoved() || !entity.isAlive() || now > entry.getValue().until() || held(entity)) {
                it.remove();
                if (entity instanceof LiftedBlockEntity lifted) lifted.suspend(false);
                if (!entity.isRemoved()) mark(entity, MARK_SUSPENDED, 0, 0, new Sorcery.Palette(0, 0));
                continue;
            }
            // Set after its own move this tick, used for its next: it moves by this, and gravity only comes after.
            Vec3d drift = entity.getVelocity().multiply(0.5D);
            entity.setVelocity(drift.x, 0.012D * MathHelper.sin(now * 0.3F), drift.z);
            entity.velocityModified = true;
            entity.fallDistance = 0.0F;
            if (entity instanceof MobEntity mob) mob.getNavigation().stop();
        }
    }

    // -------------------------------------------------------------------------
    // The push and the barrier
    // -------------------------------------------------------------------------

    /** Everything in front of you thrown away, nearer harder; projectiles turned back; a link if anything living was. */
    private static void push(ServerPlayerEntity player, Config config) {
        ServerWorld world = player.getServerWorld();
        Vec3d eye = player.getEyePos();
        Vec3d look = player.getRotationVec(1.0F);
        double cos = Math.cos(Math.toRadians(config.pushDegrees));
        LivingEntity first = null;
        for (Entity entity : world.getOtherEntities(player, player.getBoundingBox().expand(config.pushRange), entity -> !entity.isSpectator())) {
            Vec3d to = entity.getBoundingBox().getCenter().subtract(eye);
            double distance = to.length();
            if (distance > config.pushRange || distance < 1.0E-3D || to.normalize().dotProduct(look) < cos) continue;
            Vec3d away = to.normalize();
            if (entity instanceof ProjectileEntity projectile) {
                if (projectile.getOwner() == player) continue;
                projectile.setVelocity(look.multiply(Math.max(1.2D, projectile.getVelocity().length() * 1.2D)));
                projectile.setOwner(player);
                projectile.velocityModified = true;
                continue;
            }
            double strength = config.pushStrength * (1.0D - 0.5D * distance / config.pushRange) / Math.sqrt(weight(entity));
            Vec3d velocity = away.multiply(strength).add(0.0D, 0.25D + 0.15D * strength, 0.0D);
            unsuspend(entity);
            if (entity instanceof LiftedBlockEntity lifted) {
                if (!lifted.held()) lifted.knock(velocity.subtract(lifted.getVelocity()), player);
                continue;
            }
            entity.setVelocity(velocity);
            entity.velocityModified = true;
            if (entity instanceof LivingEntity living) {
                Kinetics.launched(living, player, false);
                if (first == null) first = living;
            }
        }
        sound(player, KineticSounds.PUSH, 1.2F, 1.0F);
        event(player, EVENT_PUSH, eye.add(look.multiply(1.2D)), look, 0);
        if (first != null) link(player, Sorcery.MOVE_TK_PUSH, first);
    }

    /** The barrier up: projectiles coming at you stopped dead in front of you, anyone rushing you slowed, paid for. */
    private static void barrier(ServerPlayerEntity player, Grip grip, boolean onSlot, Config config) {
        if (!onSlot || !canPay(player)) {
            dropBarrier(player, grip, onSlot);
            return;
        }
        pay(player, config.barrierCostPerSecond / 20.0F);
        ServerWorld world = player.getServerWorld();
        Vec3d eye = player.getEyePos();
        Vec3d look = player.getRotationVec(1.0F);
        double cos = Math.cos(Math.toRadians(config.barrierDegrees));
        Box around = player.getBoundingBox().expand(config.barrierRange);
        for (ProjectileEntity projectile : world.getEntitiesByClass(ProjectileEntity.class, around, projectile -> projectile.getOwner() != player)) {
            boolean already = false;
            for (Caught caught : grip.caught) if (caught.projectile() == projectile) already = true;
            if (!already) {
                Vec3d to = projectile.getPos().subtract(eye);
                if (to.length() > config.barrierRange || to.normalize().dotProduct(look) < cos) continue;
                Vec3d power = projectile instanceof ExplosiveProjectileEntity fireball
                        ? new Vec3d(fireball.powerX, fireball.powerY, fireball.powerZ) : null;
                grip.caught.add(new Caught(projectile, !projectile.hasNoGravity(), power));
                projectile.setNoGravity(true);
                sound(projectile, SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, 0.8F, 1.8F);
            }
        }
        for (Caught caught : grip.caught) {
            ProjectileEntity projectile = caught.projectile();
            if (projectile.isRemoved()) continue;
            projectile.setVelocity(Vec3d.ZERO);
            projectile.velocityModified = true;
            if (projectile instanceof ExplosiveProjectileEntity fireball) {
                fireball.powerX = 0.0D;
                fireball.powerY = 0.0D;
                fireball.powerZ = 0.0D;
            }
        }
        for (LivingEntity rushing : world.getEntitiesByClass(LivingEntity.class, player.getBoundingBox().expand(3.0D),
                entity -> entity != player && entity.isAlive() && !entity.isSpectator())) {
            Vec3d to = rushing.getPos().subtract(player.getPos());
            if (to.normalize().dotProduct(look) < cos || rushing.getVelocity().dotProduct(to) >= 0.0D) continue;
            rushing.setVelocity(rushing.getVelocity().multiply(0.3D));
            rushing.velocityModified = true;
        }
    }

    /** The barrier down: everything it stopped flung back the way you look ({@code fling}), or let fall. */
    private static void dropBarrier(ServerPlayerEntity player, Grip grip, boolean fling) {
        grip.barrier = false;
        Vec3d look = player.getRotationVec(1.0F);
        int flung = 0;
        for (Caught caught : grip.caught) {
            ProjectileEntity projectile = caught.projectile();
            if (projectile.isRemoved()) continue;
            projectile.setNoGravity(!caught.gravity());
            if (fling) {
                projectile.setOwner(player);
                projectile.setVelocity(look.multiply(config().flingSpeed));
                if (projectile instanceof ExplosiveProjectileEntity fireball) {
                    fireball.powerX = look.x * 0.1D;
                    fireball.powerY = look.y * 0.1D;
                    fireball.powerZ = look.z * 0.1D;
                }
                flung++;
            } else if (caught.power() != null && projectile instanceof ExplosiveProjectileEntity fireball) {
                fireball.powerX = caught.power().x;
                fireball.powerY = caught.power().y;
                fireball.powerZ = caught.power().z;
            }
            projectile.velocityModified = true;
        }
        grip.caught.clear();
        sound(player, SoundEvents.BLOCK_BEACON_DEACTIVATE, 0.6F, 1.6F);
        if (flung > 0) {
            sound(player, KineticSounds.PUSH, 1.0F, 1.4F);
            event(player, EVENT_FLING, player.getEyePos().add(look.multiply(1.5D)), look, 0);
            link(player, Sorcery.MOVE_TK_PUSH, null);
        }
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    /** What can be taken hold of: anything living but a boss or something far too big; things lying about; lifted blocks. */
    private static boolean grabbable(Entity entity) {
        if (!entity.isAlive() || entity.isSpectator() || held(entity)) return false;
        Config config = config();
        if (entity instanceof PlayerEntity player) return config.grabPlayers && !player.isCreative();
        if (entity instanceof EnderDragonEntity || entity instanceof WitherEntity) return false;
        if (entity instanceof LivingEntity living) return living.getMaxHealth() <= config.maxGrabHealth;
        return (entity instanceof LiftedBlockEntity && config.liftBlocks) || entity instanceof ItemEntity || entity instanceof TntEntity
                || entity instanceof FallingBlockEntity || entity instanceof AbstractMinecartEntity || entity instanceof BoatEntity;
    }

    /** The block at {@code pos}, lifted out of the world, if it may be: no block entity, breakable, not too hard. */
    @Nullable
    private static LiftedBlockEntity liftBlock(ServerWorld world, ServerPlayerEntity player, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        if (state.getBlock() instanceof CrookedBlock && world.getBlockEntity(pos) instanceof CrookedBlockEntity crooked) state = crooked.original();
        else if (state.hasBlockEntity()) return null;
        if (state.isAir() || !state.getFluidState().isEmpty()) return null;
        float hardness = state.getHardness(world, pos);
        if (hardness < 0.0F || hardness > config().maxLiftHardness || !world.canPlayerModifyAt(player, pos)) return null;
        return LiftedBlockEntity.lift(world, pos, state, player, Sorcery.paletteOf(player).primary());
    }

    /** How heavy something is to hold, a player being about 1: its size. */
    private static double weight(Entity entity) {
        if (entity instanceof LiftedBlockEntity) return 1.0D;
        double volume = entity.getWidth() * entity.getWidth() * entity.getHeight();
        return MathHelper.clamp(volume / 0.65D, 0.3D, 9.0D);
    }

    // -------------------------------------------------------------------------
    // Paying (2026-10-23: "it should start smoothly going down at a certain rate... make it use more xp the more xp
    // you have, so no matter what level, your xp goes down the same")
    // -------------------------------------------------------------------------

    /** Whether {@code player} has anything to pay with: experience, or hunger above six. */
    private static boolean canPay(ServerPlayerEntity player) {
        return player.isCreative() || hasExperience(player) || player.getHungerManager().getFoodLevel() > 6;
    }

    /**
     * {@code bars} paid: that much of the experience bar, whatever level it is at (a bar is a level's worth of
     * points at that level, so the more you have the more points it is, and the bar goes down as fast at any
     * level), taken off smoothly and shown at once; with no experience left, hunger.
     */
    private static void pay(ServerPlayerEntity player, float bars) {
        if (player.isCreative() || bars <= 0.0F) return;
        if (hasExperience(player)) {
            drain(player, bars);
        } else if (player.getHungerManager().getFoodLevel() > 6) {
            player.addExhaustion(bars * config().hungerPerBar);
        }
    }

    private static boolean hasExperience(ServerPlayerEntity player) {
        return player.experienceLevel > 0 || player.experienceProgress > 0.0F;
    }

    /** {@code bars} of the bar taken: down this level's, and on into the levels below as each runs out. */
    private static void drain(ServerPlayerEntity player, float bars) {
        float left = bars;
        while (left > 0.0F) {
            if (player.experienceProgress >= left) {
                player.experienceProgress -= left;
                break;
            }
            left -= player.experienceProgress;
            if (player.experienceLevel <= 0) {
                player.experienceProgress = 0.0F;
                break;
            }
            player.experienceLevel--;
            player.experienceProgress = 1.0F;
        }
        player.totalExperience = pointsBelow(player.experienceLevel) + Math.round(player.experienceProgress * player.getNextLevelExperience());
        player.networkHandler.sendPacket(new ExperienceBarUpdateS2CPacket(player.experienceProgress, player.totalExperience, player.experienceLevel));
    }

    /** Every point of every level below {@code level}, as vanilla counts a level's size. */
    private static int pointsBelow(int level) {
        int sum = 0;
        for (int below = 0; below < level; below++) {
            sum += below >= 30 ? 112 + (below - 30) * 9 : below >= 15 ? 37 + (below - 15) * 5 : 7 + below * 2;
        }
        return sum;
    }

    /** A link of {@code player}'s chain, landing on {@code on}. */
    private static void link(ServerPlayerEntity player, byte move, @Nullable Entity on) {
        Combo.Chain chain = Combo.chainOf(player);
        if (Combo.link(chain, move, on)) Combo.told(player, chain, Combo.CHAIN_LINK, move, 0.0F);
    }

    private static void sound(Entity at, SoundEvent sound, float volume, float pitch) {
        at.getWorld().playSound(null, at.getX(), at.getY(), at.getZ(), sound, SoundCategory.PLAYERS, volume, pitch);
    }

    /**
     * What someone's telekinesis is doing, when it changes: to them and everyone who sees them. Told again every
     * two seconds while it is doing anything, for whoever has come near since.
     */
    private static void sendState(ServerPlayerEntity player, Grip grip) {
        int flags = (grip.held != null ? HOLDING : 0) | (grip.barrier ? BARRIER : 0);
        int target = grip.held != null ? grip.held.getId() : -1;
        if (flags == grip.sentFlags && target == grip.sentTarget && (flags == 0 || now % 40 != 0)) return;
        grip.sentFlags = flags;
        grip.sentTarget = target;
        Sorcery.Palette palette = Sorcery.paletteOf(player);
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(player.getId());
        buf.writeVarInt(flags);
        buf.writeVarInt(target);
        buf.writeInt(palette.primary());
        buf.writeInt(palette.secondary());
        for (ServerPlayerEntity viewer : PlayerLookup.tracking(player)) {
            if (viewer != player) ServerPlayNetworking.send(viewer, STATE, PacketByteBufs.copy(buf));
        }
        ServerPlayNetworking.send(player, STATE, buf);
    }

    /** A moment of {@code player}'s, at {@code at} along {@code way}, to everyone near; {@code power} as much as it was. */
    private static void event(ServerPlayerEntity player, byte kind, Vec3d at, Vec3d way, int power) {
        eventAt(player.getServerWorld(), player.getId(), kind, at, way, power, Sorcery.paletteOf(player));
    }

    private static void eventAt(ServerWorld world, int id, byte kind, Vec3d at, Vec3d way, int power, Sorcery.Palette palette) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(id);
        buf.writeByte(kind);
        buf.writeDouble(at.x);
        buf.writeDouble(at.y);
        buf.writeDouble(at.z);
        buf.writeFloat((float) way.x);
        buf.writeFloat((float) way.y);
        buf.writeFloat((float) way.z);
        buf.writeVarInt(power);
        buf.writeInt(palette.primary());
        buf.writeInt(palette.secondary());
        for (ServerPlayerEntity viewer : PlayerLookup.around(world, at, 96.0D)) {
            ServerPlayNetworking.send(viewer, EVENT, PacketByteBufs.copy(buf));
        }
    }

    /** {@code entity} marked (filled, hung) for {@code ticks} (0: no longer), {@code power} as much as it is, to everyone who sees it. */
    private static void mark(Entity entity, byte kind, int ticks, int power, Sorcery.Palette palette) {
        if (!(entity.getWorld() instanceof ServerWorld)) return;
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(entity.getId());
        buf.writeByte(kind);
        buf.writeVarInt(ticks);
        buf.writeVarInt(power);
        buf.writeInt(palette.primary());
        buf.writeInt(palette.secondary());
        for (ServerPlayerEntity viewer : PlayerLookup.tracking(entity)) ServerPlayNetworking.send(viewer, MARK, PacketByteBufs.copy(buf));
        if (entity instanceof ServerPlayerEntity self) ServerPlayNetworking.send(self, MARK, buf);
    }

    // -------------------------------------------------------------------------
    // Configuration: config/cataclysm/telekinesis.json
    // -------------------------------------------------------------------------

    public static final class Config {
        /** 1 was the first; 2 (2026-10-23) costs in bars of experience, let go as it moves, the struggle, Sorcery's moves. An older file is replaced. */
        public static final int VERSION = 2;
        public int version = VERSION;
        /** How far it reaches, the nearest it holds things, how far a notch of the wheel moves them. */
        public double reach = 24.0D;
        public double minDistance = 1.8D;
        public double scrollStep = 1.0D;
        /** How hard held things are drawn to where you look, and their fastest (a player's weight; heavier, slower). */
        public double spring = 0.45D;
        public double followSpeed = 2.8D;
        /** Let go: moving at least this fast (a block a tick), it is thrown (walls and the ground hurt it); slower, it is dropped. */
        public double releaseMin = 0.3D;
        /** Hurled: how fast (a player's weight; a block on its own), and slammed down. */
        public double hurlSpeed = 2.6D;
        public double hurlBlockSpeed = 3.0D;
        public double slamSpeed = 2.6D;
        /** Swung into someone: from how fast it strikes them, and how hard for each block a tick. */
        public double swingHitSpeed = 0.8D;
        public double swingHitDamage = 4.0D;
        /** A thrown block: from how fast it strikes, how hard (plus how hard the block is), and from how fast glass shatters on a wall. */
        public double blockHitSpeed = 0.5D;
        public float blockHitDamage = 4.0F;
        public double shatterSpeed = 1.0D;
        /** Who can be held: players at all, the most health anything held may have, the hardest block lifted (obsidian is 50). */
        public boolean grabPlayers = true;
        public float maxGrabHealth = 300.0F;
        public float maxLiftHardness = 50.0F;
        /**
         * Whether blocks can be lifted (and blocks flying loose taken hold of) at all: off, set aside until it is
         * built again on the Sable backport (2026-11-06). Blocks knocked out of a wall still fly.
         */
        public boolean liftBlocks = false;
        /**
         * A held player: how long at most; their struggle, how many right keys break them free, how fast it wears
         * off (keys a second), how close together two keys may count (ticks). How long a hold lasts off the slot.
         */
        public int playerHoldTicks = 160;
        public float struggleNeeded = 12.0F;
        public float struggleDecayPerSecond = 2.0F;
        public int struggleMinTicks = 2;
        public int offSlotTicks = 60;
        /** The push: how far, how wide (degrees off the look), how hard, its wait. */
        public double pushRange = 8.0D;
        public double pushDegrees = 50.0D;
        public double pushStrength = 1.8D;
        public int pushCooldownTicks = 30;
        /** The barrier: how far, how wide; how fast what it stopped is flung back. */
        public double barrierRange = 6.0D;
        public double barrierDegrees = 60.0D;
        public double flingSpeed = 2.2D;
        public int grabCooldownTicks = 6;
        /**
         * What it all costs, in bars of experience (a bar a level's worth, whatever the level); held things and the
         * barrier a second, taken a little every tick. With none, hunger: so much exhaustion for each bar (4 is a
         * point of food).
         */
        public float grabCost = 0.1F;
        public float holdCostPerSecond = 0.2F;
        public float hurlCost = 0.25F;
        public float slamCost = 0.25F;
        public float pushCost = 0.25F;
        public float barrierCost = 0.1F;
        public float barrierCostPerSecond = 0.25F;
        public float hungerPerBar = 6.0F;
        /**
         * With Sorcery: how long a bolt's power stays in something, how many bolts fill it at most, how hard it
         * goes off (times 1.5 for each bolt more, and the chain) and how far round; how long a stun blast hangs it
         * in the air; how fast a Sorcery hit knocks it out of the grip.
         */
        public int infuseTicks = 120;
        public int maxCharges = 3;
        public float detonateDamage = 8.0F;
        public double detonateRadius = 3.5D;
        public int suspendTicks = 60;
        public double batterSpeed = 2.6D;
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Config config = new Config();

    public static Config config() {
        return config;
    }

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("cataclysm").resolve("telekinesis.json");
    }

    public static void load() {
        Path path = path();
        Config loaded = null;
        if (Files.exists(path)) {
            try (Reader reader = Files.newBufferedReader(path)) {
                loaded = GSON.fromJson(reader, Config.class);
            } catch (Exception e) {
                Cataclysm.LOGGER.warn("Couldn't read {}, using the defaults", path, e);
            }
        }
        config = loaded != null && loaded.version >= Config.VERSION ? loaded : new Config();
        config.version = Config.VERSION;
        try {
            Files.createDirectories(path.getParent());
            try (Writer writer = Files.newBufferedWriter(path)) {
                GSON.toJson(config, writer);
            }
        } catch (Exception e) {
            Cataclysm.LOGGER.warn("Couldn't write {}", path, e);
        }
    }
}
