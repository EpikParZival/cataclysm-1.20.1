package parzival.cataclysm.morph;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityGroup;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.Flutterer;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.Saddleable;
import net.minecraft.entity.ai.pathing.BirdNavigation;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.AmbientEntity;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.mob.EndermanEntity;
import net.minecraft.entity.mob.EvokerEntity;
import net.minecraft.entity.mob.FlyingEntity;
import net.minecraft.entity.mob.GhastEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.RavagerEntity;
import net.minecraft.entity.mob.SpiderEntity;
import net.minecraft.entity.passive.AbstractHorseEntity;
import net.minecraft.entity.passive.CamelEntity;
import net.minecraft.entity.passive.ChickenEntity;
import net.minecraft.entity.passive.CowEntity;
import net.minecraft.entity.passive.LlamaEntity;
import net.minecraft.entity.passive.GoatEntity;
import net.minecraft.entity.passive.BeeEntity;
import net.minecraft.entity.passive.PandaEntity;
import net.minecraft.entity.passive.RabbitEntity;
import net.minecraft.entity.passive.SheepEntity;
import net.minecraft.entity.passive.SnifferEntity;
import net.minecraft.entity.passive.SquidEntity;
import net.minecraft.entity.player.PlayerAbilities;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.packet.s2c.play.DamageTiltS2CPacket;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.mixin.morph.LivingEntitySoundInvoker;
import parzival.cataclysm.mixin.morph.MobEntitySoundInvoker;
import parzival.cataclysm.morph.illusion.MorphIllusions;
import parzival.cataclysm.morph.illusion.MorphWool;

