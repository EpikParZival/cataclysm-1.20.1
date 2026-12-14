package parzival.cataclysm.character.build.style;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import org.jetbrains.annotations.Nullable;

/**
 * How someone's powers look and sound, whatever the power: given by a domain, for everyone with it (2026-12-07: "a
 * domain would determine the style, and if we wanna make it perfect, we make the domains in such a way, that when we
 * make a power, that it automatically catches the style if its applied to a character with a specific domain"), and
 * by a character, on top of their domains' or in place of it ("character styles, thay overshadow any domain style, and
 * or combines the domain style with the character style, so we can have variation per character").
 *
 * <p>A style says nothing about any one power. It is a few general traits ({@link Formation}, {@link #sigils},
 * {@link #lightning}, {@link #voiced}, {@link #transformation}), and every power reads them and draws them its own way: a style with
 * {@link Formation#PIXELS} forms Sorcery's bubble pixel by pixel, and a power made tomorrow that forms anything forms it
 * pixel by pixel in that style too, with no change to the domain. A domain gives its style in
 * its own class ({@code Domain.style}), a character in their build in their character class
 * ({@code CharacterBuild.Builder.style}, {@code styleInstead}); who has which is {@link PowerStyles}'s to say.</p>
 *
 * <p>The colours are never a style's: they stay the character's ({@code SorceryThemes}, {@code PowerSlots.colour}), so
 * one domain's style on two characters is in each one's colours.</p>
 *
 * <p>Made with {@link #builder()}; immutable. A trait the builder was not given is left <em>unset</em>: it reads as
 * {@link #PLAIN}'s, and laid {@linkplain #over over} another style it lets that style's show through.</p>
 */
public final class PowerStyle {

    /**
     * Everybody's who has no style: things sweep into being, no sigils, no lightning (nor its sounds), every other sound
     * as it is, changes the default look.
     */
    public static final PowerStyle PLAIN = builder().build();

    /**
     * Lightning's sounds, and what is played for each without lightning (2026-12-13: "yes remove the sounds too"): its
     * crack a magic shot's hit, its thunder a magic blast, a trident's thunder its riptide's rush. Whatever plays them
     * plays these instead, with the same loudness and pitch.
     */
    private static final Map<SoundEvent, SoundEvent> CALM = Map.of(
            SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT, SoundEvents.ENTITY_SHULKER_BULLET_HIT,
            SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, SoundEvents.ENTITY_DRAGON_FIREBALL_EXPLODE,
            SoundEvents.ITEM_TRIDENT_THUNDER, SoundEvents.ITEM_TRIDENT_RIPTIDE_3);

    /** The look of every change of body whose style names none: {@code morph_sway.json}'s look of this name. */
    public static final String DEFAULT_TRANSFORMATION = "default";

    /** How whatever a power makes (a shell, a transformation, anything that forms or goes) comes and goes. */
    public enum Formation {
        /** Front to back, the way its maker faces: an even sweep. */
        SWEEP,
        /** Pixel by pixel, each at its own random moment. */
        PIXELS;

        /**
         * When, from 0 (first) to 1 (last), a piece of something forming or going comes or goes: {@code facing} is how
         * far it faces the way its maker does (1 straight ahead, -1 straight back), {@code random} a number of its own
         * from 0 to 1, the same every frame. Any power that forms something can order its pieces with this.
         */
        public float order(float facing, float random) {
            return switch (this) {
                case SWEEP -> (1.0F - facing) * 0.5F;
                case PIXELS -> random;
            };
        }
    }

    /** Null: unset. */
    @Nullable
    private final Formation formation;
    /** Null: unset. */
    @Nullable
    private final Boolean sigils;
    /** Null: unset. */
    @Nullable
    private final Boolean lightning;
    /** Only the sounds it changes; empty is none changed. */
    private final Map<SoundEvent, Optional<SoundEvent>> voices;
    /** Null: unset. */
    @Nullable
    private final String transformation;

    private PowerStyle(@Nullable Formation formation, @Nullable Boolean sigils, @Nullable Boolean lightning,
                       Map<SoundEvent, Optional<SoundEvent>> voices, @Nullable String transformation) {
        this.formation = formation;
        this.sigils = sigils;
        this.lightning = lightning;
        this.voices = Map.copyOf(voices);
        this.transformation = transformation;
    }

