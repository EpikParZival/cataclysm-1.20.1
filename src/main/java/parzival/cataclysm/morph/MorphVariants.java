package parzival.cataclysm.morph;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.VariantHolder;
import net.minecraft.entity.passive.PandaEntity;
import net.minecraft.entity.passive.SheepEntity;
import net.minecraft.entity.passive.TropicalFishEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.MutableRegistry;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.registry.Registry;
import net.minecraft.util.DyeColor;
import net.minecraft.util.Identifier;
import net.minecraft.village.VillagerData;
import net.minecraft.village.VillagerProfession;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.mixin.morph.EntityVariantNbtInvoker;
import parzival.cataclysm.mixin.morph.RegistriesRootAccessor;
import parzival.cataclysm.mixin.morph.TropicalFishVariantInvoker;

/**
 * The forms a mob comes in: sheep colours, cat breeds, villager professions, tropical fish.
 *
 * <h2>Mostly derived, because vanilla shares one interface after all</h2>
 * <p>The obvious expectation is a hand-written table — every variant is stored differently, so
 * surely each needs naming. It turns out {@link VariantHolder} covers the large majority: cat,
 * rabbit, horse, fox, mooshroom, axolotl, parrot, frog, llama, tropical fish and shulker all
 * declare {@code setVariant}/{@code getVariant} through it. So the variant is read off the probe,
 * its <em>type</em> is inspected, and the possible values come from wherever that type keeps them —
 * an enum's constants or a registry's contents. A modded mob implementing the same interface is
 * therefore listed with no change here, which is the same bet {@code MorphTraits} makes about
 * families.</p>
 *
 * <p>Three do not implement it and are named individually: <b>sheep</b> (a raw {@code DyeColor}),
 * <b>villager</b> (a {@code VillagerData} record of type, profession and level) and <b>panda</b>
 * (two hidden genes). That is a much shorter exception list than the "everything is bespoke" this
 * looked like at first.</p>
 *
 * <h2>Identified by name, never by index</h2>
 * <p>A variant travels as a <b>string key</b> — an enum constant name or a registry id — and not as
 * a position in this list. Positions only agree when both sides build the list identically, which
 * is precisely the assumption that made {@code DataTracker} ids explode in this pack's face. A name
 * is stable against a mod inserting a registry entry, against load order, and against this method
 * being reordered later.</p>
 */
public final class MorphVariants {

    /**
     * One selectable variant.
     *
     * @param key   the stable identifier that goes on the wire and into saves
     * @param name  what the player reads
     * @param value the object handed back to {@code setVariant}, or null for a special case
     */
    public record Variant(String key, String name, @Nullable Object value) {}

    /** Nothing to choose between. */
    private static final List<Variant> NONE = List.of();

    private static final Map<EntityType<?>, List<Variant>> CACHE = new HashMap<>();

    private MorphVariants() {}

    /**
     * Every variant this mob comes in, or an empty list if it only comes one way.
     *
     * <p>Cached per type: the derivation builds a throwaway probe, and the answer never changes
     * within a run.</p>
     */
    public static List<Variant> of(EntityType<?> type, World world) {
        List<Variant> cached = CACHE.get(type);
        if (cached != null) return cached;

        // A pack's definition wins outright, so it can add variants for a mob we cannot derive and
        // correct one we derive badly. See MorphVariantDefinitions.
        List<Variant> defined = MorphVariantDefinitions.forEntity(EntityType.getId(type));
        if (defined != null) {
            CACHE.put(type, defined);
            return defined;
        }

        List<Variant> derived;
        try {
            derived = derive(type, world);
        } catch (Throwable failed) {
            // One awkward mob loses its variants rather than taking the menu with it — the same
            // containment MorphTraits.probe uses.
            Cataclysm.LOGGER.warn("[Morph] Could not read variants for {}",
                    EntityType.getId(type), failed);
            derived = NONE;
        }

        CACHE.put(type, derived);
        return derived;
    }

    /** Drops every derived answer, for when a datapack reload may have changed them. */
    public static void invalidate() {
        CACHE.clear();
    }

