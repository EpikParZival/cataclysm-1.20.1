package parzival.cataclysm.character.build.power.sorcery;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageType;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.ai.RangedAttackMob;
import net.minecraft.entity.ai.control.FlightMoveControl;
import net.minecraft.entity.ai.pathing.BirdNavigation;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.mob.BlazeEntity;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.mob.FlyingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.passive.BatEntity;
import net.minecraft.entity.player.HungerManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ExplosiveProjectileEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.stat.Stats;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.CharacterSelectionManager;
import parzival.cataclysm.character.build.style.PowerStyle;
import parzival.cataclysm.character.build.style.PowerStyles;
import parzival.cataclysm.character.build.power.CharacterPower;
import parzival.cataclysm.character.build.power.PowerSlots;
import parzival.cataclysm.character.build.power.PowerStrength;
import parzival.cataclysm.combat.Combo;

/**
 * Sorcery: the basic casting kit on the first hotbar slot, for PvP. Parzival's and Kjenta's, and anyone's
 * with the Sorcery status effect ({@link SorceryEffects#SORCERY}), everything in their character's
 * colours ({@link #paletteOf}).
 *
 * <table>
 *   <tr><th>Input</th><th>Does</th></tr>
 *   <tr><td>hold X</td><td>an energy bolt ({@link EnergyBoltEntity}) in the hand while it is held, thrown
 *       when it is let go. Thrown with the view still it is slow; swung, it flies faster and hits harder,
 *       by how fast the view was turning as it went. It shrinks as it flies and fades away</td></tr>
 *   <tr><td>middle mouse, or the wheel, holding a bolt</td><td>middle mouse charges it bigger for as long as it
 *       is held, up to full, and let go of it stays the size it got to; the wheel sets its size a step a notch,
 *       up or down (2026-10-21: either, to choose)</td></tr>
 *   <tr><td>Z</td><td>a stun blast: no charge, a longer wait between them, bowing as a bolt does; what it
 *       hits is paralysed, held still where it was struck, in the air too (no falling: launched, then stunned,
 *       it hangs there for the next blow), its limbs locked. Only that, since 2026-12-06: stun blasts no longer
 *       make or join a clash ({@code stunBlastsClash}). With the beam within reach, thrown when Z comes up, since
 *       Z held on is the beam</td></tr>
 *   <tr><td>Z holding a bolt, let go of at once</td><td>both thrown together: a firework, on mirrored
 *       bows meeting where it was aimed and going off there, hurting everything round it, bigger for a
 *       bigger bolt ({@link #firework})</td></tr>
 *   <tr><td>Z held (or X and Z held together)</td><td>the beam (2026-12-06; Z alone since 2026-12-12): a bolt in
 *       the hand charges into it, the caster rooted, and it comes out once full; with a long chain going, at once. It takes
 *       {@code beamLevels} levels to start and drains them while it is out, down to nothing; once out, the
 *       keys can be let go of, and Z puts it out. It needs someone living to strike, and stays locked on them
 *       wherever the caster looks; whoever it is on is pinned where they stand (no walking, no jumping, no
 *       knockback, {@link SorceryEffects#PINNED}) and nudged back a little with each hit. It goes out on any kill
 *       (in the pillar), and when whom it was used on is gone or out of its reach (2026-12-07). Crossing another
 *       beam, or reaching a clash, it clashes; a parry it strikes turns it into a clash at once
 *       ({@link #beamStep}). Charged at someone charging theirs at you, it follows theirs, and the two come out
 *       together and clash; at someone whose beam is already on you, it comes out at once (2026-12-08,
 *       {@link #follow}). Used on a raid's Illusioner Captain, he answers it with his own; reaching the
 *       Duskbinder's ward, it starts on the ward ({@code IllusionerCounterClash}, {@code DuskWardClash})</td></tr>
 *   <tr><td>a hit holding a bolt</td><td>the bolt punch: the bolt in the hand spent on whoever is hit,
 *       harder and throwing them further the bigger it is</td></tr>
 *   <tr><td>X, in a clash</td><td>strikes: rings close on circles round the crosshair, and X as one
 *       closes pushes the meeting point the way you look, harder the better the timing</td></tr>
 *   <tr><td>Z, in a clash</td><td>breaks it off (not once five are in it: then it goes off): the winner's beam goes
 *       on into you, unless it was dragged far enough off you first, and then on past you into whatever is behind
 *       ({@link #strikesPast})</td></tr>
 *   <tr><td>right-click</td><td>the parry, at once on the press: a hit cancelled, a bolt sent back from
 *       where it struck. A melee attacker is locked in place with you for a moment to answer: X punches a
 *       blast into them, Z a stun blast (thrown back and paralysed), or a plain hit; neither, and you are
 *       both thrown apart</td></tr>
 *   <tr><td>hold right-click</td><td>the parry turns into a bubble round you, impenetrable, taking
 *       whoever is inside with you and keeping them safe from outside (not from each other); the wheel
 *       makes it bigger or smaller, and while it changes only hostile mobs are kept out (or in). It breaks
 *       after 30 damage; hold Z inside it to pour everything into it, mending it and on past whole,
 *       at a great cost of experience; let go of it crouching and it bursts outward, throwing back
 *       everything round it</td></tr>
 *   <tr><td>jump, in the air</td><td>a step on the air, twice before landing, whatever slot is selected
 *       ({@link #STEP}), each paid for like a cast; before Cloud in a Bottle or Gale get the jump</td></tr>
 *   <tr><td>X in the air, looking down</td><td>the smash down: a dive to the ground, spiking whatever is
 *       under you along with you, and a shockwave where you land that throws everything up</td></tr>
 *   <tr><td>hits (left-click)</td><td>on the Sorcery slot every third hit in a row is a kickback; crouching,
 *       a launcher that throws them up; after a step on the air a kick (the double-jump kick, and after the
 *       second step the triple-jump kick)</td></tr>
 * </table>
 *
 * <h2>The chain</h2>
 * <p>Every Sorcery hit that lands within {@code chainWindowTicks} of the last adds to a chain, and each
 * link makes the next hit harder, twice as much for a different move than the last (bolt, kick, smash,
 * shatter...), up to twice the damage. Anything paralysed, hit with anything of Sorcery's, shatters: half as
 * much again, and the stun is over. Anything launched hangs in the air, and every hit keeps it up. Getting
 * hit breaks your chain. The chain is the caster's own ({@link #COMBO}), on their HUD.</p>
 *
 * <p>Combos of its own: every second bolt that lands readies a spin shot, the next bolt (or the next stun
 * blast, which then holds them twice as long) going as if swung; a bolt, a stun blast and a bolt again is
 * the blowout, the stun burst and them thrown far. A hit of the chain in the air, or on something in the
 * air, lands harder, both harder still. The longer the chain, the shorter the waits between moves; a bolt
 * that lands on nothing makes the next wait longer.</p>
 *
 * <p>One power at a time: nothing else casts while a bolt is held, the bubble is up, a parry is open,
 * an answer to one is owed or a clash is on, and nothing at all while paralysed. A cast that cannot be
 * paid for, or a bolt let go of by leaving the slot, fizzles.</p>
 *
 * <p>Right-click only reaches this when nothing else used it: a door, food, a block to place, a bow
 * all go first ({@code MinecraftClientSorceryMixin}).</p>
 *
 * <h2>Experience is the mana</h2>
 * <p>Every cast is paid in experience points, so the XP bar is the mana bar. With none left it is paid
 * in hunger, and with no hunger left in health, down to half a heart and no further: there the cast
 * fizzles and the caster burns out. Landed hits and parries win a little back. In creative, free.</p>
 *
 * <h2>The clash</h2>
 * <p>A clash ({@link Clash}) is beams locked together (2026-12-06): two beams crossing, a beam parried, or a
 * beam reaching a clash already going, which it joins, up to five, and the fifth sets it off. Nobody outside
 * a clash can touch anyone in it. Everyone in it stays until they press Z again. The meeting point is a thing with
 * weight, and the clash a tug of war: each beam pushes it on along its line as hard as the beam is
 * straight, and each caster's aim drags it sideways (harder the shorter the beam). Out of line, the beams
 * bend, and the shorter one, bent more, gives way: so whoever is winning pulls their view away to drag it
 * out of line, and whoever is losing pulls back the other way to straighten it. Strikes push it the way
 * the striker looks, and whoever it is driven into takes {@link #GRAND_DAMAGE}, more the longer it went
 * on, and is thrown back. Wind off the beams pushes everything else away and turns projectiles back.</p>
 *
 * <p>The server decides everything. Watching clients are told each caster's state ({@link #STATE}), each
 * clash ({@link #CLASH}) and everybody nearby the moments worth a flash ({@link #EVENT}). All the numbers
 * are in {@code config/cataclysm/sorcery.json}, re-read while the game runs. {@code /sorcery spar} and
 * {@code /sorcery brawl} call up sparring echoes to try it all alone ({@link SorceryEcho}).</p>
 */
public final class Sorcery implements CharacterPower {

    public static final Sorcery INSTANCE = new Sorcery();

    public static final Identifier SPELL_ID = Cataclysm.id("sorcery");

    /** S2C, to everyone watching a caster and the caster: what they are doing. */
    public static final Identifier STATE = Cataclysm.id("sorcery_state");
    /** S2C, to everyone near: the moments worth a flash. */
    public static final Identifier EVENT = Cataclysm.id("sorcery_event");
    /** S2C, every tick, to everyone near a clash: who is in it, where their beams meet, how hard it is fought. */
    public static final Identifier CLASH = Cataclysm.id("sorcery_clash");
    /** C2S: "I stepped on the air." Counted as a jump, the fall forgotten, shown to everyone else. */
    public static final Identifier STEP = Cataclysm.id("sorcery_step");
    /**
     * C2S: a left-click that struck someone's bubble from outside it, before anything else (2026-10-21): a
     * big one keeps everyone out of reach of who is in it, so hits had nothing to land on. The holder's id.
     */
    public static final Identifier BUBBLE_STRIKE = Cataclysm.id("sorcery_bubble_strike");
    /** S2C, to a caster alone: their chain, as it grows, breaks or runs out. */
    public static final Identifier COMBO = Combo.CHAIN;
    /** S2C, to a caster alone: every wait they are under, as it starts (2026-10-21, for the HUD's list). */
    public static final Identifier COOLDOWNS = Cataclysm.id("sorcery_cooldowns");

    /** The waits, for {@link #COOLDOWNS} and the HUD's names for them. */
    public static final byte WAIT_BOLT = 0;
    public static final byte WAIT_STUN = 1;
    public static final byte WAIT_PARRY = 2;
    public static final byte WAIT_SHIELD = 3;
    public static final byte WAIT_SMASH = 4;
    public static final byte WAIT_LAUNCHER = 5;
    public static final byte WAIT_KICKBACK = 6;
    public static final byte WAIT_KICK = 7;
    public static final byte WAIT_BURNOUT = 8;
    public static final int WAITS = 9;

    /** Bolts and stun blasts, and a parry's answer: knock back, hurt through armour as armour allows. */
    public static final RegistryKey<DamageType> DAMAGE =
            RegistryKey.of(RegistryKeys.DAMAGE_TYPE, Cataclysm.id("sorcery"));
    /** Losing a clash, or caught in one going off: its own kind and its own death message. Armour helps. */
    public static final RegistryKey<DamageType> GRAND_DAMAGE =
            RegistryKey.of(RegistryKeys.DAMAGE_TYPE, Cataclysm.id("grand_sorcery"));

    /** A bolt in the hand growing towards the size the wheel set. */
    public static final int CHARGING = 1;
    /** In a clash: the beam is out. */
    public static final int BEAM = 2;
    public static final int BUBBLE = 4;
    public static final int PARRY = 8;
    /** A bolt held in the hand (X down), to be thrown when it is let go. */
    public static final int LOADED = 16;
    /** The bubble changing size: only hostile mobs are held back. */
    public static final int RESIZING = 32;
    /** Z held inside the bubble: mending it. */
    public static final int MENDING = 64;
    /** A melee hit parried: the answer is owed, both of them locked in place. */
    public static final int RIPOSTE = 128;
    /** Burnt out: nothing casts, and there is no step on the air, until it passes. */
    public static final int BURNT = 256;
    /** Diving down in a smash. */
    public static final int SMASHING = 512;

    public static final byte EVENT_PARRIED = 0;
    public static final byte EVENT_SHIELD_HIT = 1;
    public static final byte EVENT_SHATTER = 2;
    public static final byte EVENT_BURNOUT = 3;
    public static final byte EVENT_DUEL_LOST = 4;
    public static final byte EVENT_IMPACT = 5;
    /** Two beams locked, at the point they met. */
    public static final byte EVENT_CLASH = 6;
    /** A strike in a clash, at the meeting point: perfect, good or just in time, missed. */
    public static final byte EVENT_STRIKE_GREEN = 7;
    public static final byte EVENT_STRIKE_YELLOW = 8;
    public static final byte EVENT_STRIKE_RED = 9;
    /** Someone a clash killed, at their body. */
    public static final byte EVENT_OBLITERATED = 10;
    /** Paralysed by a stun blast: the entity, {@code other} the caster, {@code from} the way it flew. */
    public static final byte EVENT_STUNNED = 11;
    /** Held by a parry: the entity, {@code other} the parrier; and let go early. */
    public static final byte EVENT_HELD = 12;
    public static final byte EVENT_RELEASED = 13;
    /** A cast that could not be paid for, or a bolt let go of: sparks at the hand. */
    public static final byte EVENT_FIZZLE = 14;
    /** Blasts meeting in the air and going off: two bolts, a bolt and a stun blast, two stun blasts. */
    public static final byte EVENT_COLLIDE_BOLTS = 15;
    public static final byte EVENT_COLLIDE_MIXED = 16;
    public static final byte EVENT_COLLIDE_STUNS = 17;
    /** A clash broken off by one of them pressing Z, or left with only one in it. */
    public static final byte EVENT_CLASH_BROKEN = 18;
    /** A blast meeting some other projectile in the air (an arrow, a fireball): both go off. */
    public static final byte EVENT_COLLIDE_PROJECTILE = 19;
    /** Killed by a bolt (or a parry's answer), and by a stun blast: the body, {@code from} the way it came. */
    public static final byte EVENT_SLAIN_BOLT = 20;
    public static final byte EVENT_SLAIN_STUN = 21;
    /** A parry answered: at whoever it was answered on, {@code from} the parrier's hand, the power how charged. */
    public static final byte EVENT_RIPOSTE = 22;
    /** A parry left unanswered: both thrown apart from between them. */
    public static final byte EVENT_RIPOSTE_FAILED = 23;
    /** Someone threw themselves into a clash. */
    public static final byte EVENT_CLASH_JOINED = 24;
    /** The fifth is in: it is going to go off. And it went off. */
    public static final byte EVENT_OVERLOAD = 25;
    public static final byte EVENT_OVERLOAD_BLAST = 26;
    /** A parry answered with a stun blast: thrown back and paralysed. */
    public static final byte EVENT_RIPOSTE_STUN = 27;
    /** A step on the air, under someone's feet. */
    public static final byte EVENT_AIR_STEP = 28;
    /**
     * A move of the chain landing: the entity is whoever landed it, {@code at} the middle of whoever it
     * landed on ({@code other}), {@code from} the way it threw them, the power the move ({@code MOVE_}), the
     * colours the caster's two and their chain's multiplier, a hundred times over.
     */
    public static final byte EVENT_MOVE = 29;
    /** A smash down: the dive starting at the caster's feet; and where it landed, the power its reach. */
    public static final byte EVENT_SMASH_DIVE = 30;
    public static final byte EVENT_SMASH_LAND = 31;
    /** The bubble let go of crouching, bursting outward: at its middle, the power how far it throws. */
    public static final byte EVENT_BURST = 32;
    /** A sparring dummy hit: at its head, the power how hard, {@code other} the move. */
    public static final byte EVENT_DUMMY_HIT = 33;
    /**
     * A clash of three or more that goes on without someone who let go of it or lost it: the winner's beam
     * surging into them (2026-10-21). The entity is the winner, {@code at} where it comes from, {@code other}
     * its target, the power how many ticks it takes to land. With two, the clash's own beam goes on into
     * them instead ({@link Clash#finishing}).
     */
    public static final byte EVENT_LASH = 34;
    /** A bolt and a stun blast thrown together gone off as a firework: the power the bolt's size, in both their colours. */
    public static final byte EVENT_FIREWORK = 35;
    /**
     * A sorcerer casting something not of Sorcery's, a weapon's own ability (2026-10-21): a flourish in
     * their colours from the hand, the weapon lit up with it. {@code from} is where they look.
     */
    public static final byte EVENT_FLAIR = 36;
    /**
     * A clash let go of with the winner's beam pointed off whoever let go (2026-12-07): it struck behind them instead,
     * on a block or in the air, {@code at}, from {@code from} where the beams had met. The entity is the winner.
     */
    public static final byte EVENT_BEAM_STRUCK = 37;
    /**
     * A flier stunned (2026-12-13): knocked out of the air, it plummets for as long as the stun lasts, tumbling, the wind
     * roaring past it. {@code power} is how many ticks the stun lasts, {@code from} the way the stun blast flew,
     * {@code other} who stunned it; the entity is the one falling. Told again if it is stunned again on the way down.
     */
    public static final byte EVENT_PLUMMET = 38;
    /**
     * A plummeting flier crashing into the ground or a wall (2026-12-13: "it needs to feel and look dramatic for both
     * parties when a flyer crashes into the ground"): {@code at} where it struck, {@code from} the face it struck,
     * {@code power} how fast (blocks a tick), {@code other} who stunned it.
     */
    public static final byte EVENT_CRASH = 39;

    /** The chain's moves, for what each one does, the HUD's name for it and whether the next is a different one. */
    public static final byte MOVE_BOLT = 0;
    public static final byte MOVE_STUN = 1;
    /** A hit on the Sorcery slot; the third in a row is the kickback. */
    public static final byte MOVE_JAB = 2;
    public static final byte MOVE_KICKBACK = 3;
    /** A hit crouching: thrown up into the air, to hang there. */
    public static final byte MOVE_LAUNCHER = 4;
    /** A hit after one step on the air, and after two. */
    public static final byte MOVE_RISING_KICK = 5;
    public static final byte MOVE_SKY_KICK = 6;
    /** A bolt thrown after one step on the air, and after two: harder for it. */
    public static final byte MOVE_AIR_BOLT = 7;
    public static final byte MOVE_SKY_BOLT = 8;
    public static final byte MOVE_SMASH = 9;
    /** Anything paralysed, hit with anything of Sorcery's. */
    public static final byte MOVE_SHATTER = 10;
    /** A parry's answer, or a bolt sent back by one landing on its thrower. */
    public static final byte MOVE_COUNTER = 11;
    public static final byte MOVE_PARRY = 12;
    public static final byte MOVE_BURST = 13;
    /** Caught under a smash on its way down. */
    public static final byte MOVE_SPIKE = 14;
    /** A bolt thrown after two bolts landed in a row: as if thrown with a full swing (2026-10-21). */
    public static final byte MOVE_SPUN_BOLT = 15;
    /** A strike in a clash that landed, and a clash won: the beam keeps the chain going (2026-10-21). */
    public static final byte MOVE_BEAM = 16;
    /** The bolt in the hand spent on a hit (2026-10-21): harder, and further, the bigger it had grown. */
    public static final byte MOVE_BOLT_PUNCH = 17;
    /** A bolt and a stun blast thrown together, gone off as a firework (2026-10-21). */
    public static final byte MOVE_FIREWORK = 18;
    /** A bolt, a stun blast, and a bolt again on what it paralysed: the stun burst and them thrown far (2026-10-21). */
    public static final byte MOVE_BLOWOUT = 19;
    /** A stun blast thrown on a spin shot: faster, and holding them longer (2026-10-21). */
    public static final byte MOVE_SPUN_STUN = 20;
    /** A plain hit from behind ({@link Combo}'s, Sorcery's too): harder, more so the longer the chain. */
    public static final byte MOVE_BACKSTAB = 21;
    /** A crouching hit by someone without Sorcery ({@link Combo}'s): popped up a little. */
    public static final byte MOVE_UPPERCUT = 22;
    /**
     * A hit at the end of a spin (2026-10-22: the old spin attack, made a move of the chain, "in fours: 90,
     * 180, 270, 360, every level more damage"): a quarter turn, a half, three quarters, a whole one.
     * Everyone's ({@link Combo#spinLevel}); a sorcerer's harder and drawn as a whirl of their light.
     */
    public static final byte MOVE_SPIN = 23;
    public static final byte MOVE_SPIN_180 = 24;
    public static final byte MOVE_SPIN_270 = 25;
    public static final byte MOVE_SPIN_360 = 26;
    /** A charged hit at a sprint: thrown on the way it was run into. Everyone's. */
    public static final byte MOVE_LUNGE = 27;
    /** A charged hit falling on them: driven down. Everyone's. */
    public static final byte MOVE_PLUNGE = 28;
    /** A hit on something the chain has in the air: kept up. Everyone's. */
    public static final byte MOVE_JUGGLE = 29;
    /** Something you sent flying stopped dead by a wall, hurt by it ({@code Kinetics}). Everyone's. */
    public static final byte MOVE_KINETIC_IMPACT = 30;
    /** Telekinesis (2026-10-22): something held, let go of moving; hurled; slammed down; thrown into something; the push. */
    public static final byte MOVE_TK_THROW = 31;
    public static final byte MOVE_TK_HURL = 32;
    public static final byte MOVE_TK_SLAM = 33;
    public static final byte MOVE_TK_CRASH = 34;
    public static final byte MOVE_TK_PUSH = 35;
    /**
     * Sorcery and telekinesis at once (2026-10-23: "having both powers simultaneously activates extra abilities"):
     * a bolt into what you hold fills it with your power; it goes off when it next strikes something; a stun
     * blast into it leaves it hanging in the air; a Sorcery hit on it knocks it out of your grip, far.
     */
    public static final byte MOVE_TKS_INFUSE = 36;
    public static final byte MOVE_TKS_DETONATE = 37;
    public static final byte MOVE_TKS_SUSPEND = 38;
    public static final byte MOVE_TKS_BATTER = 39;

    /** What became of a chain, as {@link #COMBO} says: {@link Combo}'s. */
    public static final byte CHAIN_LINK = Combo.CHAIN_LINK;
    public static final byte CHAIN_BROKEN = Combo.CHAIN_BROKEN;
    public static final byte CHAIN_DROPPED = Combo.CHAIN_DROPPED;
    public static final byte CHAIN_HOLD = Combo.CHAIN_HOLD;

    /**
     * After a clash of five has gone off, its crystal (2026-10-21): growing on for {@code FINALE_GROW_TICKS},
     * its overlays closing in for {@code FINALE_CONVERGE_TICKS} while everyone near is drawn in, imploding
     * for {@code FINALE_IMPLODE_TICKS}, and bursting. The server pulls and throws; the clients draw it.
     */
    public static final int FINALE_GROW_TICKS = 60;
    /**
     * Whether the crystal goes on to that finale at all. Off since 2026-10-21 ("just keep it there for 30
     * seconds, and have it just disappear... putting it aside for later"): it stands {@code CRYSTAL_HOLD_TICKS}
     * and goes. The finale's code is kept, whole, for when it comes back.
     */
    public static final boolean FINALE = false;
    public static final int CRYSTAL_HOLD_TICKS = 600;
    public static final int FINALE_CONVERGE_TICKS = 90;
    public static final int FINALE_IMPLODE_TICKS = 10;
    /** How far it draws players in from, and how near it lets them come. */
    private static final double FINALE_PULL_RADIUS = 28.0D;
    private static final double FINALE_CLOSEST = 3.0D;

    /** The most one clash holds: the one who makes it this many sets it off. */
    public static final int CLASH_MAX = 5;

    private static final UUID BEAM_SLOW = UUID.fromString("2f0b6b8e-0d1a-4c2e-9f41-5a9c6e8d7b01");
    private static final UUID BUBBLE_SLOW = UUID.fromString("2f0b6b8e-0d1a-4c2e-9f41-5a9c6e8d7b02");
    private static final UUID RIPOSTE_ROOT = UUID.fromString("2f0b6b8e-0d1a-4c2e-9f41-5a9c6e8d7b03");
    private static final UUID MEND_SLOW = UUID.fromString("2f0b6b8e-0d1a-4c2e-9f41-5a9c6e8d7b04");
    /** Charging the beam: all but rooted. */
    private static final UUID BEAM_CHARGE_ROOT = UUID.fromString("2f0b6b8e-0d1a-4c2e-9f41-5a9c6e8d7b05");

    /** A character's two colours: the main one, and the one for sparks, arcs and the pixels that flash. */
    public record Palette(int primary, int secondary) {
    }

    /** Sorcery's own violet, for anyone whose character has no theme ({@link SorceryThemes}). */
    private static final Palette DEFAULT_PALETTE = SorceryTheme.DEFAULT.palette();

    /**
     * How slippery the ground is under something, given what it would be: on the client, for your own player thrown
     * about by a clash ({@code SorceryClient} sets {@link #clientSlip}). Read by {@code LivingEntitySorceryMixin}
     * wherever {@code travel} runs. (Paralysed, it was ice until 2026-12-12, when they were held still instead
     * ({@link #heldStill}); the riposte's stun is ice again since 2026-12-13, {@link #STUN_SLIDE}.)
     */
    public interface Slip {
        float of(LivingEntity entity, float normal);
    }

    public static Slip clientSlip = (entity, normal) -> normal;

    public static float slipperiness(LivingEntity entity, float normal) {
        // Paralysed by the riposte: on ice, sliding away (2026-12-13: "make it the combo pus hback, so they slide a long way").
        if (stunMode(entity) == STUN_SLIDE) return 0.98F;
        return clientSlip.of(entity, normal);
    }

    /**
     * How much of whatever is carrying someone paralysed they keep each tick: what was moving them dies away within a
     * few ticks (a shove of a block a tick carries them a block and two-thirds in all).
     */
    private static final double STUN_DRAG = 0.4D;

    /**
     * Paralysed, held still where the stun caught them (2026-12-12: "the stunning of an entity doesnt remove falling,
     * like it shoudl lock them in place, even the camera, so u can do like air combos. cause shift hitting somthing
     * launches it in the air, throw a stun blast, and then a energy blast"): nothing pulls them down, and whatever was
     * moving them (a launcher's lift, a blow's shove) dies away within a few ticks, so something launched and then
     * stunned hangs in the air for the next blow, and falls once it is over. Their own moving, walking, jumping and the
     * view, was taken already. In place of {@code travel}, from {@code LivingEntitySorceryMixin}, wherever the body is
     * moved: on the server for mobs, on a player's own client for them. True if it was.
     *
     * <p>Not the riposte's stun, which slides them away on ice ({@link #STUN_SLIDE}: {@code travel} as ever, on ice);
     * and caught flying, they plummet instead ({@link #plummet}), and are held still once down.</p>
     */
    public static boolean heldStill(LivingEntity entity) {
        if (!entity.isLogicalSideForUpdatingMovement()) return false;
        int mode = stunMode(entity);
        if (mode < 0 || mode == STUN_SLIDE) return false;
        if (mode == STUN_PLUMMET && !entity.isOnGround() && !entity.isTouchingWater() && !entity.isInLava()) {
            plummet(entity);
            return true;
        }
        entity.move(MovementType.SELF, entity.getVelocity());
        entity.setVelocity(entity.getVelocity().multiply(STUN_DRAG));
        return true;
    }

    /** How fast a plummeting body was last sent down, and in which tick of its world: on the side that moves it. */
    private record Falling(double speed, long at) {
    }

    private static final Map<LivingEntity, Falling> FALLING = java.util.Collections.synchronizedMap(new WeakHashMap<>());

    /**
     * Caught flying by a stun (2026-12-13: "instead that the flying mobs get stuck in the air, make them when theyere
     * stunned plummet towards the ground in the time that their stunned, also do thsi for players flying with an
     * elytra"): pulled down harder than anything falls, faster each tick up to {@code plummetMaxSpeed}, carried on
     * across by what it was flying with, a little less each tick. Nothing it does itself holds it up (a blaze's hover, a
     * wither's): it falls at least as fast as it was last sent. The ground struck hard enough is a crash ({@code
     * Kinetics}, as if the stunner had thrown it there: {@link #plummets}); no fall of its own hurts on top.
     */
    private static void plummet(LivingEntity entity) {
        Config config = config();
        Vec3d velocity = entity.getVelocity();
        long tick = entity.getWorld().getTime();
        Falling last = FALLING.get(entity);
        double down = last != null && tick - last.at() <= 1L ? Math.min(velocity.y, last.speed()) : velocity.y;
        down = Math.max(down - config.plummetGravity, -config.plummetMaxSpeed);
        entity.setVelocity(velocity.x * config.plummetGlide, down, velocity.z * config.plummetGlide);
        entity.move(MovementType.SELF, entity.getVelocity());
        FALLING.put(entity, new Falling(entity.getVelocity().y, tick));
        entity.fallDistance = 0.0F;
    }

    /** How {@code entity} is stunned ({@link #STUN_HOLD}, {@link #STUN_SLIDE}, {@link #STUN_PLUMMET}); -1 not at all. */
    private static int stunMode(LivingEntity entity) {
        StatusEffectInstance stun = entity.getStatusEffect(SorceryEffects.STUNNED);
        return stun == null ? -1 : stun.getAmplifier();
    }

    /**
     * Whether {@code entity} was caught flying by its stun, and is plummeting, or held where it came down: as the side
     * asking knows (the server; a player's own client). From {@code LivingEntitySorceryMixin} (a mob does not think
     * meanwhile, so nothing it does holds it up) and {@code Kinetics} (striking something is a crash).
     */
    public static boolean plummeting(LivingEntity entity) {
        return stunMode(entity) == STUN_PLUMMET;
    }

    /**
     * Whether a fall should not hurt {@code entity}: it is plummeting, or was a moment ago ({@link #PLUMMETS}). The
     * crash hurts it instead. From {@code LivingEntitySorceryMixin}, at {@code handleFallDamage}.
     */
    public static boolean spareFall(LivingEntity entity) {
        if (plummeting(entity)) return true;
        return !entity.getWorld().isClient() && PLUMMETS.containsKey(entity.getUuid());
    }

    /** One caster's state, server side. Players, and the sparring echoes. */
    /**
     * A caster's state. Its chain is the regular one ({@link Combo.Chain}, which it extends): one chain,
     * whatever links it, with Sorcery's own on top (the runs of bolts towards a spin shot, the clash's hold).
     */
    public static final class Caster extends Combo.Chain {
        int burnoutUntil;
        /** Experience spent and won in fractions of a point, not yet taken or given. */
        float owed;
        float won;
        int hurtSoundAt = -1000;

        /** A bolt in the hand: X is down. */
        boolean holding;
        /** Its size now and the size the wheel has set, 0 to 1; it grows towards that, and shrinks at once. */
        float charge;
        float chargeTarget;
        /** X went down and was seen to; a release without one is a tap too quick for its press. */
        boolean pressSeen;
        /** Let go before the last bolt's half second was up: thrown when it is. */
        boolean throwQueued;
        int fireReadyAt;
        int stunReadyAt;
        /** Where they looked at the end of each of the last four ticks, for how fast a throw swung. */
        final Vec3d[] looks = new Vec3d[4];

        /** The clash they are in: their beam is out. */
        @Nullable Clash clash;

        boolean useHeld;
        int useTicks;
        int parryUntil = -1;
        boolean parried;
        int parryReadyAt;
        /** A melee hit parried: who is owed an answer, and until when. */
        @Nullable LivingEntity riposte;
        int riposteUntil = -1;

        boolean bubble;
        /** What the bubble can still take before it breaks; -1 until first asked. */
        float bubbleHealth = -1.0F;
        /** Broken: it cannot be raised again until then. */
        int bubbleReadyAt;
        /** How big it is, as the wheel left it; -1 until first raised. */
        float bubbleRadius = -1.0F;
        /** Changing size: only hostile mobs are held back until then. */
        int resizeUntil = -1;
        /** Who is inside with them: carried along, kept in, kept safe. */
        final List<LivingEntity> guests = new ArrayList<>();
        @Nullable Vec3d lastPos;
        /** Z held with the bubble up, and whether that is pouring power into it. */
        boolean zHeld;
        boolean mending;
        /**
         * Z down at all; and whether it has been let go since a clash began (holding on from the stun blast
         * that started it must not break it straight off).
         */
        boolean zDown;
        boolean zFresh = true;
        /**
         * Z down alone with the beam within reach (2026-12-12: "for the beam attack, make it that u only have to hold Z
         * instead of X and Z"), and since when: a tap is a stun blast when Z comes up, held on past {@code beamTapTicks}
         * the beam's charge ({@link #beamFromZ}). And whether the charge going is one Z began alone, which X has no say in.
         */
        boolean zPending;
        int zSince;
        boolean beamByZ;
        /**
         * The beam's keys (2026-12-06): Z came down while a bolt was held, a firework if one of them comes up at
         * once; when X and Z were first both down (-1 for not); and charging the beam, since when.
         */
        boolean pendingFirework;
        int bothSince = -1;
        boolean beamCharging;
        int beamChargeStart;
        /** Whom the beam's charge began on ({@link #aimedAt}): it still comes out on them if the look slips off. */
        @Nullable LivingEntity beamAim;
        /** Whose charge this one is following ({@link #follow}), and when this one began on its own. */
        @Nullable LivingEntity beamFollowing;
        int beamOwnStart;

        /*
         * The chain itself (how many hits, how much harder the next, until when, the last move and the one
         * before it, for the combos made of three like {@link #MOVE_BLOWOUT}, the string of hits) is
         * Combo.Chain's.
         */
        /** Bolts landed in a row in the chain, towards the next spin shot; and whether one is ready. */
        int boltStreak;
        boolean spinReady;
        /** The last bolt and stun blast thrown, and when: two thrown together are a firework. */
        @Nullable EnergyBoltEntity lastBolt;
        int lastBoltAt = -1000;
        @Nullable EnergyBoltEntity lastStun;
        int lastStunAt = -1000;
        /** How long each wait ({@code WAIT_}) was when it last began, the chain having shortened it; 0 for the usual. */
        final int[] waitLength = new int[WAITS];
        /** Whether the chain was last told the caster as held by a clash. */
        boolean chainHeld;
        int launcherReadyAt;
        /** The kickback and the kicks, each with a wait of its own after it. */
        int kickbackReadyAt;
        int kickReadyAt;
        /** How long the bubble's last wait was (broken, or burst), for the HUD's bar. */
        int bubbleWaitLength = 60;
        /** The waits as last told, so they are told again only when one changes. */
        long sentWaits = Long.MIN_VALUE;
        /** Steps on the air since leaving the ground, as the client told. */
        int airSteps;
        /* A move of the chain about to do its damage itself (a smash, a counter): Combo.Chain's doing. */
        /** Whoever a plain hit just answered a parry on, and when: that hit is the counter. */
        @Nullable LivingEntity countered;
        int counteredAt = -1;

        @Override
        protected boolean held() {
            return clash != null && chain > 0;
        }

        @Override
        protected boolean spinReady() {
            return spinReady;
        }

        @Override
        protected float waitShare() {
            return Sorcery.waitShare(this, config());
        }

        @Override
        protected void fresh() {
            boltStreak = 0;
            spinReady = false;
        }

        @Override
        protected void ended() {
            boltStreak = 0;
            spinReady = false;
        }

        /** Diving in a smash down: from how high, since when, how many steps it came after; and who it spiked. */
        boolean smashing;
        double smashFrom;
        int smashStart;
        int smashSteps;
        int smashLandedAt = -1000;
        int smashReadyAt;
        @Nullable Vec3d smashLast;
        final List<LivingEntity> spiked = new ArrayList<>();

        int sentFlags = -1;
        int sentClash = -2;
        float sentCharge = -1.0F;
        float sentIntegrity = -1.0F;
        float sentRadius = -1.0F;
        int sentRiposte = -2;
    }

