package parzival.cataclysm.character.build.power.morphing;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityGroup;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.Flutterer;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.Saddleable;
import net.minecraft.entity.ai.RangedAttackMob;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.ai.control.AquaticMoveControl;
import net.minecraft.entity.ai.control.FlightMoveControl;
import net.minecraft.entity.ai.pathing.BirdNavigation;
import net.minecraft.entity.ai.pathing.SwimNavigation;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.sound.SoundEvents;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.AmbientEntity;
import net.minecraft.entity.mob.AbstractPiglinEntity;
import net.minecraft.entity.mob.AbstractSkeletonEntity;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.mob.EndermanEntity;
import net.minecraft.entity.mob.EvokerEntity;
import net.minecraft.entity.mob.FlyingEntity;
import net.minecraft.entity.mob.GhastEntity;
import net.minecraft.entity.mob.GiantEntity;
import net.minecraft.entity.mob.IllagerEntity;
import net.minecraft.entity.mob.PhantomEntity;
import net.minecraft.entity.mob.VexEntity;
import net.minecraft.entity.mob.WitchEntity;
import net.minecraft.entity.mob.WaterCreatureEntity;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.RavagerEntity;
import net.minecraft.entity.mob.SpiderEntity;
import net.minecraft.entity.passive.AbstractHorseEntity;
import net.minecraft.entity.passive.AllayEntity;
import net.minecraft.entity.passive.CamelEntity;
import net.minecraft.entity.passive.ChickenEntity;
import net.minecraft.entity.passive.CowEntity;
import net.minecraft.entity.passive.DolphinEntity;
import net.minecraft.entity.passive.LlamaEntity;
import net.minecraft.entity.passive.MerchantEntity;
import net.minecraft.entity.passive.GoatEntity;
import net.minecraft.entity.passive.IronGolemEntity;
import net.minecraft.entity.passive.BeeEntity;
import net.minecraft.entity.passive.PandaEntity;
import net.minecraft.entity.passive.RabbitEntity;
import net.minecraft.entity.passive.SheepEntity;
import net.minecraft.entity.passive.SnifferEntity;
import net.minecraft.entity.passive.SquidEntity;
import net.minecraft.entity.passive.WolfEntity;
import net.minecraft.fluid.Fluids;
import net.minecraft.entity.player.PlayerAbilities;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.RangedWeaponItem;
import net.minecraft.item.TridentItem;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.network.packet.s2c.play.DamageTiltS2CPacket;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import parzival.cataclysm.Cataclysm;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.block.Block;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;

/**
 * What a player borrows from whatever they are morphed into.
 *
 * <h2>Advantages are real; harm is theatre</h2>
 * <p>Anything that makes the disguise work — flight, gills, climbing, not minding fire — is
 * genuine, because a bat that cannot fly reads as a costume rather than a bat. Anything that
 * <em>hurts</em> is faked. An undead morph burns in the sun exactly as a zombie does: it catches
 * light, it flashes red, it groans — and the player's health never moves. The costume burns, not the
 * man inside it.</p>
 *
 * <h2>Families, not a list of mobs</h2>
 * <p>Nothing here matches on a registry id. Traits are derived from <em>what a mob is</em>, using
 * vanilla's own classification — {@link EntityGroup}, the navigation it builds, the base class it
 * extends, {@link EntityType#isFireImmune()}. A name list would need an entry per mob, would say
 * nothing about the hundreds it didn't mention, and would silently ignore every modded mob on the
 * server. Deriving it means a modded skeleton burns in daylight because it extends the same base,
 * without this file ever having heard of it.</p>
 *
 * <h2>How a type is classified</h2>
 * <p>Several of these questions can only be answered by an <em>instance</em> — navigation is built
 * in the constructor, {@code getGroup()} is an instance method, and a mob's voice is protected. So a
 * throwaway probe entity is created once per {@link EntityType}, interrogated, and discarded; only
 * the resulting {@link Profile} is kept. The probe is never added to a world. A modded constructor
 * that throws outside a spawn is caught and cached as "no traits", so one badly-behaved mob costs
 * that mob its traits rather than crashing the tick.</p>
 *
 * <h2>Interaction with the god powers</h2>
 * <p>Checked, per the spec. Flight sits on top of {@code GodAbility}'s kinetic-death clamp without
 * conflict — flight prevents the fall rather than surviving it — and the one sharp edge, losing
 * flight in mid-air, is handled explicitly below. Fire immunity cancels damage outright through
 * {@code ALLOW_DAMAGE}, so it wins over Axel's {@code modifyAppliedDamage} multiplier, which is the
 * right way round: immunity should beat a multiplier.</p>
 */
public final class MorphTraits {

    public enum Trait {
        /** Real: flight, granted through {@link PlayerAbilities} and steered by eye. See {@code MorphWings}. */
        FLIGHT,
        /** Real: breathes water and swims at pace. */
        AQUATIC,
        /** Real: fire and lava do nothing. */
        FIRE_IMMUNE,
        /** Real: climbs sheer walls, spider-style. */
        WALL_CLIMB,
        /** Real: other players can sit on you. */
        RIDEABLE,
        /** Real: catches light in the sun and burns for it, the way the mob would. */
        DAYLIGHT_BURN,
        /** Real: breathes water and cannot breathe air — a fish out of water dies of it. */
        DROWNS_IN_AIR,
        /** Real: water and rain hurt, as they do an enderman, a blaze, a snow golem, a strider. */
        HURT_BY_WATER,
        /** Real: lands as the mob does, without hurting itself. */
        NO_FALL_DAMAGE,
        /** Real: lays eggs on the mob's own clock. No button; a chicken does not decide to. */
        LAYS_EGGS,
        /** Real: has something to hold a weapon with. A cow has not. */
        HANDS,
        /** Real: stands on lava the way a strider does. */
        LAVA_WALK,
        /** Real: hits like an iron golem — both arms up, and the target goes with them. */
        SLAM,
        /** Real: hits like a ravager — the target leaves, mostly sideways. */
        BATTER,
        /** Real: will not stand still for water, rain or an arrow. */
        TELEPORTS,
        /** Real: hits like an iron golem, a ravager or neither — see the entries above. */
        ;

        // Nothing here is fake any more. MILKABLE, SHEARABLE, FUSE_ILLUSION and FIREBALL_ILLUSION
        // were the last of the costume: a cow you could milk into something that was not milk, a
        // sheep you could shear for no wool. A form copies the mob's biology now, so a trait that
        // hands back a prop is worse than not having the trait at all.
    }

    /**
     * What the action key does in this form.
     *
     * <p>One field rather than an activated trait each. Every form resolves to exactly one of these,
     * so the question "what does {@code X} do as a bee" has a single answer instead of depending on
     * which of a dozen booleans happened to be tested first — which is what made a camel jump like a
     * horse and a llama jump instead of spitting.</p>
     *
     * <p>{@link #VOICE} is the floor, not a gap: a mob with nothing else to offer speaks. Every
     * living thing in the game therefore has <em>something</em> on the key.</p>
     */
    public enum Action {
        /** Fuse, swell, bang, no blast. */
        FUSE,
        /** Wind up and spit an inert fireball. */
        FIREBALL,
        /** Fangs that erupt, shove and never bite. */
        FANGS,
        /** Spit that lands with a shove and no sting. */
        SPIT,
        /** A camel's long, low lunge. */
        DASH,
        /** A horse's vertical bound. */
        JUMP,
        /** A rabbit's short, springy hop. */
        HOP,
        /** A goat's headlong charge. */
        RAM,
        /** Lay an egg nobody can pick up. */
        EGG,
        /** Root about and turn up a seed that isn't there. */
        SNIFF,
        /** A real teleport, bounded, to whatever is being looked at. */
        BLINK,
        /** A dragon fireball that arrives and leaves nothing behind. */
        DRAGON_BREATH,
        /** A cloud of ink. */
        INK,
        /** A sneeze. */
        SNEEZE,
        /** A sting that shoves and costs the bee nothing. */
        STING,
        /** Whatever noise this mob makes. The universal fallback. */
        VOICE
    }

    /**
     * Everything derived from one entity type: what it can do, what it sounds like, and where its
     * eyes are.
     */
    public record Profile(boolean living, Set<Trait> traits, Action action, SoundEvent ambient,
                          SoundEvent hurt, float volume, float eyeHeight, double speedMultiplier,
                          double sprintMultiplier, double attackDamage, double maxHealth,
                          Class<? extends Entity> formClass) {
        boolean has(Trait trait) {
            return traits.contains(trait);
        }
    }

