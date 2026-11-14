package parzival.cataclysm.combat;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ShieldItem;
import net.minecraft.item.SwordItem;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.CharacterPower;
import parzival.cataclysm.character.build.power.PowerSlots;
import parzival.cataclysm.character.build.power.sorcery.EnergyBoltEntity;
import parzival.cataclysm.character.build.power.sorcery.Sorcery;
import parzival.cataclysm.character.build.power.sorcery.SorcerySounds;
import parzival.cataclysm.character.build.power.telekinesis.Telekinesis;
import parzival.cataclysm.combat.kinetic.Kinetics;

/**
 * Combos, for everyone (2026-10-21: "add the combo system to people who don't have sorcery, so everybody
 * can do combos"). Every player has a chain: hits soon after one another link it, each landing harder for
 * it, more for a different move than the last, and the HUD counts it ({@link #CHAIN}). The moves anyone
 * without Sorcery has, with any weapon or none, plain and physical (nothing of them looks like magic):
 *
 * <table>
 *   <tr><th>Move</th><th>How</th></tr>
 *   <tr><td>strike</td><td>a charged hit</td></tr>
 *   <tr><td>backstab</td><td>a hit from behind: harder, more so the longer the chain</td></tr>
 *   <tr><td>kickback</td><td>the third charged hit of a string: thrown back, as far as the hit was hard</td></tr>
 *   <tr><td>uppercut</td><td>a crouching hit on the ground: popped up a little</td></tr>
 *   <tr><td>parry</td><td>right-click with a sword (held up the old way, as it was blocked with before 1.9),
 *       or a shield just raised: a hit from in front turned aside and whoever struck held where they stand</td></tr>
 *   <tr><td>counter</td><td>a hit on whoever a parry holds: harder, thrown as far as it was hard</td></tr>
 *   <tr><td>spin</td><td>a hit as you come round from turning on the spot (2026-10-22: the old spin attack, in
 *       fours): a quarter turn, a half, three quarters, a whole one, each harder and throwing further; a whole
 *       one throws everyone round you too</td></tr>
 *   <tr><td>lunge</td><td>a hit at a sprint: thrown the way you ran</td></tr>
 *   <tr><td>plunge</td><td>a hit falling on them: driven down</td></tr>
 *   <tr><td>juggle</td><td>a hit on something an uppercut put in the air: kept up</td></tr>
 * </table>
 *
 * <p>All of them are a sorcerer's too, on any slot, Sorcery's way: harder, in their colours, the hard ones
 * with a sigil. One chain whatever links it, so a spin, a bolt, a juggle and a kick all count together.</p>
 *
 * <h2>Calculated, not spammed (2026-10-21)</h2>
 * <p>"Very hard to keep a combo, because it's all pretty spammy even though it should be more calculated."
 * Only a charged swing (the attack indicator nearly full) is a move, links the chain, or breaks the chain of
 * whoever it lands on; a flailing one is a plain hit and nothing more. A hit that is blocked (a shield, a
 * parry, a bubble, a bolt turned back off one) keeps the striker's chain going rather than letting it run
 * out; a bolt turned back does not break the chain of whoever it hits. And a chain lasts longer.</p>
 *
 * <h2>Sorcery's chain is this one</h2>
 * <p>A Sorcery caster's state is a {@link Chain} too ({@code Sorcery.Caster} extends it), and is the one this
 * keeps for them ({@link #adopt}): one chain, whatever links it. A sorcerer's hits, on any slot, are
 * Sorcery's own moves (these and more, stronger and in their colours); {@link #amplify} and {@link #landed}
 * run for whatever Sorcery does not claim.</p>
 */
public final class Combo {

    /** S2C: the chain, to its owner's HUD. */
    public static final Identifier CHAIN = Cataclysm.id("combo_chain");
    /** S2C: the waits of these moves running now, for the HUD. */
    public static final Identifier COOLDOWNS = Cataclysm.id("combo_cooldowns");
    /** S2C: someone holding a sword up to parry, for how many ticks; to them and everyone who sees them. */
    public static final Identifier BLOCKING = Cataclysm.id("combo_blocking");

    /** What became of a chain, as {@link #CHAIN} says: one more link, broken by a hit, or run out. */
    public static final byte CHAIN_LINK = 0;
    public static final byte CHAIN_BROKEN = 1;
    public static final byte CHAIN_DROPPED = 2;
    /** Nothing new, only whether it is held (in a clash, where it does not run out) and how long it has. */
    public static final byte CHAIN_HOLD = 3;

    /** These moves' waits, for {@link #COOLDOWNS}. */
    public static final byte WAIT_KICKBACK = 0;
    public static final byte WAIT_UPPERCUT = 1;
    public static final byte WAIT_PARRY = 2;
    public static final int WAITS = 3;
    /** S2C: a combo of combos finished ({@link #FINISHERS}): who, which, where, in their colours; to everyone near. */
    public static final Identifier FINISHER = Cataclysm.id("combo_finisher");
    /** How many of a chain's moves are remembered for its finishers. */
    private static final int HISTORY = 6;

    private static final Map<UUID, Chain> CHAINS = new HashMap<>();
    private static final Map<LivingEntity, Hit> PENDING = new java.util.IdentityHashMap<>();
    static int now;

    /** A hit that has begun and not yet ended: who, which move, how hard. */
    private record Hit(ServerPlayerEntity by, Chain chain, byte move, float dealt, boolean aerial) {
    }

    /**
     * A player's chain, and what these moves keep for it. {@code Sorcery.Caster} is one too, keeping its own
     * on top; the hooks below are where it says what is its own.
     */
    public static class Chain {
        /** How many hits, how much harder the next is (the multiplier less one), until when it lasts. */
        public int chain;
        public float chainPower;
        public int chainUntil = -1000;
        /** The last move in it and the one before, and the tick and move of the last link (one swing hitting several is one link). */
        public byte lastMove = -1;
        public byte prevMove = -1;
        public int linkTick = -1;
        public byte linkMove = -1;
        /** Whether the last hit landed in the air (theirs or the striker's), for the HUD. */
        public boolean aerial;
        /** Hits in a row, and the last one's tick: the third is a kickback. */
        public int string;
        public int lastJab = -1000;
        /** The move a hit dealt now is, for hits a move deals itself; -1 for none. */
        public byte doing = -1;
        /** The chain's moves lately, oldest first, for the combos made of combos ({@link #FINISHERS}). */
        final byte[] history = new byte[HISTORY];
        int historyLength;
        /** What the next link lands on, if anyone says ({@link #aim}); the finisher the last link made (-1), and when. */
        @Nullable Entity linkVictim;
        byte finisher = -1;
        int finisherTick = -1000;