    public static boolean hasVariants(EntityType<?> type, World world) {
        return !of(type, world).isEmpty();
    }

    /** Looks a key back up, so a saved or received choice can be applied. */
    @Nullable
    public static Variant byKey(EntityType<?> type, World world, String key) {
        for (Variant variant : of(type, world)) {
            if (variant.key().equals(key)) return variant;
        }
        return null;
    }

    /**
     * Puts a variant onto an entity.
     *
     * <p>The cast is unchecked and cannot be otherwise: {@code VariantHolder}'s parameter is erased,
     * and the value came out of the very same holder's type, so it is correct by construction even
     * though the compiler cannot see it.</p>
     */
    @SuppressWarnings("unchecked")
    public static void apply(Entity entity, Variant variant) {
        if (entity instanceof SheepEntity sheep && variant.value() instanceof DyeColor colour) {
            sheep.setColor(colour);
            return;
        }

        if (entity instanceof VillagerEntity villager && variant.value() instanceof VillagerProfession profession) {
            VillagerData data = villager.getVillagerData();
            villager.setVillagerData(data.withProfession(profession).withLevel(VILLAGER_LEVEL));
            return;
        }

        if (entity instanceof PandaEntity panda && variant.value() instanceof PandaEntity.Gene gene) {
            panda.setMainGene(gene);
            panda.setHiddenGene(gene);
            return;
        }

        if (entity instanceof TropicalFishEntity fish && variant.value() instanceof Integer packed) {
            ((TropicalFishVariantInvoker) fish).cataclysm$setPackedVariant(packed);
            return;
        }

        if (variant.value() instanceof NbtCompound nbt) {
            ((EntityVariantNbtInvoker) entity).cataclysm$readCustomData(nbt);
            return;
        }

        if (entity instanceof VariantHolder<?> holder && variant.value() != null) {
            ((VariantHolder<Object>) holder).setVariant(variant.value());
        }
    }

    /** Villagers only show their profession's clothing from level 2 upward. */
    private static final int VILLAGER_LEVEL = 2;

    // -------------------------------------------------------------------------
    // Derivation
    // -------------------------------------------------------------------------

    private static List<Variant> derive(EntityType<?> type, World world) {
        Entity probe = type.create(world);
        if (probe == null) return NONE;

        try {
            if (probe instanceof SheepEntity) return dyeColours();
            if (probe instanceof VillagerEntity) return villagerProfessions();
            if (probe instanceof PandaEntity) return pandaGenes();
            // Before the VariantHolder branch: a tropical fish IS one, but the interface only
            // reaches its pattern and would answer with colourless fish.
            if (probe instanceof TropicalFishEntity) return tropicalFish();

            if (probe instanceof VariantHolder<?> holder) {
                return fromHolder(holder);
            }

            return NONE;
        } finally {
            probe.discard();
        }
    }

    /**
     * Works out the value set from whatever the mob currently holds.
     *
     * <p>Reading the live value is the only way in: the interface is generic and erased, so there is
     * no way to ask a {@code VariantHolder} what type it takes. What it happens to be holding
     * answers the question instead.</p>
     */
    private static List<Variant> fromHolder(VariantHolder<?> holder) {
        Object current = holder.getVariant();

        // Shulkers: an Optional, empty meaning the default purple.
        if (current instanceof Optional<?> optional) {
            List<Variant> variants = new ArrayList<>();
            variants.add(new Variant("default", "Default", Optional.empty()));
            for (DyeColor colour : DyeColor.values()) {
                variants.add(new Variant(colour.getName(), prettify(colour.getName()), Optional.of(colour)));
            }
            return variants;
        }

        if (current instanceof Enum<?> constant) {
            List<Variant> variants = new ArrayList<>();
            // getDeclaringClass, not getClass: an enum constant with a body is an anonymous
            // subclass, and that subclass has no constants of its own.
            for (Object value : constant.getDeclaringClass().getEnumConstants()) {
                String name = ((Enum<?>) value).name().toLowerCase(Locale.ROOT);
                variants.add(new Variant(name, prettify(name), value));
            }
            return variants;
        }

        // Cat and frog variants were named here originally. Searching instead means a mod that
        // backs its own variant type with a registry is listed without this file knowing it exists —
        // the same bet the VariantHolder branch above makes about the interface.
        return fromOwningRegistry(current);
    }