    /** A player's own numbers, which are what every form is measured against. */
    private static final double PLAYER_BASE_ATTACK = 1.0D;
    private static final double PLAYER_BASE_HEALTH = 20.0D;

    private static final Profile BLANK = new Profile(
            false, EnumSet.noneOf(Trait.class), Action.VOICE, null, null, 1.0F, -1.0F, 1.0D, 1.0D,
            PLAYER_BASE_ATTACK, PLAYER_BASE_HEALTH, null);

    /**
     * Movement speed comes from the mob's own speed attribute, calibrated against a player.
     *
     * <p>An earlier version scaled by <em>size</em>, and it was far too generous: almost every mob
     * in the game stands between 0.9 and 2 blocks tall, so nearly all of them came out within a few
     * percent of a player's pace. The complaint was exactly that — everything moved like a person.</p>
     *
     * <p>The attribute separates them properly, because mobs differ by <b>a factor of five</b> where
     * their heights differ by less than two: a sniffer is 0.1, a cow 0.2, a zombie 0.23, a spider
     * 0.3, a giant 0.5.</p>
     *
     * <p>What it is divided by has been wrong three times, each in an instructive way. <b>0.32</b> —
     * roughly the fastest a land mob gets — put almost every mob <em>below</em> a walking player,
     * because almost every mob declares between 0.2 and 0.3. <b>0.23</b>, the zombie's own, put almost
     * every mob <em>above</em> one. <b>0.30</b> moved the crowd but left a zombie at three quarters of
     * a person, which is still a brisk shamble, and left the ceiling as somewhere the nonsense piled
     * up.</p>
     *
     * <p><b>{@value #MOB_SPEED_AT_PLAYER_PACE}, with nothing derived allowed past a walking player.</b>
     * The reasoning is the shape of the distribution rather than any one mob: a player walks, most
     * animals amble, so the anchor sits above the range the common mobs occupy rather than inside it.
     * A zombie comes out at two thirds, a cow at four sevenths, a spider a little under a person, a
     * panda at a half. Nothing derived is quicker than walking, and the three forms that <em>should</em>
     * outrun a person are named outright instead — see {@link #HORSE_PACE}.</p>
     *
     * <h2>And a declared speed above {@value #UNRELIABLE_SPEED} is not a speed</h2>
     * <p>This is the part the ceiling was hiding. A frog says 1.0, an axolotl 1.0, a dolphin 1.2, a
     * villager 0.5 — none of which describes how the animal moves, because their goals ask for a
     * fraction of it and never the whole. Clamping them put every one of those at the <em>top</em> of
     * the range: the axolotl, which flops about on land, came out the fastest thing in the game.</p>
     *
     * <p>They are treated as undeclared instead, and judged by their build like the mobs that never
     * set one. An axolotl is then half a player, a frog a little more, a villager about a person —
     * which is what each of them looks like. The dolphin genuinely is fast and is named outright for
     * it, the same way the horse and the wolf are.</p>
     *
     * <p>Size survives as the fallback for mobs that never declare a speed at all and sit on
     * vanilla's {@value #UNDECLARED_SPEED} default — ghasts and the like, which don't walk anywhere.
     * Judging those by their build is better than reading a number nobody set.</p>
     */
    private static final double PLAYER_HEIGHT = 1.8D;
    private static final double MOB_SPEED_AT_PLAYER_PACE = 0.38D;

    /** Above this, a declared speed describes a goal's ceiling rather than the animal. */
    private static final double UNRELIABLE_SPEED = 0.5D;
    private static final double UNDECLARED_SPEED = 0.7D;
    private static final double SPEED_SIZE_EXPONENT = 0.5D;
    private static final double MIN_SPEED_SCALE = 0.3D;
    private static final double MAX_SPEED_SCALE = 1.0D;

    /**
     * Two families whose attribute does not describe the animal, corrected by hand.
     *
     * <p>The horse is a measurement failure rather than a judgement: a real horse <em>rolls</em> its
     * speed when it spawns, and the throwaway probe is never initialised, so it reports the un-rolled
     * placeholder of 0.225 and a horse morph came out at human pace. The wolf is a judgement, and it
     * is worth saying so — 0.3 is what a wolf declares, and a wolf that runs down sheep should feel
     * quicker than the person it is chasing.</p>
     */
    /**
     * Walking and running are two numbers, and for one form they have to be.
     *
     * <p>Vanilla grants sprinting as a modifier on the <em>same</em> attribute a form's pace is granted
     * through, so the two multiply: a wolf at 1.4 walks at 1.4 and runs at 1.82. That run is right —
     * it is a wolf — and the walk was not, because a wolf covering ground at a person's jog while
     * playing a walk cycle reads as skating.</p>
     *
     * <p>So the correction carries both, and the modifier is swapped as sprinting starts and stops.
     * Everything derived from an attribute uses one number for both, which is what it always did.</p>
     */
    private record Pace(double walk, double sprint) {

        static Pace of(double both) {
            return new Pace(both, both);
        }
    }

    private static final Pace HORSE_PACE = Pace.of(1.4D);
    private static final Pace DOLPHIN_PACE = Pace.of(1.2D);

    /**
     * A wolf walks like an animal and runs like a wolf. The run is untouched; only the walk came down.
     *
     * <p>Below a person's 1.0, and the shortfall is not taste. Fresh Animations picks the wolf's
     * <em>running</em> animation off its limb speed, and a wolf moving at exactly a walking player's
     * pace is over that threshold — so it walked at a walk and still played a run. The pace that reads
     * as walking is the one the pack agrees is walking, which is why this number was found by trying
     * it rather than by reasoning about it: 1.0 ran, 0.9 and 0.85 both sat on the threshold and
     * flickered between the two cycles, 0.8 walks. Nudging it back up is how the flicker returns.</p>
     */
    private static final Pace WOLF_PACE = new Pace(0.8D, 1.4D);

    private static final UUID SPEED_MODIFIER_ID = UUID.fromString("6f2b1c4a-9d3e-4f18-8a77-2c5e0b9d4a13");
    private static final String SPEED_MODIFIER_NAME = "Cataclysm morph pace";
    private static final UUID ATTACK_MODIFIER_ID = UUID.fromString("b1d9a37c-52e6-4a0f-9c18-7d4e3b6f8a25");
    private static final String ATTACK_MODIFIER_NAME = "Cataclysm morph strength";
    private static final UUID HEALTH_MODIFIER_ID = UUID.fromString("c47f5e18-3a2b-4d69-8e51-9f0c6b7d2a34");
    private static final String HEALTH_MODIFIER_NAME = "Cataclysm morph body";

    /** Below this a modifier is not worth having, and is the same as one already in place. */
    private static final double MODIFIER_EPSILON = 1.0E-4D;

    /**
     * Derived once per entity type and kept — holds no entity and no world reference.
     *
     * <p>Concurrent because the climb hook is common: in single-player the client thread and the
     * integrated server thread both reach {@code LivingEntity#isClimbing}, and two threads writing
     * a plain {@code HashMap} is how you get a corrupted table or a spin in {@code get}.</p>
     */
    private static final Map<EntityType<?>, Profile> CLASSIFIED = new ConcurrentHashMap<>();

    /** Who we handed flight to, so we only ever take back our own grant. Server thread only. */
    private static final Set<UUID> GRANTED_FLIGHT = new HashSet<>();


    /** Ticks a water-breathing form has spent out of water, per player. Server thread only. */
    private static final Map<UUID, Integer> DRY = new HashMap<>();

    /** Ticks until this player's form lays its next egg. Server thread only. */
    private static final Map<UUID, Integer> EGG_TIMER = new HashMap<>();

    private static final int EFFECT_DURATION_TICKS = 200;
    private static final int EFFECT_REFRESH_BELOW_TICKS = 100;

    /**
     * How fast a borrowed pair of wings is, against a creative flier's {@value #PLAYER_FLY_SPEED}.
     *
     * <p>Creative flight is roughly eleven blocks a second and twice that sprinting, which on a bat
     * reads as a cheat rather than as wings — it outruns everything in the game by a wide margin. Cut
     * to about two thirds, a flying form is a shade under a dolphin, which is the fastest thing that
     * moves under its own power in vanilla and a fair ceiling for something that borrowed its body.</p>
     *
     * <p>The climb rate follows it for nothing, because {@code MorphWings} is written against the
     * flight speed rather than against a number of its own.</p>
     */
    private static final float MORPH_FLY_SPEED = 0.032F;
    private static final float PLAYER_FLY_SPEED = 0.05F;