        /** These moves' own waits. */
        int kickbackReadyAt;
        int uppercutReadyAt;
        int parryReadyAt;
        final int[] waitLength = new int[WAITS];
        long sentWaits = Long.MIN_VALUE;
        /** The last swing begun: when, and how charged it was. */
        int swingAt = -1000;
        float swingCharge;
        /** Parrying with a sword until then; whether that one stopped something; a shield's moment up, seen open. */
        int parryUntil = -1;
        boolean parried;
        boolean shieldOpen;
        /** Whoever a parry is holding, to be countered, and until when. */
        @Nullable LivingEntity counterOn;
        int counterUntil = -1000;
        /** Turning on the spot: the last yaw seen, which way (1, -1, 0 for not), how far round so far, the last tick it turned. */
        float spinYaw;
        boolean spinSeen;
        int spinDirection;
        float spinTurned;
        int spinLastTurn = -1000;

        /** Sorcery's: whether a clash holds the chain (it does not run out). */
        protected boolean held() {
            return false;
        }

        /** Sorcery's: a spin shot ready, for the HUD. */
        protected boolean spinReady() {
            return false;
        }

        /** How much of every wait the chain leaves, for the HUD. */
        protected float waitShare() {
            return Combo.waitShare(this);
        }

        /** A fresh chain began; Sorcery's runs of bolts with it. */
        protected void fresh() {
        }

        /** Broken by a hit, or run out. */
        protected void ended() {
        }

        /** What a chain kept before it became this one, so a chain going nothing is lost for it. */
        void copyFrom(Chain other) {
            chain = other.chain;
            chainPower = other.chainPower;
            chainUntil = other.chainUntil;
            lastMove = other.lastMove;
            prevMove = other.prevMove;
            linkTick = other.linkTick;
            linkMove = other.linkMove;
            aerial = other.aerial;
            string = other.string;
            lastJab = other.lastJab;
            kickbackReadyAt = other.kickbackReadyAt;
            uppercutReadyAt = other.uppercutReadyAt;
            parryReadyAt = other.parryReadyAt;
            System.arraycopy(other.waitLength, 0, waitLength, 0, WAITS);
            swingAt = other.swingAt;
            swingCharge = other.swingCharge;
            System.arraycopy(other.history, 0, history, 0, HISTORY);
            historyLength = other.historyLength;
        }
    }

    private Combo() {
    }