/**
 * What a player borrows from whatever they are morphed into.
 *
 * <h2>Advantages are real; harm is theatre</h2>
 * <p>Anything that makes the disguise work — flight, gills, climbing, not minding fire — is
 * genuine, because a bat that cannot fly reads as a costume rather than a bat. Anything that
 * <em>hurts</em> is faked. An undead morph burns in the sun exactly as a zombie does: it catches
 * light, it flashes red, it groans — and the player's health never moves. The costume burns, not the
 * man inside it. The same principle drives {@link MorphIllusions}: the attacks look real and do
 * nothing.</p>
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
        /** Real: creative-style flight, granted through {@link PlayerAbilities}. */
        FLIGHT,
        /** Real: breathes water and swims at pace. */
        AQUATIC,
        /** Real: fire and lava do nothing. */
        FIRE_IMMUNE,
        /** Real: climbs sheer walls, spider-style. */
        WALL_CLIMB,
        /** Real: other players can sit on you. */
        RIDEABLE,
        /** <b>Fake.</b> Catches light in the sun and flinches, but takes no damage at all. */
        FAKE_DAYLIGHT_BURN,
        /** <b>Fake.</b> Activated: fuse, swell, bang, no blast. */
        FUSE_ILLUSION,
        /** <b>Fake.</b> Activated: a real fireball that fizzles on arrival. */
        FIREBALL_ILLUSION,
        /** <b>Fake.</b> Activated: lays an egg nobody can pick up. */
        EGG_ILLUSION,
        /** <b>Fake.</b> Can be milked, into something that is not milk. */
        MILKABLE,
        /** <b>Fake.</b> Can be shorn, for no wool. */
        SHEARABLE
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
        /** Shear yourself, or grow it back. */
        SHEAR,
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
                          SoundEvent hurt, float volume, float eyeHeight, double speedMultiplier) {
        boolean has(Trait trait) {
            return traits.contains(trait);
        }
    }

    private static final Profile BLANK = new Profile(
            false, EnumSet.noneOf(Trait.class), Action.VOICE, null, null, 1.0F, -1.0F, 1.0D);

    /**
     * Movement speed comes from the mob's own speed attribute, calibrated against a player.
     *
     * <p>An earlier version scaled by <em>size</em>, and it was far too generous: almost every mob
     * in the game stands between 0.9 and 2 blocks tall, so nearly all of them came out within a few
     * percent of a player's pace. The complaint was exactly that — everything moved like a person.</p>
     *
     * <p>The attribute separates them properly, because mobs differ by <b>a factor of five</b> where
     * their heights differ by less than two: a sniffer is 0.1, a cow 0.2, a zombie 0.23, a spider
     * 0.3, a giant 0.5. Dividing by {@value #MOB_SPEED_AT_PLAYER_PACE} — roughly the fastest a land
     * mob gets — puts a spider near a walking player and everything slower where it belongs. A cow
     * ends up at three fifths of a person, a sniffer at under a third.</p>
     *
     * <p>Size survives as the fallback for mobs that never declare a speed at all and sit on
     * vanilla's {@value #UNDECLARED_SPEED} default — ghasts and the like, which don't walk anywhere.
     * Judging those by their build is better than reading a number nobody set.</p>
     */
    private static final double PLAYER_HEIGHT = 1.8D;
    private static final double MOB_SPEED_AT_PLAYER_PACE = 0.32D;
    private static final double UNDECLARED_SPEED = 0.7D;
    private static final double SPEED_SIZE_EXPONENT = 0.5D;
    private static final double MIN_SPEED_SCALE = 0.25D;
    private static final double MAX_SPEED_SCALE = 2.0D;

    private static final UUID SPEED_MODIFIER_ID = UUID.fromString("6f2b1c4a-9d3e-4f18-8a77-2c5e0b9d4a13");
    private static final String SPEED_MODIFIER_NAME = "Cataclysm morph size";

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

    /** Remaining ticks of fake sunburn per player. Server thread only. */
    private static final Map<UUID, Integer> FAKE_BURN = new HashMap<>();

    /** Server tick of the last activated illusion, for the rate limit. Server thread only. */
    private static final Map<UUID, Integer> LAST_ACTIVATION = new HashMap<>();

    private static final int ACTIVATION_COOLDOWN_TICKS = 20;

    private static final int EFFECT_DURATION_TICKS = 200;
    private static final int EFFECT_REFRESH_BELOW_TICKS = 100;

    /** Eight seconds alight per exposure, matching how long a zombie keeps burning. */
    private static final int FAKE_BURN_TICKS = 160;
    /** Vanilla burns for a point of damage each second; the flinch keeps that rhythm. */
    private static final int FAKE_HURT_INTERVAL_TICKS = 20;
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

            // The sunburn is a costume effect. The player is genuinely alight — that is the whole
            // visual — so vanilla's per-second burn tick has to be intercepted, or the illusion
            // would quietly kill them.
            if (source.isOf(DamageTypes.ON_FIRE) && FAKE_BURN.containsKey(player.getUuid())) {
                return false;
            }

            return true;
        });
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

        MorphState state = holder.cataclysm$getMorph();
        return switch (state.kind()) {
            // A form with no usable body keeps the player's own eyes; see MorphState#dimensions.
            case ENTITY -> state.dimensions() == null
                    ? -1.0F
                    : classify(state.entityType(), player.getWorld()).eyeHeight();
            // Centre of the cube — looking out of the top edge of a block reads as floating.
            case BLOCK -> 0.5F;
            case PLAYER, NONE -> -1.0F;
        };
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
        if (living.canBreatheInWater() || living.getGroup() == EntityGroup.AQUATIC) traits.add(Trait.AQUATIC);
        if (type.isFireImmune()) traits.add(Trait.FIRE_IMMUNE);
        // Fireproof undead — the wither, wither skeletons — are undead that visibly do not burn, so
        // fire immunity is what separates them rather than a list of exceptions.
        if (living.getGroup() == EntityGroup.UNDEAD && !type.isFireImmune()) traits.add(Trait.FAKE_DAYLIGHT_BURN);
        if (living instanceof SpiderEntity) traits.add(Trait.WALL_CLIMB);
        // Vanilla's own "you can sit on this" set, plus the ravager, which carries illagers in raids
        // without ever being saddleable.
        if (living instanceof Saddleable || living instanceof RavagerEntity) traits.add(Trait.RIDEABLE);
        // CowEntity covers mooshrooms; SheepEntity is the whole woolly family including modded ones.
        // Goats are milkable in vanilla but are not cows — they extend AnimalEntity directly.
        if (living instanceof CowEntity || living instanceof GoatEntity) traits.add(Trait.MILKABLE);
        if (living instanceof SheepEntity) traits.add(Trait.SHEARABLE);

        Profile profile = new Profile(true, traits, actionFor(living),
                ambientSound(living), hurtSound(living, world),
                ((LivingEntitySoundInvoker) living).cataclysm$getSoundVolume(),
                // The mob's real eye height, straight off the instance. The old guess of 0.85 of
                // the total height is wrong for anything with a neck or a head that isn't on top —
                // camels, horses and ghasts were all visibly looking out of the wrong place.
                living.getStandingEyeHeight(),
                speedScaleFor(living));

        probe.discard();
        return profile;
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
        if (probe instanceof SheepEntity) return Action.SHEAR;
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
                ? ((MobEntitySoundInvoker) mob).cataclysm$getAmbientSound()
                : null;
    }

    private static SoundEvent hurtSound(LivingEntity probe, World world) {
        return ((LivingEntitySoundInvoker) probe).cataclysm$getHurtSound(world.getDamageSources().generic());
    }

    /**
     * Four signals, because vanilla has no single "this thing flies".
     *
     * <p>{@link Flutterer} covers bees and parrots but <em>not</em> bats, which are
     * {@link AmbientEntity}; {@link FlyingEntity} is ghasts and phantoms; and a
     * {@link BirdNavigation} catches the rest — allays, the wither, and any modded mob that navigates
     * through the air, which is the signal most likely to generalise.</p>
     */
    private static boolean flies(LivingEntity probe) {
        return probe instanceof FlyingEntity
                || probe instanceof AmbientEntity
                || probe instanceof Flutterer
                || (probe instanceof MobEntity mob && mob.getNavigation() instanceof BirdNavigation);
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

            updateSpeed(player, profile);
            tickFakeSunburn(player, profile);
            tickAmbientVoice(player, profile);
        }
    }

    private static double speedScaleFor(LivingEntity probe) {
        double declared = probe.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED);

        double scale = Math.abs(declared - UNDECLARED_SPEED) < 1.0E-6D
                // Never set one, so it isn't a walker. Judge it by its build instead.
                ? Math.pow(Math.max(probe.getHeight(), 0.1D) / PLAYER_HEIGHT, SPEED_SIZE_EXPONENT)
                : declared / MOB_SPEED_AT_PLAYER_PACE;

        return MathHelper.clamp(scale, MIN_SPEED_SCALE, MAX_SPEED_SCALE);
    }

    /**
     * Applies the form's pace as an attribute modifier, and takes it off again when the form ends.
     *
     * <p>A modifier rather than a direct write, so this composes with everything else that touches
     * movement speed — Speed potions, soul sand, other abilities — instead of fighting them for the
     * same number.</p>
     */
    private static void updateSpeed(ServerPlayerEntity player, Profile profile) {
        EntityAttributeInstance speed = player.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        if (speed == null) return;

        double target = profile.speedMultiplier();
        EntityAttributeModifier existing = speed.getModifier(SPEED_MODIFIER_ID);

        if (Math.abs(target - 1.0D) < 1.0E-4D) {
            if (existing != null) speed.removeModifier(SPEED_MODIFIER_ID);
            return;
        }

        double amount = target - 1.0D;
        if (existing != null) {
            if (Math.abs(existing.getValue() - amount) < 1.0E-4D) return;
            speed.removeModifier(SPEED_MODIFIER_ID);
        }

        speed.addTemporaryModifier(new EntityAttributeModifier(
                SPEED_MODIFIER_ID, SPEED_MODIFIER_NAME, amount,
                EntityAttributeModifier.Operation.MULTIPLY_TOTAL));
    }

    private static void clearSpeed(ServerPlayerEntity player) {
        EntityAttributeInstance speed = player.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        if (speed != null && speed.getModifier(SPEED_MODIFIER_ID) != null) {
            speed.removeModifier(SPEED_MODIFIER_ID);
        }
    }

    /**
     * Grants and revokes flight, and only ever revokes a grant it made.
     *
     * <p>{@code allowFlying} is shared state — creative mode owns it too — so tracking our own
     * grants is the difference between un-morphing a bat and grounding an operator in creative.</p>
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
            GRANTED_FLIGHT.add(player.getUuid());
            player.sendAbilitiesUpdate();
        } else if (!shouldFly && granted) {
            boolean airborne = abilities.flying && !player.isOnGround();

            abilities.allowFlying = false;
            abilities.flying = false;
            GRANTED_FLIGHT.remove(player.getUuid());
            player.sendAbilitiesUpdate();

            // Un-morphing mid-air otherwise drops you the entire height you had flown to, which
            // reads as the power betraying you rather than ending.
            if (airborne) {
                player.addStatusEffect(new StatusEffectInstance(
                        StatusEffects.SLOW_FALLING, 100, 0, true, false, false));
            }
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
    private static void tickFakeSunburn(ServerPlayerEntity player, Profile profile) {
        UUID id = player.getUuid();

        if (profile.has(Trait.FAKE_DAYLIGHT_BURN) && inSunlight(player)) {
            FAKE_BURN.put(id, FAKE_BURN_TICKS);
        }

        Integer remaining = FAKE_BURN.get(id);
        if (remaining == null) {
            return;
        }

        if (remaining <= 0 || !profile.has(Trait.FAKE_DAYLIGHT_BURN)) {
            FAKE_BURN.remove(id);
            player.setFireTicks(0);
            return;
        }

        FAKE_BURN.put(id, remaining - 1);
        player.setFireTicks(Math.max(player.getFireTicks(), 20));

        if (remaining % FAKE_HURT_INTERVAL_TICKS == 0) {
            flinch(player, profile);
        }
    }

    private static boolean inSunlight(ServerPlayerEntity player) {
        World world = player.getWorld();
        if (!world.isDay() || world.isRaining() || player.isTouchingWater()) {
            return false;
        }

        return world.isSkyVisible(BlockPos.ofFloored(player.getX(), player.getEyeY(), player.getZ()));
    }

    /**
     * The look of being hurt, with none of the being hurt.
     *
     * <p>Two packets, because 1.20.1 splits the two halves of a flinch and the illusion needs both.
     * {@code sendEntityDamage} is the onlookers' half — the red flash on the model, which is what
     * makes the disguise convincing to everyone else — and it deliberately excludes the subject.
     * {@code DamageTiltS2CPacket} is the wearer's half, the camera kick that says "that hurt", and
     * without it the player would be the only person in the world who cannot see themselves burn.</p>
     */
    private static void flinch(ServerPlayerEntity player, Profile profile) {
        World world = player.getWorld();
        world.sendEntityDamage(player, world.getDamageSources().onFire());
        player.networkHandler.sendPacket(new DamageTiltS2CPacket(player));

        if (profile.hurt() != null) {
            player.getWorld().playSoundFromEntity(null, player, profile.hurt(),
                    SoundCategory.PLAYERS, profile.volume(), player.getSoundPitch());
        }
    }

    private static void tickAmbientVoice(ServerPlayerEntity player, Profile profile) {
        if (profile.ambient() == null || player.getRandom().nextInt(AMBIENT_SOUND_CHANCE) != 0) {
            return;
        }

        player.getWorld().playSoundFromEntity(null, player, profile.ambient(),
                SoundCategory.HOSTILE, profile.volume(), player.getSoundPitch());
    }

    // -------------------------------------------------------------------------
    // Activated traits
    // -------------------------------------------------------------------------

    /**
     * Fires the current form's activated illusion. Called from the keybind packet.
     *
     * <p>Rate-limited because two of these spawn entities and the key is on the client, where a held
     * button repeats as fast as the player can press it. The fuse needs no limit — it ends the morph
     * — but a field of two hundred undespawned eggs would be somebody's server.</p>
     */
    public static void activate(ServerPlayerEntity player) {
        Profile profile = profileOf(player);

        // The fuse and the ghast's wind-up limit themselves — both refuse to start while one is
        // already running, and the fuse ends the morph outright — so they skip the rate limit and
        // stay responsive. Everything else is held to one a second.
        boolean selfLimiting = profile.action() == Action.FUSE
                || profile.action() == Action.FIREBALL
                || profile.action() == Action.SNIFF;
        if (!selfLimiting && !offCooldown(player)) {
            return;
        }

        switch (profile.action()) {
            case FUSE -> MorphIllusions.startFuse(player);
            case FIREBALL -> MorphIllusions.startGhastCharge(player);
            case FANGS -> MorphIllusions.conjureFangs(player);
            case SPIT -> MorphIllusions.spit(player);
            case DASH -> MorphIllusions.camelDash(player);
            case JUMP -> MorphIllusions.horseJump(player);
            case HOP -> MorphIllusions.hop(player);
            case RAM -> MorphIllusions.ram(player);
            case EGG -> MorphIllusions.layEgg(player);
            case SHEAR -> MorphWool.toggle(player);
            case SNIFF -> MorphIllusions.startSniffing(player);
            case BLINK -> MorphIllusions.teleport(player);
            case DRAGON_BREATH -> MorphIllusions.dragonBreath(player);
            case INK -> MorphIllusions.inkCloud(player);
            case SNEEZE -> MorphIllusions.sneeze(player);
            case STING -> MorphIllusions.sting(player);
            case VOICE -> MorphIllusions.speak(player, profile.ambient(), profile.volume());
        }
    }

    private static boolean offCooldown(ServerPlayerEntity player) {
        int now = player.server.getTicks();
        Integer last = LAST_ACTIVATION.get(player.getUuid());

        if (last != null && now - last < ACTIVATION_COOLDOWN_TICKS) {
            return false;
        }

        LAST_ACTIVATION.put(player.getUuid(), now);
        return true;
    }

    // -------------------------------------------------------------------------
    // Session hygiene
    // -------------------------------------------------------------------------

    /** Drops per-life state so a fake burn can't survive the death that interrupted it. */
    public static void onMorphEnded(ServerPlayerEntity player) {
        FAKE_BURN.remove(player.getUuid());
        player.setFireTicks(0);
        clearSpeed(player);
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
        FAKE_BURN.remove(player.getUuid());
        // Attribute modifiers persist in player NBT, so a form's pace would otherwise outlive the
        // session that granted it — the same trap NoGravity and allowFlying sprang. The tick puts it
        // straight back if the player is still wearing something.
        clearSpeed(player);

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
}