    /** Eight seconds alight per lit tick, which is what a zombie sets on itself. */
    private static final int SUNBURN_SECONDS = 8;
    /** How often a worn helmet takes a point of wear instead of its wearer catching light. */
    private static final float HELMET_BURN_CHANCE = 0.05F;

    /** How long a water-breathing form lasts in air before it starts to suffer. */
    private static final int DRY_GRACE_TICKS = 200;
    private static final int DRY_DAMAGE_INTERVAL_TICKS = 20;
    private static final float DRY_DAMAGE = 2.0F;

    /** An enderman's own damage, at a rate a player can react to. See {@code tickWaterHarm}. */
    private static final int WATER_HARM_INTERVAL_TICKS = 10;
    private static final float WATER_HARM_DAMAGE = 1.0F;

    /** Vanilla's wait between eggs: five to ten minutes. */
    private static final int EGG_INTERVAL_MIN_TICKS = 6000;
    private static final int EGG_INTERVAL_SPREAD_TICKS = 6000;
    /** Roughly one idle noise every fifteen seconds, in the range real mobs sit in. */
    private static final int AMBIENT_SOUND_CHANCE = 300;

    private MorphTraits() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(MorphTraits::tick);

        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (!(entity instanceof PlayerEntity player)) {
                return true;
            }

            if (source.isIn(DamageTypeTags.IS_FIRE) && has(player, Trait.FIRE_IMMUNE)) {
                return false;
            }

            // The sunburn used to be intercepted here, because the player was set alight for the look of
            // it and the burn would otherwise have quietly killed them. It is meant to kill them now: a
            // zombie in the sun burns, and standing in it as one is the same bargain the zombie takes.

            if (source.isIn(DamageTypeTags.IS_FALL) && has(player, Trait.NO_FALL_DAMAGE)) {
                return false;
            }

            // An enderman is not hit by arrows, it is *missed* by them: vanilla's own damage method
            // teleports and returns before any damage is applied. Only projectiles — a sword still
            // lands, which is why fighting one up close is the answer to fighting one at all.
            if (has(player, Trait.TELEPORTS)
                    && source.getSource() instanceof PersistentProjectileEntity
                    && player instanceof ServerPlayerEntity dodging) {
                teleportRandomly(dodging);
                return false;
            }