    /**
     * Finds whichever registry this value belongs to, and lists that registry.
     *
     * <p>Walks the root registry — the registry of registries — asking each one whether it can name
     * the value. Only reached for a variant that is neither an enum nor an {@code Optional}, which
     * in vanilla is cats and frogs and in a modded game is whatever somebody else invented.</p>
     */
    @SuppressWarnings("unchecked")
    private static List<Variant> fromOwningRegistry(Object value) {
        for (MutableRegistry<?> candidate : RegistriesRootAccessor.cataclysm$root()) {
            Registry<Object> registry = (Registry<Object>) candidate;

            try {
                Identifier id = registry.getId(value);

                // The round trip is the whole check. DefaultedRegistry.getId NEVER returns null —
                // it answers with its own default id for anything it does not contain — so a
                // non-null id proves nothing, and the first defaulted registry in the root would
                // otherwise claim every variant in the game. Asking it to hand the value back is
                // what separates "I know this" from "here is my fallback".
                if (id != null && registry.get(id) == value) {
                    return fromRegistry(registry);
                }
            } catch (Throwable wrongType) {
                // A registry that dislikes being asked about a foreign object is simply not the one.
            }
        }

        return NONE;
    }

    private static <T> List<Variant> fromRegistry(Registry<T> registry) {
        List<Variant> variants = new ArrayList<>();

        for (T value : registry) {
            Identifier id = registry.getId(value);
            if (id == null) continue;

            variants.add(new Variant(id.toString(), prettify(id.getPath()), value));
        }

        return variants;
    }

    private static List<Variant> dyeColours() {
        List<Variant> variants = new ArrayList<>();
        for (DyeColor colour : DyeColor.values()) {
            variants.add(new Variant(colour.getName(), prettify(colour.getName()), colour));
        }
        return variants;
    }

    /**
     * Professions, minus {@code none} — a villager with no profession is the default look rather
     * than a variant, and it is already what you get by picking the mob itself.
     */
    private static List<Variant> villagerProfessions() {
        List<Variant> variants = new ArrayList<>();

        for (VillagerProfession profession : Registries.VILLAGER_PROFESSION) {
            if (profession == VillagerProfession.NONE) continue;

            Identifier id = Registries.VILLAGER_PROFESSION.getId(profession);
            if (id == null) continue;

            variants.add(new Variant(id.toString(), prettify(id.getPath()), profession));
        }

        return variants;
    }

    /**
     * The twenty-two naturally occurring fish, pattern and both colours together.
     *
     * <p>Vanilla names these in {@code getToolTipForVariant}, which is where "Clownfish" and
     * "Emperor Red Snapper" come from — far better than "Kob White Orange". The full space is over
     * three thousand combinations and nobody wants to scroll it.</p>
     */
    private static List<Variant> tropicalFish() {
        List<Variant> variants = new ArrayList<>();

        for (TropicalFishEntity.Variant fish : TropicalFishEntity.COMMON_VARIANTS) {
            int packed = fish.getId();
            String name = Text.translatable(TropicalFishEntity.getToolTipForVariant(packed)).getString();

            variants.add(new Variant(Integer.toString(packed), name, packed));
        }

        return variants;
    }

    private static List<Variant> pandaGenes() {
        List<Variant> variants = new ArrayList<>();
        for (PandaEntity.Gene gene : PandaEntity.Gene.values()) {
            String name = gene.name().toLowerCase(Locale.ROOT);
            variants.add(new Variant(name, prettify(name), gene));
        }
        return variants;
    }

    /** {@code light_blue} to {@code Light Blue}. Vanilla has no display name for most of these. */
    private static String prettify(String raw) {
        String[] words = raw.split("_");
        StringBuilder out = new StringBuilder();

        for (String word : words) {
            if (word.isEmpty()) continue;
            if (out.length() > 0) out.append(' ');
            out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }

        return out.toString();
    }
}