    public static void register() {
        load();
        ServerTickEvents.END_SERVER_TICK.register(Combo::tick);
        ServerLivingEntityEvents.ALLOW_DAMAGE.register(Combo::allowDamage);
        UseItemCallback.EVENT.register(Combo::used);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> CHAINS.remove(handler.player.getUuid()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            CHAINS.clear();
            PENDING.clear();
        });
    }

    // -------------------------------------------------------------------------
    // The chain
    // -------------------------------------------------------------------------

    public static Chain chainOf(LivingEntity entity) {
        return CHAINS.computeIfAbsent(entity.getUuid(), id -> new Chain());
    }

    /** {@code child} is {@code id}'s chain from now on (a Sorcery caster's), going on from whatever they had. */
    public static void adopt(UUID id, Chain child) {
        Chain was = CHAINS.put(id, child);
        if (was != null && was != child) child.copyFrom(was);
    }

    public static boolean chained(Chain chain) {
        return chain.chain > 0 && now <= chain.chainUntil;
    }

    /** How much harder the next hit lands for the chain: 1 with none, up to {@code most}. */
    public static float multiplier(Chain chain, float most) {
        return !chained(chain) ? 1.0F : Math.min(most, 1.0F + chain.chainPower);
    }

    /** How much of each wait the chain leaves (the longer, the shorter they are). */
    public static float waitShare(Chain chain) {
        Config config = config();
        if (!chained(chain)) return 1.0F;
        return Math.max(1.0F - config.comboCooldownMost, 1.0F - config.comboCooldownStep * chain.chain);
    }

    /**
     * How many hits in a row a hit now would make: one more if it came within {@code stringWindowTicks} of
     * the last, but not one more for a hit so quick after the last that it was only a flail.
     */
    public static int nextString(Chain chain) {
        Config config = config();
        int gap = now - chain.lastJab;
        if (gap > config.stringWindowTicks) return 1;
        return gap >= config.stringMinTicks ? chain.string + 1 : Math.max(1, chain.string);
    }

    /** A hit counted into the string of them; a kickback (or anything that ends a string) ends it. */
    public static void countString(Chain chain, boolean ends) {
        if (chain.lastJab == now && !ends) return;
        chain.string = ends ? 0 : nextString(chain);
        chain.lastJab = now;
    }

    /**
     * One more link: a fresh chain if the last ran out; the next hit harder by {@code chainStep}, twice that
     * for a different move than the last. False for a second link of the same move in the same tick (one
     * swing that hit several), which changes nothing. Nobody is told: {@link #told} after.
     */
    public static boolean link(Chain chain, byte move) {
        Config config = config();
        if (chain.linkTick == now && chain.linkMove == move) return false;
        if (!chained(chain)) {
            chain.chain = 0;
            chain.chainPower = 0.0F;
            chain.lastMove = -1;
            chain.historyLength = 0;
            chain.fresh();
        } else {
            chain.chainPower += move != chain.lastMove ? config.chainStep * 2.0F : config.chainStep;
        }
        chain.chain++;
        chain.chainUntil = now + config.chainWindowTicks;
        chain.prevMove = chain.lastMove;
        chain.lastMove = move;
        chain.linkTick = now;
        chain.linkMove = move;
        // The combos made of combos: the moves lately, and whether they finish one.
        if (chain.historyLength == HISTORY) System.arraycopy(chain.history, 1, chain.history, 0, HISTORY - 1);
        else chain.historyLength++;
        chain.history[chain.historyLength - 1] = move;
        chain.finisher = -1;
        int found = finisherOf(chain);
        if (found >= 0) {
            chain.finisher = (byte) found;
            chain.finisherTick = now;
            chain.chainPower += config.finisherPower;
            // Spent: the next needs its own moves, from here.
            chain.historyLength = 0;
        }
        return true;
    }

    /**
     * What the next link of {@code chain} lands on, so a finisher it makes goes off there ({@link #told});
     * forgotten once it is told.
     */
    public static void aim(Chain chain, @Nullable Entity victim) {
        chain.linkVictim = victim;
    }

    /** As {@link #link(Chain, byte)}, landing on {@code victim}. */
    public static boolean link(Chain chain, byte move, @Nullable Entity victim) {
        aim(chain, victim);
        return link(chain, move);
    }

    // -------------------------------------------------------------------------
    // Combos made of combos (2026-10-23: "make the combos combinable, so you can have combo combos")
    // -------------------------------------------------------------------------

    /** One step of a finisher: any of these moves; an optional one may be left out. */
    private record Step(byte[] moves, boolean optional) {
        boolean has(byte move) {
            for (byte one : moves) if (one == move) return true;
            return false;
        }
    }

    /** A combo made of combos: its name (the HUD's key), its moves in order, and how hard it goes off. */
    private record Finisher(String key, Step[] steps, float weight) {
    }

    private static Step of(byte... moves) {
        return new Step(moves, false);
    }

    private static Step maybe(byte... moves) {
        return new Step(moves, true);
    }

    /** Moves that send them flying: after one of these, a wall is the next link. */
    private static final byte[] THROWN = {Sorcery.MOVE_TK_THROW, Sorcery.MOVE_TK_HURL, Sorcery.MOVE_TKS_BATTER, Sorcery.MOVE_KICKBACK,
            Sorcery.MOVE_LUNGE, Sorcery.MOVE_SPIN_180, Sorcery.MOVE_SPIN_270, Sorcery.MOVE_SPIN_360, Sorcery.MOVE_COUNTER,
            Sorcery.MOVE_BLOWOUT, Sorcery.MOVE_BOLT_PUNCH, Sorcery.MOVE_TK_PUSH, Sorcery.MOVE_TK_CRASH};
    private static final byte[] ENERGY = {Sorcery.MOVE_BOLT, Sorcery.MOVE_AIR_BOLT, Sorcery.MOVE_SKY_BOLT, Sorcery.MOVE_SPUN_BOLT,
            Sorcery.MOVE_BOLT_PUNCH, Sorcery.MOVE_FIREWORK};

    /**
     * Every combo made of combos, the longest first (the more a sequence asks, the sooner it is found). A
     * finisher is the last few links of the chain, in order, nothing between them; once one goes off, the
     * next is made of the links after it. Everyone's: those without Sorcery or telekinesis have SKYFALL,
     * PINBALL, AMBUSH, JUGGLER and PAYBACK from the moves anyone has.
     */
    private static final Finisher[] FINISHERS = {
            // Launched, kept up, brought down.
            new Finisher("skyfall", new Step[] {of(Sorcery.MOVE_LAUNCHER, Sorcery.MOVE_UPPERCUT),
                    of(Sorcery.MOVE_JUGGLE, Sorcery.MOVE_AIR_BOLT, Sorcery.MOVE_RISING_KICK, Sorcery.MOVE_TK_THROW, Sorcery.MOVE_TKS_SUSPEND),
                    of(Sorcery.MOVE_SMASH, Sorcery.MOVE_PLUNGE, Sorcery.MOVE_TK_SLAM, Sorcery.MOVE_SKY_KICK, Sorcery.MOVE_SKY_BOLT)}, 1.2F),
            // Into a wall, and into a wall again.
            new Finisher("pinball", new Step[] {of(THROWN), of(Sorcery.MOVE_KINETIC_IMPACT), of(THROWN), of(Sorcery.MOVE_KINETIC_IMPACT)},
                    1.4F),
            // Filled with your power, thrown, and gone off.
            new Finisher("meteor", new Step[] {of(Sorcery.MOVE_TKS_INFUSE),
                    of(Sorcery.MOVE_TK_HURL, Sorcery.MOVE_TK_SLAM, Sorcery.MOVE_TK_THROW, Sorcery.MOVE_TKS_BATTER),
                    maybe(Sorcery.MOVE_KINETIC_IMPACT, Sorcery.MOVE_TK_CRASH), of(Sorcery.MOVE_TKS_DETONATE)}, 1.5F),
            // Hung in the air, knocked out of it, into a wall.
            new Finisher("grand_slam", new Step[] {of(Sorcery.MOVE_TKS_SUSPEND), of(Sorcery.MOVE_TKS_BATTER),
                    of(Sorcery.MOVE_KINETIC_IMPACT)}, 1.5F),
            // Paralysed, thrown into a wall, shattered there.
            new Finisher("icebreaker", new Step[] {of(Sorcery.MOVE_STUN, Sorcery.MOVE_SPUN_STUN),
                    of(Sorcery.MOVE_TK_HURL, Sorcery.MOVE_TK_THROW, Sorcery.MOVE_TK_SLAM, Sorcery.MOVE_KICKBACK, Sorcery.MOVE_LUNGE,
                            Sorcery.MOVE_SHATTER, Sorcery.MOVE_SPIN_270, Sorcery.MOVE_SPIN_360),
                    of(Sorcery.MOVE_KINETIC_IMPACT)}, 1.3F),
            // Thrown into a wall, and a bolt after them.
            new Finisher("ricochet", new Step[] {of(Sorcery.MOVE_TK_THROW, Sorcery.MOVE_TK_HURL, Sorcery.MOVE_KICKBACK, Sorcery.MOVE_LUNGE,
                    Sorcery.MOVE_TKS_BATTER), of(Sorcery.MOVE_KINETIC_IMPACT), of(ENERGY)}, 1.2F),
            // From behind, thrown, into a wall.
            new Finisher("ambush", new Step[] {of(Sorcery.MOVE_BACKSTAB), of(THROWN), of(Sorcery.MOVE_KINETIC_IMPACT)}, 1.2F),
            // Three juggles running.
            new Finisher("juggler", new Step[] {of(Sorcery.MOVE_JUGGLE), of(Sorcery.MOVE_JUGGLE), of(Sorcery.MOVE_JUGGLE)}, 1.0F),
            // Spun round twice, or spun and pushed: everything round you thrown.
            new Finisher("whirlwind", new Step[] {of(Sorcery.MOVE_SPIN_270, Sorcery.MOVE_SPIN_360),
                    of(Sorcery.MOVE_SPIN_270, Sorcery.MOVE_SPIN_360, Sorcery.MOVE_TK_PUSH)}, 1.0F),
            // Turned aside and answered.
            new Finisher("payback", new Step[] {of(Sorcery.MOVE_PARRY), of(Sorcery.MOVE_COUNTER)}, 0.8F),
    };

    /** The HUD's key of finisher {@code index}, or null. */
    @Nullable
    public static String finisherKey(int index) {
        return index >= 0 && index < FINISHERS.length ? FINISHERS[index].key() : null;
    }

    /** Which finisher the chain's last links make, -1 for none. */
    private static int finisherOf(Chain chain) {
        for (int i = 0; i < FINISHERS.length; i++) {
            if (matches(chain.history, chain.historyLength - 1, FINISHERS[i].steps(), FINISHERS[i].steps().length - 1)) return i;
        }
        return -1;
    }

    /** Whether the moves up to {@code at} end in the steps up to {@code step}, an optional step left out or not. */
    private static boolean matches(byte[] history, int at, Step[] steps, int step) {
        if (step < 0) return true;
        Step here = steps[step];
        if (at >= 0 && here.has(history[at]) && matches(history, at - 1, steps, step - 1)) return true;
        return here.optional() && step < steps.length - 1 && matches(history, at, steps, step - 1);
    }

    /**
     * A finisher gone off: a burst where its last link landed (or ahead of you, if nobody said), hurting what it
     * finished on hard and everyone close less, all thrown out and up; heard, and everyone near shown it.
     */
    private static void finish(ServerPlayerEntity player, Chain chain) {
        Config config = config();
        Finisher finisher = FINISHERS[chain.finisher];
        ServerWorld world = player.getServerWorld();
        Entity on = chain.linkVictim != null && chain.linkVictim.isAlive() && !chain.linkVictim.isRemoved() ? chain.linkVictim : null;
        Vec3d at = on != null ? on.getBoundingBox().getCenter() : player.getEyePos().add(player.getRotationVec(1.0F).multiply(2.5D));
        float dealt = config.finisherDamage * finisher.weight() * multiplier(chain, chainMost(chain));
        double radius = config.finisherRadius;
        for (LivingEntity near : world.getEntitiesByClass(LivingEntity.class, new net.minecraft.util.math.Box(at, at).expand(radius + 1.0D),
                entity -> entity != player && entity.isAlive() && !entity.isSpectator())) {
            double distance = near.getBoundingBox().getCenter().distanceTo(at);
            if (near != on && distance > radius) continue;
            float share = near == on ? 1.0F : 0.5F * (float) (1.0D - distance / radius);
            near.damage(Kinetics.source(world, player), dealt * share);
            Vec3d out = near.getPos().subtract(at);
            out = new Vec3d(out.x, 0.0D, out.z).lengthSquared() < 1.0E-4D ? horizontal(player.getRotationVec(1.0F)) : horizontal(out);
            near.setVelocity(out.multiply(0.9D * share).add(0.0D, 0.3D + 0.25D * share, 0.0D));
            near.velocityModified = true;
            Kinetics.launched(near, player, false);
        }
        world.playSound(null, at.x, at.y, at.z, SorcerySounds.IMPACT, SoundCategory.PLAYERS, 1.6F, 0.6F);
        world.playSound(null, at.x, at.y, at.z, SoundEvents.ENTITY_GENERIC_EXPLODE, SoundCategory.PLAYERS, 0.7F, 1.4F);
        world.playSound(null, at.x, at.y, at.z, SoundEvents.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, SoundCategory.PLAYERS, 1.0F, 0.8F);
        world.spawnParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        Sorcery.Palette palette = Sorcery.paletteOf(player);
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(player.getId());
        buf.writeByte(chain.finisher);
        buf.writeDouble(at.x);
        buf.writeDouble(at.y);
        buf.writeDouble(at.z);
        buf.writeInt(palette.primary());
        buf.writeInt(palette.secondary());
        for (ServerPlayerEntity viewer : PlayerLookup.around(world, at, 96.0D)) {
            ServerPlayNetworking.send(viewer, FINISHER, PacketByteBufs.copy(buf));
        }
    }

    /**
     * {@code attacker}'s hit was blocked (a shield, a parry, a bubble, a bolt turned back): their chain is
     * kept going, as long again as a link would make it, without a link (2026-10-21: hitting a shield
     * "shouldn't reset the combo").
     */
    public static void keepGoing(@Nullable Entity attacker) {
        if (!(attacker instanceof ServerPlayerEntity player)) return;
        Chain chain = CHAINS.get(player.getUuid());
        if (chain == null || !chained(chain)) return;
        int until = now + config().chainWindowTicks;
        if (until <= chain.chainUntil) return;
        chain.chainUntil = until;
        told(player, chain, CHAIN_HOLD, chain.lastMove, 0.0F);
    }

    /** Hit: the chain is broken, and the string of hits with it. */
    public static void breakChain(ServerPlayerEntity player, Chain chain) {
        told(player, chain, CHAIN_BROKEN, chain.lastMove, 0.0F);
        chain.chain = 0;
        chain.chainPower = 0.0F;
        chain.chainUntil = -1000;
        chain.string = 0;
        chain.ended();
    }

    /** The chain, to {@code player}'s HUD: what became of it, the move that linked it, how hard it landed. */
    public static void told(ServerPlayerEntity player, Chain chain, byte kind, byte move, float dealt) {
        Config config = config();
        // A finisher this link made goes off now, once.
        byte finished = kind == CHAIN_LINK && chain.finisher >= 0 && chain.finisherTick == now ? chain.finisher : -1;
        if (finished >= 0) finish(player, chain);
        chain.finisher = -1;
        if (kind == CHAIN_LINK) chain.linkVictim = null;
        Sorcery.Palette palette = Sorcery.paletteOf(player);
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(chain.chain);
        buf.writeFloat(multiplier(chain, chainMost(chain)));
        buf.writeByte(Math.max(0, move));
        buf.writeVarInt(Math.max(0, chain.chainUntil - now));
        buf.writeVarInt(config.chainWindowTicks);
        buf.writeByte(kind);
        buf.writeFloat(dealt);
        buf.writeBoolean(chain.held());
        buf.writeBoolean(chain.spinReady());
        buf.writeFloat(chain.waitShare());
        buf.writeBoolean(chain.aerial && chain.chain > 0);
        buf.writeInt(palette.primary());
        buf.writeInt(palette.secondary());
        buf.writeByte(finished);
        ServerPlayNetworking.send(player, CHAIN, buf);
    }

    /** The most {@code chain} multiplies by: a sorcerer's, or anyone else's. */
    public static float most(Chain chain) {
        return chainMost(chain);
    }

    /** The most a chain multiplies by: Sorcery's (on its caster) or these moves'. */
    private static float chainMost(Chain chain) {
        return chain instanceof Sorcery.Caster ? config().chainMax : config().plainChainMax;
    }

    /** Wait {@code which} of these moves begun: {@code ticks}, shortened by the chain. When it ends. */
    private static int waitFor(Chain chain, byte which, int ticks) {
        int length = Math.max(1, Math.round(ticks * waitShare(chain)));
        chain.waitLength[which] = length;
        return now + length;
    }

    // -------------------------------------------------------------------------
    // Every tick
    // -------------------------------------------------------------------------

    private static void tick(MinecraftServer server) {
        now = server.getTicks();
        PENDING.clear();
        Config config = config();
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            boolean raising = player.isUsingItem() && player.getActiveItem().getItem() instanceof ShieldItem;
            Chain chain = chainOf(player);
            turning(player, chain, config);
            if (chain.chain > 0 && now > chain.chainUntil && !chain.held()) {
                // Run out: the chain is over, and the HUD lets it go.
                told(player, chain, CHAIN_DROPPED, chain.lastMove, 0.0F);
                chain.chain = 0;
                chain.chainPower = 0.0F;
                chain.ended();
            }
            if (chain.parryUntil >= 0 && now > chain.parryUntil) {
                // A parry nobody struck: a wait before the next, so it cannot simply be held up.
                if (!chain.parried) chain.parryReadyAt = waitFor(chain, WAIT_PARRY, config.parryMissCooldownTicks);
                chain.parryUntil = -1;
            }
            // A shield's parry is its first moments up; raised and nothing struck in them, the same wait as a
            // sword's (2026-10-21: raising it over and over was "very spammable").
            boolean open = raising && player.getItemUseTime() <= config.shieldParryTicks && now >= chain.parryReadyAt;
            if (chain.shieldOpen && !open && !chain.parried) {
                chain.parryReadyAt = waitFor(chain, WAIT_PARRY, config.parryMissCooldownTicks);
            }
            if (open && !chain.shieldOpen) chain.parried = false;
            chain.shieldOpen = open;
            if (chain.counterOn != null && (now > chain.counterUntil || !chain.counterOn.isAlive())) chain.counterOn = null;
            sendWaits(player, chain);
        }
    }

    /**
     * The spin, kept count of: how far round {@code player} has turned one way without stopping (turning back
     * starts it again, so a wiggle is no spin; a pause of {@code spinWindowTicks} ends it).
     */
    private static void turning(ServerPlayerEntity player, Chain chain, Config config) {
        float yaw = player.getYaw();
        if (!chain.spinSeen) {
            chain.spinYaw = yaw;
            chain.spinSeen = true;
        }
        float delta = MathHelper.wrapDegrees(yaw - chain.spinYaw);
        chain.spinYaw = yaw;
        if (Math.abs(delta) >= config.spinMinDegreesPerTick) {
            int direction = delta > 0.0F ? 1 : -1;
            if (direction != chain.spinDirection) {
                chain.spinDirection = direction;
                chain.spinTurned = 0.0F;
            }
            chain.spinTurned += Math.abs(delta);
            chain.spinLastTurn = now;
        } else if (now - chain.spinLastTurn > config.spinWindowTicks) {
            chain.spinDirection = 0;
            chain.spinTurned = 0.0F;
        }
    }

    /** How many quarter turns {@code player} has spun, 0 to 4, if they are spinning still or just were. */
    public static int spinLevel(ServerPlayerEntity player) {
        Chain chain = CHAINS.get(player.getUuid());
        if (chain == null || now - chain.spinLastTurn > config().spinWindowTicks) return 0;
        return Math.min(4, (int) (chain.spinTurned / 90.0F));
    }

    /** The spin move for {@code level} quarter turns (1 to 4). */
    public static byte spinMove(int level) {
        return (byte) (Sorcery.MOVE_SPIN + MathHelper.clamp(level, 1, 4) - 1);
    }

    /** Which of the four spins {@code move} is, 0 to 3. */
    public static int spinIndex(byte move) {
        return MathHelper.clamp(move - Sorcery.MOVE_SPIN, 0, 3);
    }

    private static boolean isSpin(byte move) {
        return move >= Sorcery.MOVE_SPIN && move <= Sorcery.MOVE_SPIN_360;
    }

    /** A spin spent on a hit: counted again from nothing. */
    public static void spun(ServerPlayerEntity player) {
        Chain chain = CHAINS.get(player.getUuid());
        if (chain == null) return;
        chain.spinTurned = 0.0F;
        chain.spinDirection = 0;
    }

    /** Falling on them: off the ground, coming down, a fall begun (vanilla's crit, near enough). */
    public static boolean plunging(PlayerEntity player) {
        return !player.isOnGround() && player.fallDistance > 0.5F && player.getVelocity().y < 0.0D && !player.isClimbing()
                && !player.isTouchingWater() && !player.hasVehicle();
    }

    /** The waits running now, when one began or ended. */
    private static void sendWaits(ServerPlayerEntity player, Chain chain) {
        Config config = config();
        int[] ends = {chain.kickbackReadyAt, chain.uppercutReadyAt, chain.parryReadyAt};
        long signature = 17L;
        for (int end : ends) signature = signature * 31L + end;
        if (signature == chain.sentWaits) return;
        chain.sentWaits = signature;
        int[] lengths = {config.kickbackCooldownTicks, config.uppercutCooldownTicks, config.parryMissCooldownTicks};
        for (int i = 0; i < WAITS; i++) if (chain.waitLength[i] > 0) lengths[i] = chain.waitLength[i];
        PacketByteBuf buf = PacketByteBufs.create();
        int running = 0;
        for (int end : ends) if (end > now) running++;
        buf.writeVarInt(running);
        for (int i = 0; i < WAITS; i++) {
            if (ends[i] <= now) continue;
            buf.writeByte(i);
            buf.writeVarInt(ends[i] - now);
            buf.writeVarInt(Math.max(ends[i] - now, lengths[i]));
        }
        Sorcery.Palette palette = Sorcery.paletteOf(player);
        buf.writeInt(palette.primary());
        ServerPlayNetworking.send(player, COOLDOWNS, buf);
    }

    // -------------------------------------------------------------------------
    // Hits
    // -------------------------------------------------------------------------

    /**
     * From {@code PlayerEntityComboMixin}, as a swing begins, on the server: how charged it is (the attack
     * indicator; vanilla starts it over after the hit).
     */
    public static void swing(PlayerEntity player) {
        if (!(player instanceof ServerPlayerEntity server)) return;
        Chain chain = chainOf(server);
        chain.swingAt = now;
        chain.swingCharge = player.getAttackCooldownProgress(0.5F);
    }

    /** Whether {@code player}'s swing now is a charged one: a move, not a flail. For Sorcery's own hits too. */
    public static boolean charged(ServerPlayerEntity player) {
        Chain chain = CHAINS.get(player.getUuid());
        return chain != null && chain.swingAt == now && chain.swingCharge >= config().chargedSwing;
    }

    /** Whether {@code by} strikes {@code victim} from behind: within {@code backstabDegrees} of straight behind them. */
    public static boolean backstab(LivingEntity by, LivingEntity victim) {
        Vec3d facing = Vec3d.fromPolar(0.0F, victim.getBodyYaw());
        Vec3d toThem = new Vec3d(by.getX() - victim.getX(), 0.0D, by.getZ() - victim.getZ());
        if (toThem.lengthSquared() < 1.0E-4D) return false;
        return facing.dotProduct(toThem.normalize()) < -Math.cos(Math.toRadians(config().backstabDegrees));
    }

    /** How much harder a backstab lands: more the longer the chain. */
    public static float backstabBonus(Chain chain) {
        Config config = config();
        int links = chained(chain) ? chain.chain : 0;
        return Math.min(config.backstabMax, config.backstabBonus + config.backstabChainStep * links);
    }

    /**
     * From {@code LivingEntitySorceryMixin}, as a hit Sorcery did not claim begins: whether it is a charged
     * melee hit by a player, which move, and how much harder it lands for the move and the chain. Nothing is
     * counted yet: that waits for {@link #landed}.
     */
    public static float amplify(LivingEntity victim, DamageSource source, float amount) {
        if (!(victim.getWorld() instanceof ServerWorld) || amount <= 0.0F) return amount;
        PENDING.remove(victim);
        if (!(source.getAttacker() instanceof ServerPlayerEntity by) || by == victim) return amount;
        if (source.getSource() != by || !source.isOf(DamageTypes.PLAYER_ATTACK) || !charged(by)) return amount;
        Config config = config();
        Chain chain = chainOf(by);
        byte move;
        float times = 1.0F;
        float plus = 0.0F;
        int spin = spinLevel(by);
        if (chain.counterOn == victim && now <= chain.counterUntil) {
            move = Sorcery.MOVE_COUNTER;
            times = config.counterBonus;
        } else if (spin > 0) {
            move = spinMove(spin);
            plus = config.spinDamage[spinIndex(move)];
        } else if (Sorcery.juggled(victim)) {
            move = Sorcery.MOVE_JUGGLE;
            plus = config.juggleDamage;
        } else if (plunging(by)) {
            move = Sorcery.MOVE_PLUNGE;
            plus = config.plungeDamage;
        } else if (by.isSneaking() && by.isOnGround() && now >= chain.uppercutReadyAt) {
            move = Sorcery.MOVE_UPPERCUT;
            plus = config.uppercutDamage;
        } else if (by.isSprinting()) {
            move = Sorcery.MOVE_LUNGE;
            plus = config.lungeDamage;
        } else if (nextString(chain) >= 3 && now >= chain.kickbackReadyAt) {
            move = Sorcery.MOVE_KICKBACK;
            plus = config.kickbackDamage;
        } else {
            move = Sorcery.MOVE_JAB;
        }
        if (backstab(by, victim)) {
            times *= backstabBonus(chain);
            if (move == Sorcery.MOVE_JAB) move = Sorcery.MOVE_BACKSTAB;
        }
        boolean mine = airborne(by);
        boolean theirs = airborne(victim);
        boolean aerial = chained(chain) && (mine || theirs);
        if (aerial) times *= mine && theirs ? config.airComboBothBonus : config.airComboBonus;
        float dealt = (amount * times + plus) * multiplier(chain, config.plainChainMax);
        PENDING.put(victim, new Hit(by, chain, move, dealt, aerial));
        return dealt;
    }

    /**
     * From {@code LivingEntitySorceryMixin}, as any hit ends, {@code applied} whether it did anything. A
     * committed hit landing on a player breaks their chain; a player's hit blocked keeps theirs going. One of
     * these moves that landed does what it does and links the chain.
     */
    public static void landed(LivingEntity victim, DamageSource source, boolean applied) {
        if (!(victim.getWorld() instanceof ServerWorld)) return;
        Hit hit = PENDING.remove(victim);
        if (!applied && source.getAttacker() != victim && isAttack(source, victim)) keepGoing(source.getAttacker());
        if (applied && victim instanceof ServerPlayerEntity player && isAttack(source, player) && committed(source)) {
            Chain theirs = CHAINS.get(player.getUuid());
            if (theirs != null && chained(theirs)) breakChain(player, theirs);
        }
        if (hit == null || !applied) return;
        Config config = config();
        ServerPlayerEntity by = hit.by();
        Chain chain = hit.chain();
        byte move = hit.move();
        Vec3d away = horizontal(victim.getPos().subtract(by.getPos()));
        Vec3d at = victim.getBoundingBox().getCenter();
        // As far as it was hard (2026-10-21: "knockback is dependent on damage").
        float heft = MathHelper.clamp(hit.dealt() / 6.0F, 0.6F, 1.8F);
        switch (move) {
            case Sorcery.MOVE_JAB -> countString(chain, false);
            case Sorcery.MOVE_BACKSTAB -> {
                countString(chain, false);
                particles(victim, ParticleTypes.CRIT, at, 12, 0.3D, 0.25D);
                sound(victim, SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, 1.0F, 0.7F);
            }
            case Sorcery.MOVE_KICKBACK -> {
                countString(chain, true);
                chain.kickbackReadyAt = waitFor(chain, WAIT_KICKBACK, config.kickbackCooldownTicks);
                double knock = config.kickbackKnockback * heft;
                Sorcery.shove(victim, new Vec3d(away.x * knock, 0.25D, away.z * knock), 0);
                particles(victim, ParticleTypes.SWEEP_ATTACK, at, 1, 0.0D, 0.0D);
                particles(victim, ParticleTypes.POOF, at, 6, 0.25D, 0.08D);
                sound(victim, SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1.0F, 0.8F);
                sound(victim, SorcerySounds.IMPACT, 0.7F, 1.1F);
            }
            case Sorcery.MOVE_SPIN, Sorcery.MOVE_SPIN_180, Sorcery.MOVE_SPIN_270, Sorcery.MOVE_SPIN_360 -> {
                // Spun into: further and harder for each quarter turn; a whole one throws everyone round you.
                int level = spinIndex(move);
                countString(chain, true);
                spun(by);
                double knock = config.spinKnockback[level] * heft;
                Sorcery.shove(victim, new Vec3d(away.x * knock, 0.25D + 0.06D * level, away.z * knock), 0);
                particles(victim, ParticleTypes.SWEEP_ATTACK, at, 1 + level, 0.4D, 0.0D);
                particles(victim, ParticleTypes.CRIT, at, 6 + 4 * level, 0.3D, 0.3D);
                sound(victim, SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 1.0F, 1.2F - 0.12F * level);
                if (level >= 2) sound(victim, SorcerySounds.IMPACT, 0.6F + 0.2F * level, 1.2F - 0.1F * level);
                if (level == 3) {
                    for (LivingEntity near : victim.getWorld().getEntitiesByClass(LivingEntity.class,
                            by.getBoundingBox().expand(config.spinSweepRadius), entity -> entity != by && entity != victim
                                    && entity.isAlive() && !entity.isSpectator())) {
                        Vec3d out = horizontal(near.getPos().subtract(by.getPos()));
                        Sorcery.shove(near, new Vec3d(out.x * knock * 0.5D, 0.25D, out.z * knock * 0.5D), 0);
                    }
                    for (int i = 0; i < 8; i++) {
                        double angle = Math.PI * 2.0D * i / 8.0D;
                        Vec3d round = by.getPos().add(Math.cos(angle) * 1.4D, 1.0D, Math.sin(angle) * 1.4D);
                        particles(by, ParticleTypes.SWEEP_ATTACK, round, 1, 0.0D, 0.0D);
                    }
                }
            }
            case Sorcery.MOVE_LUNGE -> {
                // Run into: thrown the way you ran.
                countString(chain, true);
                Vec3d run = horizontal(by.getRotationVec(1.0F));
                double knock = config.lungeKnockback * heft;
                Sorcery.shove(victim, new Vec3d(run.x * knock, 0.25D, run.z * knock), 0);
                particles(by, ParticleTypes.CLOUD, by.getPos(), 4, 0.2D, 0.02D);
                particles(victim, ParticleTypes.CRIT, at, 8, 0.25D, 0.3D);
                sound(victim, SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1.0F, 1.0F);
                sound(victim, SorcerySounds.IMPACT, 0.6F, 1.2F);
            }
            case Sorcery.MOVE_PLUNGE -> {
                // Fallen on: driven down (on the ground, jolted).
                countString(chain, false);
                Sorcery.shove(victim, new Vec3d(0.0D, victim.isOnGround() ? 0.15D : -config.plungeKnockdown, 0.0D), 0);
                particles(victim, ParticleTypes.CRIT, at, 10, 0.3D, 0.2D);
                particles(victim, ParticleTypes.POOF, victim.getPos(), 5, 0.3D, 0.03D);
                sound(victim, SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, 1.0F, 0.7F);
            }
            case Sorcery.MOVE_JUGGLE -> {
                // Kept up, a little less each time.
                countString(chain, false);
                Sorcery.keepAloft(victim, by.getRotationVec(1.0F));
                particles(victim, ParticleTypes.CRIT, at, 5, 0.2D, 0.2D);
                sound(victim, SoundEvents.ENTITY_PLAYER_ATTACK_WEAK, 1.0F, 1.3F + 0.1F * Math.min(4, chain.chain));
            }
            case Sorcery.MOVE_UPPERCUT -> {
                countString(chain, true);
                chain.uppercutReadyAt = waitFor(chain, WAIT_UPPERCUT, config.uppercutCooldownTicks);
                Sorcery.shove(victim, new Vec3d(away.x * 0.15D, config.uppercutLift, away.z * 0.15D), 0);
                // Up, and hanging there a moment, for the juggle.
                Sorcery.launch(victim);
                particles(victim, ParticleTypes.CLOUD, victim.getPos(), 5, 0.3D, 0.02D);
                particles(victim, ParticleTypes.CRIT, at, 6, 0.2D, 0.3D);
                sound(victim, SoundEvents.ENTITY_PLAYER_ATTACK_STRONG, 1.0F, 1.1F);
            }
            case Sorcery.MOVE_COUNTER -> {
                countString(chain, true);
                chain.counterOn = null;
                Sorcery.letGo(victim);
                double knock = MathHelper.clamp(hit.dealt() * config.counterKnockbackPerDamage, config.counterKnockbackMin,
                        config.counterKnockbackMax);
                Sorcery.shove(victim, new Vec3d(away.x * knock, 0.3D, away.z * knock), 0);
                particles(victim, ParticleTypes.SWEEP_ATTACK, at, 1, 0.0D, 0.0D);
                particles(victim, ParticleTypes.CRIT, at, 14, 0.3D, 0.35D);
                sound(victim, SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1.0F, 0.7F);
                sound(victim, SoundEvents.BLOCK_ANVIL_LAND, 0.3F, 1.6F);
            }
            default -> { }
        }
        chain.aerial = hit.aerial();
        if (link(chain, move, victim)) told(by, chain, CHAIN_LINK, move, hit.dealt());
    }

    /**
     * Whether a hit counts for breaking the chain of whoever it lands on: anything but a player's flail (a
     * melee swing not charged), and not a bolt turned back off a bubble or a parry.
     */
    private static boolean committed(DamageSource source) {
        if (source.getSource() instanceof EnergyBoltEntity bolt && bolt.deflected()) return false;
        if (source.getAttacker() instanceof ServerPlayerEntity by && source.getSource() == by) {
            Chain chain = CHAINS.get(by.getUuid());
            return chain == null || chain.swingAt != now || chain.swingCharge >= config().chargedSwing;
        }
        return true;
    }

    // -------------------------------------------------------------------------
    // The parry: a sword held up, or a shield just raised
    // -------------------------------------------------------------------------

    /** Right-click with a sword (anywhere but the Sorcery slot, whose right-click is its own parry, or telekinesis's, its barrier): parrying, a moment. */
    private static TypedActionResult<ItemStack> used(PlayerEntity player, World world, Hand hand) {
        ItemStack stack = player.getStackInHand(hand);
        if (world.isClient() || !(player instanceof ServerPlayerEntity server) || hand != Hand.MAIN_HAND
                || !(stack.getItem() instanceof SwordItem)) {
            return TypedActionResult.pass(stack);
        }
        CharacterPower power = PowerSlots.resolve(server).orElse(null);
        if (power == Sorcery.INSTANCE || power == Telekinesis.INSTANCE) return TypedActionResult.pass(stack);
        Config config = config();
        Chain chain = chainOf(server);
        if (now < chain.parryReadyAt || chain.parryUntil >= now) return TypedActionResult.pass(stack);
        chain.parryUntil = now + config.parryTicks;
        chain.parried = false;
        server.swingHand(Hand.MAIN_HAND, true);
        world.playSound(null, server.getX(), server.getY(), server.getZ(), SoundEvents.ITEM_ARMOR_EQUIP_IRON, SoundCategory.PLAYERS, 0.6F, 1.6F);
        blocking(server, config.parryTicks + config.parryHoldShownTicks);
        return TypedActionResult.pass(stack);
    }

    /** Everyone who sees {@code player} (and they) told the sword is held up, for {@code ticks}. */
    private static void blocking(ServerPlayerEntity player, int ticks) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(player.getId());
        buf.writeVarInt(ticks);
        for (ServerPlayerEntity viewer : PlayerLookup.tracking(player)) {
            if (viewer != player) ServerPlayNetworking.send(viewer, BLOCKING, PacketByteBufs.copy(buf));
        }
        ServerPlayNetworking.send(player, BLOCKING, buf);
    }

    /** Before any damage: a player parrying (a sword's moment, or a shield in its first moments up) turns a hit from in front aside. */
    private static boolean allowDamage(LivingEntity victim, DamageSource source, float amount) {
        if (!(victim instanceof ServerPlayerEntity player)) return true;
        Chain chain = CHAINS.get(player.getUuid());
        if (chain == null || !isAttack(source, player)) return true;
        boolean sword = chain.parryUntil >= 0 && now <= chain.parryUntil;
        boolean shield = chain.shieldOpen && player.isUsingItem() && player.getActiveItem().getItem() instanceof ShieldItem;
        if (!sword && !shield) return true;
        Entity from = source.getSource() != null ? source.getSource() : source.getAttacker();
        if (from == null) return true;
        Vec3d toward = from.getPos().subtract(player.getPos());
        Vec3d flat = new Vec3d(toward.x, 0.0D, toward.z);
        if (flat.lengthSquared() > 1.0E-4D && flat.normalize().dotProduct(horizontal(player.getRotationVec(1.0F))) < 0.1D) return true;
        parry(player, chain, source, shield);
        return false;
    }

    /**
     * A parry that stopped something: struck aside, and a melee attacker held where they stand to be hit back
     * ({@link Sorcery#MOVE_COUNTER}; 2026-10-21: "you should be able to freeze too and hit back"); the chain
     * linked, and theirs kept going.
     */
    private static void parry(ServerPlayerEntity player, Chain chain, DamageSource source, boolean shield) {
        Config config = config();
        chain.parried = true;
        chain.parryUntil = -1;
        chain.parryReadyAt = waitFor(chain, WAIT_PARRY, config.parryCooldownTicks);
        Entity direct = source.getSource();
        Vec3d at = player.getEyePos().add(player.getRotationVec(1.0F).multiply(0.7D)).add(0.0D, -0.3D, 0.0D);
        keepGoing(source.getAttacker());
        if (source.getAttacker() instanceof LivingEntity attacker && direct == attacker && attacker.squaredDistanceTo(player) < 36.0D) {
            Sorcery.holdFor(attacker, player, config.parryHoldTicks, new Sorcery.Palette(0xF4F4F4, 0xA8B0B8));
            chain.counterOn = attacker;
            chain.counterUntil = now + config.parryHoldTicks;
        }
        if (!shield) blocking(player, config.parryHoldShownTicks);
        sound(player, shield ? SoundEvents.ITEM_SHIELD_BLOCK : SoundEvents.BLOCK_ANVIL_PLACE, shield ? 1.2F : 0.5F, shield ? 0.8F : 1.8F);
        sound(player, SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, 0.8F, 1.6F);
        particles(player, ParticleTypes.CRIT, at, 14, 0.15D, 0.4D);
        if (link(chain, Sorcery.MOVE_PARRY)) told(player, chain, CHAIN_LINK, Sorcery.MOVE_PARRY, 0.0F);
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    /** Something struck them: a mob, a player, a projectile. Not a fall, a fire, the void or a command. */
    private static boolean isAttack(DamageSource source, LivingEntity victim) {
        if (source.isIn(net.minecraft.registry.tag.DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        Entity attacker = source.getAttacker();
        Entity direct = source.getSource();
        return (attacker != null && attacker != victim) || (direct != null && direct != victim);
    }

    /** Off the ground: not on it, nor swimming, climbing or riding. */
    private static boolean airborne(LivingEntity entity) {
        return !entity.isOnGround() && !entity.isTouchingWater() && !entity.isClimbing() && !entity.hasVehicle();
    }

    /** Level, and of length one; straight along x if it was straight up or down. */
    private static Vec3d horizontal(Vec3d direction) {
        Vec3d flat = new Vec3d(direction.x, 0.0D, direction.z);
        return flat.lengthSquared() < 1.0E-6D ? new Vec3d(1.0D, 0.0D, 0.0D) : flat.normalize();
    }

    private static void sound(Entity at, SoundEvent sound, float volume, float pitch) {
        at.getWorld().playSound(null, at.getX(), at.getY(), at.getZ(), sound, SoundCategory.PLAYERS, volume, pitch);
    }

    private static void particles(Entity near, ParticleEffect particle, Vec3d at, int count, double spread, double speed) {
        if (near.getWorld() instanceof ServerWorld world) world.spawnParticles(particle, at.x, at.y, at.z, count, spread, spread, spread, speed);
    }

    // -------------------------------------------------------------------------
    // Configuration: config/cataclysm/combos.json
    // -------------------------------------------------------------------------

    /** Every number of these moves, and of the chain, Sorcery's included. */
    public static final class Config {
        /**
         * 1 was the first; 2 (2026-10-21) the calculated chain, the backstab, the uppercut and the counter; 3
         * (2026-10-22) the spin, the lunge, the plunge and the juggle. An older file is replaced.
         */
        public static final int VERSION = 3;
        public int version = VERSION;

        /** How long a chain lasts without a hit; how much harder each link makes the next; the most, a sorcerer's and anyone else's. */
        public int chainWindowTicks = 70;
        public float chainStep = 0.08F;
        public float chainMax = 2.5F;
        public float plainChainMax = 1.35F;
        /** How charged a swing must be (the attack indicator, 0 to 1) to be a move at all. */
        public float chargedSwing = 0.85F;
        /** How much shorter every wait is for each link of a chain, and at most. */
        public float comboCooldownStep = 0.04F;
        public float comboCooldownMost = 0.5F;
        /** In the air (theirs or the striker's), and both: how much harder a hit of the chain lands. */
        public float airComboBonus = 1.1F;
        public float airComboBothBonus = 1.2F;
        /** A string of hits: each within this of the last, and not quicker than this, or it is a flail. */
        public int stringWindowTicks = 40;
        public int stringMinTicks = 6;

        /** The backstab: how far round from straight behind, how much harder, more for each link, and at most. */
        public float backstabDegrees = 60.0F;
        public float backstabBonus = 1.2F;
        public float backstabChainStep = 0.05F;
        public float backstabMax = 1.6F;
        /** The kickback: what it adds, how far it throws (times how hard it was), its wait. */
        public float kickbackDamage = 1.5F;
        public float kickbackKnockback = 0.9F;
        public int kickbackCooldownTicks = 50;
        /** The uppercut: what it adds, how fast it pops them up (hanging there a moment), its wait; what a juggling hit adds. */
        public float uppercutDamage = 1.0F;
        public float uppercutLift = 0.42F;
        public int uppercutCooldownTicks = 60;
        public float juggleDamage = 0.5F;
        /**
         * The spin: how fast a turn must be to count (degrees a tick), how long a pause ends one (ticks); what a
         * quarter turn, a half, three quarters and a whole one add and how far each throws (times how hard the
         * hit was); how far round you a whole one throws everyone else.
         */
        public float spinMinDegreesPerTick = 6.0F;
        public int spinWindowTicks = 10;
        public float[] spinDamage = {1.0F, 2.0F, 3.5F, 5.0F};
        public float[] spinKnockback = {0.6F, 0.9F, 1.25F, 1.7F};
        public float spinSweepRadius = 2.5F;
        /** A hit at a sprint and one falling on them: what each adds; how far the lunge throws, how hard the plunge drives them down. */
        public float lungeDamage = 1.5F;
        public float lungeKnockback = 1.0F;
        public float plungeDamage = 1.0F;
        public float plungeKnockdown = 0.6F;
        /**
         * The parry: a sword's moment, a shield's first moments up; the waits after one that stopped something
         * and after one that did not; how long whoever was parried is held, and the sword shown up after.
         */
        public int parryTicks = 6;
        public int shieldParryTicks = 6;
        public int parryCooldownTicks = 30;
        public int parryMissCooldownTicks = 40;
        public int parryHoldTicks = 25;
        public int parryHoldShownTicks = 8;
        /** The counter: how much harder, and how far it throws for each point of damage, at least and at most. */
        public float counterBonus = 1.4F;
        public float counterKnockbackPerDamage = 0.15F;
        public float counterKnockbackMin = 0.5F;
        public float counterKnockbackMax = 2.2F;
        /**
         * A combo made of combos (2026-10-23): its burst's damage (times the finisher's own weight and the chain),
         * how far round it the burst reaches, and how much harder every hit after it lands.
         */
        public float finisherDamage = 5.0F;
        public double finisherRadius = 3.0D;
        public float finisherPower = 0.5F;

        void sanitize() {
            chainWindowTicks = Math.max(1, chainWindowTicks);
            chainMax = Math.max(1.0F, chainMax);
            plainChainMax = Math.max(1.0F, plainChainMax);
            chargedSwing = MathHelper.clamp(chargedSwing, 0.0F, 1.0F);
            comboCooldownMost = MathHelper.clamp(comboCooldownMost, 0.0F, 0.95F);
            stringWindowTicks = Math.max(1, stringWindowTicks);
            stringMinTicks = Math.max(0, stringMinTicks);
            backstabDegrees = MathHelper.clamp(backstabDegrees, 0.0F, 180.0F);
            parryTicks = Math.max(1, parryTicks);
            shieldParryTicks = Math.max(0, shieldParryTicks);
            counterKnockbackMax = Math.max(counterKnockbackMin, counterKnockbackMax);
            spinWindowTicks = Math.max(1, spinWindowTicks);
            if (spinDamage == null || spinDamage.length != 4) spinDamage = new float[] {1.0F, 2.0F, 3.5F, 5.0F};
            if (spinKnockback == null || spinKnockback.length != 4) spinKnockback = new float[] {0.6F, 0.9F, 1.25F, 1.7F};
        }
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Config config = new Config();

    public static Config config() {
        return config;
    }

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("cataclysm").resolve("combos.json");
    }

    /**
     * Read, or written with the defaults the first time; any value missing is the default, a file of an older
     * version is replaced with the defaults, and the file is written back whole.
     */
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
        config.sanitize();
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