            return true;
        });

        // The other half of "a paw cannot use a weapon". The swing is dealt with in
        // PlayerEntityMorphAttackMixin, which is where a weapon's damage is read; this is the
        // right-click, which is the only way a bow, a crossbow or a trident is ever used.
        UseItemCallback.EVENT.register((player, world, hand) -> {
            ItemStack stack = player.getStackInHand(hand);
            return isRangedWeapon(stack) && !usesWeapons(player)
                    ? TypedActionResult.fail(stack)
                    : TypedActionResult.pass(stack);
        });

        // A paw breaks nothing but foliage. The mining speed and the placement are handled in their
        // own mixins, where they can be refused before anything is drawn; this is the server having
        // the last word, for a client that asks anyway.
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) ->
                mayDisturb(player, state));

        // Health is scaled rather than granted, so the number in the player's file has to be put
        // back before that file is written. See onLogout.
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> onLogout(handler.player));
    }

    // -------------------------------------------------------------------------
    // Queries — used by the tick, the climb and sound mixins (both sides), the keybind
    // -------------------------------------------------------------------------

    /** Whether this type is a living thing at all — see {@code MorphTargets}. */
    public static boolean isLiving(EntityType<?> type, World world) {
        return classify(type, world).living();
    }

    public static boolean has(PlayerEntity player, Trait trait) {
        return profileOf(player).has(trait);
    }

    /**
     * Whether this form has anything to hold a weapon with.
     *
     * <p>Anything that is not a mob form does — a player form is a player, and an unmorphed player
     * is obviously one. Only the animals are turned down.</p>
     */
    public static boolean usesWeapons(PlayerEntity player) {
        Profile profile = profileOf(player);
        return !profile.living() || profile.has(Trait.HANDS);
    }

    /**
     * What one swing does, given what vanilla was about to do.
     *
     * <p>A form with hands keeps vanilla's answer, which already has the form's own strength in it —
     * it is on the attribute — so a zombie morph holding an iron sword hits for the zombie's three
     * plus the sword's six, exactly as a zombie holding an iron sword does.</p>
     *
     * <p>A form without hands is not holding anything, whatever is in the player's inventory slot,
     * so the weapon contributes nothing and the form hits for its own strength. That is the whole
     * difference between a wolf and a player carrying a wolf.</p>
     */
    public static double meleeDamage(PlayerEntity player, double vanilla) {
        Profile profile = profileOf(player);
        return !profile.living() || profile.has(Trait.HANDS) ? vanilla : profile.attackDamage();
    }

    /**
     * Whether this form may break or place {@code block} at all.
     *
     * <p>Hands or foliage. A form that can hold a pickaxe can use one; a form that cannot is left with
     * what an animal can do to the world by walking through it — see {@link MorphTraits#PAWS_MAY_BREAK}.
     * Everything that is not a mob form has hands by definition, so this only ever refuses an animal.</p>
     *
     * <p>Asked in three places and all three matter: the mining speed and the placement are what make it
     * <em>look</em> right on the client, and the break event is what makes it true on the server.</p>
     */
    public static boolean mayDisturb(PlayerEntity player, BlockState block) {
        return usesWeapons(player) || block.isIn(MorphTraits.PAWS_MAY_BREAK);
    }

    /** A weapon in the sense that matters here: something whose whole use is being fired. */
    private static boolean isRangedWeapon(ItemStack stack) {
        return stack.getItem() instanceof RangedWeaponItem || stack.getItem() instanceof TridentItem;
    }

    /**
     * Everything the player's current form grants. Reads the form off {@link MorphHolder}, so this
     * answers correctly on both sides — the climb hook is common code.
     */
    public static Profile profileOf(PlayerEntity player) {
        if (!(player instanceof MorphHolder holder)) return BLANK;

        MorphState state = holder.cataclysm$getMorph();
        if (state.kind() != MorphState.Kind.ENTITY) return BLANK;

        return classify(state.entityType(), player.getWorld());
    }

    /**
     * Where the camera sits in this form, or a negative value to keep the player's own.
     *
     * <p>Read from the probe rather than computed, because there is no formula: a camel's eyes are
     * near the top of a long neck, a horse's are forward of its shoulders, a ghast's are two thirds
     * up a four-block cube. Only the mob knows.</p>
     */
    public static float eyeHeightFor(PlayerEntity player) {
        if (!(player instanceof MorphHolder holder)) return -1.0F;

        return eyeHeightOf(player, holder.cataclysm$getMorph());
    }

    /**
     * The same answer, eased across a transformation and with the player's own height to fall back on.
     *
     * <p>Off the same progress as {@code MorphTransition.blendedDimensions}, which is the whole
     * reason this is safe: the eye and the box describe one body and they move together. An earlier
     * version eased only the eye and put the camera above the model — see the note there.</p>
     */
    public static float eyeHeightFor(PlayerEntity player, float own) {
        return eyeHeightFor(player, own, 0.0F);
    }

    /**
     * The same, sampled part-way through a tick — which is what the camera wants and nothing else
     * does. See {@code MorphCameraHeightMixin}.
     */
    public static float eyeHeightFor(PlayerEntity player, float own, float tickDelta) {
        if (!(player instanceof MorphHolder holder)) return own;

        MorphTransition transition = holder.cataclysm$getTransition();
        if (!transition.isRunning()) {
            return resolve(eyeHeightOf(player, holder.cataclysm$getMorph()), own);
        }

        return transition.blendedEyeHeight(
                resolve(eyeHeightOf(player, transition.from()), own),
                resolve(eyeHeightOf(player, transition.to()), own),
                tickDelta);
    }

    private static float resolve(float eyeHeight, float own) {
        return eyeHeight < 0.0F ? own : eyeHeight;
    }

    /**
     * The field-of-view multiplier, faded on and off instead of switched.
     *
     * <p>A mob form pins the lens at 1 — see {@code MobFormFovMixin} for why — and the pin used to
     * follow the applied form exactly, which meant it turned on and off in a single tick. Two things
     * change on that tick and they do not reach the client together: the form, and the movement-speed
     * modifier the form's pace is granted through. For the frame or two in between, the lens was being
     * computed from one form's speed while the pin thought it was the other's. That is the twitch, and
     * it showed most on the way back out, where the form's pace is the larger of the two.</p>
     *
     * <h2>The two directions are not symmetrical</h2>
     * <p>Fading <b>in</b> can start immediately: the multiplier is still the player's own, honestly, and
     * by the time the form's pace arrives the fade is nearly at 1 where the pace no longer matters.</p>
     *
     * <p>Fading <b>out</b> cannot. Until the form's speed modifier is gone the player's "own" multiplier
     * is still the mob's, so blending toward it early would blend toward exactly the number being
     * escaped. The pin is held for the whole settle and released across what is left, by which point
     * the attribute is the player's again.</p>
     *
     * <p>Per tick is enough. Vanilla eases this value by half the remaining distance every tick of its
     * own accord, so anything stepped here arrives smoothed anyway.</p>
     */
    public static float lensMultiplier(PlayerEntity player, float own) {
        return MathHelper.lerp(lensPin(player), own, PINNED_LENS);
    }

    /**
     * How much of the form's pace the lens should be blind to: 0 none of it, 1 all of it.
     *
     * <p>The fade described above, expressed as the fraction rather than the result, because the
     * pin is now applied to the <em>speed</em> the lens reads rather than to the multiplier it
     * returns — see {@link #lensSpeed} and {@code MobFormFovMixin}. Both forms are kept: the
     * multiplier is what {@code /morphdebug} prints, and printing the rule beside the number the
     * game came back with is how the mods fighting over that number were found.</p>
     *
     * <p>Fading the speed and fading the multiplier are the same fade. Vanilla's multiplier is
     * linear in the attribute — {@code (speed / walkSpeed + 1) / 2} — so easing one end eases the
     * other by exactly the same curve.</p>
     */
    public static float lensPin(PlayerEntity player) {
        if (!(player instanceof MorphHolder holder)) return 0.0F;

        MorphTransition transition = holder.cataclysm$getTransition();
        if (!transition.isRunning()) {
            return holder.cataclysm$getMorph().kind() == MorphState.Kind.ENTITY ? 1.0F : 0.0F;
        }

        boolean wasMob = transition.from().kind() == MorphState.Kind.ENTITY;
        boolean becomesMob = transition.to().kind() == MorphState.Kind.ENTITY;

        if (wasMob && becomesMob) return 1.0F;
        if (becomesMob) return transition.settling(0.0F);
        if (wasMob) return 1.0F - transition.releasing();

        return 0.0F;
    }

    /**
     * The movement speed the field of view is allowed to see, which is not the one the legs use.
     *
     * <p>Vanilla widens the view by {@code speed / walkSpeed}, and a form's pace is granted on that
     * same attribute, so a quick form stretched the view and a slow one pinched it. Reporting the
     * player's own walking speed in its place makes that ratio 1 and the multiplier 1 — the view a
     * standing player has — while the legs keep the number they were given.</p>
     *
     * <p>Vanilla's sprint boost rides on the same attribute, so this covers sprinting too, which is
     * the same rule rather than an exception to it: the lens belongs to the player, and while you
     * are a wolf there isn't one.</p>
     */
    public static double lensSpeed(PlayerEntity player, double speed, float walkSpeed) {
        float pin = lensPin(player);
        return pin <= 0.0F ? speed : MathHelper.lerp((double) pin, speed, walkSpeed);
    }

    /** No widening and no pinching: exactly the view a standing player has. */
    private static final float PINNED_LENS = 1.0F;

    private static float eyeHeightOf(PlayerEntity player, MorphState state) {
        return switch (state.kind()) {
            // A form with no usable body keeps the player's own eyes; see MorphState#dimensions.
            case ENTITY -> state.dimensions() == null
                    ? -1.0F
                    : classify(state.entityType(), player.getWorld()).eyeHeight();
            // Mid-block for one block — looking out of its top edge reads as floating — and a
            // player's height in proportion for anything taller: a door sees from where a person does.
            case BLOCK -> parzival.cataclysm.character.build.power.morphing.block.BlockFormShape.eyeHeightOf(state.blockState());
            case PLAYER, NONE -> -1.0F;
        };
    }

    /**
     * Drops every classification, for when the answers may have changed underneath them.
     *
     * <p>Two of the traits now come from tags, and tags arrive from the server after a client has
     * already joined and can change under a {@code /reload}. A profile cached before the tag existed
     * would be wrong for the rest of the session.</p>
     */
    public static void invalidate() {
        CLASSIFIED.clear();
    }

    /**
     * Everything a form of this mob would be given. Diagnostics only — see {@code /morphdebug traits}.
     *
     * <p>Flight and water-breathing are derived from whatever a mob is willing to say about itself,
     * and a modded mob that says nothing readable gets nothing. Rather than guess at which ones those
     * are, this prints the answer for any mob in the game, so a gap is something you look at rather
     * than something you argue about. What it does not catch goes in {@link MorphTraits}.</p>
     */
    public static Set<Trait> traitsOf(EntityType<?> type, World world) {
        return classify(type, world).traits();
    }

    private static Profile classify(EntityType<?> type, World world) {
        Profile cached = CLASSIFIED.get(type);
        if (cached != null) return cached;

        Profile profile = probe(type, world);
        CLASSIFIED.put(type, profile);
        return profile;
    }

    /**
     * Builds one throwaway instance of the type and reads its own answers off it.
     *
     * <p>Deliberately broad in what it catches: this runs for whatever anybody types into
     * {@code /morph}, including mobs from other mods whose constructors assume they are being
     * spawned properly.</p>
     */
    private static Profile probe(EntityType<?> type, World world) {
        Entity probe;
        try {
            probe = type.create(world);
        } catch (Throwable failed) {
            Cataclysm.LOGGER.warn("[Morph] Could not probe {} for traits; it gets none",
                    EntityType.getId(type), failed);
            return BLANK;
        }

        if (!(probe instanceof LivingEntity living)) {
            return BLANK;
        }

        EnumSet<Trait> traits = EnumSet.noneOf(Trait.class);

        if (flies(living)) traits.add(Trait.FLIGHT);
        if (swims(living)) traits.add(Trait.AQUATIC);
        if (type.isFireImmune()) traits.add(Trait.FIRE_IMMUNE);

        // "Undead" was enough while the burn was a costume, and stopped being enough the moment it was
        // real: a husk and a zombified piglin are undead that stand in the sun all day, and the old rule
        // would now be killing people for going outside. Vanilla keeps the answer on the mob — a zombie
        // carries its own burnsInDaylight, and skeletons and phantoms burn as families — so that is where
        // this asks. Fire immunity still settles the wither and wither skeletons without a list.
        if (!type.isFireImmune() && living.isUndead()) {
            boolean burns = living instanceof ZombieEntity zombie
                    ? zombie.burnsInDaylight()
                    : living instanceof AbstractSkeletonEntity || living instanceof PhantomEntity;

            if (burns) traits.add(Trait.DAYLIGHT_BURN);
        }

        // Declared rather than derived, for mobs that do their own sun check somewhere unreadable.
        if (type.isIn(MorphTraits.BURNS_IN_DAYLIGHT)) traits.add(Trait.DAYLIGHT_BURN);

        // Breathes water and is built to live in it, so it drowns in air — the other half of being a fish.
        // WaterCreatureEntity is the family vanilla puts on that footing (fish, squid, dolphins), rather
        // than everything that merely tolerates water, like a drowned or a turtle.
        if (living instanceof WaterCreatureEntity && living.canBreatheInWater()) traits.add(Trait.DROWNS_IN_AIR);

        // The mob's own answer: endermen, blazes, snow golems and striders all say yes to this one.
        if (living.hurtByWater()) traits.add(Trait.HURT_BY_WATER);

        // Data-driven, so a modded mob joins by being in the tag rather than by being named here.
        if (type.isIn(net.minecraft.registry.tag.EntityTypeTags.FALL_DAMAGE_IMMUNE)) {
            traits.add(Trait.NO_FALL_DAMAGE);
        }

        if (living instanceof ChickenEntity) traits.add(Trait.LAYS_EGGS);
        if (holdsItems(living)) traits.add(Trait.HANDS);
        // The mob's own answer, which is how a strider stands on lava. Asked rather than listed, so
        // anything modded that walks on it walks on it here too.
        if (living.canWalkOnFluid(Fluids.LAVA.getDefaultState())) traits.add(Trait.LAVA_WALK);
        // A golem's swing throws its target into the air, and that arc is most of what the attack is
        // to whoever is on the end of it. See LivingEntityMorphSlamMixin.
        if (living instanceof IronGolemEntity) traits.add(Trait.SLAM);
        if (living instanceof RavagerEntity) traits.add(Trait.BATTER);
        if (living instanceof EndermanEntity) traits.add(Trait.TELEPORTS);
        if (living instanceof SpiderEntity) traits.add(Trait.WALL_CLIMB);
        // Vanilla's own "you can sit on this" set, plus the ravager, which carries illagers in raids
        // without ever being saddleable.
        if (living instanceof Saddleable || living instanceof RavagerEntity) traits.add(Trait.RIDEABLE);

        Profile profile = new Profile(true, traits, actionFor(living),
                ambientSound(living), hurtSound(living, world),
                living.getSoundVolume(),
                // The mob's real eye height, straight off the instance. The old guess of 0.85 of
                // the total height is wrong for anything with a neck or a head that isn't on top —
                // camels, horses and ghasts were all visibly looking out of the wrong place.
                living.getStandingEyeHeight(),
                paceFor(living).walk(),
                paceFor(living).sprint(),
                attackDamageOf(living),
                living.getMaxHealth(),
                // Kept so other mobs' goals can be asked about this form by class — see
                // MorphInstincts. An EntityType does not know what it builds, but the probe does.
                living.getClass());

        probe.discard();
        return profile;
    }

    /**
     * Which forms can fight with a weapon rather than with themselves.
     *
     * <p>There is no "this mob has hands" in vanilla to ask, so this is the nearest honest thing:
     * the families vanilla itself arms. Every mob below is one the game will hand a sword, a bow or
     * a block to and draw holding it; nothing below is a judgement about how the model looks.
     * Matching on the base classes means a modded zombie is armed for the same reason a husk is,
     * without this file having heard of either.</p>
     *
     * <p>{@link RangedAttackMob} is the catch-all, and it is deliberately the loose end: it is the
     * one interface a modded archer is certain to implement. It also lets in the llama and the snow
     * golem, which spit and throw rather than hold. Being wrong in that direction costs a llama
     * morph nothing; being wrong the other way would leave a modded archer unable to use its own
     * bow.</p>
     */
    private static boolean holdsItems(LivingEntity probe) {
        return probe instanceof PlayerEntity
                || probe instanceof ZombieEntity              // husk, drowned, zombie villager, piglin
                || probe instanceof AbstractSkeletonEntity    // skeleton, stray, wither skeleton
                || probe instanceof AbstractPiglinEntity      // piglin, piglin brute
                || probe instanceof IllagerEntity             // pillager, vindicator, evoker, illusioner
                || probe instanceof WitchEntity
                || probe instanceof MerchantEntity            // villager, wandering trader
                || probe instanceof VexEntity
                || probe instanceof GiantEntity
                || probe instanceof EndermanEntity            // carries a block, which is the point
                || probe instanceof AllayEntity               // carries whatever it is handed
                || probe instanceof RangedAttackMob;
    }

    /**
     * The form's bare-handed strength.
     *
     * <p>Guarded rather than read, because {@code getAttributeValue} throws for an attribute the
     * entity never registered and most animals never register this one. A form with nothing to
     * declare is given the player's own fist instead of nothing: a shape you cannot defend yourself
     * in is a trap rather than a disguise, and a cow that punches like a person is the smallest
     * possible lie.</p>
     */
    private static double attackDamageOf(LivingEntity probe) {
        return probe.getAttributes().hasAttribute(EntityAttributes.GENERIC_ATTACK_DAMAGE)
                ? probe.getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE)
                : PLAYER_BASE_ATTACK;
    }

    /**
     * Picks the one thing this form does on the action key.
     *
     * <p>Ordered specific before general, because the families overlap: a camel and a llama are both
     * {@code AbstractHorseEntity}, a mooshroom is a cow, a glow squid is a squid. Whichever matches
     * first wins, so the narrow cases sit above the broad ones.</p>
     *
     * <p>Falling through to {@link Action#VOICE} is deliberate. Every living thing in the game has a
     * noise, so no mob ends up with a key that does nothing — a bat squeaks, a villager grunts, a
     * wither skeleton rattles. It is a floor, not an admission of defeat.</p>
     */
    private static Action actionFor(LivingEntity probe) {
        if (probe instanceof CreeperEntity) return Action.FUSE;
        if (probe instanceof GhastEntity) return Action.FIREBALL;
        if (probe instanceof EvokerEntity) return Action.FANGS;
        if (probe instanceof LlamaEntity) return Action.SPIT;
        if (probe instanceof CamelEntity) return Action.DASH;
        if (probe instanceof AbstractHorseEntity) return Action.JUMP;
        if (probe instanceof RabbitEntity) return Action.HOP;
        if (probe instanceof GoatEntity) return Action.RAM;
        if (probe instanceof ChickenEntity) return Action.EGG;
        if (probe instanceof SnifferEntity) return Action.SNIFF;
        if (probe instanceof EndermanEntity) return Action.BLINK;
        if (probe instanceof EnderDragonEntity) return Action.DRAGON_BREATH;
        if (probe instanceof SquidEntity) return Action.INK;
        if (probe instanceof PandaEntity) return Action.SNEEZE;
        if (probe instanceof BeeEntity) return Action.STING;
        return Action.VOICE;
    }

    private static SoundEvent ambientSound(LivingEntity probe) {
        return probe instanceof MobEntity mob
                ? mob.getAmbientSound()
                : null;
    }

    private static SoundEvent hurtSound(LivingEntity probe, World world) {
        return probe.getHurtSound(world.getDamageSources().generic());
    }

    /**
     * Six signals and a tag, because vanilla has no single "this thing flies".
     *
     * <p>{@link Flutterer} covers bees and parrots but <em>not</em> bats, which are
     * {@link AmbientEntity}; {@link FlyingEntity} is ghasts and phantoms; a {@link BirdNavigation}
     * catches allays, the wither and most modded fliers; a {@link FlightMoveControl} catches the rest
     * of them, since a mob that steers through the air usually says so there even when it paths on the
     * ground.</p>
     *
     * <p>The <b>ender dragon</b> is named outright. It matches none of the above — it is a
     * {@link MobEntity} with ordinary navigation and its own everything — and a dragon that cannot fly
     * is the single most obviously wrong form in the game.</p>
     *
     * <p>And a mob can be <b>declared</b> a flier by tag, for the ones with nothing to read at all:
     * Bewitchment's ghost writes its own move control and matches no signal here. See
     * {@link MorphTraits}.</p>
     */
    private static boolean flies(LivingEntity probe) {
        if (probe.getType().isIn(MorphTraits.FLIES)) return true;

        // A living thing built with gravity already switched off does not fall, so it flies, whoever
        // wrote it. Read off the probe, which means it only catches mobs that do this in their
        // constructor — the vex switches its own gravity off in tick(), which never runs here, and is
        // declared by tag instead. See MorphTraits.
        if (probe.hasNoGravity()) return true;

        return probe instanceof FlyingEntity
                || probe instanceof AmbientEntity
                || probe instanceof Flutterer
                || probe instanceof EnderDragonEntity
                || (probe instanceof MobEntity mob
                        && (mob.getNavigation() instanceof BirdNavigation
                                || mob.getMoveControl() instanceof FlightMoveControl));
    }

    /**
     * Whether this form belongs in water, by anything the mob is willing to say about itself.
     *
     * <p>{@code canBreatheInWater} and the aquatic entity group settle every vanilla fish, and settle
     * a modded one that extends {@code WaterCreatureEntity} — which most do. The rest are mobs built
     * on an ordinary base class that swim anyway, and the three signals after it are what they leave
     * behind: the spawn group they are registered under, a navigation that paths through water, and a
     * move control that steers in it. A mob with none of those can still be declared by tag.</p>
     */
    private static boolean swims(LivingEntity probe) {
        if (probe.getType().isIn(MorphTraits.BREATHES_WATER)) return true;

        if (probe.canBreatheInWater() || probe.getGroup() == EntityGroup.AQUATIC) return true;

        SpawnGroup group = probe.getType().getSpawnGroup();
        if (group == SpawnGroup.WATER_CREATURE
                || group == SpawnGroup.WATER_AMBIENT
                || group == SpawnGroup.UNDERGROUND_WATER_CREATURE) {
            return true;
        }

        return probe instanceof MobEntity mob
                && (mob.getNavigation() instanceof SwimNavigation
                        || mob.getMoveControl() instanceof AquaticMoveControl);
    }

    // -------------------------------------------------------------------------
    // Passive upkeep
    // -------------------------------------------------------------------------

    private static void tick(MinecraftServer server) {
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            Profile profile = profileOf(player);

            updateFlight(player, profile.has(Trait.FLIGHT));

            if (profile.has(Trait.AQUATIC)) {
                refresh(player, StatusEffects.WATER_BREATHING);
                refresh(player, StatusEffects.DOLPHINS_GRACE);
            }

            if (profile.has(Trait.FIRE_IMMUNE) && player.isOnFire()) {
                // The damage is already cancelled; this stops them standing there visibly alight.
                player.setFireTicks(0);
            }

            // Pace is a movement-speed modifier again. Pehkui's MOTION scale moves the body without the
            // attribute, which keeps the lens still — and jitters, because the server checks movement
            // against a speed the client has stopped using. The lens is pinned in MobFormFovMixin instead.
            updateSpeed(player, profile);
            updateStrength(player, profile);
            updateHealth(player, profile);
            tickSunburn(player, profile);
            tickBreathing(player, profile);
            tickWaterHarm(player, profile);
            tickEggs(player, profile);
            tickAmbientVoice(player, profile);
        }
    }

    private static Pace paceFor(LivingEntity probe) {
        Pace corrected = correctionFor(probe);
        return corrected != null ? corrected : Pace.of(speedScaleFor(probe));
    }

    private static double speedScaleFor(LivingEntity probe) {
        double declared = probe.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED);

        // Never set one, or set one that cannot be meant literally. Judge it by its build instead.
        boolean unusable = Math.abs(declared - UNDECLARED_SPEED) < 1.0E-6D
                || declared >= UNRELIABLE_SPEED;

        double scale = unusable
                ? Math.pow(Math.max(probe.getHeight(), 0.1D) / PLAYER_HEIGHT, SPEED_SIZE_EXPONENT)
                : declared / MOB_SPEED_AT_PLAYER_PACE;

        return MathHelper.clamp(scale, MIN_SPEED_SCALE, MAX_SPEED_SCALE);
    }

    /** See {@link #HORSE_PACE}. Null means "read the attribute as usual". */
    private static Pace correctionFor(LivingEntity probe) {
        // Camels and llamas are AbstractHorseEntity too, and neither is a horse in any sense that
        // matters here: a camel walks slowly and dashes, a llama plods.
        if (probe instanceof AbstractHorseEntity
                && !(probe instanceof CamelEntity)
                && !(probe instanceof LlamaEntity)) {
            return HORSE_PACE;
        }

        if (probe instanceof WolfEntity) return WOLF_PACE;

        // The one mob whose absurd declared speed is honest. Named here rather than trusted through
        // the attribute, because the attribute is thrown away for being absurd — see UNRELIABLE_SPEED.
        return probe instanceof DolphinEntity ? DOLPHIN_PACE : null;
    }

    /**
     * Puts one of the three borrowed numbers where the form wants it, and says whether that moved.
     *
     * <p>A modifier rather than a direct write, so this composes with everything else that touches
     * the same attribute — Speed potions, soul sand, Health Boost, a trinket's strength — instead of
     * fighting them for one number. Temporary rather than persistent, so none of it is written to
     * the player's file: a form's body must not outlive the form, and removing this mod must not
     * leave somebody with two hundred and fifty hearts.</p>
     */
    private static boolean setModifier(ServerPlayerEntity player, EntityAttribute attribute,
                                       UUID id, String name, double amount,
                                       EntityAttributeModifier.Operation operation) {
        EntityAttributeInstance instance = player.getAttributeInstance(attribute);
        if (instance == null) return false;

        EntityAttributeModifier existing = instance.getModifier(id);

        if (Math.abs(amount) < MODIFIER_EPSILON) {
            if (existing == null) return false;
            instance.removeModifier(id);
            return true;
        }

        if (existing != null) {
            if (Math.abs(existing.getValue() - amount) < MODIFIER_EPSILON) return false;
            instance.removeModifier(id);
        }

        instance.addTemporaryModifier(new EntityAttributeModifier(id, name, amount, operation));
        return true;
    }

    /**
     * The form's pace, which is two numbers for the forms that need two. See {@code speedScaleFor}.
     *
     * <p>Swapped as sprinting starts and stops rather than layered on top of it, because vanilla's
     * own sprint boost is a modifier on this same attribute and the two would multiply. {@code
     * setModifier} writes nothing when the amount has not moved, so for every form whose two paces
     * are the same — which is all of them but one — this costs a comparison per tick.</p>
     */
    private static void updateSpeed(ServerPlayerEntity player, Profile profile) {
        double pace = player.isSprinting() ? profile.sprintMultiplier() : profile.speedMultiplier();

        setModifier(player, EntityAttributes.GENERIC_MOVEMENT_SPEED, SPEED_MODIFIER_ID,
                SPEED_MODIFIER_NAME, pace - 1.0D,
                EntityAttributeModifier.Operation.MULTIPLY_TOTAL);
    }

    /**
     * The form's own strength, bare-handed.
     *
     * <p>Relative to the player's base rather than written over it, so a held weapon still adds what
     * a weapon adds — which is how a mob's damage works too: a zombie with an iron sword hits for its
     * own three plus the sword's six. A form with no hands never gets that far; see
     * {@link #meleeDamage}.</p>
     *
     * <p>This is why a wolf kills a sheep as fast as a wolf does: it is the wolf's four, not a
     * player's one.</p>
     */
    private static void updateStrength(ServerPlayerEntity player, Profile profile) {
        double base = player.getAttributeBaseValue(EntityAttributes.GENERIC_ATTACK_DAMAGE);
        setModifier(player, EntityAttributes.GENERIC_ATTACK_DAMAGE, ATTACK_MODIFIER_ID,
                ATTACK_MODIFIER_NAME, profile.living() ? profile.attackDamage() - base : 0.0D,
                EntityAttributeModifier.Operation.ADDITION);
    }

    /**
     * The form's heart count, keeping the fraction rather than the number.
     *
     * <p>A full-health player becomes a full-health chicken and is themselves again at full health
     * afterwards; a half-dead one stays half dead both ways. Carrying the same <em>hearts</em> across
     * instead would silently delete most of them on the way into a small form and never give them
     * back, which is a tax on curiosity.</p>
     *
     * <p>Nothing in vanilla brings health down when a maximum falls — there is no hook for it — so
     * the rescale here is the only thing that does, and the clamp at the end is the net for a player
     * whose last save caught them mid-form.</p>
     */
    private static void updateHealth(ServerPlayerEntity player, Profile profile) {
        double base = player.getAttributeBaseValue(EntityAttributes.GENERIC_MAX_HEALTH);

        float before = player.getMaxHealth();
        float health = player.getHealth();

        boolean moved = setModifier(player, EntityAttributes.GENERIC_MAX_HEALTH, HEALTH_MODIFIER_ID,
                HEALTH_MODIFIER_NAME, profile.living() ? profile.maxHealth() - base : 0.0D,
                EntityAttributeModifier.Operation.ADDITION);

        // health > before is not a fraction, it is a player who came back from a crash carrying a
        // form's hearts against their own maximum. There is nothing to scale there; the clamp below
        // is what settles it.
        if (moved && player.isAlive() && before > 0.0F && health <= before) {
            player.setHealth(health / before * player.getMaxHealth());
        }

        // Only ever applied to a body this class is responsible for. Somebody else's overheal — a mod
        // that deliberately pushes a player past their maximum — is not ours to trim.
        if ((moved || profile.living()) && player.getHealth() > player.getMaxHealth()) {
            player.setHealth(player.getMaxHealth());
        }
    }

    /** Hands back the player's own pace, strength and heart count. */
    private static void restoreBody(ServerPlayerEntity player) {
        updateSpeed(player, BLANK);
        updateStrength(player, BLANK);
        updateHealth(player, BLANK);
    }

    /**
     * Grants and revokes flight, and only ever revokes a grant it made.
     *
     * <p>{@code allowFlying} is shared state — creative mode owns it too — so tracking our own
     * grants is the difference between un-morphing a bat and grounding an operator in creative.</p>
     *
     * <p>What a winged form does with it is <em>not</em> vanilla's creative flight: the vertical keys
     * are replaced by where you are looking. See {@code MorphWings}.</p>
     */
    private static void updateFlight(ServerPlayerEntity player, boolean shouldFly) {
        PlayerAbilities abilities = player.getAbilities();

        if (abilities.creativeMode || player.isSpectator()) {
            // Their flight, not ours; forget any grant so we never take theirs away.
            GRANTED_FLIGHT.remove(player.getUuid());
            return;
        }

        boolean granted = GRANTED_FLIGHT.contains(player.getUuid());

        if (shouldFly && !granted) {
            abilities.allowFlying = true;
            abilities.setFlySpeed(MORPH_FLY_SPEED);
            GRANTED_FLIGHT.add(player.getUuid());
            player.sendAbilitiesUpdate();
        } else if (!shouldFly && granted) {
            abilities.setFlySpeed(PLAYER_FLY_SPEED);
            boolean airborne = abilities.flying && !player.isOnGround();

            abilities.allowFlying = false;
            abilities.flying = false;
            GRANTED_FLIGHT.remove(player.getUuid());
            player.sendAbilitiesUpdate();

            // Nothing. Losing your wings drops you, which is the honest consequence of losing
            // them — five seconds of Slow Falling was neither flying nor falling, and setting a
            // hovering form down on the floor turned out to teleport people out of the sky.

        }
    }

    private static void refresh(ServerPlayerEntity player, StatusEffect effect) {
        StatusEffectInstance current = player.getStatusEffect(effect);
        if (current != null && current.getDuration() > EFFECT_REFRESH_BELOW_TICKS) {
            return;
        }

        // Hidden: ambient (no swirl particles) and no HUD icon, matching every other borrowed buff
        // in the pack — the morph is the tell, not a status bar.
        player.addStatusEffect(new StatusEffectInstance(
                effect, EFFECT_DURATION_TICKS, 0, true, false, false));
    }

    // -------------------------------------------------------------------------
    // The fake sunburn
    // -------------------------------------------------------------------------

    /**
     * Burns the costume, not the wearer.
     *
     * <p>The fire is genuine — {@code setFireTicks} is what puts real flames on the model for
     * everyone watching, and there is no faking that convincingly any other way — so the damage it
     * would cause is intercepted in {@code ALLOW_DAMAGE} instead. On top of that the player is sent
     * the hurt <em>animation</em> once a second: the red flash and the camera flinch that says "that
     * hurt", with health that never moves.</p>
     */
    /**
     * Burns in the sun, the way the form would.
     *
     * <p>Vanilla's own rule, helmet and all: a zombie with something on its head cooks the helmet instead
     * of itself, and only catches light bare-headed. Eight seconds of fire per lit tick is what a zombie
     * sets, and the fire does its own damage from there — nothing here hurts anybody directly.</p>
     */
    private static void tickSunburn(ServerPlayerEntity player, Profile profile) {
        if (!profile.has(Trait.DAYLIGHT_BURN) || !inSunlight(player)) return;

        ItemStack helmet = player.getEquippedStack(EquipmentSlot.HEAD);
        if (!helmet.isEmpty()) {
            if (helmet.isDamageable() && player.getRandom().nextFloat() < HELMET_BURN_CHANCE) {
                helmet.damage(1, player, wearer -> wearer.sendEquipmentBreakStatus(EquipmentSlot.HEAD));
            }
            return;
        }

        player.setOnFireFor(SUNBURN_SECONDS);
    }

    /**
     * A form that breathes water drowns in air.
     *
     * <p>Counted here rather than written into the player's air, because a player on land has their air
     * refilled by their own tick every tick — the bar would fight us and win. The grace before the first
     * damage is a fish's own: long enough to cross a beach, not long enough to live on one.</p>
     */
    private static void tickBreathing(ServerPlayerEntity player, Profile profile) {
        UUID id = player.getUuid();

        if (!profile.has(Trait.DROWNS_IN_AIR) || player.isTouchingWater() || player.isSubmergedInWater()) {
            DRY.remove(id);
            return;
        }

        int dry = DRY.merge(id, 1, Integer::sum);
        if (dry < DRY_GRACE_TICKS || dry % DRY_DAMAGE_INTERVAL_TICKS != 0) return;

        player.damage(player.getDamageSources().dryOut(), DRY_DAMAGE);
    }

    /** Water and rain hurt some things. The mob's own answer decides which; see {@code classify}. */
    private static void tickWaterHarm(ServerPlayerEntity player, Profile profile) {
        if (!profile.has(Trait.HURT_BY_WATER)) return;
        if (!player.isTouchingWaterOrRain()) return;
        if (player.age % WATER_HARM_INTERVAL_TICKS != 0) return;

        // An enderman takes this every tick and teleports out of it within one. A player cannot, so the
        // rate is the one liberty taken with "exactly the mob": the same damage, half a second apart.
        player.damage(player.getDamageSources().drown(), WATER_HARM_DAMAGE);

        // And then it goes somewhere else, which is the whole of how an enderman survives weather —
        // rain or standing water, both. An earlier build spared the wearer while they were swimming,
        // on the grounds that being flung across the map every half second is a lot to do to somebody
        // who chose to get in; but an enderman that can tread water is not an enderman, and the
        // teleport is the reason it never has to.
        if (has(player, Trait.TELEPORTS)) {
            teleportRandomly(player);
        }
    }

    /**
     * Lays an egg, on the clock a chicken lays one on.
     *
     * <p>No button and no decision: a chicken does not choose to lay, and the whole point of taking the
     * action key away is that a form is the animal rather than an animal with a trigger. The timer is
     * vanilla's own spread — between five and ten minutes — and is kept per player rather than per form,
     * so changing into a chicken does not reset the wait and changing out of one does not bank it.</p>
     */
    private static void tickEggs(ServerPlayerEntity player, Profile profile) {
        UUID id = player.getUuid();

        if (!profile.has(Trait.LAYS_EGGS)) {
            EGG_TIMER.remove(id);
            return;
        }

        int remaining = EGG_TIMER.computeIfAbsent(id, ignored -> nextEggDelay(player)) - 1;
        if (remaining > 0) {
            EGG_TIMER.put(id, remaining);
            return;
        }

        EGG_TIMER.put(id, nextEggDelay(player));
        player.playSound(SoundEvents.ENTITY_CHICKEN_EGG, 1.0F,
                (player.getRandom().nextFloat() - player.getRandom().nextFloat()) * 0.2F + 1.0F);
        player.dropItem(Items.EGG);
    }

    /** Vanilla's own spread between one egg and the next. */
    private static int nextEggDelay(ServerPlayerEntity player) {
        return player.getRandom().nextInt(EGG_INTERVAL_SPREAD_TICKS) + EGG_INTERVAL_MIN_TICKS;
    }

    private static boolean inSunlight(ServerPlayerEntity player) {
        World world = player.getWorld();
        if (!world.isDay() || world.isRaining() || player.isTouchingWater()) {
            return false;
        }

        return world.isSkyVisible(BlockPos.ofFloored(player.getX(), player.getEyeY(), player.getZ()));
    }

    // The flinch — a red flash and a camera kick with no damage behind it — went with the fake sunburn
    // that needed it. Real fire flinches on its own.

    private static void tickAmbientVoice(ServerPlayerEntity player, Profile profile) {
        if (profile.ambient() == null || player.getRandom().nextInt(AMBIENT_SOUND_CHANCE) != 0) {
            return;
        }

        player.getWorld().playSoundFromEntity(null, player, profile.ambient(),
                SoundCategory.HOSTILE, profile.volume(), player.getSoundPitch());
    }

    // -------------------------------------------------------------------------
    // The enderman's scatter
    // -------------------------------------------------------------------------

    /**
     * Sends an enderman form somewhere else nearby, as vanilla's enderman goes when water or an arrow
     * reaches it: a random spot up to thirty-two blocks away each way and thirty-two up or down,
     * standing on something, with room for the form and nothing liquid in that room. Eight tries,
     * as vanilla's; if none lands, it stays.
     */
    private static void teleportRandomly(ServerPlayerEntity player) {
        ServerWorld world = (ServerWorld) player.getWorld();

        for (int attempt = 0; attempt < SCATTER_TRIES; attempt++) {
            double x = player.getX() + (player.getRandom().nextDouble() - 0.5D) * SCATTER_SPREAD;
            double z = player.getZ() + (player.getRandom().nextDouble() - 0.5D) * SCATTER_SPREAD;
            double y = player.getY() + player.getRandom().nextInt(SCATTER_RISE) - SCATTER_RISE / 2.0D;

            Vec3d destination = groundUnder(world, player, x, y, z);
            if (destination == null) continue;

            spillEnderParticles(world, player, player.getPos());
            player.networkHandler.requestTeleport(destination.x, destination.y, destination.z,
                    player.getYaw(), player.getPitch());
            player.onLanding();
            spillEnderParticles(world, player, destination);

            world.playSoundFromEntity(null, player, SoundEvents.ENTITY_ENDERMAN_TELEPORT,
                    SoundCategory.HOSTILE, 1.0F, 1.0F);
            return;
        }
    }

    private static Vec3d groundUnder(ServerWorld world, ServerPlayerEntity player, double x, double y, double z) {
        BlockPos.Mutable below = new BlockPos.Mutable(x, y, z);
        while (below.getY() > world.getBottomY() && !world.getBlockState(below).blocksMovement()) {
            below.move(net.minecraft.util.math.Direction.DOWN);
        }
        if (!world.getBlockState(below).blocksMovement()) return null;

        Vec3d destination = new Vec3d(x, below.getY() + 1.0D, z);
        net.minecraft.util.math.Box space = player.getDimensions(player.getPose()).getBoxAt(destination);
        if (!world.isSpaceEmpty(player, space)) return null;

        // Empty is not the same as dry. Vanilla checks the block it lands *on* for water, which
        // passes happily for a lakebed and drops the enderman in the lake — where the water hurts
        // it and it teleports again, and again. The space it will occupy is what matters, and lava
        // matters for the same reason water does, so this asks about liquid rather than about water.
        return world.containsFluid(space) ? null : destination;
    }

    private static void spillEnderParticles(ServerWorld world, ServerPlayerEntity player, Vec3d at) {
        world.spawnParticles(net.minecraft.particle.ParticleTypes.PORTAL,
                at.x, at.y + player.getHeight() * 0.5D, at.z,
                48, player.getWidth() * 0.5D, player.getHeight() * 0.4D, player.getWidth() * 0.5D, 0.3D);
    }

    /** Vanilla's own spread, from {@code EndermanEntity#teleportRandomly}. */
    private static final double SCATTER_SPREAD = 64.0D;
    private static final int SCATTER_RISE = 64;
    private static final int SCATTER_TRIES = 8;

    // -------------------------------------------------------------------------
    // Session hygiene
    // -------------------------------------------------------------------------

    /** Drops per-life state so a form's biology cannot outlive the form. */
    public static void onMorphEnded(ServerPlayerEntity player) {
        DRY.remove(player.getUuid());
        EGG_TIMER.remove(player.getUuid());
        player.setFireTicks(0);
        restoreBody(player);
    }

    /**
     * Unwinds the borrowed body before the game writes the player's file.
     *
     * <p>The modifiers themselves are temporary and are never saved — but the <em>health</em> they
     * scaled is. A player who logged out as a warden on half health would be written down with two
     * hundred and fifty hearts and read back with a maximum of twenty. Scaling them back to their
     * own body here keeps the pair in step; the next tick after they rejoin puts the form's
     * maximum straight back on.</p>
     */
    public static void onLogout(ServerPlayerEntity player) {
        restoreBody(player);
    }

    /**
     * Clears flight left over in player NBT.
     *
     * <p>Vanilla persists {@code allowFlying} ("mayfly"), so a player who logged out as a bat would
     * rejoin able to fly with our in-memory grant gone and nothing left to revoke it — the same trap
     * {@code NoGravity} sprang for the old block lock. Only touched when the player is morphed into
     * something that does not fly, which is the state we could have caused; an unmorphed player is
     * left alone. Assumes nothing else in this pack grants {@code allowFlying}, which is true today.</p>
     */
    public static void onJoin(ServerPlayerEntity player) {
        GRANTED_FLIGHT.remove(player.getUuid());

        // Nothing in the morph system sets NoGravity on a player any more — a vex form briefly did,
        // and NoGravity, unlike noClip, is written to the player's file. Anyone who logged out during
        // that would rejoin floating for good, with nothing left anywhere to clear it. Kept as the one
        // thing that can: it costs a boolean read per join and it cannot be reached any other way.
        if (player.hasNoGravity()) {
            player.setNoGravity(false);
        }
        DRY.remove(player.getUuid());
        EGG_TIMER.remove(player.getUuid());
        // Temporary modifiers are not written to the player's file, so there should be nothing here
        // to undo — but a file saved by an autosave rather than by a clean logout can still carry a
        // form's health against a player's own maximum, and this is what puts that right. The tick
        // puts the form's body straight back on if they are still wearing one.
        restoreBody(player);

        PlayerAbilities abilities = player.getAbilities();
        if (abilities.creativeMode || player.isSpectator() || !abilities.allowFlying) {
            return;
        }

        if (MorphManager.get(player.getUuid()).isActive() && !has(player, Trait.FLIGHT)) {
            abilities.allowFlying = false;
            abilities.flying = false;
            player.sendAbilitiesUpdate();
        }
    }

    // ------------------------------------------------------------------------------------------------
    // Formerly MorphTraits
    // ------------------------------------------------------------------------------------------------

    /*
     * What a morphed player sounds like — the thin surface the sound mixin calls.
     *
     * <p>Separate from {@link MorphTraits} only so the mixin depends on a two-method facade rather than
     * on the classifier's internals; the answers all come from the same cached {@link
     * MorphTraits.Profile}.</p>
     */
    /**
     * The mob's hurt sound, or null if the player is not wearing a mob — in which case the caller
     * leaves vanilla alone and the player grunts as themselves.
     *
     * <p>The damage source is ignored: it is captured once at classification time from a generic
     * source, because a mob's hurt sound varies by source for only a handful of vanilla mobs and
     * probing per damage type would mean keeping a probe entity alive to ask again.</p>
     */
    public static SoundEvent hurtSoundFor(PlayerEntity player, DamageSource source) {
        return MorphTraits.profileOf(player).hurt();
    }

    public static float volumeFor(PlayerEntity player) {
        return MorphTraits.profileOf(player).volume();
    }

    public static float pitchFor(PlayerEntity player) {
        return player.getSoundPitch();
    }

    // ------------------------------------------------------------------------------------------------
    // Formerly MorphTraits
    // ------------------------------------------------------------------------------------------------

    /*
     * The two answers a modded mob cannot give us, offered as tags instead.
     *
     * <p>Almost everything a form borrows is derived from what the mob <em>is</em> — its group, its
     * navigation, its base class, its own {@code hurtByWater} — and that is what makes a modded skeleton
     * burn without this mod having heard of it. Two things resist derivation:</p>
     *
     * <ul>
     *   <li><b>Flight.</b> Vanilla has no "this thing flies", only four signals that between them catch
     *       every vanilla flier. A mod that writes its own move control — Bewitchment's ghost does exactly
     *       that — matches none of them, and there is nothing on the entity to ask.</li>
     *   <li><b>Burning in daylight.</b> Vanilla keeps this on the mob, and a mod that implements its own
     *       sun check in its own tick keeps it somewhere unreadable. Being undead is not enough on its own
     *       — a husk and a zombified piglin stand in the sun all day.</li>
     * </ul>
     *
     * <p>So these are declared rather than derived, and declared <em>by tag</em> rather than in code: a
     * pack or another mod can add to them without touching this, and the entries this mod ships are all
     * optional, so a tag naming a mob from an absent mod costs nothing.</p>
     */
    /** Mobs whose forms can fly, beyond the four signals {@code MorphTraits.flies} already reads. */
    public static final TagKey<EntityType<?>> FLIES =
            TagKey.of(RegistryKeys.ENTITY_TYPE, Cataclysm.id("morph/flies"));

    /**
     * Mobs whose forms belong in water, beyond everything {@code MorphTraits.swims} already reads.
     *
     * <p>The counterpart to {@link #FLIES}, and for the same reason: most modded fish extend
     * {@code WaterCreatureEntity} or are registered under a water spawn group and need nothing, but a
     * mob that swims on an ordinary base class with its own movement has nothing to be asked.</p>
     */
    public static final TagKey<EntityType<?>> BREATHES_WATER =
            TagKey.of(RegistryKeys.ENTITY_TYPE, Cataclysm.id("morph/breathes_water"));

    /** Mobs whose forms catch light in the sun, beyond the families vanilla declares. */
    public static final TagKey<EntityType<?>> BURNS_IN_DAYLIGHT =
            TagKey.of(RegistryKeys.ENTITY_TYPE, Cataclysm.id("morph/burns_in_daylight"));

    /**
     * What a form with no hands is still allowed to break and place.
     *
     * <p>A wolf cannot mine stone, which is the point — but an animal that cannot push through grass or
     * eat a wheat crop is a strange place to have drawn the line, and where exactly the line sits is a
     * matter of taste rather than of fact. So it is a tag: leaves, flowers, saplings, crops and the
     * loose green things by default, and moved without touching any code.</p>
     */
    public static final TagKey<Block> PAWS_MAY_BREAK =
            TagKey.of(RegistryKeys.BLOCK, Cataclysm.id("morph_paws_may_break"));
}