    /**
     * Beams locked together: two casters, or up to five. The meeting point has weight and glides: each beam
     * pushes it on along its line as hard as the beam is straight ({@link #strength}), each caster's aim drags
     * it sideways, weighted by how short the beam is, strikes push it the way the striker looks, and it never
     * leaves the ball whose middle is the middle of their hands and whose edge reaches the farthest of them,
     * so whoever it is pushed at, it gets to.
     */
    static final class Clash {
        @Nullable DuskWardClash.Channel wardChannel;
        boolean wardBeam;
        final int id;
        final ServerWorld world;
        final List<LivingEntity> members = new ArrayList<>();
        Vec3d point;
        Vec3d velocity = Vec3d.ZERO;
        final int startedAt;
        @Nullable net.minecraft.entity.mob.IllusionerEntity counterCaptain;
        @Nullable LivingEntity counterPractice;
        /** How far apart the first two were, for how far a strike pushes. */
        final float spacing;
        /** How hard it is being fought, 0 to 1: everyone's view turning, the point moving. */
        float struggle;
        /** When the fifth came in, or -1. */
        int overloadAt = -1;
        /** Nobody loses before then: a moment after it starts, and after anyone comes into it. */
        int graceUntil;
        @Nullable LivingEntity lastStriker;
        @Nullable LivingEntity overloadedBy;
        final Map<UUID, Integer> strikeReady = new HashMap<>();
        final Map<UUID, Vec3d> lastLook = new HashMap<>();
        /** How hard each member's beam pushes this tick, 0 to 1, in the members' order. */
        float[] strengths = new float[0];
        /** How many ticks running some beam has been bent past {@code clashSnapDegrees}. */
        int bentFor;
        /**
         * Let go of or lost, two in it: the one who did is out of it, and the winner's beam goes on into them
         * (2026-10-21: "the opponent's beam just continues into you"). Whom, from where it was, from when,
         * when it lands, and what it does.
         */
        @Nullable LivingEntity finishing;
        Vec3d finishFrom = Vec3d.ZERO;
        int finishStart;
        int finishLands;
        float finishDamage;
        double finishKnockback;
        /**
         * Let go of with the winner's beam pointed off them (2026-12-07, {@link #strikesPast}): where it strikes
         * instead, behind them, and the living thing it strikes there, if any. Null while it goes into them.
         */
        @Nullable Vec3d finishAt;
        @Nullable LivingEntity finishOn;

        /**
         * One caster's own beam, met by nobody yet (2026-12-06): a clash of one, its point the beam's tip. How
         * far it has reached out, what it is on, when it next hurts that, and when an echo's goes out by itself
         * (-1 for a player's, which runs until put out or paid out).
         */
        boolean solo;
        double reach;
        @Nullable LivingEntity on;
        int nextHit;
        int endsAt = -1;
        /**
         * Whom it was used on (2026-12-07: "there has to be a living entity to use it on, if that entity dies the
         * beam does too"; then "lock it onto the target"): it goes to them wherever its caster looks, and goes out
         * when they die, are gone or get out of its reach. Null for an echo's that came out on nobody, which
         * follows its look.
         */
        @Nullable LivingEntity target;

        Clash(int id, ServerWorld world, Vec3d point, int startedAt, float spacing) {
            this.id = id;
            this.world = world;
            this.point = point;
            this.startedAt = startedAt;
            this.spacing = spacing;
        }
    }

    /** Someone a stun blast paralysed: how they were turned when it struck, kept. Players keep their own. */
    private record Stun(LivingEntity entity, float yaw, float pitch, float headYaw, float bodyYaw) {
    }

    /** Who paralysed {@code victim}, while they are: whose the crack is if a wall shatters them. */
    /** A flier knocked out of the air: by whom (null: nobody's power), and the last tick it was falling. */
    private static final class Plummet {
        final LivingEntity victim;
        @Nullable
        LivingEntity by;
        int falling;

        Plummet(LivingEntity victim, @Nullable LivingEntity by, int falling) {
            this.victim = victim;
            this.by = by;
            this.falling = falling;
        }
    }

    /** How long after it stopped falling a fall does not hurt what plummeted ({@link #spareFall}). */
    private static final int PLUMMET_GRACE_TICKS = 10;

    private record Stunner(LivingEntity victim, LivingEntity by) {
    }

    /** Someone a parry holds: until when, and the jumps they had made when it began. */
    private record Hold(LivingEntity entity, int until, int jumpsAtStart) {
    }

    /**
     * A shove to give at the end of the tick, after whatever the hit that earned it does to their speed:
     * their speed becomes {@code velocity}; or, a {@code lift}, they keep going the way they were (slowed)
     * with that added, and rise at least as fast as it says. Given {@code at} a later tick, they are held
     * where they are until then: the hit's pause, before it sends them (2026-10-21: the chain's hits "have
     * to feel something").
     */
    private record Push(LivingEntity entity, Vec3d velocity, boolean lift, int at) {
        Push(LivingEntity entity, Vec3d velocity, boolean lift) {
            this(entity, velocity, lift, now);
        }
    }

    /** Thrown up by the chain: hanging in the air until then, and how many hits have kept it up. */
    private record Juggle(LivingEntity entity, int since, int until, int pops) {
    }

    /**
     * A clash's beam on its way into someone who let go of it or lost it, in a clash that goes on without
     * them: whose it is, where it comes from, when it set out and when it lands, and what it does.
     */
    private record Lash(LivingEntity target, @Nullable LivingEntity winner, Vec3d from, int start, int lands, float damage,
                        double knockback, Palette palette) {
    }

    /** A Sorcery hit about to land, as worked out before it does: whose, which move, how much harder, and whether in the air. */
    private record Hit(ServerPlayerEntity by, Caster caster, byte move, boolean shatter, float dealt, boolean aerial) {
    }

    static final Map<UUID, Caster> CASTERS = new HashMap<>();
    static final List<Clash> CLASHES = new ArrayList<>();
    private static final Map<UUID, Stun> STUNS = new HashMap<>();
    private static final Map<UUID, Stunner> STUNNED_BY = new HashMap<>();
    /** Fliers a stun knocked out of the air, by their id, while they fall and for a moment after. */
    private static final Map<UUID, Plummet> PLUMMETS = new HashMap<>();
    private static final Map<UUID, Hold> HOLDS = new HashMap<>();
    /** Guests of a bubble, by their id: whose bubble keeps them. */
    private static final Map<UUID, UUID> GUEST_OF = new HashMap<>();
    private static final List<Push> PUSHES = new ArrayList<>();
    private static final Map<UUID, Juggle> JUGGLES = new HashMap<>();
    private static final List<Lash> LASHES = new ArrayList<>();
    /** Crystals gone off and not yet burst: where, and when they went off. */
    private record Finale(ServerWorld world, Vec3d at, int start) {
    }

    private static final List<Finale> FINALES = new ArrayList<>();
    /** A clash's beam landing: past the parry and the bubble, which do not stop a clash lost. */
    private static boolean lashing;
    /** The hit each victim is taking right now, between the start of its damage and the end. */
    private static final Map<LivingEntity, Hit> PENDING = new java.util.IdentityHashMap<>();
    private static int nextClashId = 1;

    static int now;

    private Sorcery() {
    }