    public static Builder builder() {
        return new Builder();
    }

    /** How what its powers make comes and goes; {@link Formation#SWEEP} plainly. */
    public Formation formation() {
        return formation != null ? formation : Formation.SWEEP;
    }

    /**
     * Whether its powers mark what they strike with sigils (two rings and a six-pointed star where a hard blow lands, runes
     * in a duel's circles); not plainly (2026-12-07: "not really lore fitting, and doesnt fit any character right now").
     */
    public boolean sigils() {
        return sigils != null && sigils;
    }

    /**
     * Whether its powers crackle with lightning: arcs off a casting arm and a clash's light, forks crawling over whoever
     * they hold, jagged bolts, a beam zig-zagging and its thread thrown into a new shape every moment; not plainly
     * (2026-12-12: "try to remove as much of the lighting or electricity effects on the default sorcery effects, i feel
     * as if they dont entirely fit"). Without it the same things are drawn calm: smooth, steady, or not at all; and
     * lightning's own sounds, its crack and its thunder, are played as something else ({@link #voiced}, 2026-12-13).
     */
    public boolean lightning() {
        return lightning != null && lightning;
    }

    /**
     * How a body changing into another is drawn, its own or one its powers cause: the name of a whole look, tuned in
     * {@code morph_sway.json} ({@code MorphSwayConfig}); {@value #DEFAULT_TRANSFORMATION} plainly. A look of its own and
     * not worked out from the other traits, since one domain's change may be nothing like another's (2026-12-08: "like
     * here we had the rim transition, and maybe a different domain has the style of like their body contorting into a
     * different morph").
     */
    public String transformation() {
        return transformation != null ? transformation : DEFAULT_TRANSFORMATION;
    }

    /**
     * What its powers play for {@code sound}: the same, unless the style gives another; null for nothing. Without
     * {@link #lightning}, lightning's own sounds are played as something else ({@link #calm}), unless the style gives
     * them a voice of its own.
     */
    @Nullable
    public SoundEvent voiced(SoundEvent sound) {
        Optional<SoundEvent> instead = voices.get(sound);
        if (instead != null) return instead.orElse(null);
        return lightning() ? sound : calm(sound);
    }

    /** What is played for {@code sound} without lightning: something else for lightning's own sounds, any other as it is. */
    public static SoundEvent calm(SoundEvent sound) {
        return CALM.getOrDefault(sound, sound);
    }

    /**
     * This style laid over {@code under}: each trait this one sets, this one's; each it leaves unset, {@code under}'s.
     * Sounds both change, this one's. How a character's own style combines with their domains'.
     */
    public PowerStyle over(PowerStyle under) {
        Map<SoundEvent, Optional<SoundEvent>> both = new HashMap<>(under.voices);
        both.putAll(voices);
        return new PowerStyle(formation != null ? formation : under.formation, sigils != null ? sigils : under.sigils,
                lightning != null ? lightning : under.lightning, both, transformation != null ? transformation : under.transformation);
    }

    public static final class Builder {

        @Nullable
        private Formation formation;
        @Nullable
        private Boolean sigils;
        @Nullable
        private Boolean lightning;
        private final Map<SoundEvent, Optional<SoundEvent>> voices = new HashMap<>();
        @Nullable
        private String transformation;

        private Builder() {
        }

        public Builder formation(Formation formation) {
            this.formation = Objects.requireNonNull(formation, "formation");
            return this;
        }

        public Builder sigils(boolean sigils) {
            this.sigils = sigils;
            return this;
        }

        public Builder lightning(boolean lightning) {
            this.lightning = lightning;
            return this;
        }

        /** {@code instead} wherever one of its powers would play {@code sound}; null for nothing. */
        public Builder voice(SoundEvent sound, @Nullable SoundEvent instead) {
            voices.put(Objects.requireNonNull(sound, "sound"), Optional.ofNullable(instead));
            return this;
        }

        /** The look called {@code look} in {@code morph_sway.json} for every change of body its powers make. */
        public Builder transformation(String look) {
            this.transformation = Objects.requireNonNull(look, "look");
            return this;
        }

        public PowerStyle build() {
            return new PowerStyle(formation, sigils, lightning, voices, transformation);
        }
    }
}