    public static void register() {
        SorcerySounds.register();
        ServerTickEvents.END_SERVER_TICK.register(Sorcery::tick);
        ServerLivingEntityEvents.ALLOW_DAMAGE.register(Sorcery::allowDamage);
        ServerLivingEntityEvents.AFTER_DEATH.register(Sorcery::died);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> end(handler.player));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            CASTERS.clear();
            CLASHES.clear();
            DuskWardClash.clear();
            STUNS.clear();
            STUNNED_BY.clear();
            PLUMMETS.clear();
            HOLDS.clear();
            GUEST_OF.clear();
            SHELL_STRIKES.clear();
            PUSHES.clear();
            JUGGLES.clear();
            PENDING.clear();
            LASHES.clear();
            FINALES.clear();
        });
        // The status effect puts Sorcery on the first slot, whoever they are.
        PowerSlots.grant(new PowerSlots.Grant() {
            @Override
            public @Nullable CharacterPower power(ServerPlayerEntity player, int slot) {
                return slot == 0 && player.hasStatusEffect(SorceryEffects.SORCERY) ? INSTANCE : null;
            }

            @Override
            public int colour(ServerPlayerEntity player) {
                return player.hasStatusEffect(SorceryEffects.SORCERY) ? paletteOf(player).primary() : PowerSlots.NO_COLOUR;
            }
        });
        SorceryEcho.register();
        ServerPlayNetworking.registerGlobalReceiver(STEP, (server, player, handler, buf, responseSender) ->
                server.execute(() -> stepped(player)));
        ServerPlayNetworking.registerGlobalReceiver(BUBBLE_STRIKE, (server, player, handler, buf, responseSender) -> {
            int holder = buf.readVarInt();
            server.execute(() -> struckBubble(player, holder));
        });
    }

    /**
     * A step on the air, as the stepper's own client took it (it moves them; this only counts it): paid
     * for like a cast ({@code stepCost}, experience, then hunger, then health; 2026-10-21, asked for), a jump
     * in the statistics (so it breaks a hold like one) and in hunger, the fall so far forgotten, counted for
     * the kicks and bolts that come after it, and a sound and a flash under their feet for everyone else.
     * Only for someone who has Sorcery and is off the ground; the client does not step while it is burnt
     * out or has nothing left to pay with.
     */
    private static void stepped(ServerPlayerEntity player) {
        Config config = config();
        if (!PowerSlots.owns(player, INSTANCE) || player.isOnGround() || !config.airSteps) return;
        Caster caster = casterOf(player);
        if (burntOut(caster) || caster.smashing) return;
        if (!spend(player, caster, config.stepCost)) {
            fizzle(player);
            return;
        }
        caster.airSteps++;
        player.incrementStat(Stats.JUMP);
        player.addExhaustion(player.isSprinting() ? 0.2F : 0.05F);
        player.fallDistance = 0.0F;
        Palette palette = paletteOf(player);
        event(player, EVENT_AIR_STEP, player.getPos(), player.getVelocity(), player.getId(), 1.0F,
                palette.primary(), palette.secondary());
        // Everyone else; the stepper's own client already played it.
        player.getWorld().playSound(player, player.getX(), player.getY(), player.getZ(), SoundEvents.BLOCK_GLASS_STEP,
                SoundCategory.PLAYERS, 0.9F, 1.0F);
        player.getWorld().playSound(player, player.getX(), player.getY(), player.getZ(), SoundEvents.BLOCK_AMETHYST_BLOCK_STEP,
                SoundCategory.PLAYERS, 0.8F, 1.2F);
    }

    // -------------------------------------------------------------------------
    // The power's keys
    // -------------------------------------------------------------------------

    @Override
    public Text name() {
        return Text.translatable("power.cataclysm.sorcery");
    }

    @Override
    public Identifier spellId() {
        return SPELL_ID;
    }

    /** Spell Engine's own cast of the icon's spell. Everything here runs off the keys instead. */
    @Override
    public void onPrimary(ServerPlayerEntity player) {
    }

    /**
     * X went down: a bolt in the hand, held until X comes up. In a clash, X strikes instead (the client
     * judges the timing and sends the strike). Owed a parry's answer, X is the answer: a blast punched into
     * them at once. High enough in the air and looking down, the smash down instead.
     */
    @Override
    public void onPrimaryDown(ServerPlayerEntity player) {
        Caster caster = casterOf(player);
        caster.pressSeen = true;
        if (caster.clash != null) return;
        if (caster.riposte != null) {
            if (canPay(player, caster)) punch(player, caster, false);
            return;
        }
        if (busy(player, caster)) return;
        if (canSmash(player, caster, config())) {
            smash(player, caster, config());
            return;
        }
        // Not ready yet: no bolt at all (2026-10-21), and the cast fizzles, as one that cannot be paid for does.
        // One used to be held, and thrown by itself the moment the wait was over, long after X was let go of.
        if (now < caster.fireReadyAt) {
            fizzle(player);
            return;
        }
        if (!canPay(player, caster)) return;
        caster.holding = true;
        caster.charge = 0.0F;
        caster.chargeTarget = 0.0F;
        caster.throwQueued = false;
        // Z already down (a stun blast just thrown with it): X and Z together, towards the beam.
        if (caster.zDown) caster.bothSince = now;
        // Z down and not yet a tap or the beam: with the bolt now, as if Z had come with it (a firework if either comes
        // up at once, the beam if both are held on).
        if (caster.zPending) {
            caster.zPending = false;
            caster.pendingFirework = config().fireworks;
        }
        play(player, SoundEvents.BLOCK_RESPAWN_ANCHOR_CHARGE, 0.35F, 1.9F);
    }

    /** X came up: the bolt in the hand is thrown. */
    @Override
    public void onPrimary(ServerPlayerEntity player, int heldTicks) {
        Caster caster = casterOf(player);
        // A tap too quick for its press to be seen: pressed and let go at once.
        if (!caster.pressSeen) onPrimaryDown(player);
        caster.pressSeen = false;
        // Let go while charging the beam: it breaks (not a charge Z began alone: X has no say in that). Let go at once
        // after Z came with the bolt: the firework.
        if (caster.beamCharging) {
            if (!caster.beamByZ) breakCharge(player, caster);
            return;
        }
        if (caster.pendingFirework && caster.holding && fireworkNow(player, caster, config())) return;
        caster.pendingFirework = false;
        caster.bothSince = -1;
        if (!caster.holding) return;
        if (now >= caster.fireReadyAt) {
            thrown(player, caster, now);
        } else {
            caster.throwQueued = true;
        }
    }

    /**
     * The bolt in the hand, thrown, as big as its charge. How fast the view was swinging as it went is
     * how fast it flies, how hard it hits and how far it throws what it hits. {@code latest} is the
     * newest tick whose look is recorded.
     */
    @Nullable
    private static EnergyBoltEntity thrown(ServerPlayerEntity player, Caster caster, int latest) {
        Config config = config();
        float size = caster.charge;
        caster.holding = false;
        caster.throwQueued = false;
        caster.charge = 0.0F;
        caster.chargeTarget = 0.0F;
        if (burntOut(caster) || stunned(player)) return null;
        float swing = swing(player, caster, config, latest);
        // Every second bolt that landed charges one spin shot: this one goes as if thrown with a full swing
        // (2026-10-21: "every 3 successful bolt hits, not after 3"; then "every 2").
        boolean spun = caster.spinReady && chained(caster);
        if (spun) {
            swing = 1.0F;
            caster.spinReady = false;
        }
        if (!spend(player, caster, MathHelper.lerp(size, config.blastCost, config.chargedBlastCost))) {
            fizzle(player);
            return null;
        }

        float harder = MathHelper.lerp(swing, 1.0F, config.swungDamageMultiplier);
        float speed = MathHelper.lerp(swing, config.blastSpeed, config.swungBlastSpeed);
        // Thrown after a step on the air, or two: the double- and triple-jump bolts, harder for it.
        int steps = player.isOnGround() ? 0 : Math.min(2, caster.airSteps);
        float jumped = steps == 2 ? config.skyBoltBonus : steps == 1 ? config.airBoltBonus : 1.0F;
        EnergyBoltEntity bolt = EnergyBoltEntity.fire(player, EnergyBoltEntity.KIND_BOLT, size, swing, paletteOf(player),
                MathHelper.lerp(size, config.blastDamage, config.chargedBlastDamage) * harder * jumped,
                size >= 0.5F || steps == 2 ? config.chargedBlastRadius * Math.max(size, 0.5F) * (1.0F + 0.3F * swing) : 0.0F,
                swing * config.swungKnockback, speed, Math.max(10, Math.round(config.blastRange / speed)), 0.0F);
        bolt.setMove(steps == 2 ? MOVE_SKY_BOLT : steps == 1 ? MOVE_AIR_BOLT : spun ? MOVE_SPUN_BOLT : MOVE_BOLT);
        if (spun) play(player, SoundEvents.ITEM_TRIDENT_RIPTIDE_1, 0.7F, 1.6F);
        boltWait(player, caster, boltWaitTicks(caster, config));
        // The arm throws it, seen by everyone, the thrower too.
        player.swingHand(Hand.MAIN_HAND, true);

        // Not a pew: a bang, a boom for a big one, a sonic crack for the biggest.
        float power = Math.max(size, swing * 0.7F);
        play(player, SoundEvents.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 0.7F + 0.5F * power, 1.3F - 0.5F * size);
        play(player, SoundEvents.ENTITY_ILLUSIONER_CAST_SPELL, 0.6F, 1.8F - size * 0.6F);
        if (size >= 0.4F) play(player, SoundEvents.ENTITY_GENERIC_EXPLODE, 0.3F + 0.6F * size, 1.8F - 0.6F * size);
        if (size >= 0.75F) play(player, SoundEvents.ENTITY_WARDEN_SONIC_BOOM, 0.5F * size, 1.5F);
        if (swing > 0.4F) {
            play(player, SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, swing * 0.7F, 1.4F);
            play(player, SoundEvents.ENTITY_PLAYER_ATTACK_STRONG, swing * 0.6F, 1.2F);
        }
        // A stun blast thrown a moment ago: the two are a firework.
        if (config.fireworks && caster.lastStun != null && !caster.lastStun.isRemoved() && !caster.lastStun.paired()
                && now - caster.lastStunAt <= config.fireworkWindowTicks) {
            EnergyBoltEntity.pair(bolt, caster.lastStun, player);
            caster.lastStun = null;
        } else {
            caster.lastBolt = bolt;
            caster.lastBoltAt = now;
        }
        return bolt;
    }

    /** The wait after a bolt: shortened by the chain, never below the half second of vanilla's hurt time. */
    private static int boltWaitTicks(Caster caster, Config config) {
        return Math.max(Math.min(10, config.blastCooldownTicks), wait(caster, config.blastCooldownTicks, config));
    }

    /** The next bolt {@code ticks} from now: on the HUD's list, and on the spell's icon. */
    private static void boltWait(ServerPlayerEntity player, Caster caster, int ticks) {
        caster.fireReadyAt = now + ticks;
        caster.waitLength[WAIT_BOLT] = ticks;
        parzival.cataclysm.character.build.power.PowerSpellSource.cooldown(player, SPELL_ID, ticks);
    }

    /**
     * A wait of {@code ticks}, shorter the longer the caster's chain (2026-10-21: "the more combo, the less
     * cooldown"): {@code comboCooldownStep} less for each link, {@code comboCooldownMost} less at most.
     */
    private static int wait(Caster caster, int ticks, Config config) {
        return Math.max(1, Math.round(ticks * waitShare(caster, config)));
    }

    /** What share of each wait the caster's chain leaves, 1 with none. */
    static float waitShare(Caster caster, Config config) {
        if (!chained(caster)) return 1.0F;
        return Math.max(1.0F - config.comboCooldownMost, 1.0F - config.comboCooldownStep * caster.chain);
    }

    /** Wait {@code which} begun: {@code ticks}, shortened by the chain. When it ends. */
    private static int waitFor(Caster caster, byte which, int ticks, Config config) {
        int length = wait(caster, ticks, config);
        caster.waitLength[which] = length;
        return now + length;
    }

    /**
     * How fast the caster's view was turning as they threw, 0 (still) to 1 (a full swing or faster):
     * the fastest turn over the last three ticks, measured here from the looks the server already has,
     * so it cannot be claimed.
     */
    private static float swing(ServerPlayerEntity player, Caster caster, Config config, int latest) {
        Vec3d look = player.getRotationVec(1.0F);
        float fastest = 0.0F;
        for (int back = 0; back < 3; back++) {
            Vec3d then = caster.looks[(latest - back) & 3];
            if (then == null) continue;
            double cos = MathHelper.clamp(look.dotProduct(then), -1.0D, 1.0D);
            fastest = Math.max(fastest, (float) Math.toDegrees(Math.acos(cos)) / (back + 1));
        }
        return MathHelper.clamp(fastest / Math.max(1.0F, config.fullSwingDegreesPerTick), 0.0F, 1.0F);
    }

    /**
     * The wheel. Holding a bolt: the size it is to grow to, a step a notch, up or down. With the bubble
     * up: the bubble, bigger or smaller, and for a moment only hostile mobs are held back by it.
     */
    @Override
    public void onScroll(ServerPlayerEntity player, int steps) {
        Caster caster = casterOf(player);
        if (steps == 0 || caster.riposte != null) return;
        Config config = config();
        if (caster.holding) {
            // The wheel sets the bolt's size, a step a notch; it grows (or shrinks at once) to it.
            int stepsInAll = config.sizeSteps;
            int at = MathHelper.clamp(Math.round(caster.chargeTarget * stepsInAll) + steps, 0, stepsInAll);
            caster.chargeTarget = at / (float) stepsInAll;
            if (caster.charge > caster.chargeTarget) caster.charge = caster.chargeTarget;
            play(player, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 0.5F, 0.8F + caster.chargeTarget * 1.0F);
            return;
        }
        if (caster.bubble) {
            float before = bubbleRadius(caster, config);
            caster.bubbleRadius = MathHelper.clamp(before + steps * config.bubbleResizeStep,
                    config.bubbleMinRadius, config.bubbleMaxRadius);
            if (caster.bubbleRadius == before) return;
            caster.resizeUntil = now + config.bubbleResizeWindowTicks;
            play(player, SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, 0.8F, 1.6F - (caster.bubbleRadius - 1.0F) * 0.25F);
            play(player, SoundEvents.BLOCK_BEACON_POWER_SELECT, 0.4F, 1.4F + (steps > 0 ? 0.3F : -0.2F));
        }
    }

    /**
     * Middle mouse, holding a bolt: it grows while the button is held, at a full bolt's pace
     * ({@code chargeTicks}), and stops where it got to when it is let go of.
     */
    @Override
    public void onMiddle(ServerPlayerEntity player, boolean down) {
        Caster caster = casterOf(player);
        if (!caster.holding) return;
        if (down) {
            if (caster.charge >= 1.0F) return;
            caster.chargeTarget = 1.0F;
            play(player, SoundEvents.BLOCK_BEACON_POWER_SELECT, 0.35F, 1.5F + caster.charge * 0.5F);
        } else {
            caster.chargeTarget = caster.charge;
        }
    }

    /**
     * Z: a stun blast; held on, the beam (2026-12-12). In a clash, Z (pressed again, not held on from the blast that
     * started it) breaks it off; owed a parry's answer, a stun blast punched into them; inside the bubble, held, it
     * pours power into it.
     */
    @Override
    public void onSecondary(ServerPlayerEntity player) {
        Caster caster = casterOf(player);
        Config config = config();
        caster.zDown = true;
        if (caster.clash != null) {
            if (!caster.zFresh) return;
            if (caster.clash.overloadAt >= 0) {
                // Too late: five are in it, and nobody is getting out.
                play(player, SoundEvents.BLOCK_RESPAWN_ANCHOR_DEPLETE.value(), 0.8F, 0.6F);
                return;
            }
            breakOff(player, caster.clash);
            return;
        }
        if (caster.riposte != null) {
            if (canPay(player, caster)) punch(player, caster, true);
            return;
        }
        if (caster.bubble) {
            caster.zHeld = true;
            return;
        }
        // Holding a bolt: Z with it is a firework once either key comes up at once (2026-10-21, asked for), and the
        // beam's charge once both are held on past beamTapTicks (2026-12-06). Which, waits for that.
        if (caster.holding) {
            caster.pendingFirework = config.fireworks;
            caster.bothSince = now;
            return;
        }
        if (busy(player, caster)) return;
        // Able to bring the beam out, Z held on is the beam (2026-12-12): whether this is a tap, the stun blast, waits for
        // Z to come up or to be held past beamTapTicks. Not able to, the stun blast goes on the press, as ever.
        if (mightBeam(player, caster, config)) {
            caster.zPending = true;
            caster.zSince = now;
            return;
        }
        stunOnZ(player, caster, config);
    }

    /** Z for a stun blast: thrown and paid for, if nothing else is going and it is ready; a moment after a bolt, a firework. */
    private static void stunOnZ(ServerPlayerEntity player, Caster caster, Config config) {
        if (busy(player, caster) || now < caster.stunReadyAt) return;
        if (!canPay(player, caster)) return;
        EnergyBoltEntity stun = stunBlast(player, caster, config);
        // A moment after a bolt: the two are a firework.
        if (stun != null && config.fireworks && caster.lastBolt != null && !caster.lastBolt.isRemoved() && !caster.lastBolt.paired()
                && now - caster.lastBoltAt <= config.fireworkWindowTicks) {
            EnergyBoltEntity.pair(caster.lastBolt, stun, player);
            caster.lastBolt = null;
            caster.lastStun = null;
        }
    }

    /**
     * A stun blast, paid for, along the look. On a spin shot (2026-10-21: "hit your target twice with the
     * energy blast, and as the third use the stun bolt, having a longer lasting stun effect"), faster, and
     * holding whatever it hits for {@code spunStunTicks}.
     */
    @Nullable
    private static EnergyBoltEntity stunBlast(ServerPlayerEntity player, Caster caster, Config config) {
        if (!spend(player, caster, config.stunCost)) {
            fizzle(player);
            return null;
        }
        boolean spun = caster.spinReady && chained(caster);
        if (spun) caster.spinReady = false;
        float speed = spun ? Math.min(3.9F, config.stunSpeed * config.spunStunSpeed) : config.stunSpeed;
        int life = Math.max(1, Math.round(config.stunLifeTicks * config.stunSpeed / speed));
        EnergyBoltEntity stun = EnergyBoltEntity.fire(player, EnergyBoltEntity.KIND_STUN, 0.0F, spun ? 1.0F : 0.0F, paletteOf(player),
                config.stunDamage, 0.0F, 0.0F, speed, life, config.stunSpreadDegrees);
        if (spun) stun.setMove(MOVE_SPUN_STUN);
        caster.stunReadyAt = waitFor(caster, WAIT_STUN, config.stunCooldownTicks, config);
        caster.lastStun = stun;
        caster.lastStunAt = now;
        player.swingHand(Hand.MAIN_HAND, true);
        play(player, SoundEvents.ENTITY_SHULKER_SHOOT, 0.9F, 1.6F);
        play(player, SoundEvents.BLOCK_BEACON_DEACTIVATE, 0.6F, 2.0F);
        play(player, SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT, 0.35F, 1.9F);
        if (spun) play(player, SoundEvents.ITEM_TRIDENT_RIPTIDE_1, 0.7F, 1.9F);
        return stun;
    }

    /**
     * Both thrown at once, a firework: Z came with the bolt and one of the two keys came up before the beam's
     * charge began. False if it could not be (waits, paralysed, nothing to pay with): the bolt is still held.
     */
    private static boolean fireworkNow(ServerPlayerEntity player, Caster caster, Config config) {
        caster.pendingFirework = false;
        caster.bothSince = -1;
        if (caster.smashing || stunned(player) || now < caster.fireReadyAt || now < caster.stunReadyAt || !canPay(player, caster)) {
            return false;
        }
        caster.lastStun = null;
        EnergyBoltEntity bolt = thrown(player, caster, now);
        if (bolt == null) return true;
        EnergyBoltEntity stun = stunBlast(player, caster, config);
        caster.lastBolt = null;
        caster.lastStun = null;
        if (stun != null) EnergyBoltEntity.pair(bolt, stun, player);
        return true;
    }

    /** Z let go: the mending stops, and a clash may now be broken off with it. */
    @Override
    public void onSecondaryUp(ServerPlayerEntity player, int heldTicks) {
        Caster caster = casterOf(player);
        // Let go while charging the beam: it breaks. Let go at once after coming with the bolt: the firework.
        if (caster.beamCharging) {
            breakCharge(player, caster);
        } else if (caster.pendingFirework && caster.holding) {
            fireworkNow(player, caster, config());
        } else if (caster.zPending) {
            // Let go of before beamTapTicks: a tap, and the stun blast.
            caster.zPending = false;
            stunOnZ(player, caster, config());
        }
        caster.zPending = false;
        caster.pendingFirework = false;
        caster.bothSince = -1;
        caster.zHeld = false;
        caster.zDown = false;
        caster.zFresh = true;
        if (caster.mending) endMending(player, caster);
    }

    /**
     * Right-click nothing else used. Pressed: the parry, at once, the moment it goes down. Held on, after a
     * moment the parry becomes the bubble; let go, the bubble goes, and let go crouching, it bursts.
     */
    @Override
    public void onUse(ServerPlayerEntity player, boolean down) {
        Caster caster = casterOf(player);
        Config config = config();
        if (down) {
            if (caster.useHeld) return;
            caster.useHeld = true;
            caster.useTicks = 0;
            if (busy(player, caster) || now < caster.parryReadyAt) return;
            if (!canPay(player, caster)) return;
            if (!spend(player, caster, config.parryCost)) {
                fizzle(player);
                return;
            }
            caster.parryUntil = now + config.parryWindowTicks;
            caster.parried = false;
            play(player, SoundEvents.BLOCK_AMETHYST_CLUSTER_HIT, 0.6F, 1.6F);
            play(player, SoundEvents.ITEM_ARMOR_EQUIP_CHAIN, 0.5F, 1.8F);
            return;
        }
        if (!caster.useHeld) return;
        caster.useHeld = false;
        if (caster.bubble) {
            if (player.isSneaking() && config.bubbleBurst) {
                burst(player, caster, config);
            } else {
                stopBubble(player, caster, false);
            }
        }
    }

    /** A strike in a clash, as the striker's own screen judged it: 0 perfect, 1 good, 2 just in time, 3 missed. */
    @Override
    public void onStrike(ServerPlayerEntity player, int quality) {
        strike(player, quality);
    }

    // -------------------------------------------------------------------------
    // One power at a time
    // -------------------------------------------------------------------------

    /** Already doing something, or paralysed: nothing else casts. */
    private static boolean busy(LivingEntity entity, Caster caster) {
        return caster.holding || caster.bubble || (caster.parryUntil >= 0 && now <= caster.parryUntil)
                || caster.clash != null || caster.riposte != null || caster.smashing || stunned(entity);
    }

    static boolean stunned(LivingEntity entity) {
        return entity.hasStatusEffect(SorceryEffects.STUNNED);
    }

    /** Burnt out or with nothing left to pay with: the cast fizzles. */
    private static boolean canPay(ServerPlayerEntity player, Caster caster) {
        if (burntOut(caster) || drained(player, config())) {
            fizzle(player);
            return false;
        }
        return true;
    }

    /** Sparks at the hand and a hiss: a cast that came to nothing. */
    private static void fizzle(LivingEntity entity) {
        event(entity, EVENT_FIZZLE, handOf(entity));
        play(entity, SoundEvents.BLOCK_REDSTONE_TORCH_BURNOUT, 0.6F, 1.4F);
        play(entity, SoundEvents.BLOCK_FIRE_EXTINGUISH, 0.4F, 1.8F);
    }

    // -------------------------------------------------------------------------
    // Every tick
    // -------------------------------------------------------------------------

    private static void tick(MinecraftServer server) {
        now = server.getTicks();
        Config config = config();
        // A hit whose end was never seen (cancelled before it began) is forgotten.
        PENDING.clear();

        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (!PowerSlots.owns(player, INSTANCE)) {
                end(player);
                continue;
            }
            Caster caster = casterOf(player);
            if (player.isCreative()) caster.burnoutUntil = 0;
            if (player.isOnGround() || player.isTouchingWater() || player.isClimbing() || player.hasVehicle()
                    || player.getAbilities().flying) {
                caster.airSteps = 0;
            }
            if (caster.smashing) diving(player, caster, config);
            // In a clash the beam is hitting the whole time: the chain does not run out (2026-10-21).
            boolean held = caster.held();
            if (held) caster.chainUntil = Math.max(caster.chainUntil, now + Combo.config().chainWindowTicks);
            if (held != caster.chainHeld) {
                caster.chainHeld = held;
                if (caster.chain > 0) sendCombo(player, caster, CHAIN_HOLD, caster.lastMove, 0.0F);
            }
            // Run out, the chain is over: Combo's, for everyone's.
            boolean onSlot = PowerSlots.resolve(player).orElse(null) == INSTANCE;
            if (!onSlot || !player.isAlive() || player.isSpectator()) {
                // A bolt let go of by leaving the slot fizzles out; so does the beam's charge.
                if (caster.beamCharging) breakCharge(player, caster);
                if (caster.holding) fizzle(player);
                caster.holding = false;
                caster.zPending = false;
                caster.throwQueued = false;
                caster.charge = 0.0F;
                caster.chargeTarget = 0.0F;
                caster.useHeld = false;
                caster.zHeld = false;
                if (caster.bubble) stopBubble(player, caster, false);
                if (caster.riposte != null) endRiposte(player, caster);
                if (caster.clash != null && !player.isAlive()) leave(caster.clash, player, true);
            }

            if (caster.holding && caster.charge < caster.chargeTarget) {
                caster.charge = Math.min(caster.chargeTarget, caster.charge + 1.0F / config.chargeTicks);
                if (caster.charge >= 1.0F) play(player, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 1.0F, 1.6F);
            }
            // Let go too soon after the last one: thrown now that it may be. This tick's look is not
            // recorded yet, so the newest is the last tick's.
            if (caster.throwQueued && caster.holding && now >= caster.fireReadyAt) {
                thrown(player, caster, now - 1);
            }
            beamKeys(player, caster, config);

            // The bubble mends while it is down, once it may be raised again.
            if (caster.bubbleHealth < 0.0F) caster.bubbleHealth = config.bubbleHealth;
            if (!caster.bubble && now >= caster.bubbleReadyAt) {
                caster.bubbleHealth = Math.min(config.bubbleHealth, caster.bubbleHealth + config.bubbleRegenPerSecond / 20.0F);
            }

            // A parry nobody struck: a short wait before the next, so it cannot simply be held up.
            if (caster.parryUntil >= 0 && now > caster.parryUntil) {
                if (!caster.parried) caster.parryReadyAt = now + config.parryMissCooldownTicks;
                caster.parryUntil = -1;
            }

            if (caster.useHeld) {
                caster.useTicks++;
                if (caster.useTicks == config.bubbleAfterTicks && caster.riposte == null) {
                    // Held on: the parry becomes the bubble, without the wait an unused parry costs.
                    if (caster.parryUntil >= 0 && !caster.parried) caster.parryUntil = -1;
                    if (!busy(player, caster) && !burntOut(caster) && !drained(player, config)
                            && now >= caster.bubbleReadyAt && caster.bubbleHealth > 0.0F) {
                        raiseBubble(player, caster, config);
                    }
                }
            }

            if (caster.bubble) {
                if (!spend(player, caster, config.bubbleCostPerSecond / 20.0F)) {
                    stopBubble(player, caster, true);
                } else {
                    keepBubble(player, caster, config);
                    turnProjectiles(player, caster, config);
                    mend(player, caster, config);
                }
            } else if (caster.mending) {
                endMending(player, caster);
            }

            riposte(player, caster, config);

            // A clash drains them; whoever cannot keep paying loses it. A beam of one's own drains levels instead
            // (beamStep).
            if (caster.clash != null && !caster.clash.solo && !spend(player, caster, config.clashCostPerSecond / 20.0F)) {
                lose(caster.clash, player, config);
            }

            caster.looks[now & 3] = player.getRotationVec(1.0F);
        }

        SorceryEcho.tick(server);
        for (Clash clash : new ArrayList<>(CLASHES)) {
            if (CLASHES.contains(clash)) step(clash, config);
        }
        DuskWardClash.tickSessions();
        IllusionerCounterClash.tick();

        stuns();
        plummets();
        holds(config);
        lashes(config);
        finales();
        juggles();
        pushes();

        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            Caster caster = CASTERS.get(player.getUuid());
            if (caster != null) sync(player, caster);
        }
        for (Clash clash : CLASHES) sendClash(clash);
    }

    // -------------------------------------------------------------------------
    // Blasts meeting in the air, and the clash they start
    // -------------------------------------------------------------------------

    /**
     * Two blasts met in the air. Two stun blasts fired close enough together by two casters who are free
     * to: a clash, where they met. Anything else: both go off like a firework, in both their colours.
     */
    static void collide(EnergyBoltEntity first, EnergyBoltEntity second) {
        if (!(first.getWorld() instanceof ServerWorld world)) return;
        Vec3d point = first.getPos().add(second.getPos()).multiply(0.5D);
        boolean stunA = first.kind() == EnergyBoltEntity.KIND_STUN;
        boolean stunB = second.kind() == EnergyBoltEntity.KIND_STUN;
        Config config = config();

        if (config.stunBlastsClash && stunA && stunB && first.getOwner() instanceof LivingEntity a && second.getOwner() instanceof LivingEntity b
                && a != b && Math.abs(first.bornAt() - second.bornAt()) <= config.duelWindowTicks) {
            Caster ca = CASTERS.get(a.getUuid());
            Caster cb = CASTERS.get(b.getUuid());
            if (ca != null && cb != null && free(a, ca) && free(b, cb)) {
                first.discard();
                second.discard();
                startClash(world, List.of(a, b), point, true);
                return;
            }
        }

        first.discard();
        second.discard();
        byte kind = stunA && stunB ? EVENT_COLLIDE_STUNS : stunA || stunB ? EVENT_COLLIDE_MIXED : EVENT_COLLIDE_BOLTS;
        Entity by = first.getOwner() != null ? first.getOwner() : first;
        event(by, kind, point, point, second.getOwner() != null ? second.getOwner().getId() : -1, 1.0F,
                first.colour(), first.colour2(), second.colour(), second.colour2());
        // A firework's boom and its crackle, and something of each kind of blast in it.
        sound(world, point, SoundEvents.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 2.0F, 0.9F);
        sound(world, point, SoundEvents.ENTITY_FIREWORK_ROCKET_BLAST_FAR, 2.0F, 1.0F);
        if (kind == EVENT_COLLIDE_BOLTS) {
            sound(world, point, SoundEvents.ENTITY_DRAGON_FIREBALL_EXPLODE, 1.0F, 1.4F);
            sound(world, point, SoundEvents.BLOCK_AMETHYST_BLOCK_BREAK, 1.0F, 0.7F);
        } else if (kind == EVENT_COLLIDE_MIXED) {
            sound(world, point, SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT, 1.0F, 1.5F);
            sound(world, point, SoundEvents.BLOCK_GLASS_BREAK, 1.0F, 0.8F);
            sound(world, point, SoundEvents.ENTITY_PLAYER_HURT_FREEZE, 0.8F, 1.6F);
        } else {
            sound(world, point, SoundEvents.BLOCK_RESPAWN_ANCHOR_DEPLETE.value(), 1.0F, 1.7F);
            sound(world, point, SoundEvents.ENTITY_ILLUSIONER_MIRROR_MOVE, 1.0F, 1.5F);
        }
    }

    /**
     * A blast met some other projectile in the air: both go off, a firework in the blast's colours and the
     * other's own (an arrow's pale wood, a fireball's orange). Only what is spent anyway is destroyed: arrows,
     * fireballs and skulls, thrown snowballs, eggs, pearls and potions, spit, shulker bullets, rockets, Spell
     * Engine's spells. Anything else may be somebody's weapon in flight (a trident, a hurled weapon, a thrown
     * scythe), and is knocked out of the air instead of lost.
     */
    static void collide(EnergyBoltEntity bolt, ProjectileEntity other) {
        if (!(bolt.getWorld() instanceof ServerWorld world)) return;
        Vec3d point = bolt.getPos().add(other.getPos()).multiply(0.5D);
        int tint = other instanceof ExplosiveProjectileEntity ? 0xFF8A2A
                : other instanceof PersistentProjectileEntity ? 0xFFF0C8 : 0xFFFFFF;
        bolt.discard();
        if (expendable(other)) {
            other.discard();
        } else {
            other.setVelocity(other.getVelocity().multiply(-0.15D).add(0.0D, 0.2D, 0.0D));
            other.velocityModified = true;
        }
        Entity by = bolt.getOwner() != null ? bolt.getOwner() : bolt;
        event(by, EVENT_COLLIDE_PROJECTILE, point, point, other.getOwner() != null ? other.getOwner().getId() : -1, 0.7F,
                bolt.colour(), bolt.colour2(), tint, 0xFFFFFF);
        LivingEntity thrower = bolt.getOwner() instanceof LivingEntity owner ? owner : null;
        sound(thrower, world, point, SoundEvents.ENTITY_FIREWORK_ROCKET_BLAST, 2.0F, 1.1F);
        sound(thrower, world, point, SoundEvents.ENTITY_FIREWORK_ROCKET_TWINKLE, 1.2F, 1.2F);
        sound(thrower, world, point, other instanceof ExplosiveProjectileEntity ? SoundEvents.ENTITY_GENERIC_EXPLODE
                : SoundEvents.BLOCK_AMETHYST_BLOCK_BREAK, 0.9F, 1.3F);
    }

    /** Whether a projectile is spent anyway, and can go off with a blast; see {@link #collide(EnergyBoltEntity, ProjectileEntity)}. */
    private static boolean expendable(ProjectileEntity projectile) {
        if (projectile instanceof net.minecraft.entity.projectile.ArrowEntity
                || projectile instanceof net.minecraft.entity.projectile.SpectralArrowEntity
                || projectile instanceof ExplosiveProjectileEntity
                || projectile instanceof net.minecraft.entity.projectile.thrown.ThrownEntity
                || projectile instanceof net.minecraft.entity.projectile.ShulkerBulletEntity
                || projectile instanceof net.minecraft.entity.projectile.LlamaSpitEntity
                || projectile instanceof net.minecraft.entity.projectile.FireworkRocketEntity) {
            return true;
        }
        return "spell_engine".equals(net.minecraft.registry.Registries.ENTITY_TYPE.getId(projectile.getType()).getNamespace());
    }

    /**
     * A blast reaching a clash: a stun blast thrown by someone free to cast joins its caster to it (the
     * fifth sets it off); anything else is swallowed by the light where the beams meet. True if it did
     * either, and is gone.
     */
    static boolean intoClash(EnergyBoltEntity bolt) {
        if (parzival.cataclysm.character.build.power.illagerrts.raid.DuskbinderDefenses.blockIncoming(bolt)) return true;
        if (CLASHES.isEmpty()) return false;
        Config config = config();
        Vec3d from = bolt.getPos();
        Vec3d to = from.add(bolt.getVelocity());
        for (Clash clash : new ArrayList<>(CLASHES)) {
            if (clash.wardChannel != null || clash.world != bolt.getWorld()) continue;
            Entity owner = bolt.getOwner();
            if (owner instanceof LivingEntity living && clash.members.contains(living)) continue;
            boolean stun = bolt.kind() == EnergyBoltEntity.KIND_STUN;
            double reach = stun ? config.clashJoinRange : 0.6D;
            double near = segmentDistance(from, to, clash.point, clash.point);
            if (stun) {
                for (LivingEntity member : clash.members) {
                    near = Math.min(near, segmentDistance(from, to, handOf(member), clash.point));
                }
            }
            if (near > reach) continue;

            Vec3d at = nearestOn(from, to, clash.point);
            bolt.discard();
            if (stun && config.stunBlastsClash && !clash.solo && clash.counterCaptain == null
                    && owner instanceof LivingEntity living && clash.members.size() < CLASH_MAX && clash.overloadAt < 0
                    && living.squaredDistanceTo(clash.point) < 48.0D * 48.0D) {
                Caster caster = CASTERS.get(living.getUuid());
                if (caster != null && free(living, caster)) {
                    join(clash, living, caster, config);
                    return true;
                }
            }
            // Swallowed: a burst where the beams meet.
            event(owner != null ? owner : bolt, EVENT_COLLIDE_STUNS, at, at, -1, 0.6F, bolt.colour(), bolt.colour2(),
                    0xFFFFFF, 0xFFFFFF);
            LivingEntity thrower = owner instanceof LivingEntity threw ? threw : null;
            sound(thrower, clash.world, at, SoundEvents.ENTITY_FIREWORK_ROCKET_BLAST, 1.5F, 1.4F);
            sound(thrower, clash.world, at, SoundEvents.BLOCK_RESPAWN_ANCHOR_DEPLETE.value(), 0.8F, 1.8F);
            return true;
        }
        return false;
    }

    /** Free to clash: on Sorcery and doing nothing else (the echoes always are). */
    static boolean free(LivingEntity entity, Caster caster) {
        if (entity instanceof ServerPlayerEntity player && PowerSlots.resolve(player).orElse(null) != INSTANCE) return false;
        return !busy(entity, caster);
    }

    /**
     * A clash, of two blasts that met ({@code opening}: they are thrown apart and slide away from it, and a
     * blinding flash) or of the brawling echoes.
     */
    static Clash startClash(ServerWorld world, List<LivingEntity> members, Vec3d point, boolean opening) {
        return startClash(world,members,point,opening,false);
    }

    static Clash startWardBeam(ServerWorld world,LivingEntity attacker,Vec3d point){
        return startClash(world,List.of(attacker),point,false,true);
    }

    private static Clash startClash(ServerWorld world,List<LivingEntity> members,Vec3d point,boolean opening,boolean ward){
        Config config = config();
        float spacing = members.size() >= 2 ? (float) handOf(members.get(0)).distanceTo(handOf(members.get(1))) : 10.0F;
        // Met right by someone's hand: started nearer the middle of them, so nobody has lost before it begins.
        Vec3d middle = Vec3d.ZERO;
        for (LivingEntity member : members) middle = middle.add(handOf(member));
        middle = middle.multiply(1.0D / Math.max(1, members.size()));
        for (int i = 0; !ward && i < 12; i++) {
            double nearest = Double.MAX_VALUE;
            for (LivingEntity member : members) nearest = Math.min(nearest, handOf(member).distanceTo(point));
            if (nearest >= config.clashLossRange + 1.0D) break;
            point = point.lerp(middle, 0.25D);
        }
        Clash clash = new Clash(nextClashId++, world, point, now, Math.max(3.0F, spacing));
        clash.wardBeam=ward;
        clash.graceUntil = now + config.clashGraceTicks;
        CLASHES.add(clash);
        for (LivingEntity member : members) {
            Caster caster = casterOf(member);
            clash.members.add(member);
            caster.clash = clash;
            caster.zFresh = !caster.zDown;
            if (member instanceof ServerPlayerEntity player) slow(player, BEAM_SLOW, config.beamSlow);
            // Thrown apart. Players are shoved by their own client, which is told by the event; the rest here.
            if (opening && !(member instanceof ServerPlayerEntity)) {
                shove(member, horizontal(member.getPos().subtract(point)), config.clashOpeningPush, 0.15D);
            }
        }
        if(ward){
            sound(world,point,SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME,.65f,.82f);
            sendClash(clash);
            return clash;
        }
        int other = members.size() >= 2 ? members.get(1).getId() : -1;
        event(members.get(0), EVENT_CLASH, point, point, other, opening ? 1.0F : 0.5F, palettes(members));
        sound(world, point, SorcerySounds.CLASH_START, 3.0F, 1.0F);
        sound(world, point, SoundEvents.ENTITY_ELDER_GUARDIAN_CURSE, 0.7F, 1.8F);
        sound(world, point, SoundEvents.ITEM_TRIDENT_THUNDER, 1.2F, 1.2F);
        sound(world, point, SoundEvents.ENTITY_GENERIC_EXPLODE, 1.0F, 1.2F);
        sound(world, point, SoundEvents.ENTITY_WARDEN_SONIC_CHARGE, 0.8F, 1.6F);
        sendClash(clash);
        return clash;
    }

    /** One more in: thrown back from it, a flash; the fifth sets it off. */
    private static void join(Clash clash, LivingEntity entity, Caster caster, Config config) {
        clash.members.add(entity);
        caster.clash = clash;
        caster.zFresh = !caster.zDown;
        clash.graceUntil = Math.max(clash.graceUntil, now + config.clashGraceTicks);
        if (entity instanceof ServerPlayerEntity player) slow(player, BEAM_SLOW, config.beamSlow);
        else shove(entity, horizontal(entity.getPos().subtract(clash.point)), config.clashOpeningPush * 0.5D, 0.1D);
        event(entity, EVENT_CLASH_JOINED, clash.point, handOf(entity), clash.id, clash.members.size(), palettes(clash.members));
        sound(clash.world, clash.point, SorcerySounds.CLASH_START, 2.5F, 1.25F);
        sound(clash.world, clash.point, SoundEvents.ITEM_TRIDENT_THUNDER, 1.0F, 1.5F);
        if (clash.members.size() >= CLASH_MAX) {
            clash.overloadAt = now;
            clash.overloadedBy = entity;
            event(entity, EVENT_OVERLOAD, clash.point, clash.point, clash.id, 1.0F, palettes(clash.members));
            sound(clash.world, clash.point, SorcerySounds.OVERLOAD_CHARGE, 6.0F, 1.0F);
            sound(clash.world, clash.point, SoundEvents.BLOCK_BEACON_ACTIVATE, 2.0F, 0.5F);
        }
        sendClash(clash);
    }

    /**
     * One out of a clash: broken off, lost, dead or gone. With one left (and nothing going off) it is over,
     * and the last beam goes out.
     */
    private static void leave(Clash clash, LivingEntity entity, boolean quietly) {
        clash.members.remove(entity);
        Caster caster = CASTERS.get(entity.getUuid());
        if (caster != null && caster.clash == clash) caster.clash = null;
        if (entity instanceof ServerPlayerEntity player) unslow(player, BEAM_SLOW);
        if (clash.members.size() < 2 && clash.overloadAt < 0) {
            if (!quietly) {
                event(clash.members.isEmpty() ? entity : clash.members.get(0), EVENT_CLASH_BROKEN, clash.point);
            }
            endClash(clash);
        }
    }

    /** Over: everyone out, their beams going out, and the clients told. */
    static void endClash(Clash clash) {
        for (LivingEntity member : new ArrayList<>(clash.members)) {
            Caster caster = CASTERS.get(member.getUuid());
            if (caster != null && caster.clash == clash) caster.clash = null;
            if (member instanceof ServerPlayerEntity player) unslow(player, BEAM_SLOW);
        }
        if(clash.counterPractice!=null){
            Caster actor=CASTERS.get(clash.counterPractice.getUuid());
            if(actor!=null && actor.clash==null)CASTERS.remove(clash.counterPractice.getUuid(),actor);
            if(!clash.counterPractice.isRemoved())sendState(clash.counterPractice,null);
        }
        if(clash.counterCaptain!=null){
            if(!clash.counterCaptain.isRemoved()) sendState(clash.counterCaptain,null);
            Caster c=CASTERS.get(clash.counterCaptain.getUuid());
            if(c!=null && c.clash==null)CASTERS.remove(clash.counterCaptain.getUuid(),c);
        }
        clash.members.clear();
        CLASHES.remove(clash);
        sendClash(clash);
        DuskWardClash.closed(clash);
    }

    /**
     * One of them pressed Z (2026-10-21): they are out, the other wins, and the beam they were holding back
     * goes on into them ({@link #driveIn}), over {@code breakBeamTicks}, as a clash lost; unless it was dragged
     * off them first, and then it goes on past them ({@link #strikesPast}).
     */
    private static void breakOff(ServerPlayerEntity player, Clash clash) {
        if (clash.wardChannel != null) { DuskWardClash.cancel(clash); return; }
        // A beam of one's own: Z puts it out.
        if (clash.solo) {
            endBeam(clash);
            return;
        }
        Config config = config();
        Vec3d point = clash.point;
        sound(clash.world, point, SoundEvents.BLOCK_BEACON_DEACTIVATE, 1.0F, 1.2F);
        sound(clash.world, point, SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT, 0.6F, 0.8F);
        // Let go, and whatever was holding it back is not any more: it goes on, along the winner's line. Pointed at
        // them, into them; dragged far enough off them, past them, into whatever is behind (2026-12-07). Against a
        // captain the counter is his to win, and it goes into them as before.
        if (clash.counterCaptain == null && strikesPast(clash, player, config)) return;
        driveIn(clash, player, config.breakBeamTicks, config);
    }

    /**
     * Let go of with the winner's beam pointed off whoever let go (2026-12-07: "u can break it by going enough ofcourse
     * with the beam and canceling it so it strikes behind you instead of you, if the beam is pointing at you and u
     * cancel it u simply get hit, or die"). The winner's beam goes on along its line, from their hand through where
     * the beams met. If that line passes at least {@code letGoMissMargin} clear of their body, it misses them: it runs
     * on past them to the first block or living thing behind, within {@code beamRange}, and strikes that instead, a
     * living thing as a clash lost, a block with a burst and nobody hurt. Whoever let go is out of it, unhurt. True if
     * it missed; false if it points at them, and goes into them as before.
     */
    private static boolean strikesPast(Clash clash, LivingEntity loser, Config config) {
        if (clash.overloadAt >= 0 || clash.finishing != null) return false;
        LivingEntity winner = winnerOver(clash, loser);
        if (winner == null) return false;
        Vec3d hand = handOf(winner);
        Vec3d line = clash.point.subtract(hand);
        if (line.lengthSquared() < 1.0E-4D) return false;
        Vec3d far = clash.point.add(line.normalize().multiply(config.beamRange));
        Box body = loser.getBoundingBox().expand(config.letGoMissMargin);
        if (body.contains(clash.point) || body.raycast(hand, far).isPresent()) return false;

        // Clear of them: on to whatever is behind, the first block, or something living before it.
        net.minecraft.util.hit.BlockHitResult block = clash.world.raycast(new net.minecraft.world.RaycastContext(clash.point,
                far, net.minecraft.world.RaycastContext.ShapeType.COLLIDER, net.minecraft.world.RaycastContext.FluidHandling.NONE,
                winner));
        Vec3d end = block.getType() != net.minecraft.util.hit.HitResult.Type.MISS ? block.getPos() : far;
        net.minecraft.util.hit.EntityHitResult hit = net.minecraft.entity.projectile.ProjectileUtil.raycast(winner, clash.point,
                end, new Box(clash.point, end).expand(1.0D),
                entity -> entity instanceof LivingEntity living && living != loser && !clash.members.contains(living)
                        && living.isAlive() && !living.isSpectator(),
                clash.point.squaredDistanceTo(end));
        LivingEntity on = hit != null && hit.getEntity() instanceof LivingEntity living ? living : null;
        Vec3d at = on != null ? on.getBoundingBox().getCenter() : end;

        Vec3d from = clash.point;
        float seconds = (now - clash.startedAt) / 20.0F;
        float damage = beamDamage(winner, seconds, config);
        double knockback = Math.min(config.duelKnockbackMax, config.duelKnockback + config.duelKnockbackPerSecond * seconds);
        sound(clash.world, from, SoundEvents.ITEM_TRIDENT_RIPTIDE_3, 1.0F, 1.2F);
        if (clash.members.size() == 2) {
            // The clash kept for it, as for a beam going into them: its point runs on to where it strikes.
            clash.members.remove(loser);
            Caster caster = CASTERS.get(loser.getUuid());
            if (caster != null && caster.clash == clash) caster.clash = null;
            if (loser instanceof ServerPlayerEntity player) unslow(player, BEAM_SLOW);
            clash.finishing = loser;
            clash.finishAt = at;
            clash.finishOn = on;
            clash.finishFrom = from;
            clash.finishStart = now;
            clash.finishLands = now + Math.max(1, config.breakBeamTicks);
            clash.finishDamage = damage;
            clash.finishKnockback = knockback;
            sendClash(clash);
            return true;
        }
        // Three or more: it goes on without them, and the winner's beam strikes behind them on its own.
        leave(clash, loser, true);
        if (on != null) lash(on, winner, from, damage, knockback, config.breakBeamTicks);
        else struckPast(clash.world, winner, at, from);
        return true;
    }

    /** A let-go's beam gone on past whoever let go, striking a block or the air: a burst where it lands, nobody hurt. */
    private static void struckPast(ServerWorld world, @Nullable LivingEntity winner, Vec3d at, Vec3d from) {
        Palette palette = winner != null ? paletteOf(winner) : DEFAULT_PALETTE;
        eventFar(world, winner != null ? winner.getId() : -1, EVENT_BEAM_STRUCK, at, from, -1, 1.0F,
                new int[] {palette.primary(), palette.secondary()}, 96.0D);
        lostSounds(winner, world, at, 0.8F);
    }

    // -------------------------------------------------------------------------
    // The beam of one's own (2026-12-06: "hold both x and z... u can let go of the buttons, pressing z still
    // cancels it... if someone starts a beam u dont have to wait for the charge up yourself, u could maybe pary it
    // and it also makes a beam clash"; "needs 100 levels, then drain. it can go down to zero")
    // -------------------------------------------------------------------------

    /**
     * Z held on alone, or X and Z held together. Past {@code beamTapTicks} down, the bolt in the hand (with Z alone, one
     * that comes up for it: {@link #beamFromZ}) becomes the beam's charge; with a chain of {@code beamChainLinks} or more
     * going, the beam comes out at once instead (the chain's finisher). Charging, the bolt swells in the hand and the
     * caster is all but rooted; full, the beam comes out, and the keys may be let go of.
     */
    private static void beamKeys(ServerPlayerEntity player, Caster caster, Config config) {
        if (caster.beamCharging) {
            if (!caster.holding || stunned(player) || burntOut(caster)) {
                breakCharge(player, caster);
                return;
            }
            // Theirs came out on us while ours charged: ours comes out now, to meet it.
            if (caster.beamAim != null && beamOn(caster.beamAim, player)) {
                fireBeam(player, caster, config);
                return;
            }
            follow(player, caster);
            int ticks = now - caster.beamChargeStart;
            caster.charge = Math.min(1.0F, ticks / (float) config.beamChargeTicks);
            caster.chargeTarget = 1.0F;
            if (ticks % 4 == 0) play(player, SoundEvents.BLOCK_BEACON_POWER_SELECT, 0.4F + 0.4F * caster.charge, 0.6F + caster.charge);
            if (ticks % 10 == 0) play(player, SoundEvents.ENTITY_WARDEN_SONIC_CHARGE, 0.3F + 0.5F * caster.charge, 1.2F + 0.6F * caster.charge);
            IllusionerCounterClash.readies(caster.beamAim, player, ticks, config.beamChargeTicks);
            if (ticks >= config.beamChargeTicks) fireBeam(player, caster, config);
            return;
        }
        if (caster.zPending) {
            if (!caster.zDown) {
                caster.zPending = false;
            } else if (now - caster.zSince >= config.beamTapTicks) {
                caster.zPending = false;
                beamFromZ(player, caster, config);
            }
            return;
        }
        if (!caster.holding || !caster.zDown || caster.bothSince < 0 || now - caster.bothSince < config.beamTapTicks) return;
        caster.pendingFirework = false;
        caster.bothSince = -1;
        caster.beamAim = null;
        if (!mayBeam(player, caster, config)) return;
        LivingEntity aim = aimedAt(player, caster, config);
        if (aim == null) return;
        caster.beamAim = aim;
        // Theirs already out on us (2026-12-08: "or tries to attack yoi with one"): ours comes out at once, and the
        // two meet in a clash. So does the chain's finisher.
        if (beamOn(aim, player) || (chained(caster) && caster.chain >= config.beamChainLinks)) {
            fireBeam(player, caster, config);
            return;
        }
        startCharge(player, caster, config);
    }

    /**
     * Z held on alone past {@code beamTapTicks} (2026-12-12): the beam's charge, a bolt coming up in the hand to swell
     * into it as one held with X does, and the same from there (Z let go of, it breaks). With nobody along the look to
     * strike, a word on the action bar, and the stun blast it would have been.
     */
    private static void beamFromZ(ServerPlayerEntity player, Caster caster, Config config) {
        if (busy(player, caster)) return;
        if (!mightBeam(player, caster, config)) {
            stunOnZ(player, caster, config);
            return;
        }
        LivingEntity aim = beamTarget(player, config);
        if (aim == null) {
            player.sendMessage(Text.literal("The beam needs someone to strike"), true);
            stunOnZ(player, caster, config);
            return;
        }
        if (!canPay(player, caster)) return;
        caster.holding = true;
        caster.charge = 0.0F;
        caster.chargeTarget = 0.0F;
        caster.throwQueued = false;
        caster.beamByZ = true;
        caster.beamAim = aim;
        if (beamOn(aim, player) || (chained(caster) && caster.chain >= config.beamChainLinks)) {
            fireBeam(player, caster, config);
            return;
        }
        startCharge(player, caster, config);
    }

    /** Whether {@code player} could bring the beam out now, asked quietly: {@link #mayBeam} without the fizzle or the word. */
    private static boolean mightBeam(ServerPlayerEntity player, Caster caster, Config config) {
        return !stunned(player) && !burntOut(caster) && !caster.smashing
                && (player.isCreative() || player.experienceLevel >= config.beamLevels);
    }

    /** The beam's charge begins, on {@code caster.beamAim}: the caster all but rooted, following a charge at them. */
    private static void startCharge(ServerPlayerEntity player, Caster caster, Config config) {
        caster.beamCharging = true;
        caster.beamChargeStart = now;
        caster.beamOwnStart = now;
        caster.beamFollowing = null;
        follow(player, caster);
        caster.charge = Math.min(1.0F, (now - caster.beamChargeStart) / (float) config.beamChargeTicks);
        caster.chargeTarget = 1.0F;
        slow(player, BEAM_CHARGE_ROOT, config.beamChargeSlow);
        play(player, SoundEvents.BLOCK_BEACON_ACTIVATE, 0.8F, 1.6F);
        play(player, SoundEvents.ENTITY_ELDER_GUARDIAN_CURSE, 0.25F, 2.0F);
    }

    /**
     * A beam charged at someone charging theirs back (2026-12-08: "if someone is readying their beam.clash or tries to
     * attack yoi with one, ur cool down should follow that of the enemy, so the beams clash and activate at the same
     * time"): the later charge follows the earlier, from when it began, so both come out on the same tick and cross in
     * a clash. Theirs broken off, this one goes back to its own pace. One follows the other, never both each other.
     */
    private static void follow(ServerPlayerEntity player, Caster caster) {
        LivingEntity them = caster.beamAim;
        Caster theirs = them == null ? null : CASTERS.get(them.getUuid());
        if (theirs != null && theirs != caster && theirs.beamCharging && theirs.beamAim == player && theirs.beamFollowing != player) {
            caster.beamFollowing = them;
            caster.beamChargeStart = Math.min(caster.beamOwnStart, theirs.beamChargeStart);
        } else if (caster.beamFollowing != null) {
            caster.beamFollowing = null;
            caster.beamChargeStart = caster.beamOwnStart;
        }
    }

    /** Whether {@code them} has a beam of their own out on {@code us}: locked on us, or striking us. */
    static boolean beamOn(LivingEntity them, LivingEntity us) {
        Caster theirs = CASTERS.get(them.getUuid());
        Clash beam = theirs == null ? null : theirs.clash;
        return beam != null && beam.solo && beam.wardChannel == null && (beam.target == us || beam.on == us);
    }

    /**
     * Whether {@code player} may bring the beam out now: not paralysed, burnt out or diving, and with
     * {@code beamLevels} levels (in creative, always). If not, it fizzles, and the bolt is still in the hand.
     */
    private static boolean mayBeam(ServerPlayerEntity player, Caster caster, Config config) {
        if (stunned(player) || burntOut(caster) || caster.smashing) {
            fizzle(player);
            return false;
        }
        if (player.isCreative() || player.experienceLevel >= config.beamLevels) return true;
        fizzle(player);
        player.sendMessage(Text.literal("The beam takes " + config.beamLevels + " levels"), true);
        return false;
    }

    /** The charge full, or the chain's finisher: the bolt in the hand is gone, and the beam comes out. */
    private static void fireBeam(ServerPlayerEntity player, Caster caster, Config config) {
        caster.beamCharging = false;
        caster.beamByZ = false;
        caster.beamFollowing = null;
        caster.holding = false;
        caster.throwQueued = false;
        caster.charge = 0.0F;
        caster.chargeTarget = 0.0F;
        caster.pendingFirework = false;
        caster.bothSince = -1;
        unslow(player, BEAM_CHARGE_ROOT);
        if (caster.clash != null || !mayBeam(player, caster, config)) {
            caster.beamAim = null;
            return;
        }
        LivingEntity target = aimedAt(player, caster, config);
        caster.beamAim = null;
        if (target == null) return;
        startBeam(player, caster, config, target);
        player.swingHand(Hand.MAIN_HAND, true);
    }

    /**
     * Whom the beam would be on (2026-12-07: "there has to be a living entity to use it on"): whoever
     * {@link #beamTarget} finds along the look; or, if the look has slipped off them while it charged, whom the
     * charge began on, still alive, in range and in sight. If nobody, it fizzles, with a word on the action bar.
     */
    @Nullable
    private static LivingEntity aimedAt(ServerPlayerEntity player, Caster caster, Config config) {
        LivingEntity target = beamTarget(player, config);
        LivingEntity before = caster.beamAim;
        if (target == null && before != null && before.isAlive() && !before.isRemoved() && before.getWorld() == player.getWorld()
                && player.squaredDistanceTo(before) <= (double) config.beamRange * config.beamRange && player.canSee(before)) {
            target = before;
        }
        if (target != null) return target;
        fizzle(player);
        player.sendMessage(Text.literal("The beam needs someone to strike"), true);
        return null;
    }

    /**
     * The first living thing along {@code member}'s look, from the eyes, within {@code beamRange} and short of any
     * block, each a little bigger than it is ({@code beamAimMargin}) so that it need not be dead centre. Not a
     * spectator, and not an armour stand that is not an echo.
     */
    @Nullable
    static LivingEntity beamTarget(LivingEntity member, Config config) {
        ServerWorld world = (ServerWorld) member.getWorld();
        Vec3d eye = member.getEyePos();
        Vec3d end = eye.add(member.getRotationVec(1.0F).multiply(config.beamRange));
        net.minecraft.util.hit.BlockHitResult block = world.raycast(new net.minecraft.world.RaycastContext(eye, end,
                net.minecraft.world.RaycastContext.ShapeType.COLLIDER, net.minecraft.world.RaycastContext.FluidHandling.NONE, member));
        if (block.getType() != net.minecraft.util.hit.HitResult.Type.MISS) end = block.getPos();
        double margin = config.beamAimMargin;
        LivingEntity best = null;
        double nearest = Double.MAX_VALUE;
        for (LivingEntity living : world.getEntitiesByClass(LivingEntity.class, new Box(eye, end).expand(margin + 1.0D),
                living -> living != member && living.isAlive() && !living.isSpectator()
                        && (!(living instanceof net.minecraft.entity.decoration.ArmorStandEntity) || SorceryEcho.isEcho(living)))) {
            Box box = living.getBoundingBox().expand(margin);
            java.util.Optional<Vec3d> at = box.contains(eye) ? java.util.Optional.of(eye) : box.raycast(eye, end);
            if (at.isEmpty()) continue;
            double distance = eye.squaredDistanceTo(at.get());
            if (distance < nearest) {
                nearest = distance;
                best = living;
            }
        }
        return best;
    }

    /** The charge broken (a key let go of, struck, paralysed): it fizzles, and the bolt that was charging is gone. */
    private static void breakCharge(ServerPlayerEntity player, Caster caster) {
        if (!caster.beamCharging) return;
        caster.beamCharging = false;
        caster.beamByZ = false;
        caster.beamFollowing = null;
        caster.holding = false;
        caster.throwQueued = false;
        caster.charge = 0.0F;
        caster.chargeTarget = 0.0F;
        caster.pendingFirework = false;
        caster.bothSince = -1;
        caster.beamAim = null;
        unslow(player, BEAM_CHARGE_ROOT);
        fizzle(player);
        play(player, SoundEvents.BLOCK_BEACON_DEACTIVATE, 0.8F, 1.4F);
    }

    /**
     * A beam of one's own, out of the hand: a clash of one ({@link Clash#solo}), its point the beam's tip, which the
     * clients already draw as a beam from the hand. {@link #beamStep} runs it. On nobody in particular: it goes out
     * only when put out, paid out, or its caster is gone.
     */
    static Clash startBeam(LivingEntity member, Caster caster, Config config) {
        return startBeam(member, caster, config, null);
    }

    /** {@link #startBeam(LivingEntity, Caster, Config)}, locked on {@code target}: see {@link #beamStep}. */
    static Clash startBeam(LivingEntity member, Caster caster, Config config, @Nullable LivingEntity target) {
        ServerWorld world = (ServerWorld) member.getWorld();
        Vec3d hand = handOf(member);
        Clash clash = new Clash(nextClashId++, world, hand, now, 10.0F);
        clash.solo = true;
        clash.target = target;
        clash.nextHit = now;
        clash.strengths = new float[] {1.0F};
        CLASHES.add(clash);
        clash.members.add(member);
        caster.clash = clash;
        caster.zFresh = !caster.zDown;
        if (member instanceof ServerPlayerEntity player) slow(player, BEAM_SLOW, config.beamSlow);
        // It comes out hard: thunder, a blast, a sonic boom under the guardian's curse.
        sound(member, world, hand, SoundEvents.ITEM_TRIDENT_THUNDER, 1.4F, 1.3F);
        sound(member, world, hand, SoundEvents.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 1.2F, 0.7F);
        sound(member, world, hand, SoundEvents.ENTITY_WARDEN_SONIC_BOOM, 0.7F, 1.5F);
        sound(member, world, hand, SoundEvents.ENTITY_ELDER_GUARDIAN_CURSE, 0.5F, 1.8F);
        sendClash(clash);
        return clash;
    }

    /**
     * A sparring echo's beam at whoever it faces, for {@code echoBeamTicks}: to parry into a clash, or to answer with
     * one's own. False if it is busy.
     */
    static boolean echoBeam(LivingEntity echo) {
        Caster caster = casterOf(echo);
        if (caster.clash != null || busy(echo, caster)) return false;
        Config config = config();
        Clash clash = startBeam(echo, caster, config, beamTarget(echo, config));
        clash.endsAt = now + config.echoBeamTicks;
        return true;
    }

    /**
     * One tick of a beam of one's own. It reaches out, {@code beamReachPerTick} blocks a tick up to {@code beamRange},
     * locked on whom it was used on ({@link Clash#target}), wherever its caster looks (2026-12-07: "lock it onto the
     * target"); an echo's that came out on nobody along its look. It stops at the first block or living thing in its
     * way, its tip a moment behind. Whatever living thing it is on is pinned where it stands ({@link #pin}: "stuck in
     * place so theres no knockback"). Every {@code beamHitTicks} it hurts that ({@code beamDamage}, scaled by
     * {@link #amplify} for the caster's levels and chain) and nudges it back along the beam by {@code beamPush} ("just
     * push them back ever so slightly"). It drains {@code beamLevelsPerSecond} levels a second, down to nothing,
     * where it goes out and the caster burns out. It meets: another beam crossing it, and the two lock in a clash
     * where they cross; a clash, and it joins it (the fifth sets it off); someone parrying, and the two lock in a
     * clash ({@link #parriedInto}); a raid's Illusioner Captain, and he answers it with his own; the Duskbinder's ward,
     * and it starts on the ward. It goes out on any kill, the body going up in the pillar as with every beam's kill
     * ("any kill should end it"), and when whom it was used on is gone or further than {@code beamRange}.
     */
    private static void beamStep(Clash clash, Config config) {
        LivingEntity member = clash.members.isEmpty() ? null : clash.members.get(0);
        Caster caster = member == null ? null : CASTERS.get(member.getUuid());
        if (member == null || caster == null || caster.clash != clash || member.isRemoved() || !member.isAlive()
                || member.getWorld() != clash.world || stunned(member) || (clash.endsAt >= 0 && now >= clash.endsAt)) {
            endBeam(clash);
            return;
        }
        if (member instanceof ServerPlayerEntity player && !drainLevels(player, caster, config.beamLevelsPerSecond / 20.0F)) {
            endBeam(clash);
            burnOut(player, caster);
            return;
        }
        ServerWorld world = clash.world;
        Vec3d hand = handOf(member);
        LivingEntity target = clash.target;
        if (target != null && (target.isRemoved() || !target.isAlive() || target.getWorld() != clash.world
                || hand.squaredDistanceTo(target.getBoundingBox().getCenter()) > (double) config.beamRange * config.beamRange)) {
            endBeam(clash);
            return;
        }
        // Locked on them: the way to them, wherever the caster looks.
        Vec3d look = member.getRotationVec(1.0F);
        if (target != null) {
            Vec3d to = target.getBoundingBox().getCenter().subtract(hand);
            if (to.lengthSquared() > 1.0E-6D) look = to.normalize();
        }
        clash.reach = Math.min(config.beamRange, clash.reach + config.beamReachPerTick);
        Vec3d end = hand.add(look.multiply(clash.reach));
        net.minecraft.util.hit.BlockHitResult block = world.raycast(new net.minecraft.world.RaycastContext(hand, end,
                net.minecraft.world.RaycastContext.ShapeType.COLLIDER, net.minecraft.world.RaycastContext.FluidHandling.NONE, member));
        if (block.getType() != net.minecraft.util.hit.HitResult.Type.MISS) end = block.getPos();
        net.minecraft.util.hit.EntityHitResult hit = net.minecraft.entity.projectile.ProjectileUtil.raycast(member, hand, end,
                new Box(hand, end).expand(1.0D),
                entity -> entity instanceof LivingEntity living && living != member && living.isAlive() && !living.isSpectator(),
                hand.squaredDistanceTo(end));
        LivingEntity on = hit != null && hit.getEntity() instanceof LivingEntity living ? living : null;
        Vec3d tip = on != null ? on.getBoundingBox().getCenter() : end;
        clash.on = on;
        clash.point = clash.point.lerp(tip, config.beamFollow);
        clash.velocity = Vec3d.ZERO;

        // A raid's captains answer a beam: the Illusioner with his own, the Duskbinder's ward by holding it off.
        if (IllusionerCounterClash.answer(clash, member, target != null ? target : on)) return;
        if (DuskWardClash.start(clash, member, hand, tip)) return;
        if (meets(clash, member, caster, hand, config)) return;
        if (on instanceof ServerPlayerEntity parrier && parriedInto(clash, member, parrier, config)) return;

        if (on != null) pin(on);
        int age = now - clash.startedAt;
        if (age % 10 == 0) sound(member, world, clash.point, SoundEvents.BLOCK_CONDUIT_AMBIENT, 0.8F, 1.8F);
        if (on == null || now < clash.nextHit) return;
        clash.nextHit = now + config.beamHitTicks;
        float damage = member instanceof PlayerEntity ? config.beamDamage : config.echoBeamDamage;
        Vec3d centre = on.getBoundingBox().getCenter();
        caster.doing = MOVE_BEAM;
        try {
            on.damage(damage(world, DAMAGE, member, member), damage);
        } finally {
            caster.doing = -1;
        }
        if (on.isDead()) {
            // A kill: the pillar, and the body to pixels, as a clash's beam does; and the beam goes out.
            Palette palette = paletteOf(member);
            event(on, EVENT_OBLITERATED, centre, hand, member.getId(), 1.0F, palette.primary(), palette.secondary());
            lostSounds(member, world, on.getPos(), 0.7F);
            endBeam(clash);
            return;
        }
        // Pinned, so no knockback: only a nudge back along the beam, level.
        Vec3d back = horizontal(look).multiply(config.beamPush);
        on.addVelocity(back.x, 0.0D, back.z);
        on.velocityModified = true;
        sound(member, world, clash.point, SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT, 0.5F, 1.9F);
    }

    /**
     * A beam of one's own meeting another, or a clash: two beams passing within {@code beamClashDistance} lock in a
     * clash where they cross; reaching a clash (its meeting point or any of its beams, within
     * {@code clashJoinRange}) that is not yet going off, it joins it, and the fifth sets it off. True if it did, and
     * is no longer its own.
     */
    static boolean meets(Clash beam, LivingEntity member, Caster caster, Vec3d hand, Config config) {
        for (Clash other : new ArrayList<>(CLASHES)) {
            // The ward counts its own attackers and the captain counter is a two-caster duel.
            if (other == beam || other.world != beam.world || other.wardBeam || other.counterCaptain != null
                    || other.finishing != null || other.members.isEmpty() || other.members.contains(member)) {
                continue;
            }
            if (other.solo) {
                LivingEntity them = other.members.get(0);
                if (CASTERS.get(them.getUuid()) == null) continue;
                Vec3d theirHand = handOf(them);
                if (segmentDistance(hand, beam.point, theirHand, other.point) > config.beamClashDistance) continue;
                Vec3d at = crossing(hand, beam.point, theirHand, other.point);
                endClash(beam);
                endClash(other);
                startClash(beam.world, List.of(member, them), at, true);
                return true;
            }
            if (other.overloadAt >= 0 || other.members.size() >= CLASH_MAX) continue;
            double near = segmentDistance(hand, beam.point, other.point, other.point);
            for (LivingEntity them : other.members) {
                near = Math.min(near, segmentDistance(hand, beam.point, handOf(them), other.point));
            }
            if (near > config.clashJoinRange || member.squaredDistanceTo(other.point) > 48.0D * 48.0D) continue;
            endClash(beam);
            join(other, member, caster, config);
            return true;
        }
        return false;
    }

    /** Where two segments come nearest each other, about: the middle of the nearest points, by turns. */
    private static Vec3d crossing(Vec3d a, Vec3d b, Vec3d c, Vec3d d) {
        Vec3d p = nearestOn(a, b, d);
        Vec3d q = nearestOn(c, d, p);
        p = nearestOn(a, b, q);
        q = nearestOn(c, d, p);
        return p.lerp(q, 0.5D);
    }

    /**
     * A beam struck someone parrying it, on Sorcery and free to: no charge and no levels needed, the two lock in a
     * clash, {@code beamParryMeet} of the way from the beam's caster to the parrier. Their levels still decide how
     * hard they push in it ({@link PowerStrength}).
     */
    private static boolean parriedInto(Clash beam, LivingEntity member, ServerPlayerEntity parrier, Config config) {
        Caster theirs = CASTERS.get(parrier.getUuid());
        if (theirs == null || theirs.clash != null || theirs.parryUntil < 0 || now > theirs.parryUntil) return false;
        if (PowerSlots.resolve(parrier).orElse(null) != INSTANCE) return false;
        theirs.parried = true;
        theirs.parryUntil = -1;
        if (!free(parrier, theirs)) return false;
        link(parrier, theirs, MOVE_PARRY, 0.0F);
        Vec3d centre = parrier.getBoundingBox().getCenter();
        Vec3d towards = handOf(member).subtract(centre);
        towards = towards.lengthSquared() < 1.0E-4D ? parrier.getRotationVec(1.0F) : towards.normalize();
        event(parrier, EVENT_PARRIED, centre.add(towards.multiply(0.65D)), towards, member.getId());
        play(parrier, SoundEvents.ITEM_SHIELD_BLOCK, 1.0F, 1.0F);
        play(parrier, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 1.2F, 1.2F);
        Vec3d at = handOf(member).lerp(handOf(parrier), config.beamParryMeet);
        endClash(beam);
        startClash(beam.world, List.of(member, parrier), at, true);
        return true;
    }

    /** How long a beam's pin outlasts the beam leaving them, in ticks; renewed while it is on them. */
    private static final int PIN_TICKS = 6;

    /**
     * Pinned where they stand while a beam of one's own is on them ({@link SorceryEffects#PINNED}): no walking, no
     * jumping, no knockback; free to look round and fight back. Renewed every few ticks, so it is gone a moment after
     * the beam leaves them, and a mob stops where it is going.
     */
    private static void pin(LivingEntity on) {
        StatusEffectInstance had = on.getStatusEffect(SorceryEffects.PINNED);
        if (had == null || had.getDuration() <= PIN_TICKS / 2) {
            on.addStatusEffect(new StatusEffectInstance(SorceryEffects.PINNED, PIN_TICKS, 0, false, false, true));
        }
        if (on instanceof MobEntity mob) mob.getNavigation().stop();
    }

    /** A beam of one's own going out: put out with Z, paid out, a kill, whom it was on gone, or its caster gone. */
    private static void endBeam(Clash clash) {
        LivingEntity member = clash.members.isEmpty() ? null : clash.members.get(0);
        Vec3d at = member == null ? clash.point : handOf(member);
        sound(member, clash.world, at, SoundEvents.BLOCK_BEACON_DEACTIVATE, 1.0F, 1.3F);
        endClash(clash);
    }

    /**
     * Drains {@code levels} levels of experience, at what a level is worth where they are now, a point at a time;
     * true while anything is left (in creative, always).
     */
    private static boolean drainLevels(ServerPlayerEntity player, Caster caster, float levels) {
        if (player.isCreative()) return true;
        int have = experience(player);
        if (have <= 0) return false;
        caster.owed += levels * Math.max(1, player.getNextLevelExperience());
        int owed = (int) caster.owed;
        if (owed > 0) {
            caster.owed -= owed;
            player.addExperience(-Math.min(owed, have));
        }
        return experience(player) > 0;
    }

    /**
     * One tick of a clash: the tug of war (2026-10-21: the user's design, made to work: "if the middle point
     * is over your half, the other player has to pull away to make more progress, and you have to pull
     * back, and the other way around").
     *
     * <ul>
     *   <li>Each beam pushes the meeting point on along its line, from its caster's hand through the middle
     *       of them all, as hard as it is straight ({@link #strength}). In line, the pushes cancel.</li>
     *   <li>Each caster's aim drags it sideways, towards where they aim, the shorter beam the harder; and the
     *       beams want to be straight, so out of line it is drawn back in a little.</li>
     *   <li>Out of line, both beams bend, and the shorter one bends more for the same pull, so it gives
     *       way, and the point slides on towards whoever is losing. Whoever is winning drags it out of line
     *       by turning their view away from it; whoever is losing turns theirs the other way to drag it
     *       back. Past the middle, the other way round.</li>
     * </ul>
     *
     * <p>It drifts a little towards whoever has less left to pay with; it glides, and is kept inside the
     * ball round them. Whoever it reaches loses. Wind off the beams pushes everything else away and turns
     * projectiles back. With five in it, it stops moving, swells and goes off.</p>
     */
    private static void step(Clash clash, Config config) {
        if (DuskWardClash.step(clash)) return;
        if(clash.counterCaptain!=null && (!clash.counterCaptain.isAlive() || clash.counterCaptain.isRemoved()
                || parzival.cataclysm.character.build.power.illagerrts.rts.RaidAftermath.active(clash.counterCaptain))){
            endClash(clash);return;
        }
        if(clash.counterCaptain!=null){
            if(clash.finishing instanceof ServerPlayerEntity p && !IllusionerCounterClash.eligible(clash.counterCaptain,p)){
                endClash(clash);return;
            }
            syncEcho(clash.counterCaptain);
            if(clash.counterPractice!=null)syncEcho(clash.counterPractice);
        }
        if (clash.solo) {
            beamStep(clash, config);
            return;
        }
        if (clash.finishing != null) {
            finishing(clash);
            return;
        }
        for (Iterator<LivingEntity> it = clash.members.iterator(); it.hasNext(); ) {
            LivingEntity member = it.next();
            Caster caster = CASTERS.get(member.getUuid());
            if (member.isRemoved() || !member.isAlive() || member.getWorld() != clash.world || caster == null
                    || caster.clash != clash) {
                it.remove();
                if (caster != null && caster.clash == clash) caster.clash = null;
                if (member instanceof ServerPlayerEntity player) unslow(player, BEAM_SLOW);
            }
        }
        if (clash.members.isEmpty() || (clash.members.size() < 2 && clash.overloadAt < 0)) {
            if (!clash.members.isEmpty()) event(clash.members.get(0), EVENT_CLASH_BROKEN, clash.point);
            endClash(clash);
            return;
        }

        if(clash.counterCaptain!=null){
            LivingEntity shooter=clash.members.get(1);
            if(shooter!=clash.counterPractice && (!(shooter instanceof ServerPlayerEntity p) ||
                    !IllusionerCounterClash.eligible(clash.counterCaptain,p))){endClash(clash);return;}
            if(IllusionerCounterClash.advance(clash,shooter))lose(clash,shooter,config);
            return;
        }
        int n = clash.members.size();
        Vec3d[] hands = new Vec3d[n];
        Vec3d centre = Vec3d.ZERO;
        for (int i = 0; i < n; i++) {
            hands[i] = handOf(clash.members.get(i));
            centre = centre.add(hands[i]);
        }
        centre = centre.multiply(1.0D / n);
        double radius = 0.0D;
        for (Vec3d hand : hands) radius = Math.max(radius, hand.distanceTo(centre));

        Vec3d velocity = clash.velocity;
        float turning = 0.0F;
        if (clash.strengths.length != n) clash.strengths = new float[n];
        float weakest = 1.0F;
        // The longer it goes on, the harder everything in it pushes (2026-10-21: one went on two minutes):
        // the same fight, a lean or a strike counting for more and more, so it comes to an end.
        float fervour = fervour(clash, config);
        float mostBent = 0.0F;
        if (clash.overloadAt >= 0) {
            // Five in it: it will not be pushed any more. It trembles at the middle of them and swells.
            velocity = velocity.multiply(0.5D).add(centre.subtract(clash.point).multiply(0.05D));
            java.util.Arrays.fill(clash.strengths, 1.0F);
        } else {
            // Each beam pushes it on along its line, as hard as it is straight.
            Vec3d push = Vec3d.ZERO;
            for (int i = 0; i < n; i++) {
                Vec3d axis = centre.subtract(hands[i]);
                if (axis.lengthSquared() < 1.0E-6D) {
                    clash.strengths[i] = 1.0F;
                    continue;
                }
                axis = axis.normalize();
                float strength = strength(hands[i], axis, clash.point, config);
                clash.strengths[i] = strength;
                weakest = Math.min(weakest, strength);
                mostBent = Math.max(mostBent, bend(hands[i], axis, clash.point));
                // Lower levels, a weaker push (2026-12-06); the bend it shows is the beam's own.
                push = push.add(axis.multiply(strength * PowerStrength.of(clash.members.get(i))));
            }
            velocity = velocity.add(push.multiply(config.clashBeamPush * fervour));

            // Each beam drags it sideways towards where its caster aims, the shorter beam the harder: towards
            // where the aim crosses the point's cross-section of the caster's line, so only ever sideways.
            // (Dragged towards the nearest point of the aim instead, it was also drawn along the line towards
            // whoever leaned, and leaning lost: 2026-10-21, found in a simulation before it was played.)
            Vec3d drag = Vec3d.ZERO;
            double weights = 0.0D;
            for (int i = 0; i < n; i++) {
                LivingEntity member = clash.members.get(i);
                Vec3d look = member.getRotationVec(1.0F);
                Vec3d out = clash.point.subtract(hands[i]);
                double distance = Math.max(0.75D, out.length());
                Vec3d axis = centre.subtract(hands[i]);
                axis = axis.lengthSquared() < 1.0E-6D ? look : axis.normalize();
                double along = Math.max(0.5D, out.dotProduct(axis));
                Vec3d onLine = hands[i].add(axis.multiply(along));
                Vec3d aside = hands[i].add(look.multiply(along / Math.max(0.2D, look.dotProduct(axis)))).subtract(onLine);
                // No harder than a lean of forty-five degrees: looking right away is not a bigger pull.
                if (aside.length() > along) aside = aside.normalize().multiply(along);
                Vec3d aimed = onLine.add(aside);
                double weight = Math.pow(1.0D / distance, config.clashLeverage);
                drag = drag.add(aimed.subtract(clash.point).multiply(weight));
                weights += weight;
            }
            if (weights > 0.0D) velocity = velocity.add(drag.multiply(config.clashAimPull * fervour / weights));

            // The beams want to be straight: out of line, drawn back into it a little (for more than two,
            // towards the middle of them, more gently), so a lean has to be held to keep it out.
            Vec3d inLine = n == 2 ? nearestOn(hands[0], hands[1], clash.point) : centre;
            velocity = velocity.add(inLine.subtract(clash.point).multiply(config.clashStraighten * (n == 2 ? 1.0D : 0.3D)));

            // A little towards whoever of two has less left to pay with; square roots, so a hundred levels
            // against ten is an edge and not the whole fight.
            if (n == 2) {
                float ra = MathHelper.sqrt(reserve(clash.members.get(0), config));
                float rb = MathHelper.sqrt(reserve(clash.members.get(1), config));
                float lead = (ra - rb) / Math.max(1.0F, Math.max(ra, rb));
                Vec3d line = hands[1].subtract(hands[0]);
                if (line.lengthSquared() > 1.0E-6D) velocity = velocity.add(line.normalize().multiply(lead * config.clashDrift));
            }
            double wobble = config.clashWobble;
            velocity = velocity.add((clash.world.random.nextDouble() - 0.5D) * wobble, (clash.world.random.nextDouble() - 0.5D) * wobble,
                    (clash.world.random.nextDouble() - 0.5D) * wobble);
        }
        velocity = velocity.multiply(config.clashDamping);
        double speed = velocity.length();
        double fastest = config.clashMaxSpeed * Math.min(2.5D, fervour);
        if (speed > fastest) velocity = velocity.multiply(fastest / speed);
        Vec3d point = clash.point.add(velocity);

        // Kept inside the ball round them: pushed at someone, it gets to them.
        Vec3d off = point.subtract(centre);
        double distance = off.length();
        double limit = Math.max(0.6D, radius * 0.98D);
        if (distance > limit) {
            Vec3d normal = off.multiply(1.0D / distance);
            point = centre.add(normal.multiply(limit));
            double outward = velocity.dotProduct(normal);
            if (outward > 0.0D) velocity = velocity.subtract(normal.multiply(outward));
        }
        // Never nearer the ground than a block (2026-10-21, asked for): there it slides over it.
        double floor = floorUnder(clash, point, config);
        if (point.y < floor) {
            point = new Vec3d(point.x, floor, point.z);
            if (velocity.y < 0.0D) velocity = new Vec3d(velocity.x, 0.0D, velocity.z);
        }
        clash.point = point;
        clash.velocity = velocity;

        // How hard it is fought: how fast their views turn, how fast the point moves.
        for (LivingEntity member : clash.members) {
            Vec3d look = member.getRotationVec(1.0F);
            Vec3d last = clash.lastLook.put(member.getUuid(), look);
            if (last != null) {
                turning += (float) Math.toDegrees(Math.acos(MathHelper.clamp(look.dotProduct(last), -1.0D, 1.0D)));
            }
        }
        // ...and how bent the most bent beam is.
        float struggle = MathHelper.clamp(turning / (n * 5.0F) + (float) velocity.length() * 4.0F + (1.0F - weakest) * 0.9F,
                0.0F, 1.0F);
        if (clash.overloadAt >= 0) struggle = Math.max(struggle, (now - clash.overloadAt) / (float) config.clashOverloadTicks);
        clash.struggle = clash.struggle * 0.8F + struggle * 0.2F;

        int age = now - clash.startedAt;
        if (age % 10 == 0) sound(clash.world, point, SoundEvents.BLOCK_CONDUIT_AMBIENT, 1.0F, 1.6F);
        if (clash.struggle > 0.5F && age % 7 == 0) {
            sound(clash.world, point, SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT, 0.4F + clash.struggle * 0.5F, 1.8F);
        }
        wind(clash, hands, config);

        if (clash.overloadAt >= 0) {
            int since = now - clash.overloadAt;
            if (since % 8 == 0) sound(clash.world, point, SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, 1.5F, 1.4F + since * 0.008F);
            if (since >= config.clashOverloadTicks) blast(clash, config);
            return;
        }

        if (now < clash.graceUntil) return;
        // Bent too far, too long (a feat: 2026-10-21, "if it bends too far... it breaks, and just takes a lot of
        // xp"), or gone on far too long: it snaps, nobody wins, and it costs them all.
        clash.bentFor = mostBent > config.clashSnapDegrees ? clash.bentFor + 1 : 0;
        if (clash.bentFor >= config.clashSnapTicks || now - clash.startedAt > config.clashMaxSeconds * 20) {
            snap(clash, config);
            return;
        }
        for (int i = 0; i < n; i++) {
            if (point.distanceTo(hands[i]) < config.clashLossRange) {
                lose(clash, clash.members.get(i), config);
                return;
            }
        }
    }

    /** How much harder everything in {@code clash} pushes for how long it has gone on: 1 at first, growing, to {@code clashFervourMax}. */
    private static float fervour(Clash clash, Config config) {
        float seconds = Math.max(0.0F, (now - clash.startedAt) / 20.0F - config.clashFervourAfterSeconds);
        return Math.min(config.clashFervourMax, 1.0F + seconds * config.clashFervourPerSecond);
    }

    /** How far out of line a beam from {@code hand} is bent, in degrees, seen from the hand ({@link #strength}'s measure). */
    private static float bend(Vec3d hand, Vec3d axis, Vec3d point) {
        Vec3d out = point.subtract(hand);
        double length = out.length();
        if (length < 1.0E-4D) return 0.0F;
        return (float) Math.toDegrees(Math.acos(MathHelper.clamp(out.dotProduct(axis) / length, -1.0D, 1.0D)));
    }

    /**
     * The clash snaps: bent too far for too long, or gone on past {@code clashMaxSeconds}. Nobody wins; everyone
     * in it loses {@code clashSnapCost} experience (all they have, if less) and is thrown back from where the
     * beams met, with a crack of it.
     */
    private static void snap(Clash clash, Config config) {
        Vec3d at = clash.point;
        List<LivingEntity> members = new ArrayList<>(clash.members);
        event(members.get(0), EVENT_CLASH_BROKEN, at);
        sound(clash.world, at, SoundEvents.ENTITY_GENERIC_EXPLODE, 2.0F, 1.3F);
        sound(clash.world, at, SoundEvents.BLOCK_GLASS_BREAK, 2.0F, 0.6F);
        sound(clash.world, at, SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, 1.5F, 1.6F);
        sound(clash.world, at, SorcerySounds.CLASH_LOST, 1.5F, 1.4F);
        endClash(clash);
        for (LivingEntity member : members) {
            if (member instanceof ServerPlayerEntity player && !player.isCreative()) {
                player.addExperience(-Math.min(config.clashSnapCost, totalExperience(player)));
            }
            Vec3d away = horizontal(member.getPos().subtract(at));
            shove(member, away, 1.1D, 0.4D);
        }
    }

    /** All the experience points {@code player} has, levels and the bar towards the next. */
    private static int totalExperience(ServerPlayerEntity player) {
        int level = player.experienceLevel;
        int points;
        if (level <= 16) points = level * level + 6 * level;
        else if (level <= 31) points = (int) (2.5D * level * level - 40.5D * level + 360.0D);
        else points = (int) (4.5D * level * level - 162.5D * level + 2220.0D);
        return points + Math.round(player.experienceProgress * player.getNextLevelExperience());
    }

    /**
     * How hard a beam from {@code hand} pushes, 0.15 to 1: full while the meeting point is in line with it
     * (on {@code axis}, from the hand through the middle of them all), falling to the least once it is
     * {@code clashBuckleDegrees} out of line as seen from the hand, which for the same pull sideways is
     * sooner for a shorter beam; and weaker for a beam longer than {@code clashBeamReach}, so walking off
     * does not win it.
     */
    static float strength(Vec3d hand, Vec3d axis, Vec3d point, Config config) {
        Vec3d out = point.subtract(hand);
        double length = out.length();
        if (length < 1.0E-4D) return 0.15F;
        double cos = MathHelper.clamp(out.dotProduct(axis) / length, -1.0D, 1.0D);
        float bend = (float) Math.toDegrees(Math.acos(cos));
        float straight = MathHelper.clamp(1.0F - bend / Math.max(1.0F, config.clashBuckleDegrees), 0.0F, 1.0F);
        float reach = (float) MathHelper.clamp(1.0D - (length - config.clashBeamReach) / Math.max(1.0F, config.clashBeamFalloff),
                0.0D, 1.0D);
        return 0.15F + 0.85F * straight * (0.4F + 0.6F * reach);
    }

    /**
     * The lowest a clash's meeting point may be where it is: {@code clashFloor} above the first solid block
     * under it within that; inside a block, a little higher than it is, so it rises out of it. Nothing under
     * it near enough, no floor.
     */
    private static double floorUnder(Clash clash, Vec3d point, Config config) {
        if (clash.members.isEmpty() || config.clashFloor <= 0.0F) return Double.NEGATIVE_INFINITY;
        net.minecraft.util.hit.BlockHitResult hit = clash.world.raycast(new net.minecraft.world.RaycastContext(point,
                point.add(0.0D, -config.clashFloor, 0.0D), net.minecraft.world.RaycastContext.ShapeType.COLLIDER,
                net.minecraft.world.RaycastContext.FluidHandling.NONE, clash.members.get(0)));
        if (hit.getType() == net.minecraft.util.hit.HitResult.Type.MISS) return Double.NEGATIVE_INFINITY;
        return hit.isInsideBlock() ? point.y + 0.2D : hit.getPos().y + config.clashFloor;
    }

    /**
     * The wind off a clash: everything near any of its beams that is not in it is pushed away from the
     * beam, and projectiles near it are turned back off it.
     */
    private static void wind(Clash clash, Vec3d[] hands, Config config) {
        double reach = config.duelWindRange;
        Box around = new Box(clash.point, clash.point);
        for (Vec3d hand : hands) around = around.union(new Box(hand, hand));
        around = around.expand(reach);
        for (Entity entity : clash.world.getOtherEntities(null, around, entity -> !(entity instanceof LivingEntity living
                && clash.members.contains(living)) && !entity.isSpectator()
                && (entity instanceof LivingEntity || entity instanceof ProjectileEntity))) {
            Vec3d at = entity.getBoundingBox().getCenter();
            Vec3d nearest = null;
            double distance = Double.MAX_VALUE;
            for (Vec3d hand : hands) {
                Vec3d point = nearestOn(hand, clash.point, at);
                double d = point.distanceTo(at);
                if (d < distance) {
                    distance = d;
                    nearest = point;
                }
            }
            if (nearest == null || distance > reach) continue;
            Vec3d away = at.subtract(nearest);
            away = away.lengthSquared() < 1.0E-6D ? new Vec3d(0.0D, 1.0D, 0.0D) : away.normalize();
            if (entity instanceof ProjectileEntity projectile) {
                if (projectile instanceof EnergyBoltEntity) continue;
                Vec3d velocity = projectile.getVelocity();
                double into = velocity.dotProduct(away);
                if (into < 0.0D && distance < reach * 0.6D) {
                    projectile.setVelocity(velocity.subtract(away.multiply(2.0D * into)));
                    projectile.velocityModified = true;
                }
                continue;
            }
            double push = config.duelWindPush * (1.0D - distance / reach);
            entity.addVelocity(away.x * push, 0.04D + Math.max(0.0D, away.y) * push * 0.5D, away.z * push);
            entity.velocityModified = true;
        }
    }

    /** The point on the segment {@code a}-{@code b} nearest {@code p}. */
    private static Vec3d nearestOn(Vec3d a, Vec3d b, Vec3d p) {
        Vec3d along = b.subtract(a);
        double length = along.lengthSquared();
        if (length < 1.0E-9D) return a;
        double t = MathHelper.clamp(p.subtract(a).dotProduct(along) / length, 0.0D, 1.0D);
        return a.add(along.multiply(t));
    }

    /** How near the segments {@code a}-{@code b} and {@code c}-{@code d} come to each other. */
    private static double segmentDistance(Vec3d a, Vec3d b, Vec3d c, Vec3d d) {
        Vec3d u = b.subtract(a);
        Vec3d v = d.subtract(c);
        Vec3d w = a.subtract(c);
        double uu = u.dotProduct(u);
        double uv = u.dotProduct(v);
        double vv = v.dotProduct(v);
        double uw = u.dotProduct(w);
        double vw = v.dotProduct(w);
        double denominator = uu * vv - uv * uv;
        double s;
        double t;
        if (uu < 1.0E-9D && vv < 1.0E-9D) return a.distanceTo(c);
        if (uu < 1.0E-9D) {
            s = 0.0D;
            t = MathHelper.clamp(vw / vv, 0.0D, 1.0D);
        } else if (vv < 1.0E-9D) {
            t = 0.0D;
            s = MathHelper.clamp(-uw / uu, 0.0D, 1.0D);
        } else {
            s = denominator < 1.0E-9D ? 0.0D : MathHelper.clamp((uv * vw - vv * uw) / denominator, 0.0D, 1.0D);
            t = MathHelper.clamp((uv * s + vw) / vv, 0.0D, 1.0D);
            s = MathHelper.clamp((uv * t - uw) / uu, 0.0D, 1.0D);
        }
        return a.add(u.multiply(s)).distanceTo(c.add(v.multiply(t)));
    }

    /**
     * A strike in a clash, as the striker's own screen judged it (or an echo's dice): 0 perfect, 1 good, 2
     * just in time, 3 missed. It shoves the meeting point the way the striker looks (a miss jolts it back at
     * them), as far for a long clash as a short one; a moment before the next. With five in it, strikes only
     * feed the light.
     */
    static void strike(LivingEntity striker, int quality) {
        Caster caster = CASTERS.get(striker.getUuid());
        Clash clash = caster == null ? null : caster.clash;
        if (clash == null || clash.solo) return;
        Config config = config();
        int ready = clash.strikeReady.getOrDefault(striker.getUuid(), 0);
        if (now < ready) return;
        clash.strikeReady.put(striker.getUuid(), now + config.clashStrikeCooldownTicks);

        quality = MathHelper.clamp(quality, 0, 3);
        float push = quality == 0 ? config.clashHitPerfect : quality == 1 ? config.clashHitGood
                : quality == 2 ? config.clashHitOk : -config.clashHitMissRecoil;
        if (clash.overloadAt < 0) {
            float scale = MathHelper.clamp(clash.spacing / 10.0F, 0.6F, 2.0F) * fervour(clash, config);
            if (push > 0.0F) scale *= PowerStrength.of(striker);
            clash.velocity = clash.velocity.add(striker.getRotationVec(1.0F).multiply(push * scale));
            if (push > 0.0F) clash.lastStriker = striker;
        }
        byte kind = quality == 0 ? EVENT_STRIKE_GREEN : quality <= 2 ? EVENT_STRIKE_YELLOW : EVENT_STRIKE_RED;
        // A strike that landed is a hit like any other: the beam keeps the chain going.
        if (quality < 3 && striker instanceof ServerPlayerEntity player) link(player, caster, MOVE_BEAM, 0.0F);
        Palette palette = paletteOf(striker);
        event(striker, kind, clash.point, handOf(striker), clash.id, quality == 0 ? 1.0F : quality == 1 ? 0.6F : quality == 2 ? 0.3F : 0.0F,
                palette.primary(), palette.secondary());
        Vec3d at = clash.point;
        if (quality == 0) {
            sound(striker, clash.world, at, SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT, 1.2F, 1.4F);
            sound(striker, clash.world, at, SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, 1.0F, 0.8F);
            sound(striker, clash.world, at, SoundEvents.ENTITY_IRON_GOLEM_ATTACK, 0.9F, 0.6F);
        } else if (quality <= 2) {
            sound(striker, clash.world, at, SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, 1.0F, quality == 1 ? 1.2F : 0.9F);
            sound(striker, clash.world, at, SoundEvents.ENTITY_PLAYER_ATTACK_WEAK, 0.8F, 1.0F);
        } else {
            sound(striker, clash.world, at, SoundEvents.BLOCK_FIRE_EXTINGUISH, 0.8F, 0.8F);
            sound(striker, clash.world, at, SoundEvents.BLOCK_REDSTONE_TORCH_BURNOUT, 0.8F, 0.7F);
        }
    }

    /** Driven all the way in: the beam goes on into them ({@link #driveIn}), the last of the way, and they have lost. */
    private static void lose(Clash clash, LivingEntity loser, Config config) {
        if (clash.wardChannel != null) { DuskWardClash.cancel(clash); return; }
        driveIn(clash, loser, config.lossBeamTicks, config);
    }

    /**
     * {@code loser} out of a clash, let go of or lost: the winner's beam goes on into them over {@code ticks}
     * and lands as a clash lost ({@link #beamLands}). With two in it, the clash is kept for it, the loser out
     * and the winner's beam still out, its meeting point running on into them, so it is the very beam that
     * does it; with more, the clash goes on without them, and the winner's beam surges into them on its own
     * ({@link #lash}).
     */
    private static void driveIn(Clash clash, LivingEntity loser, int ticks, Config config) {
        // Already going on into someone: nothing else happens to it now.
        if (clash.finishing != null) return;
        Vec3d point = clash.point;
        float seconds = (now - clash.startedAt) / 20.0F;
        LivingEntity winner = winnerOver(clash, loser);
        float damage = beamDamage(winner, seconds, config);
        double knockback = Math.min(config.duelKnockbackMax, config.duelKnockback + config.duelKnockbackPerSecond * seconds);
        if (clash.members.size() == 2 && clash.overloadAt < 0 && winner != null) {
            clash.members.remove(loser);
            Caster caster = CASTERS.get(loser.getUuid());
            if (caster != null && caster.clash == clash) caster.clash = null;
            if (loser instanceof ServerPlayerEntity player) unslow(player, BEAM_SLOW);
            clash.finishing = loser;
            clash.finishFrom = point;
            clash.finishStart = now;
            clash.finishLands = now + Math.max(1, ticks);
            clash.finishDamage = damage;
            clash.finishKnockback = knockback;
            sound(clash.world, loser.getPos(), SoundEvents.ENTITY_WARDEN_SONIC_CHARGE, 1.2F, 1.6F);
            sound(clash.world, point, SoundEvents.ITEM_TRIDENT_RIPTIDE_3, 1.0F, 1.2F);
            sendClash(clash);
            return;
        }
        leave(clash, loser, true);
        lash(loser, winner, point, damage, knockback, ticks);
    }

    /**
     * A clash finishing: the meeting point runs on from where it was into whoever let go of it or lost it,
     * slowly and then all at once, the winner's beam after it; there it lands, and the clash is over. Either
     * of them gone first, it is over with nothing landing.
     */
    private static void finishing(Clash clash) {
        LivingEntity target = clash.finishing;
        LivingEntity winner = clash.members.isEmpty() ? null : clash.members.get(0);
        // Gone on past them (strikesPast): whoever let go no longer matters, only what it strikes behind them.
        boolean past = clash.finishAt != null;
        if (target == null || winner == null || winner.isRemoved() || !winner.isAlive()
                || (!past && (target.isRemoved() || !target.isAlive() || target.getWorld() != clash.world))) {
            endClash(clash);
            return;
        }
        LivingEntity on = past ? clash.finishOn : target;
        if (on != null && (on.isRemoved() || !on.isAlive() || on.getWorld() != clash.world)) on = null;
        Vec3d to = on != null ? on.getBoundingBox().getCenter() : clash.finishAt;
        float into = MathHelper.clamp((now - clash.finishStart) / (float) Math.max(1, clash.finishLands - clash.finishStart), 0.0F, 1.0F);
        clash.point = clash.finishFrom.lerp(to, into * into);
        clash.velocity = Vec3d.ZERO;
        if (now < clash.finishLands) return;
        Vec3d from = clash.finishFrom;
        if (past) {
            endClash(clash);
            if (on != null) beamLands(on, winner, from, clash.finishDamage, clash.finishKnockback);
            else struckPast(clash.world, winner, to, from);
            return;
        }
        if(clash.counterCaptain!=null && winner==clash.counterCaptain)
            parzival.cataclysm.character.build.power.illagerrts.raid.CaptainWinds.counterImpact(
                    clash.world,winner.getUuid(),target.getBoundingBox().getCenter());
        endClash(clash);
        beamLands(target, winner, from, clash.finishDamage, clash.finishKnockback);
    }

    /** A clash's beam's damage: as a clash lost after {@code seconds}, and harder by half of what the winner's chain adds. */
    private static float beamDamage(@Nullable LivingEntity winner, float seconds, Config config) {
        float damage = Math.min(config.duelLossDamageMax, config.duelLossDamage + config.duelLossDamagePerSecond * seconds);
        Caster winning = winner != null ? CASTERS.get(winner.getUuid()) : null;
        if (winning != null) damage *= 1.0F + config.clashComboShare * (chainMultiplier(winning, config) - 1.0F);
        if (winner != null) damage *= PowerStrength.of(winner);
        return damage;
    }

    /** Who wins over {@code loser}: whoever struck last, if they are still in it; else whoever is farthest. */
    @Nullable
    private static LivingEntity winnerOver(Clash clash, LivingEntity loser) {
        return clash.lastStriker != null && clash.lastStriker != loser && clash.members.contains(clash.lastStriker)
                ? clash.lastStriker : farthest(clash, loser);
    }

    /**
     * A clash's beam surging into {@code target} from {@code from} on its own, landing in {@code ticks}, as
     * a clash lost: for a clash of three or more that goes on without them. Everyone near sees it surge in.
     */
    private static void lash(LivingEntity target, @Nullable LivingEntity winner, Vec3d from, float damage, double knockback, int ticks) {
        if (!(target.getWorld() instanceof ServerWorld world)) return;
        Palette palette = winner != null ? paletteOf(winner) : DEFAULT_PALETTE;
        int delay = Math.max(1, ticks);
        LASHES.add(new Lash(target, winner, from, now, now + delay, damage, knockback, palette));
        eventFar(world, winner != null ? winner.getId() : -1, EVENT_LASH, from, from, target.getId(), delay,
                new int[] {palette.primary(), palette.secondary()}, 96.0D);
        sound(winner, world, target.getPos(), SoundEvents.ENTITY_WARDEN_SONIC_CHARGE, 1.2F, 1.4F + 4.0F / (delay + 6.0F));
        sound(winner, world, from, SoundEvents.ITEM_TRIDENT_RIPTIDE_3, 1.0F, 1.2F);
    }

    /** The beams on their way in: each lands when its time is up. */
    private static void lashes(Config config) {
        for (Iterator<Lash> it = LASHES.iterator(); it.hasNext(); ) {
            Lash lash = it.next();
            if (lash.target().isRemoved() || !lash.target().isAlive()) {
                it.remove();
                continue;
            }
            if (now < lash.lands()) continue;
            it.remove();
            beamLands(lash.target(), lash.winner(), lash.from(), lash.damage(), lash.knockback());
        }
    }

    /**
     * A clash's beam landing on {@code target}, from {@code from}: a clash lost. {@link #GRAND_DAMAGE},
     * armour taking its share; thrown back; burnt out; a burst of light on them, and a pillar if it killed.
     * An echo goes up in light. The winner's chain gains a link.
     */
    private static void beamLands(LivingEntity target, @Nullable LivingEntity winner, Vec3d from, float damage, double knockback) {
        Palette palette = winner != null ? paletteOf(winner) : DEFAULT_PALETTE;
        Vec3d centre = target.getBoundingBox().getCenter();
        event(target, EVENT_DUEL_LOST, centre, from, winner != null ? winner.getId() : -1, 1.0F, palette.primary(), palette.secondary());
        if (target.getWorld() instanceof ServerWorld world) lostSounds(winner, world, target.getPos(), 1.0F);
        if (winner instanceof ServerPlayerEntity player) {
            Caster winning = CASTERS.get(player.getUuid());
            if (winning != null) link(player, winning, MOVE_BEAM, damage);
        }
        if (SorceryEcho.isEcho(target)) {
            SorceryEcho.defeated(target, winner);
            return;
        }
        lashing = true;
        try {
            target.damage(damage(target.getWorld(), GRAND_DAMAGE, winner, winner), damage);
        } finally {
            lashing = false;
        }
        Vec3d away = target.getPos().subtract(from);
        if (away.horizontalLengthSquared() < 0.25D && winner != null) away = target.getPos().subtract(winner.getPos());
        away = horizontal(away);
        target.takeKnockback(knockback, -away.x, -away.z);
        target.velocityModified = true;
        if (target.isDead()) {
            event(target, EVENT_OBLITERATED, centre, from, winner != null ? winner.getId() : -1, 1.0F, palette.primary(), palette.secondary());
        }
        Caster caster = CASTERS.get(target.getUuid());
        if (target instanceof ServerPlayerEntity player && caster != null) burnOut(player, caster);
    }

    /** A clash breaking into someone. */
    private static void lostSounds(@Nullable LivingEntity whose, ServerWorld world, Vec3d at, float loud) {
        sound(whose, world, at, SorcerySounds.CLASH_LOST, 3.0F * loud, 1.0F);
        sound(whose, world, at, SoundEvents.ENTITY_GENERIC_EXPLODE, 1.2F * loud, 0.9F);
        sound(whose, world, at, SoundEvents.ENTITY_WARDEN_SONIC_BOOM, 1.0F * loud, 1.2F);
        sound(whose, world, at, SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, 0.6F * loud, 1.5F);
    }

    /** Whoever in the clash is farthest from {@code from}: who gets the credit when nobody struck last. */
    @Nullable
    private static LivingEntity farthest(Clash clash, LivingEntity from) {
        LivingEntity best = null;
        double distance = -1.0D;
        for (LivingEntity member : clash.members) {
            if (member == from) continue;
            double d = member.squaredDistanceTo(from);
            if (d > distance) {
                distance = d;
                best = member;
            }
        }
        return best;
    }

    /**
     * Five in one clash, and it has swelled long enough: it goes off. Everyone in it is thrown out of it,
     * hurt; everything else living around it takes less the farther off it is; the echoes go up in light.
     * The crystal that grew in its light as it swelled is the clients' ({@code SorceryCrystal}): it stays a
     * moment, pulsing, implodes and bursts, and magic rains down after. The ground is left be (2026-10-21:
     * "a custom crystal formation, without terrain damage, or flying blocks").
     */
    private static void blast(Clash clash, Config config) {
        Vec3d at = clash.point;
        ServerWorld world = clash.world;
        List<LivingEntity> members = new ArrayList<>(clash.members);
        int[] colours = palettes(members);
        LivingEntity cause = clash.overloadedBy != null ? clash.overloadedBy : members.isEmpty() ? null : members.get(0);
        endClash(clash);
        eventFar(world, cause != null ? cause.getId() : -1, EVENT_OVERLOAD_BLAST, at, at, clash.id, 1.0F, colours, 192.0D);
        if (FINALE) FINALES.add(new Finale(world, at, now));
        sound(world, at, SorcerySounds.OVERLOAD_BLAST, 10.0F, 1.0F);
        sound(world, at, SoundEvents.ENTITY_GENERIC_EXPLODE, 6.0F, 0.6F);
        sound(world, at, SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, 8.0F, 0.8F);
        sound(world, at, SoundEvents.ENTITY_WARDEN_SONIC_BOOM, 5.0F, 0.7F);

        double reach = config.clashOverloadRadius;
        for (LivingEntity entity : world.getEntitiesByClass(LivingEntity.class, new Box(at, at).expand(reach),
                entity -> entity.isAlive() && !entity.isSpectator())) {
            double distance = entity.getBoundingBox().getCenter().distanceTo(at);
            if (distance > reach) continue;
            float share = (float) Math.pow(1.0D - distance / reach, 0.8D);
            boolean member = members.contains(entity);
            Vec3d away = entity.getBoundingBox().getCenter().subtract(at);
            away = away.lengthSquared() < 1.0E-4D ? new Vec3d(1.0D, 0.0D, 0.0D) : away.normalize();
            if (SorceryEcho.isEcho(entity)) {
                SorceryEcho.defeated(entity, cause);
                continue;
            }
            float damage = member ? config.clashOverloadMemberDamage : Math.max(1.0F, config.clashOverloadDamage * share);
            entity.damage(damage(world, GRAND_DAMAGE, cause, cause), damage);
            double knock = config.clashOverloadKnockback * (member ? 1.0D : 0.3D + 0.7D * share);
            shove(entity, horizontal(away), knock, 0.5D + 0.4D * share);
            if (entity.isDead()) {
                event(entity, EVENT_OBLITERATED, entity.getBoundingBox().getCenter(), at, cause != null ? cause.getId() : -1, 1.0F, colours);
            }
        }
    }

    /**
     * The crystals after going off: while their overlays close in, every player within
     * {@code FINALE_PULL_RADIUS} drawn towards it, harder as they quicken (2026-10-21: "the players that are
     * near it are sucked in"), never nearer than {@code FINALE_CLOSEST}; at the burst, everyone near thrown
     * clear of it, unhurt (the blast before was what hurt).
     */
    private static void finales() {
        for (Iterator<Finale> it = FINALES.iterator(); it.hasNext(); ) {
            Finale finale = it.next();
            int converging = now - finale.start() - FINALE_GROW_TICKS;
            if (converging < 0) continue;
            Vec3d at = finale.at();
            if (converging >= FINALE_CONVERGE_TICKS + FINALE_IMPLODE_TICKS) {
                it.remove();
                for (LivingEntity entity : finale.world().getEntitiesByClass(LivingEntity.class, new Box(at, at).expand(FINALE_PULL_RADIUS),
                        entity -> entity.isAlive() && !entity.isSpectator())) {
                    Vec3d away = entity.getBoundingBox().getCenter().subtract(at);
                    double distance = away.length();
                    if (distance > FINALE_PULL_RADIUS) continue;
                    double share = 1.0D - distance / FINALE_PULL_RADIUS;
                    Vec3d flat = horizontal(away);
                    shove(entity, flat, 0.6D + 1.4D * share, 0.4D + 0.5D * share);
                }
                continue;
            }
            float t = MathHelper.clamp(converging / (float) FINALE_CONVERGE_TICKS, 0.0F, 1.0F);
            double speed = 0.06D + 0.55D * t * t;
            for (ServerPlayerEntity player : finale.world().getPlayers(player -> player.isAlive() && !player.isSpectator()
                    && player.getBoundingBox().getCenter().distanceTo(at) < FINALE_PULL_RADIUS)) {
                Vec3d to = at.subtract(player.getBoundingBox().getCenter());
                double distance = to.length();
                if (distance < FINALE_CLOSEST) continue;
                // Gentler at the edge of its reach; never faster than would carry them past where it lets go.
                double reach = 1.0D - distance / FINALE_PULL_RADIUS;
                double pull = Math.min(distance - FINALE_CLOSEST, speed * (0.4D + 0.6D * reach));
                Vec3d velocity = to.multiply(pull / distance);
                player.setVelocity(velocity.x, Math.max(player.getVelocity().y, velocity.y * 0.5D), velocity.z);
                player.velocityModified = true;
                player.fallDistance = 0.0F;
            }
        }
    }

    /** {@link #EVENT_FLAIR}, for a sorcerer's cast of a spell not their power's; nothing for anyone else. */
    public static void flair(ServerPlayerEntity player) {
        if (!player.hasStatusEffect(SorceryEffects.SORCERY)) return;
        Palette palette = paletteOf(player);
        event(player, EVENT_FLAIR, handOf(player), player.getRotationVec(1.0F), -1, 1.0F, palette.primary(), palette.secondary());
    }

    /**
     * About where the hand a beam or a blast leaves is, as the clash's physics has it: the server's, and the
     * client's when it wants the same (the tug's arrow, how near the point is).
     */
    public static Vec3d handOf(LivingEntity entity) {
        return entity.getEyePos().add(entity.getRotationVec(1.0F).multiply(0.6D)).add(0.0D, -0.28D, 0.0D);
    }

    /** Level, and of length one; straight along x if it was straight up or down. */
    private static Vec3d horizontal(Vec3d direction) {
        Vec3d flat = new Vec3d(direction.x, 0.0D, direction.z);
        return flat.lengthSquared() < 1.0E-6D ? new Vec3d(1.0D, 0.0D, 0.0D) : flat.normalize();
    }

    /** Thrown along {@code direction} at {@code strength}, and up by {@code up}, now. */
    private static void shove(LivingEntity entity, Vec3d direction, double strength, double up) {
        entity.setVelocity(direction.x * strength, up, direction.z * strength);
        entity.velocityModified = true;
    }

    // -------------------------------------------------------------------------
    // The stun and the hold
    // -------------------------------------------------------------------------

    /**
     * How a stun holds whoever it paralyses, its effect's amplifier (so a player's own client, which moves them, knows
     * too): held still where it caught them ({@link #heldStill}); sliding away over ice, the riposte's (2026-12-13); or,
     * caught flying, plummeting to the ground ({@link #plummet}).
     */
    public static final int STUN_HOLD = 0;
    public static final int STUN_SLIDE = 1;
    public static final int STUN_PLUMMET = 2;

    /**
     * Paralysed by a stun blast: for {@code stunTicks}, no walking, jumping or looking, held still where it was
     * struck, in the air too ({@link #heldStill}), frozen as it was struck, limbs and all (the limbs are each client's).
     * Caught flying, it plummets instead ({@link #flier}, 2026-12-13).
     */
    static void stun(LivingEntity target, @Nullable Entity by, Vec3d direction) {
        stun(target, by, direction, config().stunTicks);
    }

    /** As {@link #stun(LivingEntity, Entity, Vec3d)}, for {@code ticks}: a spun stun blast holds them longer. */
    static void stun(LivingEntity target, @Nullable Entity by, Vec3d direction, int ticks) {
        stun(target, by, direction, ticks, STUN_HOLD);
    }

    /**
     * As {@link #stun(LivingEntity, Entity, Vec3d, int)}, held {@code how} ({@link #STUN_HOLD}, {@link #STUN_SLIDE}).
     * Caught flying, or still plummeting from a stun before, it plummets whatever was asked. A stun on a stun lasts as
     * long as the longer of the two.
     */
    static void stun(LivingEntity target, @Nullable Entity by, Vec3d direction, int ticks, int how) {
        StatusEffectInstance had = target.getStatusEffect(SorceryEffects.STUNNED);
        boolean stillFalling = had != null && had.getAmplifier() == STUN_PLUMMET && !target.isOnGround();
        boolean plummets = stillFalling || flier(target);
        int lasts = had != null ? Math.max(ticks, had.getDuration()) : ticks;
        if (plummets) grounded(target);
        // Set outright, not added: added, a stun of another kind than the one it has would wait behind it.
        target.setStatusEffect(new StatusEffectInstance(SorceryEffects.STUNNED, lasts, plummets ? STUN_PLUMMET : how,
                false, false, true), by);
        ticks = lasts;
        if (!(target instanceof ServerPlayerEntity)) {
            STUNS.put(target.getUuid(), new Stun(target, target.getYaw(), target.getPitch(), target.getHeadYaw(), target.getBodyYaw()));
        }
        LivingEntity stunner = by instanceof LivingEntity living ? living : null;
        if (stunner != null) {
            STUNNED_BY.put(target.getUuid(), new Stunner(target, stunner));
        } else {
            STUNNED_BY.remove(target.getUuid());
        }
        Palette palette = stunner != null ? paletteOf(stunner) : DEFAULT_PALETTE;
        event(target, EVENT_STUNNED, target.getBoundingBox().getCenter(), direction, by != null ? by.getId() : -1, ticks,
                palette.primary(), palette.secondary());
        ServerWorld world = (ServerWorld) target.getWorld();
        Vec3d at = target.getPos();
        sound(stunner, world, at, SoundEvents.ENTITY_PLAYER_HURT_FREEZE, 1.0F, 1.3F);
        sound(stunner, world, at, SoundEvents.BLOCK_GLASS_BREAK, 0.7F, 1.7F);
        sound(stunner, world, at, SoundEvents.ENTITY_GUARDIAN_ATTACK, 0.4F, 2.0F);
        if (plummets) {
            Plummet plummet = PLUMMETS.get(target.getUuid());
            if (plummet == null) {
                PLUMMETS.put(target.getUuid(), new Plummet(target, stunner, now));
                // Knocked out of the air: the rush of it.
                sound(stunner, world, at, SoundEvents.ENTITY_PHANTOM_SWOOP, 1.6F, 0.6F);
                sound(stunner, world, at, SoundEvents.ENTITY_ENDER_DRAGON_FLAP, 1.2F, 1.4F);
            } else {
                plummet.by = stunner;
                plummet.falling = now;
            }
            event(target, EVENT_PLUMMET, target.getBoundingBox().getCenter(), direction, by != null ? by.getId() : -1, ticks,
                    palette.primary(), palette.secondary());
        }
    }

    /**
     * Whether {@code entity} is flying as a stun catches it, and so plummets: a player gliding on an elytra or flying,
     * and a mob that flies (ghasts, phantoms, bats, bees, parrots, allays, blazes, the wither, anything that steers
     * itself through the air like them), off the ground. Not something launched up into the air (it is held there for
     * the next blow), nor a vex, which goes through walls, nor the dragon, which moves itself.
     */
    private static boolean flier(LivingEntity entity) {
        if (entity.isOnGround() || entity.isTouchingWater() || entity.isInLava() || entity.hasVehicle() || entity.noClip) {
            return false;
        }
        if (entity instanceof PlayerEntity player) return player.isFallFlying() || player.getAbilities().flying;
        if (entity instanceof EnderDragonEntity) return false;
        if (entity instanceof FlyingEntity || entity instanceof BatEntity || entity instanceof BlazeEntity) return true;
        return entity instanceof MobEntity mob
                && (mob.getMoveControl() instanceof FlightMoveControl || mob.getNavigation() instanceof BirdNavigation);
    }

    /** Knocked out of the air: an elytra folded, a player's flying stopped. Pressing jump once the stun is over opens it again. */
    private static void grounded(LivingEntity target) {
        if (!(target instanceof ServerPlayerEntity player)) return;
        if (player.isFallFlying()) player.stopFallFlying();
        if (player.getAbilities().flying) {
            player.getAbilities().flying = false;
            player.sendAbilitiesUpdate();
        }
    }

    /**
     * Fliers falling: thrown at the ground by whoever stunned them, as far as {@code Kinetics} is concerned, so the
     * ground hurts as a wall does, dents, and links their chain ({@link #crashed}); the fall itself counted as nothing.
     * Forgotten a moment after they stop falling.
     */
    private static void plummets() {
        for (Iterator<Plummet> it = PLUMMETS.values().iterator(); it.hasNext(); ) {
            Plummet plummet = it.next();
            LivingEntity victim = plummet.victim;
            if (victim.isRemoved() || !victim.isAlive()) {
                it.remove();
                continue;
            }
            if (plummeting(victim) && !victim.isOnGround()) {
                plummet.falling = now;
                parzival.cataclysm.combat.kinetic.Kinetics.launched(victim, plummet.by, true);
                victim.fallDistance = 0.0F;
            } else if (now - plummet.falling > PLUMMET_GRACE_TICKS) {
                it.remove();
            }
        }
    }

    /**
     * A plummeting flier struck the ground or a wall at {@code speed}, at {@code at}, on a face looking along {@code
     * normal} ({@code Kinetics} has hurt it, shattered its stun and dented what it struck): the crash, seen and heard
     * by everyone near, and felt by the one who fell and whoever stunned them most of all.
     */
    public static void crashed(LivingEntity victim, @Nullable Entity by, double speed, Vec3d normal, Vec3d at) {
        if (!(victim.getWorld() instanceof ServerWorld world)) return;
        Plummet plummet = PLUMMETS.get(victim.getUuid());
        if (plummet != null) plummet.falling = now;
        LivingEntity stunner = by instanceof LivingEntity living ? living : plummet != null ? plummet.by : null;
        Palette palette = stunner != null ? paletteOf(stunner) : DEFAULT_PALETTE;
        Vec3d where = normal.y > 0.5D ? victim.getPos() : at;
        event(victim, EVENT_CRASH, where, normal, stunner != null ? stunner.getId() : -1, (float) speed,
                palette.primary(), palette.secondary());
        float heavy = (float) MathHelper.clamp(speed / Math.max(0.1D, config().plummetMaxSpeed), 0.3D, 1.0D);
        sound(stunner, world, where, SoundEvents.ENTITY_GENERIC_EXPLODE, 1.0F + heavy, 0.8F - 0.2F * heavy);
        sound(stunner, world, where, SoundEvents.BLOCK_ANVIL_LAND, 0.5F + 0.4F * heavy, 0.5F);
        sound(stunner, world, where, SorcerySounds.IMPACT, 1.2F + heavy, 0.7F);
    }

    /** Mobs a stun blast paralysed stay turned as they were struck, and go nowhere of their own accord. */
    private static void stuns() {
        STUNNED_BY.values().removeIf(stunner -> stunner.victim().isRemoved() || !stunner.victim().isAlive()
                || !stunned(stunner.victim()));
        for (Iterator<Stun> it = STUNS.values().iterator(); it.hasNext(); ) {
            Stun stun = it.next();
            LivingEntity entity = stun.entity();
            if (entity.isRemoved() || !entity.isAlive() || !stunned(entity)) {
                it.remove();
                continue;
            }
            entity.setYaw(stun.yaw());
            entity.setPitch(stun.pitch());
            entity.setHeadYaw(stun.headYaw());
            entity.setBodyYaw(stun.bodyYaw());
            entity.prevYaw = stun.yaw();
            entity.prevPitch = stun.pitch();
            if (entity instanceof MobEntity mob) mob.getNavigation().stop();
        }
    }

    /** Shared rooted hold for a physical wall impact; same movement rules and jump escape as parries. */
    public static void holdFromImpact(LivingEntity target, ServerPlayerEntity by, int ticks) {
        if(!target.getWorld().isClient)hold(target,by,Math.max(1,Math.min(ticks,100)));
    }

    /**
     * Held by a parry: rooted where they stand for up to {@code ticks}, free to look round and to fight
     * back, unable to move; five jumps break it.
     */
    private static void hold(LivingEntity target, ServerPlayerEntity by, int ticks) {
        hold(target, by, ticks, paletteOf(by));
    }

    private static void hold(LivingEntity target, ServerPlayerEntity by, int ticks, Palette palette) {
        target.addStatusEffect(new StatusEffectInstance(SorceryEffects.HELD, ticks, 0, false, false, true));
        int jumps = target instanceof ServerPlayerEntity player ? jumps(player) : 0;
        HOLDS.put(target.getUuid(), new Hold(target, now + ticks, jumps));
        event(target, EVENT_HELD, target.getBoundingBox().getCenter(), handOf(by), by.getId(), ticks,
                palette.primary(), palette.secondary());
        play(by, target, SoundEvents.BLOCK_CHAIN_PLACE, 1.0F, 0.8F);
        play(by, target, SoundEvents.BLOCK_RESPAWN_ANCHOR_SET_SPAWN, 0.6F, 1.6F);
    }

    private static void holds(Config config) {
        for (Iterator<Hold> it = HOLDS.values().iterator(); it.hasNext(); ) {
            Hold hold = it.next();
            LivingEntity entity = hold.entity();
            if (entity.isRemoved() || !entity.isAlive() || now > hold.until()
                    || !entity.hasStatusEffect(SorceryEffects.HELD)) {
                it.remove();
                continue;
            }
            if (entity instanceof ServerPlayerEntity player && jumps(player) - hold.jumpsAtStart() >= config.holdJumpsToEscape) {
                // Jumped free.
                player.removeStatusEffect(SorceryEffects.HELD);
                event(player, EVENT_RELEASED);
                play(player, SoundEvents.BLOCK_CHAIN_BREAK, 1.0F, 1.0F);
                play(player, SoundEvents.ITEM_SHIELD_BREAK, 0.6F, 1.4F);
                it.remove();
                continue;
            }
            if (!(entity instanceof ServerPlayerEntity)) {
                Vec3d velocity = entity.getVelocity();
                entity.setVelocity(0.0D, Math.min(0.0D, velocity.y), 0.0D);
                if (entity instanceof MobEntity mob) mob.getNavigation().stop();
            }
        }
    }

    /** Let go of a hold, answered or not. */
    private static void release(LivingEntity target) {
        HOLDS.remove(target.getUuid());
        target.removeStatusEffect(SorceryEffects.HELD);
    }

    private static int jumps(ServerPlayerEntity player) {
        return player.getStatHandler().getStat(Stats.CUSTOM.getOrCreateStat(Stats.JUMP));
    }

    /**
     * Shoves owed, now that the hits that earned them are done with their speed. One whose moment has not
     * come holds them still where they were struck: the hit's pause.
     */
    private static void pushes() {
        for (Iterator<Push> it = PUSHES.iterator(); it.hasNext(); ) {
            Push push = it.next();
            LivingEntity entity = push.entity();
            if (entity.isRemoved() || !entity.isAlive()) {
                it.remove();
                continue;
            }
            if (now < push.at()) {
                entity.setVelocity(Vec3d.ZERO);
                entity.velocityModified = true;
                continue;
            }
            it.remove();
            // Thrown: a wall soon after hurts (Kinetics), credited to whoever struck them.
            parzival.cataclysm.combat.kinetic.Kinetics.launched(entity, entity.getAttacker(), false);
            if (push.lift()) {
                Vec3d velocity = entity.getVelocity();
                entity.setVelocity(velocity.x * 0.5D + push.velocity().x, Math.max(velocity.y, push.velocity().y),
                        velocity.z * 0.5D + push.velocity().z);
            } else {
                entity.setVelocity(push.velocity());
            }
            entity.velocityModified = true;
        }
    }

    // -------------------------------------------------------------------------
    // The parry's answer
    // -------------------------------------------------------------------------

    /**
     * A melee hit parried: the attacker and the parrier both locked in place for {@code riposteTicks}, for
     * the parrier to answer.
     */
    private static void beginRiposte(ServerPlayerEntity player, Caster caster, LivingEntity attacker, Config config) {
        caster.riposte = attacker;
        caster.riposteUntil = now + config.riposteTicks;
        hold(attacker, player, config.riposteTicks + 2);
        slow(player, RIPOSTE_ROOT, 1.0F);
    }

    /** Each tick of an answer owed: gone, escaped, or left too long, when both are thrown apart. */
    private static void riposte(ServerPlayerEntity player, Caster caster, Config config) {
        LivingEntity target = caster.riposte;
        if (target == null) return;
        if (!target.isAlive() || target.isRemoved() || target.getWorld() != player.getWorld()
                || !HOLDS.containsKey(target.getUuid())) {
            endRiposte(player, caster);
            return;
        }
        if (now < caster.riposteUntil) return;

        // Unanswered: both thrown apart, and on with the fight.
        Vec3d between = player.getBoundingBox().getCenter().lerp(target.getBoundingBox().getCenter(), 0.5D);
        Vec3d away = horizontal(target.getPos().subtract(player.getPos()));
        release(target);
        if (caster.holding) fizzle(player);
        caster.holding = false;
        caster.charge = 0.0F;
        caster.chargeTarget = 0.0F;
        shove(target, away, config.riposteFailPush, 0.25D);
        shove(player, away.negate(), config.riposteFailPush * 0.8D, 0.2D);
        Palette palette = paletteOf(player);
        event(player, EVENT_RIPOSTE_FAILED, between, away, target.getId(), 1.0F, palette.primary(), palette.secondary());
        play(player, SoundEvents.ITEM_SHIELD_BLOCK, 1.0F, 0.7F);
        play(player, SoundEvents.BLOCK_AMETHYST_BLOCK_BREAK, 1.0F, 1.1F);
        play(player, SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1.0F, 0.8F);
        endRiposte(player, caster);
    }

    /**
     * The parry answered, at point blank, one press: X a blast punched into them (hurt, and thrown far
     * back), Z a stun blast (paralysed, and thrown back as the chain's kickback throws, once the hit's pause is over,
     * sliding a long way over ground gone to ice: 2026-12-13, "make it the combo pus hback, so they slide a long way").
     */
    private static void punch(ServerPlayerEntity player, Caster caster, boolean stun) {
        Config config = config();
        LivingEntity target = caster.riposte;
        if (target == null) return;
        if (!spend(player, caster, stun ? config.stunCost : config.chargedBlastCost)) {
            fizzle(player);
            endRiposte(player, caster);
            return;
        }
        release(target);
        Vec3d away = horizontal(target.getPos().subtract(player.getPos()));
        Palette palette = paletteOf(player);
        player.swingHand(Hand.MAIN_HAND, true);
        caster.doing = MOVE_COUNTER;
        if (stun) {
            target.damage(damage(player.getWorld(), DAMAGE, player, player), config.riposteStunDamage);
            stun(target, player, away, config.stunTicks, STUN_SLIDE);
            shove(target, new Vec3d(away.x * config.riposteStunKnockback, 0.25D, away.z * config.riposteStunKnockback), 0);
            event(target, EVENT_RIPOSTE_STUN, target.getBoundingBox().getCenter(), handOf(player), player.getId(), 1.0F,
                    palette.primary(), palette.secondary());
            play(player, target, SorcerySounds.RIPOSTE, 1.4F, 1.4F);
            play(player, target, SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT, 1.2F, 1.6F);
            play(player, target, SoundEvents.ENTITY_SHULKER_SHOOT, 1.0F, 1.2F);
            caster.stunReadyAt = waitFor(caster, WAIT_STUN, config.stunCooldownTicks, config);
        } else {
            target.damage(damage(player.getWorld(), DAMAGE, player, player), config.riposteDamage);
            shove(target, away, config.riposteKnockback, 0.55D);
            event(target, EVENT_RIPOSTE, target.getBoundingBox().getCenter(), handOf(player), player.getId(), 1.0F,
                    palette.primary(), palette.secondary());
            play(player, target, SorcerySounds.RIPOSTE, 2.0F, 0.95F);
            play(player, target, SoundEvents.ENTITY_IRON_GOLEM_ATTACK, 1.0F, 0.8F);
            play(player, target, SoundEvents.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 1.2F, 0.8F);
            play(player, target, SoundEvents.ENTITY_GENERIC_EXPLODE, 0.8F, 1.4F);
            boltWait(player, caster, boltWaitTicks(caster, config));
        }
        caster.doing = -1;
        shove(player, away.negate(), 0.4D, 0.1D);
        endRiposte(player, caster);
    }

    private static void endRiposte(ServerPlayerEntity player, Caster caster) {
        caster.riposte = null;
        caster.riposteUntil = -1;
        unslow(player, RIPOSTE_ROOT);
    }

    // -------------------------------------------------------------------------
    // The bubble
    // -------------------------------------------------------------------------

    private static float bubbleRadius(Caster caster, Config config) {
        if (caster.bubbleRadius < 0.0F) caster.bubbleRadius = config.bubbleRadius;
        return caster.bubbleRadius;
    }

    private static Vec3d centreOf(LivingEntity entity) {
        return entity.getBoundingBox().getCenter();
    }

    private static void raiseBubble(ServerPlayerEntity player, Caster caster, Config config) {
        caster.bubble = true;
        caster.lastPos = player.getPos();
        caster.resizeUntil = -1;
        slow(player, BUBBLE_SLOW, config.bubbleSlow);
        // Whoever is inside as it goes up comes along.
        float radius = bubbleRadius(caster, config);
        Vec3d centre = centreOf(player);
        caster.guests.clear();
        for (LivingEntity inside : player.getWorld().getEntitiesByClass(LivingEntity.class,
                new Box(centre, centre).expand(radius), entity -> entity != player && !entity.isSpectator()
                        && entity.getBoundingBox().getCenter().distanceTo(centre) < radius && !opponent(player, entity))) {
            caster.guests.add(inside);
            GUEST_OF.put(inside.getUuid(), player.getUuid());
        }
        play(player, SoundEvents.BLOCK_BEACON_ACTIVATE, 0.6F, 1.9F);
        play(player, SoundEvents.BLOCK_AMETHYST_CLUSTER_PLACE, 1.0F, 1.2F);
    }

    /**
     * The bubble each tick: impenetrable. Whoever is inside moves with it and stays in; whoever is outside
     * stays out. While it changes size, only hostile mobs are held: anyone else may come or go, and who is
     * inside when it settles is who it carries. Nothing is ever moved through a block to do it: what a
     * wall stops is let go of once it is well outside.
     */
    private static void keepBubble(ServerPlayerEntity player, Caster caster, Config config) {
        float radius = bubbleRadius(caster, config);
        Vec3d centre = centreOf(player);
        boolean resizing = now < caster.resizeUntil;
        Vec3d moved = caster.lastPos == null ? Vec3d.ZERO : player.getPos().subtract(caster.lastPos);
        caster.lastPos = player.getPos();
        // A teleport is not walking: nobody is dragged across the world after it.
        if (moved.lengthSquared() > 4.0D) moved = Vec3d.ZERO;

        if (caster.resizeUntil >= 0 && now == caster.resizeUntil) {
            // Settled: who it carries now.
            for (LivingEntity guest : caster.guests) GUEST_OF.remove(guest.getUuid());
            caster.guests.clear();
            for (LivingEntity inside : player.getWorld().getEntitiesByClass(LivingEntity.class,
                    new Box(centre, centre).expand(radius), entity -> entity != player && !entity.isSpectator()
                            && entity.getBoundingBox().getCenter().distanceTo(centre) < radius && !opponent(player, entity))) {
                caster.guests.add(inside);
                GUEST_OF.put(inside.getUuid(), player.getUuid());
            }
        }

        // Those inside: carried along, and kept in.
        for (Iterator<LivingEntity> it = caster.guests.iterator(); it.hasNext(); ) {
            LivingEntity guest = it.next();
            Vec3d offset = guest.getBoundingBox().getCenter().subtract(centre);
            if (guest.isRemoved() || !guest.isAlive() || guest.getWorld() != player.getWorld()
                    || offset.length() > radius + 1.5D) {
                GUEST_OF.remove(guest.getUuid());
                it.remove();
                continue;
            }
            if (resizing && !(guest instanceof Monster)) continue;
            if (moved.lengthSquared() > 1.0E-8D) move(guest, moved, true);
            offset = guest.getBoundingBox().getCenter().subtract(centre);
            double limit = Math.max(0.2D, radius - guest.getWidth() * 0.5D - 0.1D);
            double distance = offset.length();
            if (distance > limit) {
                Vec3d inward = offset.multiply((limit - distance) / Math.max(1.0E-4D, distance));
                move(guest, inward, false);
            }
        }

        // Everyone else: kept out.
        for (LivingEntity outsider : player.getWorld().getEntitiesByClass(LivingEntity.class,
                new Box(centre, centre).expand(radius + 2.0D), entity -> entity != player && !entity.isSpectator()
                        && !caster.guests.contains(entity))) {
            if (resizing && !(outsider instanceof Monster)) continue;
            Vec3d offset = outsider.getBoundingBox().getCenter().subtract(centre);
            double distance = offset.length();
            double limit = radius + outsider.getWidth() * 0.5D + 0.1D;
            if (distance >= limit) continue;
            Vec3d outward = distance < 1.0E-4D ? new Vec3d(1.0D, 0.0D, 0.0D) : offset.multiply(1.0D / distance);
            move(outsider, outward.multiply(limit - distance), false);
            // Caught well inside (an opponent as it went up): thrown out at once, not edged out.
            boolean deep = distance < limit - 0.8D;
            double shove = deep ? 0.6D : 0.15D;
            outsider.addVelocity(outward.x * shove, deep ? 0.2D : 0.0D, outward.z * shove);
            outsider.velocityModified = true;
        }

        // A mob after someone in it, pressed up against it, strikes the bubble instead: out of reach of
        // anyone inside a big one, it would otherwise never land a blow at all.
        for (MobEntity mob : player.getWorld().getEntitiesByClass(MobEntity.class,
                new Box(centre, centre).expand(radius + 2.5D), mob -> mob.isAlive() && !caster.guests.contains(mob))) {
            LivingEntity target = mob.getTarget();
            if (target == null || (target != player && !caster.guests.contains(target))) continue;
            if (mob instanceof RangedAttackMob || mob instanceof CreeperEntity) continue;
            EntityAttributeInstance attack = mob.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE);
            if (attack == null || attack.getValue() <= 0.0D) continue;
            double reach = mob.getWidth() * 0.5D + 1.2D;
            if (mob.getBoundingBox().getCenter().distanceTo(centre) > radius + reach) continue;
            Integer ready = SHELL_STRIKES.get(mob.getUuid());
            if (ready != null && now < ready) continue;
            SHELL_STRIKES.put(mob.getUuid(), now + 20);
            mob.swingHand(Hand.MAIN_HAND);
            mob.getLookControl().lookAt(centre.x, centre.y, centre.z);
            if (!strikeShell(player, caster, mob, (float) attack.getValue(), config)) return;
        }
    }

    /** When each mob striking a bubble may strike it again. */
    private static final Map<UUID, Integer> SHELL_STRIKES = new HashMap<>();

    /**
     * Whether {@code entity} is someone a bubble going up should not take in: a hostile mob, a mob after
     * {@code holder}, or anyone fighting them (either struck the other in the last five seconds). They are
     * kept out with everyone else outside, and thrown clear if it went up round them.
     */
    private static boolean opponent(ServerPlayerEntity holder, LivingEntity entity) {
        if (entity instanceof Monster) return true;
        if (entity instanceof MobEntity mob && mob.getTarget() == holder) return true;
        return holder.getAttacker() == entity || holder.getAttacking() == entity
                || entity.getAttacker() == holder || entity.getAttacking() == holder;
    }

    /**
     * {@link #BUBBLE_STRIKE}: {@code attacker}'s left-click met {@code holderId}'s bubble. The hit as a
     * swing of theirs would land (their attack damage, by how charged the swing was), on the bubble; only
     * from outside it, and only within reach of its surface.
     */
    private static void struckBubble(ServerPlayerEntity attacker, int holderId) {
        if (!(attacker.getWorld().getEntityById(holderId) instanceof ServerPlayerEntity holder) || holder == attacker) return;
        Caster caster = CASTERS.get(holder.getUuid());
        if (caster == null || !caster.bubble || caster.guests.contains(attacker) || attacker.isSpectator() || !attacker.isAlive()) return;
        Config config = config();
        Vec3d centre = centreOf(holder);
        double radius = bubbleRadius(caster, config);
        double fromShell = attacker.getEyePos().distanceTo(centre) - radius;
        if (fromShell < -0.2D || fromShell > (attacker.isCreative() ? 6.0D : 4.0D)) return;
        float charged = attacker.getAttackCooldownProgress(0.5F);
        float damage = (float) attacker.getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * (0.2F + charged * charged * 0.8F);
        attacker.resetLastAttackedTicks();
        attacker.onAttacking(holder);
        strikeShell(holder, caster, attacker, damage, config);
    }

    /** {@code by} struck the bubble round {@code holder} for {@code damage}, from outside; false if that broke it. */
    private static boolean strikeShell(ServerPlayerEntity holder, Caster caster, LivingEntity by, float damage, Config config) {
        Vec3d centre = centreOf(holder);
        Vec3d toward = by.getBoundingBox().getCenter().subtract(centre);
        Vec3d at = centre.add(toward.lengthSquared() < 1.0E-6D ? Vec3d.ZERO : toward.normalize().multiply(bubbleRadius(caster, config)));
        Combo.keepGoing(by);
        event(holder, EVENT_SHIELD_HIT, at);
        play(holder, SoundEvents.BLOCK_AMETHYST_BLOCK_HIT, 1.0F, 1.0F);
        if (!spend(holder, caster, damage * config.bubbleCostPerDamage) || !wear(holder, caster, damage)) {
            if (caster.bubble) stopBubble(holder, caster, true);
            return false;
        }
        return true;
    }

    /**
     * Moves an entity by {@code by}: a mob as it would move itself, stopped by blocks (setting its position
     * outright pushed mobs into walls, where they suffocated); a player, whose own client moves them, by a
     * velocity the client is told of. Carried ({@code carry}), a player goes the way the bubble went this
     * tick, their own falling kept (adding it to what they had would build up, friction or not); pushed,
     * they are given a shove towards where they should be.
     */
    private static void move(LivingEntity entity, Vec3d by, boolean carry) {
        if (entity instanceof ServerPlayerEntity player) {
            Vec3d velocity = player.getVelocity();
            player.setVelocity(carry ? new Vec3d(by.x, velocity.y, by.z) : velocity.add(by.multiply(0.6D)));
            player.velocityModified = true;
        } else {
            entity.move(MovementType.SELF, by);
        }
    }

    /**
     * Projectiles flying into a bubble from outside are turned back off its surface; its own go out freely,
     * as do those of anyone inside, and anything already inside it.
     */
    private static void turnProjectiles(ServerPlayerEntity player, Caster caster, Config config) {
        Vec3d centre = centreOf(player);
        double radius = bubbleRadius(caster, config);
        Box around = new Box(centre, centre).expand(radius + 2.0D);
        for (ProjectileEntity projectile : player.getWorld().getEntitiesByClass(ProjectileEntity.class, around,
                projectile -> projectile.getOwner() != player && !caster.guests.contains(projectile.getOwner()))) {
            Vec3d from = projectile.getPos().subtract(centre);
            double distance = from.length();
            Vec3d velocity = projectile.getVelocity();
            if (distance > radius + 0.6D || distance < radius - 0.4D || velocity.dotProduct(from) >= 0.0D) continue;

            Vec3d struck = projectile.getPos();
            Vec3d normal = from.multiply(1.0D / distance);
            Vec3d turned = velocity.subtract(normal.multiply(2.0D * velocity.dotProduct(normal)));
            projectile.setVelocity(turned);
            projectile.setPosition(centre.add(normal.multiply(radius + 0.65D)));
            projectile.velocityModified = true;
            float wear = projectile instanceof EnergyBoltEntity bolt ? bolt.damage() : config.bubbleProjectileDamage;
            // Turned back off it: the thrower's chain is kept going, as for any hit on a shield.
            Combo.keepGoing(projectile.getOwner());
            if (projectile instanceof EnergyBoltEntity bolt) bolt.deflectedBy(player, paletteOf(player));
            event(player, EVENT_SHIELD_HIT, struck);
            play(player, SoundEvents.BLOCK_AMETHYST_BLOCK_HIT, 1.0F, 1.4F);
            if (!spend(player, caster, config.bubbleProjectileCost) || !wear(player, caster, wear)) {
                if (caster.bubble) stopBubble(player, caster, true);
                return;
            }
        }
    }

    /**
     * Z held inside the bubble: everything poured into it. Two streams of power from the raised hands into
     * its inside, for as long as Z is held, mending it and on past whole to {@code bubbleOvercharge} times
     * as strong, draining experience fast (half as much again past whole) and all but rooting the caster.
     * An emergency: it strains, shakes (on the caster's own client) and sings. Overcharge drains back to
     * whole once Z is let go.
     */
    private static void mend(ServerPlayerEntity player, Caster caster, Config config) {
        float whole = config.bubbleHealth;
        float most = whole * config.bubbleOvercharge;
        if (!caster.zHeld) {
            if (caster.mending) endMending(player, caster);
            if (caster.bubbleHealth > whole) {
                caster.bubbleHealth = Math.max(whole, caster.bubbleHealth - config.overchargeDrainPerSecond / 20.0F);
            }
            return;
        }
        float heal = Math.min(config.mendPerSecond / 20.0F, Math.max(0.0F, most - caster.bubbleHealth));
        if (heal > 0.0F) {
            float cost = heal * config.mendCostPerHealth * (caster.bubbleHealth >= whole ? 1.5F : 1.0F);
            if (!spend(player, caster, cost)) {
                endMending(player, caster);
                caster.zHeld = false;
                return;
            }
        }
        if (!caster.mending) {
            play(player, SoundEvents.BLOCK_CONDUIT_ACTIVATE, 1.0F, 1.3F);
            play(player, SoundEvents.BLOCK_BEACON_ACTIVATE, 0.8F, 1.6F);
            play(player, SoundEvents.ENTITY_ILLUSIONER_PREPARE_MIRROR, 0.8F, 1.4F);
            slow(player, MEND_SLOW, config.mendSlow);
        }
        caster.mending = true;
        boolean wasWhole = caster.bubbleHealth >= whole;
        caster.bubbleHealth = Math.min(most, caster.bubbleHealth + heal);
        float strength = caster.bubbleHealth / Math.max(1.0F, whole);
        if (!wasWhole && caster.bubbleHealth >= whole) {
            // Whole, and on past it.
            play(player, SoundEvents.BLOCK_RESPAWN_ANCHOR_CHARGE, 1.0F, 1.4F);
            play(player, SoundEvents.BLOCK_BEACON_POWER_SELECT, 0.8F, 1.8F);
        }
        int age = now;
        if (age % 3 == 0) play(player, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 0.7F, Math.min(2.0F, 0.8F + 0.6F * strength));
        if (age % 7 == 0) play(player, SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, 0.8F, Math.min(2.0F, 0.9F + 0.4F * strength));
        if (age % 10 == 0) play(player, SoundEvents.BLOCK_BEACON_AMBIENT, 1.0F, Math.min(2.0F, 1.2F + 0.4F * strength));
        if (age % 14 == 0) play(player, SoundEvents.ENTITY_WARDEN_HEARTBEAT, 1.0F, 1.5F);
        if (heal <= 0.0F && age % 20 == 0) play(player, SoundEvents.BLOCK_RESPAWN_ANCHOR_SET_SPAWN, 0.6F, 1.8F);
    }

    private static void endMending(ServerPlayerEntity player, Caster caster) {
        caster.mending = false;
        unslow(player, MEND_SLOW);
        play(player, SoundEvents.BLOCK_BEACON_DEACTIVATE, 0.6F, 1.6F);
    }

    // -------------------------------------------------------------------------
    // Hits
    // -------------------------------------------------------------------------

    /**
     * Every hit on everything: the parry and the bubble take hits on a caster (the bubble only those from
     * outside it), the bubble those from outside on whoever it carries, a parry's answer lands, and a
     * caster's landed hits win experience back.
     */
    private static boolean allowDamage(LivingEntity victim, DamageSource source, float amount) {
        if (lashing) return true;
        Config config = config();

        // Landing from a smash down: no fall, however far it was.
        if (victim instanceof ServerPlayerEntity smasher && source.isIn(net.minecraft.registry.tag.DamageTypeTags.IS_FALL)) {
            Caster caster = CASTERS.get(smasher.getUuid());
            if (caster != null && (caster.smashing || now - caster.smashLandedAt <= 5)) return false;
        }

        // In a clash, nobody outside it can touch them (2026-12-06): only those in it with them.
        Caster dueling = CASTERS.get(victim.getUuid());
        if (dueling != null && dueling.clash != null && !dueling.clash.solo && isAttack(source, victim)
                && !(source.getAttacker() instanceof LivingEntity by && dueling.clash.members.contains(by))) {
            return false;
        }

        // Someone inside a bubble, struck from outside it: the bubble takes it.
        UUID keeper = GUEST_OF.get(victim.getUuid());
        if (keeper != null && victim.getServer() != null && isAttack(source, victim)) {
            ServerPlayerEntity holder = victim.getServer().getPlayerManager().getPlayer(keeper);
            Caster caster = holder == null ? null : CASTERS.get(keeper);
            if (caster != null && caster.bubble && caster.guests.contains(victim) && !fromInside(holder, caster, source, config)) {
                event(holder, EVENT_SHIELD_HIT, struckFrom(source, victim));
                Combo.keepGoing(source.getAttacker());
                play(holder, SoundEvents.BLOCK_AMETHYST_BLOCK_HIT, 1.0F, 1.0F);
                if (!wear(holder, caster, amount)) stopBubble(holder, caster, true);
                return false;
            }
        }

        if (victim instanceof ServerPlayerEntity player) {
            Caster caster = CASTERS.get(player.getUuid());
            if (caster != null && isAttack(source, player)) {
                if (caster.parryUntil >= 0 && now <= caster.parryUntil) {
                    parry(player, caster, source, config);
                    return false;
                }
                // The bubble keeps out the outside; whoever is in it with you can still hit you.
                if (caster.bubble && !fromInside(player, caster, source, config)) {
                    event(player, EVENT_SHIELD_HIT, struckFrom(source, player));
                    Combo.keepGoing(source.getAttacker());
                    play(player, SoundEvents.BLOCK_AMETHYST_BLOCK_HIT, 1.0F, 1.0F);
                    if (!spend(player, caster, amount * config.bubbleCostPerDamage) || !wear(player, caster, amount)) {
                        if (caster.bubble) stopBubble(player, caster, true);
                    }
                    return false;
                }
                // Struck while charging the beam: the charge breaks, and the hit lands.
                if (caster.beamCharging) breakCharge(player, caster);
            }
        }

        if (source.getAttacker() instanceof ServerPlayerEntity attacker && attacker != victim) {
            Caster caster = CASTERS.get(attacker.getUuid());
            boolean melee = source.getSource() == attacker && !source.isOf(DAMAGE) && !source.isOf(GRAND_DAMAGE);
            // A parry answered with a plain hit: it lands as it would, and throws them back besides.
            if (caster != null && melee && caster.riposte == victim) {
                caster.countered = victim;
                caster.counteredAt = now;
                release(victim);
                Vec3d away = horizontal(victim.getPos().subtract(attacker.getPos()));
                PUSHES.add(new Push(victim, new Vec3d(away.x * config.riposteMeleeKnockback, 0.35D, away.z * config.riposteMeleeKnockback),
                        false));
                Palette palette = paletteOf(attacker);
                event(victim, EVENT_RIPOSTE, victim.getBoundingBox().getCenter(), handOf(attacker), attacker.getId(), 0.35F,
                        palette.primary(), palette.secondary());
                play(attacker, victim, SorcerySounds.RIPOSTE, 1.2F, 1.3F);
                play(attacker, victim, SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1.0F, 0.8F);
                play(attacker, victim, SoundEvents.ENTITY_IRON_GOLEM_ATTACK, 0.8F, 1.0F);
                endRiposte(attacker, caster);
            }
        }
        return true;
    }

    /** Whether a hit on the bubble's holder came from inside it: one of those it carries, or anything within it. */
    private static boolean fromInside(ServerPlayerEntity holder, Caster caster, DamageSource source, Config config) {
        Entity attacker = source.getAttacker();
        if (attacker instanceof LivingEntity living && caster.guests.contains(living)) return true;
        Vec3d from = attacker != null ? attacker.getBoundingBox().getCenter() : struckFrom(source, holder);
        return attacker != holder && from.distanceTo(centreOf(holder)) < bubbleRadius(caster, config) - 0.1D;
    }

    /**
     * Killed by sorcery's blasts: told, so everyone near sees the body go the way the blast that did it
     * makes things go. A bolt (or a parry's answer) blows them apart; a stun blast freezes them in
     * lightning and shatters them.
     */
    private static void died(LivingEntity entity, DamageSource source) {
        // A hit of the chain that killed (a kick, a kickback, a launcher on the Sorcery slot): blown apart
        // the way it threw them; a shattering one, frozen and shattered.
        Hit hit = PENDING.get(entity);
        boolean sorcery = source.isOf(DAMAGE) || source.isOf(GRAND_DAMAGE);
        if (!sorcery && hit == null) return;
        // Taken apart by sorcery, a slime does not come back as smaller slimes: it leaves a little of itself.
        if (entity instanceof net.minecraft.entity.mob.SlimeEntity slime && slime.getSize() > 1) {
            int size = slime.getSize();
            boolean magma = slime instanceof net.minecraft.entity.mob.MagmaCubeEntity;
            slime.dropStack(new net.minecraft.item.ItemStack(magma ? net.minecraft.item.Items.MAGMA_CREAM
                    : net.minecraft.item.Items.SLIME_BALL, Math.max(1, magma ? size / 2 + 1 : size)));
            slime.setSize(1, false);
        }
        Vec3d centre = entity.getBoundingBox().getCenter();
        if (hit != null && !(source.getSource() instanceof EnergyBoltEntity)) {
            Palette palette = paletteOf(hit.by());
            Vec3d way = hit.move() == MOVE_SMASH || hit.move() == MOVE_LAUNCHER ? new Vec3d(0.0D, 1.0D, 0.0D)
                    : horizontal(entity.getPos().subtract(hit.by().getPos()));
            event(entity, hit.shatter() ? EVENT_SLAIN_STUN : EVENT_SLAIN_BOLT, centre, way, hit.by().getId(), 1.0F,
                    palette.primary(), palette.secondary());
            play(hit.by(), entity, hit.shatter() ? SoundEvents.ENTITY_PLAYER_HURT_FREEZE : SoundEvents.ENTITY_FIREWORK_ROCKET_LARGE_BLAST,
                    1.4F, 0.7F);
            return;
        }
        if (!source.isOf(DAMAGE)) return;
        if (source.getSource() instanceof EnergyBoltEntity bolt) {
            LivingEntity thrower = bolt.getOwner() instanceof LivingEntity owner ? owner : null;
            Vec3d flew = bolt.getVelocity().lengthSquared() > 1.0E-6D ? bolt.getVelocity().normalize() : Vec3d.ZERO;
            // A stun blast, or a bolt shattering something paralysed: frozen, then shattered.
            byte kind = bolt.kind() == EnergyBoltEntity.KIND_STUN || stunned(entity) ? EVENT_SLAIN_STUN : EVENT_SLAIN_BOLT;
            event(entity, kind, centre, flew, bolt.getOwner() != null ? bolt.getOwner().getId() : -1, 1.0F,
                    bolt.colour(), bolt.colour2());
            if (kind == EVENT_SLAIN_STUN) {
                play(thrower, entity, SoundEvents.ENTITY_PLAYER_HURT_FREEZE, 1.2F, 0.7F);
                play(thrower, entity, SoundEvents.BLOCK_POWDER_SNOW_STEP, 1.0F, 0.6F);
            } else {
                play(thrower, entity, SoundEvents.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 1.5F, 0.7F);
                play(thrower, entity, SoundEvents.BLOCK_AMETHYST_BLOCK_BREAK, 1.2F, 0.6F);
            }
        } else if (source.getAttacker() instanceof LivingEntity caster && source.getSource() == caster) {
            Palette palette = paletteOf(caster);
            event(entity, EVENT_SLAIN_BOLT, centre, horizontal(entity.getPos().subtract(caster.getPos())), caster.getId(), 1.0F,
                    palette.primary(), palette.secondary());
            play(caster, entity, SoundEvents.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 1.5F, 0.7F);
        }
    }

    /** Where a hit came from: what struck, or who sent it; the victim's middle if neither. */
    private static Vec3d struckFrom(DamageSource source, LivingEntity victim) {
        Entity by = source.getSource() != null ? source.getSource() : source.getAttacker();
        if (by != null) return by.getBoundingBox().getCenter();
        Vec3d at = source.getPosition();
        return at != null ? at : victim.getBoundingBox().getCenter();
    }

    /** Something struck them: a mob, a player, a projectile. Not a fall, a fire, the void or a command. */
    private static boolean isAttack(DamageSource source, LivingEntity victim) {
        if (source.isIn(net.minecraft.registry.tag.DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        Entity attacker = source.getAttacker();
        Entity direct = source.getSource();
        return (attacker != null && attacker != victim) || (direct != null && direct != victim);
    }

    /**
     * A parry: the hit cancelled, experience won back, the ring of it where the hit struck; and a melee
     * attacker locked in place with the parrier, owed an answer.
     */
    private static void parry(ServerPlayerEntity player, Caster caster, DamageSource source, Config config) {
        caster.parried = true;
        caster.parryUntil = -1;
        Combo.keepGoing(source.getAttacker());
        earn(player, caster, config.parryRefund);
        link(player, caster, MOVE_PARRY, 0.0F);
        Vec3d centre = player.getBoundingBox().getCenter();
        Vec3d towards = struckFrom(source, player).subtract(centre);
        towards = towards.lengthSquared() < 1.0E-4D ? player.getRotationVec(1.0F) : towards.normalize();
        Entity attacker = source.getAttacker();
        event(player, EVENT_PARRIED, centre.add(towards.multiply(0.65D)), towards, attacker != null ? attacker.getId() : -1);
        play(player, SoundEvents.ITEM_SHIELD_BLOCK, 1.0F, 1.3F);
        play(player, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 1.2F, 1.5F);
        play(player, SoundEvents.BLOCK_ANVIL_PLACE, 0.3F, 2.0F);

        if (source.getSource() == attacker && attacker instanceof LivingEntity living && living != player && living.isAlive()
                && caster.riposte == null && caster.clash == null) {
            beginRiposte(player, caster, living, config);
        }
    }

    /**
     * Whether {@code player} parries or turns a blast hitting them now. Called by the blast before it does
     * anything, so it can turn round instead. A blast from inside the bubble is not turned.
     */
    static boolean parries(ServerPlayerEntity player, Entity bolt) {
        Caster caster = CASTERS.get(player.getUuid());
        if (caster == null) return false;
        if (caster.parryUntil >= 0 && now <= caster.parryUntil) {
            caster.parried = true;
            caster.parryUntil = -1;
            Config config = config();
            earn(player, caster, config.parryRefund);
            link(player, caster, MOVE_PARRY, 0.0F);
            Vec3d velocity = bolt.getVelocity();
            Vec3d from = velocity.lengthSquared() > 1.0E-6D ? velocity.normalize().negate() : player.getRotationVec(1.0F);
            event(player, EVENT_PARRIED, bolt.getPos(), from, -1);
            play(player, SoundEvents.ITEM_SHIELD_BLOCK, 1.0F, 1.3F);
            play(player, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 1.2F, 1.5F);
            return true;
        }
        // A blast fast enough to cross the bubble's edge between two ticks is turned here instead.
        if (caster.bubble) {
            Config config = config();
            if (bolt instanceof ProjectileEntity projectile && projectile.getOwner() instanceof LivingEntity owner
                    && (caster.guests.contains(owner) || owner == player)) {
                return false;
            }
            event(player, EVENT_SHIELD_HIT, bolt.getPos());
            play(player, SoundEvents.BLOCK_AMETHYST_BLOCK_HIT, 1.0F, 1.4F);
            float wear = bolt instanceof EnergyBoltEntity energy ? energy.damage() : config.bubbleProjectileDamage;
            if (!spend(player, caster, config.bubbleProjectileCost) || !wear(player, caster, wear)) {
                if (caster.bubble) stopBubble(player, caster, true);
            }
            return true;
        }
        return false;
    }

    /** Whether {@code target} is inside someone's bubble, which a blast from outside then meets instead. */
    @Nullable
    static ServerPlayerEntity bubbleKeeping(LivingEntity target) {
        UUID keeper = GUEST_OF.get(target.getUuid());
        if (keeper == null || target.getServer() == null) return null;
        ServerPlayerEntity holder = target.getServer().getPlayerManager().getPlayer(keeper);
        Caster caster = holder == null ? null : CASTERS.get(keeper);
        return caster != null && caster.bubble && caster.guests.contains(target) ? holder : null;
    }

    // -------------------------------------------------------------------------
    // The chain (2026-10-21: "make a whole combo system with all these powers, satisfying to combo, multiple
    // attacks after one another does more damage, triple and double jump attacks, kick backs, smash downs")
    // -------------------------------------------------------------------------

    /**
     * From {@code LivingEntitySorceryMixin}, as any hit begins, on the server: whether it is one of
     * Sorcery's, which move, and how much harder it lands for the move and for the chain so far. A bolt knows
     * its own move; a hit on the Sorcery slot is a jab, the third in a row a kickback, crouching a launcher,
     * after a step on the air a kick; and anything of Sorcery's on something paralysed shatters it. Nothing
     * is counted or paid for yet: that waits for {@link #landed}, in case it does not land.
     */
    public static float amplify(LivingEntity victim, DamageSource source, float amount) {
        if (!(victim.getWorld() instanceof ServerWorld) || amount <= 0.0F) return amount;
        PENDING.remove(victim);
        if (!(source.getAttacker() instanceof ServerPlayerEntity by) || by == victim) return amount;
        Caster caster = CASTERS.get(by.getUuid());
        if (caster == null || !PowerSlots.owns(by, INSTANCE)) return amount;
        Config config = config();
        Entity direct = source.getSource();
        byte move;
        float times = 1.0F;
        float plus = 0.0F;
        if (direct instanceof EnergyBoltEntity bolt) {
            move = bolt.move();
        } else if (direct == by && source.isOf(DAMAGE) && caster.doing >= 0) {
            move = caster.doing;
        } else if (direct == by && source.isOf(net.minecraft.entity.damage.DamageTypes.PLAYER_ATTACK)) {
            // A sorcerer's hits are Sorcery's moves on any slot (2026-10-21: off the slot they came out white,
            // and plain), and only charged ones (Combo's rule: a flail is just a hit).
            if (!Combo.charged(by)) return amount;
            move = caster.riposte == victim || (caster.counteredAt == now && caster.countered == victim) ? MOVE_COUNTER
                    : meleeMove(by, victim, caster, config);
            if (Combo.backstab(by, victim)) {
                times = Combo.backstabBonus(caster);
                if (move == MOVE_JAB) move = MOVE_BACKSTAB;
            }
            switch (move) {
                case MOVE_JAB, MOVE_BACKSTAB -> plus = config.jabDamage;
                case MOVE_KICKBACK -> plus = config.kickbackDamage;
                case MOVE_LAUNCHER -> plus = config.launcherDamage;
                case MOVE_RISING_KICK -> times *= config.risingKickBonus;
                case MOVE_SKY_KICK -> times *= config.skyKickBonus;
                case MOVE_BOLT_PUNCH -> plus = MathHelper.lerp(caster.charge, config.boltPunchDamage, config.chargedBoltPunchDamage);
                case MOVE_SPIN, MOVE_SPIN_180, MOVE_SPIN_270, MOVE_SPIN_360 -> plus = config.spinDamage[Combo.spinIndex(move)];
                case MOVE_LUNGE -> plus = config.lungeDamage;
                case MOVE_PLUNGE -> plus = config.plungeDamage;
                case MOVE_JUGGLE -> plus = config.jabDamage;
                default -> { }
            }
        } else {
            return amount;
        }
        boolean shatter = !isStun(move) && stunned(victim);
        if (shatter) times *= config.shatterBonus;
        // A bolt, a stun blast, and a bolt again on what it paralysed: the blowout (2026-10-21, asked for).
        if (shatter && isEnergy(move) && chained(caster) && isStun(caster.lastMove) && isEnergy(caster.prevMove)) {
            move = MOVE_BLOWOUT;
            times *= config.blowoutBonus;
        }
        // In the air, or on something in the air, a hit of the chain lands harder (2026-10-21, asked for).
        boolean mine = airborne(by);
        boolean theirs = airborne(victim);
        boolean aerial = chained(caster) && (mine || theirs);
        if (aerial) times *= mine && theirs ? config.airComboBothBonus : config.airComboBonus;
        // Lower levels, weaker powers (2026-12-06): all of Sorcery's own energy, and of a hit only what Sorcery adds.
        float strength = PowerStrength.of(by);
        boolean energy = direct instanceof EnergyBoltEntity || source.isOf(DAMAGE);
        float dealt = energy ? (amount * times + plus) * chainMultiplier(caster, config) * strength
                : (amount * times + plus * strength) * chainMultiplier(caster, config);
        PENDING.put(victim, new Hit(by, caster, move, shatter, dealt, aerial));
        return dealt;
    }

    /** Whether the hit {@code victim} is taking is one of Sorcery's, worked out by {@link #amplify}. */
    public static boolean claims(LivingEntity victim) {
        return PENDING.containsKey(victim);
    }

    /** The hard hits of the chain: each its own sigil. */
    private static boolean hard(byte move) {
        return move == MOVE_KICKBACK || move == MOVE_LAUNCHER || move == MOVE_RISING_KICK || move == MOVE_SKY_KICK
                || move == MOVE_SHATTER || move == MOVE_COUNTER || move == MOVE_BLOWOUT || move == MOVE_BOLT_PUNCH
                || move == MOVE_SPIN_270 || move == MOVE_SPIN_360 || move == MOVE_PLUNGE || move == MOVE_TKS_INFUSE
                || move == MOVE_TKS_DETONATE || move == MOVE_TKS_SUSPEND || move == MOVE_TKS_BATTER;
    }

    /** A stun blast, spun or not. */
    private static boolean isStun(byte move) {
        return move == MOVE_STUN || move == MOVE_SPUN_STUN;
    }

    /** A bolt of any kind, thrown or punched in. */
    private static boolean isEnergy(byte move) {
        return move == MOVE_BOLT || move == MOVE_AIR_BOLT || move == MOVE_SKY_BOLT || move == MOVE_SPUN_BOLT || move == MOVE_BOLT_PUNCH;
    }

    /** Whether the caster's chain is going. */
    private static boolean chained(Caster caster) {
        return Combo.chained(caster);
    }

    /** Off the ground: not on it, nor swimming, climbing or riding. */
    private static boolean airborne(LivingEntity entity) {
        return !entity.isOnGround() && !entity.isTouchingWater() && !entity.isClimbing() && !entity.hasVehicle();
    }

    /** Which move a hit on the Sorcery slot is, as it begins: worked out, not yet counted. Holding a bolt, the bolt punch. */
    private static byte meleeMove(ServerPlayerEntity by, LivingEntity victim, Caster caster, Config config) {
        // The moves anyone has (Combo's), Sorcery's as strong: the spin first, whatever else.
        int spin = Combo.spinLevel(by);
        boolean afford = by.isCreative() || (!burntOut(caster) && !drained(by, config));
        if (!afford) return spin > 0 ? Combo.spinMove(spin) : MOVE_JAB;
        // A bolt in the hand, and the bolt ready: spent on the hit (2026-10-21, asked for).
        if (caster.holding && now >= caster.fireReadyAt) return MOVE_BOLT_PUNCH;
        if (spin > 0) return Combo.spinMove(spin);
        if (!by.isOnGround() && caster.airSteps > 0 && now >= caster.kickReadyAt) {
            return caster.airSteps >= 2 ? MOVE_SKY_KICK : MOVE_RISING_KICK;
        }
        if (Combo.plunging(by)) return MOVE_PLUNGE;
        if (by.isSneaking() && by.isOnGround() && now >= caster.launcherReadyAt) return MOVE_LAUNCHER;
        if (by.isSprinting()) return MOVE_LUNGE;
        if (nextString(caster, config) >= 3 && now >= caster.kickbackReadyAt) return MOVE_KICKBACK;
        return juggled(victim) ? MOVE_JUGGLE : MOVE_JAB;
    }

    /**
     * How many hits in a row a hit now would make: one more if it came within {@code stringWindowTicks} of
     * the last, but not one more for a hit so quick after the last that it was only a flail.
     */
    private static int nextString(Caster caster, Config config) {
        return Combo.nextString(caster);
    }

    /**
     * From {@code LivingEntitySorceryMixin}, as any hit ends, {@code applied} whether it did anything. Any
     * hit landing on a caster breaks their chain. A Sorcery hit that landed does what its move does (paid
     * for now), keeps up whatever the chain has in the air, is shown to everyone near, and links the chain.
     */
    public static void landed(LivingEntity victim, DamageSource source, boolean applied) {
        if (!(victim.getWorld() instanceof ServerWorld)) return;
        Hit hit = PENDING.remove(victim);
        // A hit landing on someone breaks their chain: Combo.landed, for everyone.
        if (hit == null || !applied) return;
        Config config = config();
        ServerPlayerEntity by = hit.by();
        Caster caster = hit.caster();
        byte move = hit.move();
        Vec3d away = horizontal(victim.getPos().subtract(by.getPos()));
        Vec3d look = by.getRotationVec(1.0F);
        Vec3d way = away;
        // Whether the move throws them itself; if not, and the chain has them in the air, it keeps them up.
        boolean thrown = true;
        // How big a bolt punched in was.
        float punchSize = 0.0F;
        switch (move) {
            case MOVE_JAB -> {
                countString(caster, config, false);
                thrown = false;
                play(by, victim, SoundEvents.BLOCK_AMETHYST_BLOCK_HIT, 0.7F, 1.4F + 0.2F * caster.string);
            }
            case MOVE_BACKSTAB -> {
                countString(caster, config, false);
                thrown = false;
                play(by, victim, SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, 1.0F, 0.7F);
                play(by, victim, SoundEvents.BLOCK_AMETHYST_BLOCK_BREAK, 0.7F, 1.6F);
                impact(by, victim, caster, config, 1.2F);
            }
            case MOVE_KICKBACK -> {
                countString(caster, config, true);
                caster.kickbackReadyAt = waitFor(caster, WAIT_KICKBACK, config.kickbackCooldownTicks, config);
                spend(by, caster, config.kickbackCost);
                PUSHES.add(new Push(victim, new Vec3d(away.x * config.kickbackKnockback, 0.32D, away.z * config.kickbackKnockback), false,
                        now + config.hitPauseTicks));
                impact(by, victim, caster, config, 0.9F);
                play(by, victim, SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1.0F, 0.8F);
                play(by, victim, SoundEvents.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 0.9F, 1.2F);
                play(by, victim, SoundEvents.BLOCK_AMETHYST_BLOCK_BREAK, 0.8F, 1.0F);
            }
            case MOVE_LAUNCHER -> {
                caster.string = 0;
                caster.launcherReadyAt = waitFor(caster, WAIT_LAUNCHER, config.launcherCooldownTicks, config);
                spend(by, caster, config.launcherCost);
                PUSHES.add(new Push(victim, new Vec3d(away.x * 0.12D, config.launcherLift, away.z * 0.12D), false, now + config.hitPauseTicks - 1));
                impact(by, victim, caster, config, 1.15F);
                juggle(victim, config);
                way = new Vec3d(0.0D, 1.0D, 0.0D);
                play(by, victim, SoundEvents.ENTITY_PLAYER_ATTACK_STRONG, 1.0F, 0.9F);
                play(by, victim, SoundEvents.ENTITY_FIREWORK_ROCKET_LAUNCH, 1.0F, 1.1F);
                play(by, victim, SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, 1.0F, 1.5F);
            }
            case MOVE_RISING_KICK -> {
                caster.string = 0;
                caster.kickReadyAt = waitFor(caster, WAIT_KICK, config.kickCooldownTicks, config);
                spend(by, caster, config.kickCost);
                way = horizontal(look);
                PUSHES.add(new Push(victim, new Vec3d(way.x * config.risingKickKnockback, 0.5D, way.z * config.risingKickKnockback), false,
                        now + config.hitPauseTicks - 1));
                impact(by, victim, caster, config, 1.05F);
                juggle(victim, config);
                play(by, victim, SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 1.0F, 1.3F);
                play(by, victim, SoundEvents.ENTITY_PLAYER_ATTACK_STRONG, 0.8F, 1.2F);
                play(by, victim, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 1.0F, 1.6F);
            }
            case MOVE_SKY_KICK -> {
                caster.string = 0;
                caster.kickReadyAt = waitFor(caster, WAIT_KICK, config.kickCooldownTicks, config);
                spend(by, caster, config.kickCost);
                // Along the look, down too: kicked from above, they are driven into the ground.
                way = look;
                Vec3d kick = look.multiply(config.skyKickKnockback);
                PUSHES.add(new Push(victim, new Vec3d(kick.x, Math.max(-1.6D, kick.y + 0.25D), kick.z), false, now + config.hitPauseTicks + 1));
                impact(by, victim, caster, config, 0.8F);
                if (kick.y > -0.3D) juggle(victim, config);
                play(by, victim, SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, 1.0F, 0.8F);
                play(by, victim, SoundEvents.ITEM_TRIDENT_RIPTIDE_2, 0.8F, 1.3F);
                play(by, victim, SoundEvents.ENTITY_IRON_GOLEM_ATTACK, 0.8F, 1.0F);
                play(by, victim, SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT, 0.5F, 1.8F);
            }
            case MOVE_BOLT_PUNCH -> {
                // The bolt in the hand, spent on them: as big as it had grown, paid for as a bolt thrown is.
                punchSize = caster.charge;
                caster.string = 0;
                caster.holding = false;
                caster.throwQueued = false;
                caster.charge = 0.0F;
                caster.chargeTarget = 0.0F;
                spend(by, caster, MathHelper.lerp(punchSize, config.blastCost, config.chargedBlastCost));
                boltWait(by, caster, boltWaitTicks(caster, config));
                way = horizontal(look);
                double knock = MathHelper.lerp(punchSize, config.boltPunchKnockback, config.chargedBoltPunchKnockback);
                PUSHES.add(new Push(victim, new Vec3d(way.x * knock, 0.3D + 0.25D * punchSize, way.z * knock), false,
                        now + config.hitPauseTicks));
                impact(by, victim, caster, config, 1.0F - 0.25F * punchSize);
                play(by, victim, SoundEvents.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 0.9F + 0.4F * punchSize, 1.2F - 0.4F * punchSize);
                play(by, victim, SoundEvents.BLOCK_AMETHYST_BLOCK_BREAK, 1.0F, 1.1F - 0.3F * punchSize);
                play(by, victim, SoundEvents.ENTITY_PLAYER_ATTACK_STRONG, 0.8F, 0.9F);
                if (punchSize >= 0.4F) play(by, victim, SoundEvents.ENTITY_GENERIC_EXPLODE, 0.4F + 0.5F * punchSize, 1.5F - 0.4F * punchSize);
                if (punchSize >= 0.75F) play(by, victim, SoundEvents.ENTITY_WARDEN_SONIC_BOOM, 0.4F * punchSize, 1.6F);
            }
            case MOVE_BLOWOUT -> {
                // The stun burst, and them blown far away along the bolt.
                way = horizontal(victim.getPos().subtract(by.getPos()));
                PUSHES.add(new Push(victim, new Vec3d(way.x * config.blowoutKnockback, config.blowoutLift, way.z * config.blowoutKnockback),
                        false, now + config.hitPauseTicks + 1));
                impact(by, victim, caster, config, 0.75F);
                play(by, victim, SoundEvents.ENTITY_GENERIC_EXPLODE, 1.0F, 1.1F);
                play(by, victim, SoundEvents.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 1.2F, 0.8F);
                play(by, victim, SoundEvents.ENTITY_WARDEN_SONIC_BOOM, 0.35F, 1.7F);
                play(by, victim, SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1.0F, 0.7F);
            }
            case MOVE_SPIN, MOVE_SPIN_180, MOVE_SPIN_270, MOVE_SPIN_360 -> {
                // Spun into: thrown as far as the turn was long; a whole one throws everyone round you too.
                int level = Combo.spinIndex(move);
                countString(caster, config, true);
                Combo.spun(by);
                double knock = config.spinKnockback[level];
                PUSHES.add(new Push(victim, new Vec3d(away.x * knock, 0.3D + 0.08D * level, away.z * knock), false,
                        now + config.hitPauseTicks));
                impact(by, victim, caster, config, 1.2F - 0.1F * level);
                play(by, victim, SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 1.0F, 1.3F - 0.15F * level);
                play(by, victim, SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, 0.8F, 1.6F - 0.2F * level);
                if (level == 3) {
                    for (LivingEntity near : victim.getWorld().getEntitiesByClass(LivingEntity.class,
                            by.getBoundingBox().expand(config.spinSweepRadius), entity -> entity != by && entity != victim
                                    && entity.isAlive() && !entity.isSpectator())) {
                        Vec3d out = horizontal(near.getPos().subtract(by.getPos()));
                        PUSHES.add(new Push(near, new Vec3d(out.x * knock * 0.6D, 0.3D, out.z * knock * 0.6D), false,
                                now + config.hitPauseTicks));
                    }
                    play(by, SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 1.2F, 0.7F);
                    play(by, SoundEvents.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 0.8F, 1.3F);
                }
            }
            case MOVE_LUNGE -> {
                // Run into: thrown on the way they were run at.
                countString(caster, config, true);
                way = horizontal(look);
                PUSHES.add(new Push(victim, new Vec3d(way.x * config.lungeKnockback, 0.3D, way.z * config.lungeKnockback), false,
                        now + config.hitPauseTicks));
                impact(by, victim, caster, config, 1.0F);
                play(by, victim, SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1.0F, 1.0F);
                play(by, victim, SoundEvents.ITEM_TRIDENT_RIPTIDE_1, 0.6F, 1.5F);
            }
            case MOVE_PLUNGE -> {
                // Fallen on: driven down (on the ground, jolted).
                countString(caster, config, false);
                way = new Vec3d(0.0D, -1.0D, 0.0D);
                PUSHES.add(new Push(victim, new Vec3d(0.0D, victim.isOnGround() ? 0.2D : -config.plungeKnockdown, 0.0D), false,
                        now + config.hitPauseTicks));
                impact(by, victim, caster, config, 0.85F);
                play(by, victim, SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, 1.0F, 0.7F);
                play(by, victim, SoundEvents.ENTITY_IRON_GOLEM_ATTACK, 0.6F, 1.2F);
            }
            case MOVE_JUGGLE -> {
                countString(caster, config, false);
                thrown = false;
                play(by, victim, SoundEvents.BLOCK_AMETHYST_BLOCK_HIT, 0.7F, 1.6F + 0.1F * Math.min(4, caster.string));
            }
            case MOVE_BOLT, MOVE_STUN, MOVE_SPUN_STUN, MOVE_AIR_BOLT, MOVE_SKY_BOLT, MOVE_SPUN_BOLT -> thrown = false;
            default -> { }
        }
        byte shown = hit.shatter() && move != MOVE_BLOWOUT ? MOVE_SHATTER : move;
        if (hit.shatter()) {
            shatter(by, victim);
            impact(by, victim, caster, config, 1.3F);
        }
        if (!thrown) keepUp(victim, look, config);
        // Struck while your telekinesis holds it (or hangs it in the air): the two powers together.
        byte fused = parzival.cataclysm.character.build.power.telekinesis.Telekinesis.fuse(by, victim, move, isEnergy(move), isStun(move));
        if (fused >= 0) shown = fused;
        Palette palette = paletteOf(by);
        int multiplier = Math.round(chainMultiplier(caster, config) * 100.0F);
        // A sigil on every third link of the chain, and on every hard hit, not on every one (2026-10-22).
        int count = chained(caster) ? caster.chain + 1 : 1;
        boolean sigil = hard(shown) || count % 3 == 0;
        event(by, EVENT_MOVE, victim.getBoundingBox().getCenter(), way, victim.getId(), shown, palette.primary(), palette.secondary(),
                multiplier, Math.round(punchSize * 100.0F), sigil ? 1 : 0);
        if (SorceryEcho.isDummy(victim)) {
            event(victim, EVENT_DUMMY_HIT, victim.getEyePos().add(0.0D, 0.7D, 0.0D), way, shown, hit.dealt(), palette.primary(),
                    palette.secondary());
        }
        caster.aerial = hit.aerial();
        Combo.aim(caster, victim);
        link(by, caster, shown, hit.dealt(), isEnergy(move) || move == MOVE_BLOWOUT);
    }

    /** A hit on the Sorcery slot counted into the string of them; a kickback ends it. */
    private static void countString(Caster caster, Config config, boolean kickback) {
        Combo.countString(caster, kickback);
    }

    /** Something paralysed, shattered by {@code by} (null: by nobody's power): the stun is over, with the crack of it. */
    private static void shatter(@Nullable LivingEntity by, LivingEntity victim) {
        victim.removeStatusEffect(SorceryEffects.STUNNED);
        STUNS.remove(victim.getUuid());
        STUNNED_BY.remove(victim.getUuid());
        play(by, victim, SoundEvents.BLOCK_GLASS_BREAK, 1.0F, 0.9F);
        play(by, victim, SoundEvents.ENTITY_PLAYER_HURT_FREEZE, 1.0F, 1.4F);
        play(by, victim, SoundEvents.BLOCK_AMETHYST_CLUSTER_BREAK, 1.0F, 1.0F);
    }

    /** The low punch under a move of {@code by}'s chain landing, heavier the longer the chain. */
    private static void impact(LivingEntity by, LivingEntity victim, Caster caster, Config config, float pitch) {
        float chain = chainMultiplier(caster, config) - 1.0F;
        play(by, victim, SorcerySounds.IMPACT, 0.9F + 0.5F * chain, pitch - 0.15F * chain);
    }

    /**
     * One more link in {@code by}'s chain: a fresh chain if the last ran out; the next hit harder by
     * {@code chainStep}, twice that for a different move than the last; a little experience won back, more
     * the longer it is; and their HUD told. One swing or blast that hits several at once is one link.
     */
    private static void link(ServerPlayerEntity by, Caster caster, byte move, float dealt) {
        link(by, caster, move, dealt, false);
    }

    /** As {@link #link(ServerPlayerEntity, Caster, byte, float)}, {@code bolt} whether it was a bolt that landed. */
    private static void link(ServerPlayerEntity by, Caster caster, byte move, float dealt, boolean bolt) {
        Config config = config();
        // The chain's link itself is Combo's; what is Sorcery's goes on top.
        if (!Combo.link(caster, move)) return;
        // Bolts in a row; a parry or the beam in between does not break the run, anything else does. Every
        // second ({@code spinStreak}) charges a spin shot, and the count starts again.
        if (bolt) {
            if (++caster.boltStreak >= config.spinStreak) {
                caster.boltStreak = 0;
                caster.spinReady = true;
            }
        } else if (move != MOVE_PARRY && move != MOVE_BEAM) {
            caster.boltStreak = 0;
        }
        if (move != MOVE_PARRY) {
            earn(by, caster, (move == MOVE_JAB ? config.meleeHitPoints : config.boltHitPoints) * chainMultiplier(caster, config));
        }
        sendCombo(by, caster, CHAIN_LINK, move, dealt);
    }

    /** How much harder a caster's next hit lands for their chain: 1 with none, up to {@code chainMax}. */
    static float chainMultiplier(Caster caster, Config config) {
        return Combo.multiplier(caster, Combo.config().chainMax);
    }

    /** Hit: the chain is broken, and the string of hits with it. */
    private static void breakChain(ServerPlayerEntity player, Caster caster) {
        Combo.breakChain(player, caster);
    }

    // For Combo: the hit's pause and the throw, and the hold.

    /** {@code victim} thrown by {@code velocity} once the hit's pause (and {@code extraPause} more ticks) is over. */
    public static void shove(LivingEntity victim, Vec3d velocity, int extraPause) {
        PUSHES.add(new Push(victim, velocity, false, now + config().hitPauseTicks + extraPause));
    }

    /** Held where they stand by a parry ({@link #hold}), {@code by}'s, for {@code ticks}, drawn in {@code palette}. */
    public static void holdFor(LivingEntity target, ServerPlayerEntity by, int ticks, Palette palette) {
        hold(target, by, ticks, palette);
    }

    /** A hold let go of: answered. */
    public static void letGo(LivingEntity target) {
        if (HOLDS.containsKey(target.getUuid())) release(target);
    }

    /** Thrown up by a move, to hang there while hits keep it up. */
    public static void launch(LivingEntity victim) {
        juggle(victim, config());
    }

    /** Hit while the chain has it in the air: popped up again, a little less each time. */
    public static void keepAloft(LivingEntity victim, Vec3d look) {
        keepUp(victim, look, config());
    }

    /** Whether the chain has {@code victim} in the air: thrown up, and not landed; or held up, or hung there, by telekinesis. */
    public static boolean juggled(LivingEntity victim) {
        return (JUGGLES.containsKey(victim.getUuid()) && !victim.isOnGround())
                || parzival.cataclysm.character.build.power.telekinesis.Telekinesis.held(victim)
                || parzival.cataclysm.character.build.power.telekinesis.Telekinesis.suspended(victim);
    }

    /**
     * Something paralysed slammed into a wall ({@code Kinetics}): shattered, as a hit shatters it. Whether it was
     * paralysed (the wall then hurts it as much harder as a shattering hit is).
     */
    public static boolean shatterAgainst(LivingEntity victim) {
        if (!stunned(victim)) return false;
        Stunner stunner = STUNNED_BY.get(victim.getUuid());
        shatter(stunner != null ? stunner.by() : null, victim);
        return true;
    }

    /** How much harder a hit that shatters lands. */
    public static float shatterBonus() {
        return config().shatterBonus;
    }

    /** Thrown up into the air by the chain: it hangs there a while, and hits keep it up. */
    private static void juggle(LivingEntity victim, Config config) {
        Juggle was = JUGGLES.get(victim.getUuid());
        JUGGLES.put(victim.getUuid(), new Juggle(victim, now, now + config.juggleTicks, was != null ? was.pops() : 0));
    }

    /** Something the chain has in the air, hit again while it is still up: popped up, a little less each time. */
    private static void keepUp(LivingEntity victim, Vec3d look, Config config) {
        Juggle juggle = JUGGLES.get(victim.getUuid());
        if (juggle == null || victim.isOnGround()) return;
        float pop = config.jugglePop * (float) Math.pow(0.85D, juggle.pops());
        Vec3d way = horizontal(look).multiply(0.12D);
        PUSHES.add(new Push(victim, new Vec3d(way.x, pop, way.z), true));
        JUGGLES.put(victim.getUuid(), new Juggle(victim, juggle.since(), now + config.juggleTicks, juggle.pops() + 1));
    }

    /**
     * Everything the chain has in the air: let go once it lands (after the moment it takes to leave the
     * ground) or its time is up. A mob falls at half the speed while it is up, so there is time to follow it
     * (a player's own client moves them, and only the pops reach it).
     */
    private static void juggles() {
        for (Iterator<Juggle> it = JUGGLES.values().iterator(); it.hasNext(); ) {
            Juggle juggle = it.next();
            LivingEntity entity = juggle.entity();
            if (entity.isRemoved() || !entity.isAlive() || now > juggle.until() || (entity.isOnGround() && now - juggle.since() > 4)) {
                it.remove();
                continue;
            }
            // Paralysed, it is held still already ({@link #heldStill}): a lift now would float it up.
            if (!(entity instanceof ServerPlayerEntity) && !stunned(entity) && !entity.isOnGround() && entity.getVelocity().y < 0.0D) {
                entity.setVelocity(entity.getVelocity().add(0.0D, 0.04D, 0.0D));
            }
        }
    }

    /** In the air, high enough, looking down, free to cast and ready: X dives instead of holding a bolt. */
    private static boolean canSmash(ServerPlayerEntity player, Caster caster, Config config) {
        if (!config.smash || player.isOnGround() || player.isTouchingWater() || player.isClimbing() || player.hasVehicle()
                || player.getAbilities().flying || player.isFallFlying() || caster.smashing || now < caster.smashReadyAt) {
            return false;
        }
        return player.getPitch() >= config.smashPitch && above(player) >= config.smashMinHeight;
    }

    /** How far below someone's feet the ground is (water counts), up to 64 blocks. */
    private static double above(LivingEntity entity) {
        Vec3d feet = entity.getPos();
        net.minecraft.util.hit.BlockHitResult hit = entity.getWorld().raycast(new net.minecraft.world.RaycastContext(feet,
                feet.add(0.0D, -64.0D, 0.0D), net.minecraft.world.RaycastContext.ShapeType.COLLIDER,
                net.minecraft.world.RaycastContext.FluidHandling.ANY, entity));
        return hit.getType() == net.minecraft.util.hit.HitResult.Type.MISS ? 64.0D : feet.y - hit.getPos().y;
    }

    /**
     * The smash down: paid for, and down they go, fast and a little the way they look, told to their client
     * as knockback is. On the way nothing else casts and there is no step on the air.
     */
    private static void smash(ServerPlayerEntity player, Caster caster, Config config) {
        if (!canPay(player, caster)) return;
        if (!spend(player, caster, config.smashCost)) {
            fizzle(player);
            return;
        }
        caster.smashing = true;
        caster.smashFrom = player.getY();
        caster.smashStart = now;
        caster.smashSteps = Math.min(2, caster.airSteps);
        caster.smashLast = player.getPos();
        caster.spiked.clear();
        Vec3d ahead = horizontal(player.getRotationVec(1.0F));
        player.setVelocity(ahead.x * 0.25D, -config.smashSpeed, ahead.z * 0.25D);
        player.velocityModified = true;
        player.fallDistance = 0.0F;
        player.swingHand(Hand.MAIN_HAND, true);
        Palette palette = paletteOf(player);
        event(player, EVENT_SMASH_DIVE, player.getPos(), new Vec3d(0.0D, -1.0D, 0.0D), player.getId(), 1.0F,
                palette.primary(), palette.secondary());
        play(player, SoundEvents.ITEM_TRIDENT_RIPTIDE_1, 0.9F, 1.3F);
        play(player, SoundEvents.ENTITY_PHANTOM_SWOOP, 0.8F, 1.5F);
        play(player, SoundEvents.BLOCK_RESPAWN_ANCHOR_CHARGE, 0.6F, 1.6F);
    }

    /**
     * Each tick of a dive: the fall forgotten; whatever living thing it passes through spiked along with it,
     * hurt and driven down ahead of it; and once it is on something, the landing.
     */
    private static void diving(ServerPlayerEntity player, Caster caster, Config config) {
        player.fallDistance = 0.0F;
        Vec3d from = caster.smashLast != null ? caster.smashLast : player.getPos();
        Vec3d to = player.getPos();
        caster.smashLast = to;
        Box body = player.getBoundingBox();
        Box swept = body.union(body.offset(from.subtract(to))).expand(0.5D, 0.3D, 0.5D);
        for (LivingEntity under : player.getWorld().getEntitiesByClass(LivingEntity.class, swept,
                entity -> entity != player && entity.isAlive() && !entity.isSpectator() && !caster.spiked.contains(entity))) {
            caster.spiked.add(under);
            caster.doing = MOVE_SPIKE;
            under.damage(damage(player.getWorld(), DAMAGE, player, player), config.spikeDamage);
            caster.doing = -1;
            PUSHES.add(new Push(under, new Vec3d(0.0D, -1.4D, 0.0D), false));
            play(player, under, SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, 1.0F, 0.7F);
        }
        if (player.isOnGround() || player.isTouchingWater() || player.isClimbing() || player.hasVehicle()
                || player.getAbilities().flying || now - caster.smashStart > 80 || !player.isAlive()) {
            land(player, caster, config);
        }
    }

    /**
     * Landed from a smash down: a shockwave over the ground round them, as wide and as hard as the fall was
     * long (and harder after steps on the air: the double- and triple-jump smash), hurting everything in it,
     * nearer harder, and throwing it out and up into the air, to hang there for the chain. In water, smaller.
     */
    private static void land(ServerPlayerEntity player, Caster caster, Config config) {
        caster.smashing = false;
        caster.smashLandedAt = now;
        caster.smashReadyAt = waitFor(caster, WAIT_SMASH, config.smashCooldownTicks, config);
        caster.airSteps = 0;
        caster.smashLast = null;
        if (!player.isAlive()) return;
        double fallen = Math.max(0.0D, caster.smashFrom - player.getY());
        float jumped = caster.smashSteps == 2 ? config.skyKickBonus : caster.smashSteps == 1 ? config.risingKickBonus : 1.0F;
        float water = player.isTouchingWater() ? 0.6F : 1.0F;
        double reach = Math.min(config.smashRadiusMax, config.smashRadius + config.smashRadiusPerBlock * fallen) * water;
        float hurt = Math.min(config.smashDamageMax, config.smashDamage + config.smashDamagePerBlock * (float) fallen) * jumped * water;
        Vec3d at = player.getPos();
        ServerWorld world = player.getServerWorld();
        Palette palette = paletteOf(player);
        event(player, EVENT_SMASH_LAND, at, new Vec3d(0.0D, 1.0D, 0.0D), (int) Math.round(fallen), (float) reach,
                palette.primary(), palette.secondary());
        float heavy = (float) Math.min(1.0D, fallen / 12.0D);
        sound(player, world, at, SoundEvents.ENTITY_GENERIC_EXPLODE, 1.0F + heavy, 0.8F);
        sound(player, world, at, SoundEvents.BLOCK_ANVIL_LAND, 0.6F + 0.4F * heavy, 0.6F);
        sound(player, world, at, SoundEvents.ENTITY_WARDEN_ATTACK_IMPACT, 1.2F, 0.8F);
        sound(player, world, at, SoundEvents.ENTITY_ZOMBIE_BREAK_WOODEN_DOOR, 0.7F, 0.6F);
        sound(player, world, at, SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT, 0.8F, 1.2F);
        if (heavy > 0.5F) sound(player, world, at, SoundEvents.ENTITY_WARDEN_SONIC_BOOM, 0.6F * heavy, 1.4F);
        for (LivingEntity near : world.getEntitiesByClass(LivingEntity.class, new Box(at, at).expand(reach, 3.0D, reach),
                entity -> entity != player && entity.isAlive() && !entity.isSpectator())) {
            Vec3d off = near.getPos().subtract(at);
            double flat = Math.sqrt(off.x * off.x + off.z * off.z);
            if (flat > reach || Math.abs(off.y) > 3.0D) continue;
            float share = 1.0F - (float) (flat / reach) * 0.6F;
            caster.doing = MOVE_SMASH;
            near.damage(damage(world, DAMAGE, player, player), hurt * share);
            caster.doing = -1;
            Vec3d away = horizontal(off);
            double knock = config.smashKnockback * share;
            PUSHES.add(new Push(near, new Vec3d(away.x * knock, 0.45D + 0.3D * share, away.z * knock), false));
            juggle(near, config);
        }
    }

    /**
     * Let go of crouching, the bubble bursts outward: it breaks (and must mend before it can be raised
     * again), and everything outside it within {@code burstReach} of its edge is hurt and thrown back, harder
     * the stronger it still was (an overcharged one hardest) and the nearer they stood. Whoever was inside it
     * is left be.
     */
    private static void burst(ServerPlayerEntity player, Caster caster, Config config) {
        float integrity = MathHelper.clamp(caster.bubbleHealth / Math.max(1.0F, config.bubbleHealth), 0.25F, config.bubbleOvercharge);
        float radius = bubbleRadius(caster, config);
        Vec3d centre = centreOf(player);
        List<LivingEntity> inside = new ArrayList<>(caster.guests);
        stopBubble(player, caster, true);
        // Burst, it takes longer to come back than broken.
        caster.bubbleReadyAt = now + config.burstCooldownTicks;
        caster.bubbleWaitLength = config.burstCooldownTicks;
        double reach = radius + config.burstReach;
        ServerWorld world = player.getServerWorld();
        Palette palette = paletteOf(player);
        event(player, EVENT_BURST, centre, centre, player.getId(), (float) reach, palette.primary(), palette.secondary());
        sound(player, world, centre, SoundEvents.ENTITY_GENERIC_EXPLODE, 1.0F, 1.3F);
        sound(player, world, centre, SoundEvents.BLOCK_BEACON_DEACTIVATE, 1.0F, 0.8F);
        sound(player, world, centre, SoundEvents.ENTITY_WARDEN_SONIC_BOOM, 0.4F + 0.2F * integrity, 1.6F);
        for (LivingEntity near : world.getEntitiesByClass(LivingEntity.class, new Box(centre, centre).expand(reach),
                entity -> entity != player && entity.isAlive() && !entity.isSpectator() && !inside.contains(entity))) {
            double distance = near.getBoundingBox().getCenter().distanceTo(centre);
            if (distance > reach) continue;
            float share = 1.0F - (float) (distance / reach) * 0.5F;
            caster.doing = MOVE_BURST;
            near.damage(damage(world, DAMAGE, player, player), config.burstDamage * integrity * share);
            caster.doing = -1;
            Vec3d away = horizontal(near.getPos().subtract(player.getPos()));
            double knock = config.burstKnockback * Math.min(1.5F, integrity) * share;
            PUSHES.add(new Push(near, new Vec3d(away.x * knock, 0.35D, away.z * knock), false));
        }
    }

    /**
     * {@code player}'s chain, to them alone: how long it is, how much harder their next hit lands, the move
     * that last linked it, how long it has left of how long it lasts, what became of it, what the last hit
     * did, whether a clash holds it, whether a spin shot is ready, how much of each wait it leaves and whether
     * the last hit was in the air.
     */
    private static void sendCombo(ServerPlayerEntity player, Caster caster, byte kind, byte move, float dealt) {
        Combo.told(player, caster, kind, move, dealt);
    }

    /**
     * A bolt that landed on nothing (2026-10-21: "if you fail a combo with your energy blast, a cooldown of
     * 1.5 seconds instead of 0.5"): the next waits until {@code boltMissCooldownTicks} after it was thrown,
     * and at least the usual wait after it missed.
     */
    static void missed(EnergyBoltEntity bolt) {
        if (!(bolt.getOwner() instanceof ServerPlayerEntity player)) return;
        Caster caster = CASTERS.get(player.getUuid());
        // Only a combo can be failed (2026-10-21): with no chain going, a miss is only a miss.
        if (caster == null || !chained(caster)) return;
        Config config = config();
        int until = Math.max(bolt.bornAt() + config.boltMissCooldownTicks, now + config.blastCooldownTicks);
        if (until <= caster.fireReadyAt) return;
        boltWait(player, caster, until - now);
        caster.waitLength[WAIT_BOLT] = Math.max(until - now, config.boltMissCooldownTicks);
    }

    /**
     * A firework pair gone off at {@code at} (2026-10-21: "the bigger the energy blast the bigger the
     * firework, and let it be an attack too"): everything living within {@code fireworkRadius} of it (more for
     * a bigger bolt) but its caster hurt, nearer harder, and thrown out from it; a link of the chain. The
     * firework itself is the clients', in both blasts' colours. {@code second} may already be gone.
     */
    static void firework(EnergyBoltEntity first, @Nullable EnergyBoltEntity second, Vec3d at) {
        if (!(first.getWorld() instanceof ServerWorld world)) return;
        EnergyBoltEntity bolt = first.kind() == EnergyBoltEntity.KIND_BOLT || second == null ? first : second;
        EnergyBoltEntity other = bolt == first ? second : first;
        float size = bolt.kind() == EnergyBoltEntity.KIND_BOLT ? bolt.charge() : 0.0F;
        Entity owner = bolt.getOwner();
        first.discard();
        if (second != null) second.discard();
        Config config = config();
        double radius = MathHelper.lerp(size, config.fireworkRadius, config.chargedFireworkRadius);
        float damage = MathHelper.lerp(size, config.fireworkDamage, config.chargedFireworkDamage);
        double knockback = MathHelper.lerp(size, config.fireworkKnockback, config.chargedFireworkKnockback);
        bolt.setMove(MOVE_FIREWORK);
        for (LivingEntity near : world.getEntitiesByClass(LivingEntity.class, new Box(at, at).expand(radius),
                entity -> entity != owner && entity.isAlive() && !entity.isSpectator())) {
            Vec3d centre = near.getBoundingBox().getCenter();
            double distance = centre.distanceTo(at);
            if (distance > radius) continue;
            float share = 1.0F - (float) (distance / radius) * 0.6F;
            near.damage(damage(world, DAMAGE, bolt, owner), damage * share);
            Vec3d away = centre.subtract(at);
            away = away.lengthSquared() < 1.0E-4D ? new Vec3d(0.0D, 1.0D, 0.0D) : away.normalize();
            double knock = knockback * share;
            PUSHES.add(new Push(near, new Vec3d(away.x * knock, 0.25D + Math.max(0.0D, away.y) * knock * 0.5D, away.z * knock), false));
        }
        int[] colours = other != null ? new int[] {bolt.colour(), bolt.colour2(), other.colour(), other.colour2()}
                : new int[] {bolt.colour(), bolt.colour2()};
        eventFar(world, owner != null ? owner.getId() : -1, EVENT_FIREWORK, at, at, -1, size, colours, 128.0D);
        LivingEntity thrower = owner instanceof LivingEntity threw ? threw : null;
        float loud = 1.0F + size;
        sound(thrower, world, at, SoundEvents.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 2.5F * loud, 0.8F - 0.2F * size);
        sound(thrower, world, at, SoundEvents.ENTITY_FIREWORK_ROCKET_BLAST_FAR, 3.0F * loud, 0.9F);
        sound(thrower, world, at, SoundEvents.ENTITY_GENERIC_EXPLODE, 0.8F + 0.8F * size, 1.3F - 0.3F * size);
        sound(thrower, world, at, SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT, 1.0F, 1.4F);
        sound(thrower, world, at, SoundEvents.BLOCK_AMETHYST_BLOCK_BREAK, 1.2F, 0.8F);
        if (size >= 0.75F) sound(thrower, world, at, SoundEvents.ENTITY_WARDEN_SONIC_BOOM, 0.6F * size, 1.4F);
    }

    // -------------------------------------------------------------------------
    // Paying: experience, then hunger, then health
    // -------------------------------------------------------------------------

    /**
     * Pays {@code points} of experience for a cast. With no experience left, the rest is paid in hunger;
     * with no hunger left, in health, never below {@code minHealth}: where that is not enough the caster
     * burns out and this returns false. Free in creative.
     */
    private static boolean spend(ServerPlayerEntity player, Caster caster, float points) {
        if (player.isCreative() || points <= 0.0F) return true;
        Config config = config();
        caster.owed += points;
        int owed = (int) caster.owed;
        if (owed <= 0) return true;
        caster.owed -= owed;

        int taken = Math.min(owed, experience(player));
        if (taken > 0) player.addExperience(-taken);
        int left = owed - taken;
        if (left <= 0) return true;

        HungerManager hunger = player.getHungerManager();
        if (hunger.getFoodLevel() > 0) {
            hunger.addExhaustion(left * config.hungerPerPoint);
            return true;
        }

        float health = player.getHealth() - left * config.healthPerPoint;
        if (health < config.minHealth) {
            if (player.getHealth() > config.minHealth) player.setHealth(config.minHealth);
            if (!burntOut(caster)) burnOut(player, caster);
            return false;
        }
        player.setHealth(health);
        if (now - caster.hurtSoundAt >= 10) {
            caster.hurtSoundAt = now;
            play(player, SoundEvents.ENTITY_PLAYER_HURT, 0.4F, 1.3F);
        }
        return true;
    }

    /** The bubble takes {@code damage}; false if that broke it. */
    private static boolean wear(ServerPlayerEntity player, Caster caster, float damage) {
        caster.bubbleHealth -= damage;
        return caster.bubbleHealth > 0.0F;
    }

    /** Wins {@code points} of experience back, a whole point at a time. */
    private static void earn(ServerPlayerEntity player, Caster caster, float points) {
        caster.won += points;
        int won = (int) caster.won;
        if (won <= 0) return;
        caster.won -= won;
        player.addExperience(won);
    }

    /** Nothing left to pay with: no experience, no hunger, health at the floor. */
    private static boolean drained(ServerPlayerEntity player, Config config) {
        return !player.isCreative() && experience(player) <= 0 && player.getHungerManager().getFoodLevel() <= 0
                && player.getHealth() <= config.minHealth + 0.01F;
    }

    /** All a caster could still pay, in points: their experience, their hunger, their health above the floor. */
    private static float reserve(LivingEntity entity, Config config) {
        if (!(entity instanceof ServerPlayerEntity player)) return 400.0F;
        if (player.isCreative()) return 1.0E6F;
        HungerManager hunger = player.getHungerManager();
        float food = (hunger.getFoodLevel() + hunger.getSaturationLevel()) * 4.0F / Math.max(0.01F, config.hungerPerPoint);
        float life = Math.max(0.0F, player.getHealth() - config.minHealth) / Math.max(0.01F, config.healthPerPoint);
        return experience(player) + food + life;
    }

    /**
     * Whether {@code player} has anything left to pay with: experience, hunger, or health above half a heart.
     * For the client too, which knows all three of its own player; the step on the air asks it.
     */
    public static boolean canAfford(PlayerEntity player) {
        return player.isCreative() || experience(player) > 0 || player.getHungerManager().getFoodLevel() > 0
                || player.getHealth() > 1.01F;
    }

    /** Every experience point they have, whatever their level: what the bar shows, counted. */
    static int experience(PlayerEntity player) {
        long level = player.experienceLevel;
        long below;
        if (level <= 16) {
            below = level * level + 6 * level;
        } else if (level <= 31) {
            below = (long) (2.5D * level * level - 40.5D * level + 360.0D);
        } else {
            below = (long) (4.5D * level * level - 162.5D * level + 2220.0D);
        }
        long points = below + Math.round(player.experienceProgress * player.getNextLevelExperience());
        return (int) Math.min(Integer.MAX_VALUE, Math.max(0L, points));
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    static Caster casterOf(LivingEntity entity) {
        return CASTERS.computeIfAbsent(entity.getUuid(), id -> {
            Caster caster = new Caster();
            Combo.adopt(id, caster);
            return caster;
        });
    }

    /** Everything a caster was doing stops, for one who left, lost the power or died. */
    static void end(LivingEntity entity) {
        Caster caster = CASTERS.get(entity.getUuid());
        if (caster == null) return;
        if (caster.clash != null) leave(caster.clash, entity, false);
        CASTERS.remove(entity.getUuid());
        // Their chain goes on as a plain one: without Sorcery, its moves are Combo's.
        Combo.adopt(entity.getUuid(), new Combo.Chain());
        if (entity instanceof ServerPlayerEntity player) {
            if (caster.bubble) stopBubble(player, caster, false);
            if (caster.riposte != null) release(caster.riposte);
            unslow(player, BEAM_SLOW);
            unslow(player, BEAM_CHARGE_ROOT);
            unslow(player, BUBBLE_SLOW);
            unslow(player, RIPOSTE_ROOT);
            unslow(player, MEND_SLOW);
            if (!player.isDisconnected()) sendState(player, null);
        } else {
            sendState(entity, null);
        }
    }

    private static void stopBubble(ServerPlayerEntity player, Caster caster, boolean broken) {
        if (!caster.bubble) return;
        caster.bubble = false;
        if (caster.mending) endMending(player, caster);
        caster.bubbleHealth = Math.min(caster.bubbleHealth, config().bubbleHealth);
        caster.resizeUntil = -1;
        for (LivingEntity guest : caster.guests) GUEST_OF.remove(guest.getUuid());
        caster.guests.clear();
        unslow(player, BUBBLE_SLOW);
        if (broken) {
            // A while before it can be raised again, whole.
            Config config = config();
            caster.bubbleReadyAt = now + config.bubbleBrokenCooldownTicks;
            caster.bubbleWaitLength = config.bubbleBrokenCooldownTicks;
            caster.bubbleHealth = config.bubbleHealth;
            event(player, EVENT_SHATTER);
            play(player, SoundEvents.BLOCK_GLASS_BREAK, 1.0F, 1.2F);
            play(player, SoundEvents.BLOCK_AMETHYST_BLOCK_BREAK, 1.0F, 0.8F);
            play(player, SoundEvents.ENTITY_ZOMBIE_VILLAGER_CURE, 0.3F, 2.0F);
        } else {
            // Let go: a wait before the next (2026-10-21: it was "very spammable"), shorter for a longer chain.
            Config config = config();
            caster.bubbleReadyAt = waitFor(caster, WAIT_SHIELD, config.bubbleCooldownTicks, config);
            caster.bubbleWaitLength = config.bubbleCooldownTicks;
            play(player, SoundEvents.BLOCK_BEACON_DEACTIVATE, 0.5F, 1.8F);
        }
    }

    private static boolean burntOut(Caster caster) {
        return now < caster.burnoutUntil;
    }

    private static void burnOut(ServerPlayerEntity player, Caster caster) {
        caster.burnoutUntil = now + config().burnoutTicks;
        caster.beamCharging = false;
        caster.pendingFirework = false;
        caster.bothSince = -1;
        unslow(player, BEAM_CHARGE_ROOT);
        if (caster.holding) fizzle(player);
        caster.holding = false;
        caster.throwQueued = false;
        caster.charge = 0.0F;
        caster.chargeTarget = 0.0F;
        event(player, EVENT_BURNOUT);
        play(player, SoundEvents.BLOCK_FIRE_EXTINGUISH, 0.6F, 1.4F);
    }

    private static void slow(ServerPlayerEntity player, UUID id, float by) {
        EntityAttributeInstance speed = player.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        if (speed == null || speed.getModifier(id) != null || by <= 0.0F) return;
        speed.addTemporaryModifier(new EntityAttributeModifier(id, "Sorcery", -by,
                EntityAttributeModifier.Operation.MULTIPLY_TOTAL));
    }

    private static void unslow(ServerPlayerEntity player, UUID id) {
        EntityAttributeInstance speed = player.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        if (speed != null) speed.removeModifier(id);
    }

    static DamageSource damage(World world, RegistryKey<DamageType> type, @Nullable Entity source,
                               @Nullable Entity attacker) {
        return new DamageSource(world.getRegistryManager().get(RegistryKeys.DAMAGE_TYPE).entryOf(type),
                source, attacker);
    }

    /** A caster's colours: their character's theme's ({@link SorceryThemes}), an echo's own, or the default violet. */
    public static Palette paletteOf(LivingEntity entity) {
        if(IllusionerCounterClash.captain(entity))return IllusionerCounterClash.COLOURS;
        Palette echo = SorceryEcho.paletteOf(entity);
        if (echo != null) return echo;
        return SorceryThemes.orDefault(parzival.cataclysm.character.CharacterSpellBookAssigner.characterOf(entity).orElse(null)).palette();
    }

    /** Everyone's two colours, in turn. */
    private static int[] palettes(List<LivingEntity> entities) {
        int[] colours = new int[entities.size() * 2];
        for (int i = 0; i < entities.size(); i++) {
            Palette palette = paletteOf(entities.get(i));
            colours[i * 2] = palette.primary();
            colours[i * 2 + 1] = palette.secondary();
        }
        return colours;
    }

    /** {@code sound} at {@code entity}, of their own Sorcery: in their style's voice ({@code PowerStyle#voiced}). */
    static void play(LivingEntity entity, SoundEvent sound, float volume, float pitch) {
        play(entity, entity, sound, volume, pitch);
    }

    /**
     * {@code sound} at {@code at}, of {@code whose} Sorcery: in whose style's voice, wherever it is heard. A hit's sounds
     * are the hitter's, played at the one hit (2026-12-08: "make them follow their hitter"). Whose null: nobody's, the
     * sound as it is.
     */
    static void play(@Nullable LivingEntity whose, LivingEntity at, SoundEvent sound, float volume, float pitch) {
        SoundEvent voiced = voiced(whose, sound);
        if (voiced == null) return;
        at.getWorld().playSound(null, at.getX(), at.getY(), at.getZ(), voiced, SoundCategory.PLAYERS, volume, pitch);
    }

    /**
     * {@code sound} at a point, nobody's: a clash's, which is everyone's in it, and the like. In the plain style's voice:
     * as it is, but for lightning's own sounds (2026-12-13), which nobody's style has.
     */
    private static void sound(ServerWorld world, Vec3d at, SoundEvent sound, float volume, float pitch) {
        sound(null, world, at, sound, volume, pitch);
    }

    /** {@code sound} at a point, of {@code whose} Sorcery: in whose style's voice; whose null for nobody's. */
    static void sound(@Nullable LivingEntity whose, ServerWorld world, Vec3d at, SoundEvent sound, float volume, float pitch) {
        SoundEvent voiced = voiced(whose, sound);
        if (voiced == null) return;
        world.playSound(null, at.x, at.y, at.z, voiced, SoundCategory.PLAYERS, volume, pitch);
    }

    /** What {@code whose} Sorcery plays for {@code sound}: their style's voice; nobody's, the plain style's. */
    @Nullable
    private static SoundEvent voiced(@Nullable LivingEntity whose, SoundEvent sound) {
        return whose == null ? PowerStyle.PLAIN.voiced(sound) : PowerStyles.of(SorceryPower.INSTANCE, whose).voiced(sound);
    }

    // -------------------------------------------------------------------------
    // Telling clients
    // -------------------------------------------------------------------------

    static void sync(LivingEntity entity, Caster caster) {
        Config config = config();
        int flags = (caster.holding && caster.charge < caster.chargeTarget ? CHARGING : 0) | (caster.holding ? LOADED : 0)
                | (caster.clash != null ? BEAM : 0) | (caster.bubble ? BUBBLE : 0)
                | (caster.parryUntil >= 0 && now <= caster.parryUntil ? PARRY : 0)
                | (caster.bubble && now < caster.resizeUntil ? RESIZING : 0)
                | (caster.mending ? MENDING : 0)
                | (caster.riposte != null ? RIPOSTE : 0)
                | (burntOut(caster) ? BURNT : 0)
                | (caster.smashing ? SMASHING : 0);
        int clash = caster.clash == null ? -1 : caster.clash.id;
        int riposte = caster.riposte == null ? -1 : caster.riposte.getId();
        float integrity = MathHelper.clamp(caster.bubbleHealth / Math.max(1.0F, config.bubbleHealth), 0.0F, config.bubbleOvercharge);
        float radius = bubbleRadius(caster, config);
        if (flags != caster.sentFlags || clash != caster.sentClash || riposte != caster.sentRiposte
                || Math.abs(caster.charge - caster.sentCharge) > 0.02F
                || Math.abs(integrity - caster.sentIntegrity) > 0.02F
                || Math.abs(radius - caster.sentRadius) > 0.01F
                || (flags != 0 && now % 20 == 0)) {
            caster.sentFlags = flags;
            caster.sentClash = clash;
            caster.sentRiposte = riposte;
            caster.sentCharge = caster.charge;
            caster.sentIntegrity = integrity;
            caster.sentRadius = radius;
            sendState(entity, caster);
        }
        if (entity instanceof ServerPlayerEntity player) syncWaits(player, caster, config);
    }

    /**
     * {@code player}'s waits, to them, whenever one starts or changes: each that is running, how long it has
     * left and how long it was, for the HUD's list ({@code SorceryCooldowns}).
     */
    private static void syncWaits(ServerPlayerEntity player, Caster caster, Config config) {
        int[] ends = {caster.fireReadyAt, caster.stunReadyAt, caster.parryReadyAt, caster.bubbleReadyAt, caster.smashReadyAt,
                caster.launcherReadyAt, caster.kickbackReadyAt, caster.kickReadyAt, caster.burnoutUntil};
        long signature = 17L;
        for (int end : ends) signature = signature * 31L + end;
        if (signature == caster.sentWaits) return;
        caster.sentWaits = signature;
        int[] lengths = {config.blastCooldownTicks, config.stunCooldownTicks, config.parryMissCooldownTicks, caster.bubbleWaitLength,
                config.smashCooldownTicks, config.launcherCooldownTicks, config.kickbackCooldownTicks, config.kickCooldownTicks,
                config.burnoutTicks};
        for (int i = 0; i < lengths.length; i++) if (caster.waitLength[i] > 0) lengths[i] = caster.waitLength[i];
        PacketByteBuf buf = PacketByteBufs.create();
        int running = 0;
        for (int end : ends) if (end > now) running++;
        buf.writeVarInt(running);
        for (int i = 0; i < ends.length; i++) {
            if (ends[i] <= now) continue;
            buf.writeByte(i);
            buf.writeVarInt(ends[i] - now);
            buf.writeVarInt(Math.max(ends[i] - now, lengths[i]));
        }
        ServerPlayNetworking.send(player, COOLDOWNS, buf);
    }

    /** For the echoes, which are not in the player list. */
    static void syncEcho(LivingEntity entity) {
        Caster caster = CASTERS.get(entity.getUuid());
        if (caster != null) sync(entity, caster);
    }

    /** What {@code entity} is doing, to them and everyone tracking them; a caster of null for nothing. */
    private static void sendState(LivingEntity entity, @Nullable Caster caster) {
        Config config = config();
        Palette palette = paletteOf(entity);
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(entity.getId());
        buf.writeVarInt(caster == null ? 0 : Math.max(0, caster.sentFlags));
        buf.writeInt(palette.primary());
        buf.writeInt(palette.secondary());
        buf.writeFloat(caster == null ? config.bubbleRadius : bubbleRadius(caster, config));
        buf.writeVarInt(caster == null || caster.clash == null ? -1 : caster.clash.id);
        buf.writeFloat(caster == null ? 0.0F : caster.charge);
        buf.writeFloat(caster == null ? 1.0F
                : MathHelper.clamp(caster.bubbleHealth / Math.max(1.0F, config.bubbleHealth), 0.0F, config.bubbleOvercharge));
        buf.writeVarInt(caster == null || caster.riposte == null ? -1 : caster.riposte.getId());
        buf.writeVarInt(caster == null || caster.riposte == null ? 0 : Math.max(0, caster.riposteUntil - now));
        for (ServerPlayerEntity viewer : PlayerLookup.tracking(entity)) {
            if (viewer != entity) ServerPlayNetworking.send(viewer, STATE, PacketByteBufs.copy(buf));
        }
        if (entity instanceof ServerPlayerEntity player) ServerPlayNetworking.send(player, STATE, buf);
    }

    /**
     * A clash, to everyone near enough to see or hear it: its members (none once it is over) and how hard
     * each one's beam is pushing, where their beams meet, how hard it is fought, how long since five came
     * into it (-1 for not), how long it has gone on.
     */
    private static void sendClash(Clash clash) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(clash.id);
        buf.writeVarInt(clash.members.size());
        for (int i = 0; i < clash.members.size(); i++) {
            buf.writeVarInt(clash.members.get(i).getId());
            buf.writeByte(Math.round(MathHelper.clamp(i < clash.strengths.length ? clash.strengths[i] : 1.0F, 0.0F, 1.0F) * 255.0F));
        }
        buf.writeDouble(clash.point.x);
        buf.writeDouble(clash.point.y);
        buf.writeDouble(clash.point.z);
        buf.writeFloat(clash.struggle);
        buf.writeVarInt(clash.overloadAt < 0 ? -1 : now - clash.overloadAt);
        buf.writeVarInt(Math.max(0, now - clash.startedAt));
        buf.writeVarInt(config().clashOverloadTicks);
        if(clash.wardBeam)buf.writeBoolean(true);
        for (ServerPlayerEntity viewer : PlayerLookup.around(clash.world, clash.point, 160.0D)) {
            ServerPlayNetworking.send(viewer, CLASH, PacketByteBufs.copy(buf));
        }
    }

    static void event(Entity entity, byte kind) {
        event(entity, kind, entity.getBoundingBox().getCenter());
    }

    /** At a point of its own: where a bubble was struck, where a bolt landed. */
    static void event(Entity entity, byte kind, Vec3d at) {
        event(entity, kind, at, at, -1);
    }

    static void event(Entity entity, byte kind, Vec3d at, Vec3d from, int other) {
        event(entity, kind, at, from, other, 1.0F);
    }

    /**
     * With a second point, a second entity, a strength and colours: where a lost clash broke from and who
     * won it, the way a stun blast flew and who cast it, the colours of the blasts that met.
     */
    static void event(Entity entity, byte kind, Vec3d at, Vec3d from, int other, float power, int... colours) {
        if (!(entity.getWorld() instanceof ServerWorld world)) return;
        eventFar(world, entity.getId(), kind, at, from, other, power, colours, 96.0D);
    }

    private static void eventFar(ServerWorld world, int id, byte kind, Vec3d at, Vec3d from, int other, float power,
                                 int[] colours, double radius) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(id);
        buf.writeByte(kind);
        buf.writeDouble(at.x);
        buf.writeDouble(at.y);
        buf.writeDouble(at.z);
        buf.writeDouble(from.x);
        buf.writeDouble(from.y);
        buf.writeDouble(from.z);
        buf.writeVarInt(other);
        buf.writeFloat(power);
        buf.writeVarInt(colours.length);
        for (int colour : colours) buf.writeInt(colour);
        for (ServerPlayerEntity viewer : PlayerLookup.around(world, at, radius)) {
            ServerPlayNetworking.send(viewer, EVENT, PacketByteBufs.copy(buf));
        }
    }

    // -------------------------------------------------------------------------
    // Configuration: config/cataclysm/sorcery.json
    // -------------------------------------------------------------------------

    /**
     * Every number of the kit, tuned with the game running. Costs and winnings are in experience points:
     * level 5 is 55 of them, level 10 is 160, level 30 is 1,395.
     */
    public static final class Config {
        /**
         * Version 2 paid in experience; 3 gave the bubble durability; 4 made the clash a game; 5 made Z a
         * stun blast and the clash its meeting, the bubble impenetrable and resizable, the parry a hold; 6
         * gave the clash weight, more players and the circles, the parry an answer, the bubble mending; 7
         * made the answer one press (X or Z), the mending overcharge, and added the step on the air; 8 made
         * the clash a tug of war, the step paid for, and added the chain and its moves; 9 curved the bolts,
         * spun the fourth of a run, paused the big hits, kept the chain through a clash and sent a clash's beam
         * in at whoever lets go or loses; 10 took the shield away from that again; 11 gave the new moves waits,
         * made the spin shot every third bolt, and gave a clash of five ten seconds, layers and a crystal
         * formation; 12 made the spin shot every second bolt and the stun blast able to take it, curved the stun
         * blast, added the firework, the bolt punch and the blowout, shorter waits for a longer chain, a longer
         * one after a miss, harder hits in the air and the floor under a clash, and left the ground be; 15
         * (2026-12-07) made the beam's push a nudge, its target pinned; 16 (2026-12-08) made the beam reach 50
         * blocks, of 40; 17 (2026-12-13) made fliers plummet. An older file is replaced (2026-12-07: "u can do new config versions ... its better for
         * testing").
         */
        static final int VERSION = 17;

        public int configVersion = VERSION;

        /** With no experience left: hunger per point owed, as exhaustion (4 is one food point or one of saturation). */
        public float hungerPerPoint = 1.0F;
        /** With no hunger left either: health per point owed. */
        public float healthPerPoint = 0.35F;
        /** Paying never takes health below this (half a heart); there the cast fizzles and the caster burns out. */
        public float minHealth = 1.0F;
        /** How long a caster who could not pay cannot cast. */
        public int burnoutTicks = 30;

        /** The smallest bolt and a fully charged one: what they cost, what they do, and the charged one's burst. */
        public float blastCost = 3.0F;
        public float chargedBlastCost = 10.0F;
        public float blastDamage = 4.0F;
        public float chargedBlastDamage = 12.0F;
        public float chargedBlastRadius = 2.5F;
        /** From nothing to full (middle mouse held, or towards what the wheel set); and how many sizes the wheel steps through. */
        public int chargeTicks = 40;
        public int sizeSteps = 8;
        /** Between bolts; at least the half second vanilla's hurt time ignores a second hit for. */
        public int blastCooldownTicks = 10;
        /** Blocks a tick: a bolt thrown with the view still, and one thrown with a full swing. */
        public float blastSpeed = 1.1F;
        public float swungBlastSpeed = 3.6F;
        /** How fast the view must be turning for a full swing, in degrees a tick (20 ticks a second). */
        public float fullSwingDegreesPerTick = 25.0F;
        /** A full swing's bolt hits this many times harder, and throws what it hits this far besides. */
        public float swungDamageMultiplier = 1.75F;
        public float swungKnockback = 0.8F;
        /** How far a bolt goes before it has shrunk to nothing, whatever its speed. */
        public float blastRange = 64.0F;
        /** What is left of a bolt's damage by the time it has nearly faded, as a share. */
        public float fadedDamageShare = 0.4F;

        /** The stun blast (Z): cost, the wait between them, speed and range, aim spread, and what it does. */
        public float stunCost = 5.0F;
        public int stunCooldownTicks = 60;
        public float stunSpeed = 1.7F;
        public int stunLifeTicks = 24;
        public float stunSpreadDegrees = 1.5F;
        public float stunDamage = 1.0F;
        public int stunTicks = 30;
        /**
         * A flier the stun catches plummets: pulled down this much faster each tick (blocks a tick), up to this fast, and
         * keeping this much of its way across each tick. Striking the ground at that speed is Kinetics' crash.
         */
        public float plummetGravity = 0.12F;
        public float plummetMaxSpeed = 2.0F;
        public float plummetGlide = 0.97F;

        /** How much slower a caster moves while in a clash, 0 to 1. */
        public float beamSlow = 0.3F;

        /**
         * Whether two stun blasts meeting still start a clash, and one thrown into a clash still joins it, as before
         * 2026-12-06. Off: Z is the stun blast and nothing else, and clashes are made of beams. The raid captains
         * answer beams only, whatever this is (2026-12-08: "Make it beams only").
         */
        public boolean stunBlastsClash = false;
        /** Two stun blasts clash only if they were fired within this many ticks of each other ({@code stunBlastsClash}). */
        public int duelWindowTicks = 30;

        /**
         * The beam of one's own (2026-12-06). X and Z held together for {@code beamTapTicks} begin its charge (either
         * let go of sooner, Z with a bolt is still the firework), {@code beamChargeTicks} long, the caster slowed by
         * {@code beamChargeSlow}; with a chain of {@code beamChainLinks} or more going, it comes out at once. It takes
         * {@code beamLevels} levels to start (none in creative) and drains {@code beamLevelsPerSecond} levels a
         * second while it is out, down to nothing, where it goes out and the caster burns out.
         */
        public int beamTapTicks = 6;
        public int beamChargeTicks = 40;
        public float beamChargeSlow = 0.9F;
        public int beamChainLinks = 10;
        public int beamLevels = 100;
        public float beamLevelsPerSecond = 5.0F;
        /**
         * How far it reaches (and how far whom it is locked on may get before it goes out), how many blocks a tick it
         * reaches out, how much of the way to where it aims its tip goes each tick (1: at once), how often it hurts
         * what it is on, how much (before the caster's levels and chain), and how far each hit nudges them back along
         * it (they are pinned, so only this: blocks a tick of speed, level). An echo's beam does
         * {@code echoBeamDamage} and lasts {@code echoBeamTicks}.
         */
        public float beamRange = 50.0F;
        public float beamReachPerTick = 4.0F;
        public float beamFollow = 0.6F;
        public int beamHitTicks = 10;
        public float beamDamage = 5.0F;
        public float beamPush = 0.06F;
        /**
         * The beam needs a living thing to come out on: the first along the look within {@code beamRange}, each
         * counted this much bigger all round, so that the aim need not be dead on.
         */
        public float beamAimMargin = 0.5F;
        public float echoBeamDamage = 2.0F;
        public int echoBeamTicks = 60;
        /**
         * Two beams passing this close lock in a clash. A beam parried starts one this far along the way from its
         * caster's hand to the parrier's.
         */
        public float beamClashDistance = 1.0F;
        public float beamParryMeet = 0.6F;
        /** A stun blast this close to a clash's meeting point or one of its beams joins its caster to it. */
        public float clashJoinRange = 1.6F;
        /** Each in a clash pays this a second. */
        public float clashCostPerSecond = 9.0F;
        /**
         * The meeting point: how much of its speed it keeps each tick, how fast it can go, how hard the beams
         * drag it sideways towards where they aim, how much more a shorter beam drags it (the power of one
         * over its length), how far it drifts a tick towards whoever of two has less to pay with, and its
         * tremble.
         */
        public float clashDamping = 0.86F;
        public float clashMaxSpeed = 0.45F;
        public float clashAimPull = 0.11F;
        public float clashLeverage = 2.0F;
        public float clashDrift = 0.004F;
        public float clashWobble = 0.006F;
        /**
         * The tug: how hard a straight beam pushes the meeting point on along its line (cancelled by the
         * others while they are straight too), how far out of line (degrees, seen from the caster's hand)
         * bends a beam to all but nothing, how hard the beams draw it back into line, how long a beam can be
         * at full strength, and over how much more it weakens.
         */
        public float clashBeamPush = 0.04F;
        public float clashBuckleDegrees = 30.0F;
        public float clashStraighten = 0.018F;
        public float clashBeamReach = 14.0F;
        public float clashBeamFalloff = 10.0F;
        /** How hard a strike shoves it the way the striker looks: perfect, good, just in time; a miss jolts it back. */
        public float clashHitPerfect = 0.14F;
        public float clashHitGood = 0.08F;
        public float clashHitOk = 0.035F;
        public float clashHitMissRecoil = 0.05F;
        /** The least time between one caster's strikes. */
        public int clashStrikeCooldownTicks = 5;
        /** It reaching this close to someone's hand, they lose. */
        public float clashLossRange = 1.5F;
        /**
         * The fervour: after how many seconds everything in a clash starts pushing harder, how much more each
         * second after, and at most (2026-10-21).
         */
        public float clashFervourAfterSeconds = 10.0F;
        public float clashFervourPerSecond = 0.06F;
        public float clashFervourMax = 4.0F;
        /** A beam bent past this many degrees for this many ticks snaps the clash; and so does going on past this many seconds. */
        public float clashSnapDegrees = 50.0F;
        public int clashSnapTicks = 10;
        public int clashMaxSeconds = 120;
        /** What a snapped clash costs everyone in it, in experience points. */
        public int clashSnapCost = 160;
        /** How hard everyone is thrown apart as a clash starts (players slide away on their own client). */
        public float clashOpeningPush = 0.45F;
        /** How long after it starts, or after someone comes into it, before anybody can lose. */
        public int clashGraceTicks = 20;
        /** Five in it: how long it swells before it goes off, how far it reaches, what it does. */
        public int clashOverloadTicks = 200;
        public float clashOverloadRadius = 24.0F;
        public float clashOverloadDamage = 30.0F;
        public float clashOverloadMemberDamage = 16.0F;
        public float clashOverloadKnockback = 3.0F;
        /** How near the ground a clash's meeting point may come, in blocks (2026-10-21: "always at least one block above"). */
        public float clashFloor = 1.0F;
        /**
         * What losing does, as {@link #GRAND_DAMAGE}: this, more each second the clash went on, up to the
         * most; and the knockback, the same way. Armour takes its share.
         */
        public float duelLossDamage = 40.0F;
        public float duelLossDamagePerSecond = 1.5F;
        public float duelLossDamageMax = 80.0F;
        public float duelKnockback = 1.6F;
        public float duelKnockbackPerSecond = 0.08F;
        public float duelKnockbackMax = 4.0F;
        /** The wind off a clash: how far from the beams it reaches, and how hard it pushes at the beam. */
        public float duelWindRange = 2.5F;
        public float duelWindPush = 0.25F;

        public float parryCost = 1.0F;
        public int parryWindowTicks = 10;
        /** After a parry nothing struck. */
        public int parryMissCooldownTicks = 20;
        public float parryRefund = 4.0F;
        /** This many jumps break a parry's hold. */
        public int holdJumpsToEscape = 5;
        /**
         * A melee hit parried: how long both are locked for the answer, and what the answer does: X's blast
         * (damage, knockback), Z's stun blast (damage, knockback, and the stun), a plain hit's extra
         * knockback, and how hard both are thrown apart when there is no answer.
         */
        public int riposteTicks = 30;
        public float riposteDamage = 9.0F;
        public float riposteKnockback = 2.4F;
        public float riposteStunDamage = 2.0F;
        /** Z's answer throws them this hard once the hit's pause is over, as the kickback throws, onto ice: they slide far. */
        public float riposteStunKnockback = 1.6F;
        public float riposteMeleeKnockback = 1.6F;
        public float riposteFailPush = 0.9F;

        /** Holding right-click this long turns the parry into the bubble. */
        public int bubbleAfterTicks = 6;
        public float bubbleCostPerSecond = 4.0F;
        /** Experience the bubble costs for each point of damage it soaks, and for each projectile it turns. */
        public float bubbleCostPerDamage = 0.0F;
        public float bubbleProjectileCost = 1.0F;
        /** How much damage the bubble takes before it breaks, and how fast it mends while lowered. */
        public float bubbleHealth = 30.0F;
        public float bubbleRegenPerSecond = 4.0F;
        /**
         * Pouring power into it with Z: how fast, the experience each point costs (half as much again past
         * whole), how far past whole it goes (times its health), how fast that drains once Z is let go, and
         * how much slower the caster moves meanwhile.
         */
        public float mendPerSecond = 20.0F;
        public float mendCostPerHealth = 3.5F;
        public float bubbleOvercharge = 2.0F;
        public float overchargeDrainPerSecond = 3.0F;
        public float mendSlow = 0.7F;

        /**
         * The step on the air: whether there is one (how many and how high are the client's: two, a small
         * step), and what each costs.
         */
        public boolean airSteps = true;
        public float stepCost = 2.0F;
        /**
         * Letting go of the bubble crouching bursts it: whether it does, and what it does to everything
         * within {@code burstReach} of its edge (times how strong it still was).
         */
        public boolean bubbleBurst = true;
        public float burstDamage = 4.0F;
        public float burstKnockback = 1.5F;
        public float burstReach = 2.5F;
        /** Broken, it cannot be raised again for this long; it is whole again after. */
        public int bubbleBrokenCooldownTicks = 60;
        /** Let go of, it cannot be raised again for this long (2026-10-21). */
        public int bubbleCooldownTicks = 70;
        /** What a projectile other than a bolt does to the bubble; a bolt does its own damage. */
        public float bubbleProjectileDamage = 4.0F;
        /** Its size: to start with, the smallest and largest the wheel makes it, a notch, and the moment after. */
        public float bubbleRadius = 1.6F;
        public float bubbleMinRadius = 1.2F;
        public float bubbleMaxRadius = 4.0F;
        public float bubbleResizeStep = 0.4F;
        public int bubbleResizeWindowTicks = 15;
        public float bubbleSlow = 0.4F;

        /** Won back for a landed move and a landed plain hit, times the chain's multiplier. */
        public float boltHitPoints = 1.0F;
        public float meleeHitPoints = 0.5F;
        /**
         * The chain: how long after a hit the next must land to link it, how much harder each link makes
         * the next (twice that for a different move than the last), and the most it can make a hit, as times.
         */
        /** Read by nothing since 2026-10-21: the chain's numbers are {@code combos.json}'s ({@link Combo.Config}). */
        public int chainWindowTicks = 50;
        public float chainStep = 0.08F;
        public float chainMax = 2.0F;
        /** Bolts landed in a row before the next one (or the next stun blast) goes as if thrown with a full swing. */
        public int spinStreak = 2;
        /**
         * A stun blast on a spin shot: so many times faster (3.9 blocks a tick at most), and holding what it
         * hits this long instead of {@code stunTicks}.
         */
        public float spunStunSpeed = 1.6F;
        public int spunStunTicks = 60;
        /**
         * A bolt that lands on nothing: the next waits until this long after it was thrown (and at least the
         * usual wait after it missed).
         */
        public int boltMissCooldownTicks = 30;
        /**
         * The chain shortens the waits between moves: this much less for each link, this much less at most
         * (a bolt's never below the half second vanilla's hurt time ignores a second hit for).
         */
        public float comboCooldownStep = 0.04F;
        public float comboCooldownMost = 0.5F;
        /** A hit of the chain landing in the air (the caster or what it hits): so many times harder; both, this. */
        public float airComboBonus = 1.15F;
        public float airComboBothBonus = 1.3F;
        /** The bolt punch (a hit holding a bolt): what it adds to the hit for the smallest bolt and a full one, and how far it throws. */
        public float boltPunchDamage = 5.0F;
        public float chargedBoltPunchDamage = 14.0F;
        public float boltPunchKnockback = 1.0F;
        public float chargedBoltPunchKnockback = 2.6F;
        /** The blowout (a bolt, a stun blast, a bolt): so many times harder again, and how far and high it throws. */
        public float blowoutBonus = 1.25F;
        public float blowoutKnockback = 2.6F;
        public float blowoutLift = 0.55F;
        /**
         * The firework (a bolt and a stun blast thrown together): whether there is one, how close together the
         * two must be thrown, how far off they meet at most and how far apart they bow on the way; and, for the
         * smallest bolt and a full one, how far it reaches, what it does and how hard it throws.
         */
        public boolean fireworks = true;
        public int fireworkWindowTicks = 4;
        public float fireworkRange = 24.0F;
        public float fireworkBow = 1.6F;
        public float fireworkRadius = 3.0F;
        public float chargedFireworkRadius = 6.0F;
        public float fireworkDamage = 6.0F;
        public float chargedFireworkDamage = 16.0F;
        public float fireworkKnockback = 0.9F;
        public float chargedFireworkKnockback = 1.8F;
        /** How long a big move of the chain holds whoever it hit still before it sends them: its weight. */
        public int hitPauseTicks = 3;
        /**
         * A clash let go of (Z) or lost: how long the winner's beam takes to go on into whoever did, and how
         * much of what the winner's chain adds to a hit it adds to it.
         */
        public int breakBeamTicks = 12;
        public int lossBeamTicks = 4;
        public float clashComboShare = 0.5F;
        /**
         * A clash let go of (2026-12-07): how far clear of the body of whoever let go the winner's beam must point,
         * in blocks, to go on past them and strike behind them instead of into them. A block: a tug bends beams by
         * tens of degrees, and letting go is meant to be safe only when it has been dragged clearly off them.
         */
        public float letGoMissMargin = 1.0F;
        /**
         * Bolts curve as they fly (2026-10-21): whether, and how far out of line at most, as a share of how
         * far they are thrown and in blocks; still arriving where they were aimed, and never into a wall on
         * the way (a curve that would be is turned another way, flattened, or straightened).
         */
        public boolean boltCurve = true;
        public float boltCurveShare = 0.12F;
        public float boltCurveMax = 1.8F;
        /** The stun blast's curve, flatter; and how near two that could clash must pass to draw together. */
        public float stunCurveShare = 0.08F;
        public float stunCurveMax = 1.2F;
        public float stunSeekRange = 3.5F;
        /**
         * Hits on the Sorcery slot: a string of them is hits no more than {@code stringWindowTicks} apart and
         * no fewer than {@code stringMinTicks}; the third is a kickback, paid for, harder by this much and
         * throwing them this far.
         */
        /** Read by nothing since 2026-10-21: {@code combos.json}'s. */
        public int stringWindowTicks = 30;
        public int stringMinTicks = 6;
        public float kickbackCost = 2.0F;
        public float kickbackDamage = 3.5F;
        public float kickbackKnockback = 2.0F;
        /** What a sorcerer's plain hit (a strike, a backstab) adds, the power in it (2026-10-21: "physically more powerful"). */
        public float jabDamage = 1.0F;
        /** A hit crouching: the launcher, paid for, harder by this much, throwing them up this fast; and the wait after one. */
        public float launcherCost = 3.0F;
        public float launcherDamage = 2.5F;
        public float launcherLift = 0.9F;
        public int launcherCooldownTicks = 60;
        /**
         * A hit after a step on the air: the double-jump kick (one step) and the triple-jump kick (two), paid
         * for, so many times harder, and how far they kick; and a bolt thrown after one step or two, so many
         * times harder.
         */
        public float kickCost = 2.0F;
        /** The waits after a kickback, after a kick (either), and after the bubble is burst (longer than broken). */
        public int kickbackCooldownTicks = 40;
        public int kickCooldownTicks = 24;
        public int burstCooldownTicks = 100;
        /**
         * The spin (2026-10-22): what a quarter turn, a half, three quarters and a whole one add, how far each
         * throws, and how far round you a whole one throws everyone else.
         */
        public float[] spinDamage = {2.0F, 3.5F, 5.5F, 8.0F};
        public float[] spinKnockback = {0.9F, 1.3F, 1.8F, 2.4F};
        public float spinSweepRadius = 3.0F;
        /** A hit at a sprint and one falling on them: what each adds; how far the lunge throws, how hard the plunge drives them down. */
        public float lungeDamage = 2.5F;
        public float lungeKnockback = 1.5F;
        public float plungeDamage = 2.5F;
        public float plungeKnockdown = 0.9F;
        public float risingKickBonus = 1.45F;
        public float skyKickBonus = 1.8F;
        public float risingKickKnockback = 1.3F;
        public float skyKickKnockback = 2.1F;
        public float airBoltBonus = 1.25F;
        public float skyBoltBonus = 1.5F;
        /** Anything paralysed, hit with anything of Sorcery's: so many times harder, and the stun is over. */
        public float shatterBonus = 1.5F;
        /** Thrown up by the chain: how long it hangs there, and how hard each hit pops it back up (less each time). */
        public int juggleTicks = 40;
        public float jugglePop = 0.42F;
        /**
         * The smash down: whether there is one, its cost, how steeply down the look must be (degrees) and how
         * high above the ground, how fast the dive starts; the shockwave's damage and reach, and how much more
         * of each for every block fallen, to the most; how hard it throws; the wait after one; and what being
         * spiked on the way down does.
         */
        public boolean smash = true;
        public float smashCost = 6.0F;
        public float smashPitch = 50.0F;
        public float smashMinHeight = 1.5F;
        public float smashSpeed = 1.6F;
        public float smashDamage = 4.0F;
        public float smashDamagePerBlock = 0.6F;
        public float smashDamageMax = 14.0F;
        public float smashRadius = 2.5F;
        public float smashRadiusPerBlock = 0.25F;
        public float smashRadiusMax = 6.0F;
        public float smashKnockback = 0.9F;
        public int smashCooldownTicks = 60;
        public float spikeDamage = 3.0F;

        void sanitize() {
            chargeTicks = Math.max(1, chargeTicks);
            sizeSteps = Math.max(1, sizeSteps);
            blastSpeed = Math.max(0.1F, blastSpeed);
            swungBlastSpeed = MathHelper.clamp(swungBlastSpeed, blastSpeed, 3.9F);
            stunSpeed = MathHelper.clamp(stunSpeed, 0.1F, 3.9F);
            stunLifeTicks = Math.max(1, stunLifeTicks);
            beamSlow = MathHelper.clamp(beamSlow, 0.0F, 1.0F);
            beamTapTicks = Math.max(1, beamTapTicks);
            beamChargeTicks = Math.max(1, beamChargeTicks);
            beamChargeSlow = MathHelper.clamp(beamChargeSlow, 0.0F, 1.0F);
            beamChainLinks = Math.max(1, beamChainLinks);
            beamLevels = Math.max(0, beamLevels);
            beamLevelsPerSecond = Math.max(0.0F, beamLevelsPerSecond);
            beamRange = Math.max(2.0F, beamRange);
            beamReachPerTick = Math.max(0.1F, beamReachPerTick);
            beamFollow = MathHelper.clamp(beamFollow, 0.05F, 1.0F);
            beamHitTicks = Math.max(1, beamHitTicks);
            beamAimMargin = MathHelper.clamp(beamAimMargin, 0.0F, 2.0F);
            echoBeamTicks = Math.max(1, echoBeamTicks);
            beamClashDistance = Math.max(0.1F, beamClashDistance);
            beamParryMeet = MathHelper.clamp(beamParryMeet, 0.1F, 0.9F);
            bubbleSlow = MathHelper.clamp(bubbleSlow, 0.0F, 1.0F);
            bubbleAfterTicks = Math.max(1, bubbleAfterTicks);
            bubbleMinRadius = Math.max(0.6F, bubbleMinRadius);
            bubbleMaxRadius = Math.max(bubbleMinRadius, bubbleMaxRadius);
            bubbleRadius = MathHelper.clamp(bubbleRadius, bubbleMinRadius, bubbleMaxRadius);
            chainMax = Math.max(1.0F, chainMax);
            spinStreak = Math.max(1, spinStreak);
            spunStunSpeed = Math.max(0.1F, spunStunSpeed);
            spunStunTicks = Math.max(1, spunStunTicks);
            boltMissCooldownTicks = Math.max(0, boltMissCooldownTicks);
            comboCooldownStep = Math.max(0.0F, comboCooldownStep);
            comboCooldownMost = MathHelper.clamp(comboCooldownMost, 0.0F, 0.9F);
            fireworkWindowTicks = Math.max(0, fireworkWindowTicks);
            fireworkRange = Math.max(2.0F, fireworkRange);
            fireworkRadius = Math.max(0.5F, fireworkRadius);
            chargedFireworkRadius = Math.max(0.5F, chargedFireworkRadius);
            stunSeekRange = Math.max(0.0F, stunSeekRange);
            clashFloor = MathHelper.clamp(clashFloor, 0.0F, 3.0F);
            hitPauseTicks = MathHelper.clamp(hitPauseTicks, 1, 10);
            breakBeamTicks = Math.max(1, breakBeamTicks);
            lossBeamTicks = Math.max(1, lossBeamTicks);
            letGoMissMargin = MathHelper.clamp(letGoMissMargin, 0.0F, 4.0F);
            chainWindowTicks = Math.max(1, chainWindowTicks);
            clashBuckleDegrees = Math.max(1.0F, clashBuckleDegrees);
            juggleTicks = Math.max(1, juggleTicks);
            smashSpeed = MathHelper.clamp(smashSpeed, 0.1F, 3.9F);
            if (spinDamage == null || spinDamage.length != 4) spinDamage = new float[] {2.0F, 3.5F, 5.5F, 8.0F};
            if (spinKnockback == null || spinKnockback.length != 4) spinKnockback = new float[] {0.9F, 1.3F, 1.8F, 2.4F};
            minHealth = Math.max(0.5F, minHealth);
            bubbleHealth = Math.max(1.0F, bubbleHealth);
            holdJumpsToEscape = Math.max(1, holdJumpsToEscape);
            clashDamping = MathHelper.clamp(clashDamping, 0.0F, 0.99F);
            clashMaxSpeed = Math.max(0.01F, clashMaxSpeed);
            clashOverloadTicks = Math.max(1, clashOverloadTicks);
            clashStrikeCooldownTicks = Math.max(1, clashStrikeCooldownTicks);
            riposteTicks = Math.max(1, riposteTicks);
            bubbleOvercharge = Math.max(1.0F, bubbleOvercharge);
            mendSlow = MathHelper.clamp(mendSlow, 0.0F, 1.0F);
        }
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = FabricLoader.getInstance().getConfigDir().resolve("cataclysm/sorcery.json");
    private static Config config;
    private static long configModified = -1L;
    private static long nextConfigCheck;

    static Config config() {
        long time = System.currentTimeMillis();
        if (config != null && time < nextConfigCheck) return config;
        nextConfigCheck = time + 2000L;
        try {
            long modified = Files.exists(CONFIG_PATH) ? Files.getLastModifiedTime(CONFIG_PATH).toMillis() : -1L;
            if (config != null && modified == configModified) return config;
            Config read = null;
            if (modified >= 0L) {
                try (Reader reader = Files.newBufferedReader(CONFIG_PATH)) {
                    read = GSON.fromJson(reader, Config.class);
                }
            }
            // An older file's numbers mean something else now: start again from the defaults.
            if (read == null || read.configVersion != Config.VERSION) read = new Config();
            read.sanitize();
            Files.createDirectories(CONFIG_PATH.getParent());
            try (Writer writer = Files.newBufferedWriter(CONFIG_PATH)) {
                GSON.toJson(read, writer);
            }
            configModified = Files.getLastModifiedTime(CONFIG_PATH).toMillis();
            config = read;
        } catch (Exception failed) {
            if (config == null) {
                config = new Config();
                config.sanitize();
            }
        }
        return config;
    }
}
