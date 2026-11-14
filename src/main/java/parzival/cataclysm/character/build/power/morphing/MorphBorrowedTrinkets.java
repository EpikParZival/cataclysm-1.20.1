package parzival.cataclysm.character.build.power.morphing;

import com.google.common.collect.Multimap;
import dev.emi.trinkets.api.SlotReference;
import dev.emi.trinkets.api.Trinket;
import dev.emi.trinkets.api.TrinketsApi;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.compat.ArtifactsCompat;
import parzival.cataclysm.compat.TrinketsCompat;

/**
 * Makes borrowed trinkets and artifacts actually do something — without ever putting one in an inventory.
 *
 * <h2>The rule this is built around</h2>
 * <p><b>A borrowed item is never written into the wearer's real inventory.</b> The obvious way to make
 * borrowed trinkets work is to swap them into the wearer's trinket component and swap them back on
 * unmorph, and that is exactly the design that must not be used here. Everything can interrupt it: a
 * server stopping between the swap and the restore, a client crash, a death, a grave mod deciding what
 * to bury. The off-hand already proved what that costs — one read-then-write of a borrowed stack
 * duplicated somebody else's item and destroyed a real one, permanently, in survival.</p>
 *
 * <p>So nothing moves. The borrowed stacks live only in the loadout and their <em>effects</em> are
 * reproduced on the wearer. There is no window in which a crash could strand an item, because there is
 * never an item anywhere it does not belong. <b>If this code stops running mid-morph, the worst case is
 * that a borrowed trinket stops working</b> — a cosmetic regression, not a lost inventory.</p>
 *
 * <h2>Three ways a worn item has an effect, and where each one is reproduced</h2>
 * <ul>
 *   <li><b>Trinkets' own hooks</b> — {@code Trinket.tick} and {@code Trinket.getModifiers}. Malum's
 *   trinkets and most others. Ticked here with the wearer's own slot reference; modifiers applied here as
 *   temporary ones.</li>
 *   <li><b>Artifacts' checks</b> — {@code isEquipped} and {@code getEquipped} on the wearer's component,
 *   which is how fall damage, the double jump and the toggles decide. Answered by
 *   {@code TrinketComponentBorrowedMixin}.</li>
 *   <li><b>Artifacts' tick</b> — {@code wornTick}, driven by Artifacts' own mixin walking the wearer's
 *   <em>real</em> inventory. Jump boost, hunger, item attraction and every attribute artifact live here,
 *   and none of it goes through Trinkets: Artifacts' {@code Trinket} has neither a {@code tick} nor a
 *   {@code getModifiers}, which is why borrowed artifacts were ticked and did nothing. The borrowed stack
 *   is handed to {@code wornTick} directly, through {@link ArtifactsCompat}.</li>
 * </ul>
 *
 * <h2>Persistent modifiers are adopted before the tick ends</h2>
 * <p>The attribute artifacts — crystal heart, power glove, feral claws, steadfast spikes — add their
 * modifiers as <b>persistent</b>, which means saved with the player. Handed a borrowed stack,
 * {@code wornTick} would pin two extra hearts to the wearer's save file, and a crash before unmorph would
 * make them permanent. That cannot be switched off from outside and cannot be predicted from the item,
 * so it is measured instead: the wearer's modifiers are listed before the borrowed tick and again after,
 * and anything new is taken off and put back as a <em>temporary</em> modifier with the same id, value and
 * operation, then recorded. Same id on purpose — Artifacts' own next tick finds it present and correct
 * and leaves it alone, and it can never stack with the wearer's real copy of the same artifact, which
 * Artifacts does not allow for two real ones either.</p>
 *
 * <p>Why this is safe rather than merely usually fine: a player is only ever saved between ticks, on the
 * server thread, and the swap runs in a {@code finally} inside the same tick as the add. Nothing
 * persistent exists at any moment a save can happen. A server that dies mid-tick writes no save at all.</p>
 *
 * <h2>Removal takes back only what is still ours</h2>
 * <p>Every modifier this class adds is recorded as the exact object, and removal checks that the
 * modifier under that id is still that object before touching it. The case that needs it: the wearer
 * puts on a real crystal heart while disguised as somebody wearing one. Artifacts' {@code onEquip}
 * replaces the adopted modifier with its own persistent one under the same id — same id, different
 * object — and it is now theirs. Removing by id at unmorph would strip a real artifact's hearts and clamp
 * their health down to match. Removing by identity leaves it alone.</p>
 *
 * <h2>What is deliberately not reproduced</h2>
 * <p>{@code onEquip} and {@code onUnequip}. The first is the persistent add described above, done
 * outside a tick; the second removes by fixed id and clamps health, so calling it for a borrowed artifact
 * would reach the wearer's own real one. Two consequences are accepted instead: a borrowed potion effect
 * outlives the face by up to its forty-tick fuse, and the running shoes' sprint bonus — a temporary
 * modifier Artifacts adds and removes itself — is taken off at unmorph through the same record as
 * everything else, rather than by the item.</p>
 */
public final class MorphBorrowedTrinkets {

    /** The identity vanilla gives a modifier: which attribute it sits on, and its id. */
    private record Key(EntityAttribute attribute, UUID id) {
    }

    /**
     * The modifiers this mod has put on each wearer — the exact objects, so exactly what was added can be
     * taken away and nothing that merely shares an id.
     *
     * <p>Recorded rather than rebuilt from the loadout at removal time: the loadout may already have
     * changed by then, and removing a modifier that was never added is how attributes drift.</p>
     */
    private static final Map<UUID, Map<Key, EntityAttributeModifier>> APPLIED = new HashMap<>();

    private MorphBorrowedTrinkets() {
    }

    /**
     * Ticks every borrowed trinket and artifact as though it were worn.
     *
     * <p>Called once per server tick for a player wearing a face. Cheap when there is nothing borrowed,
     * which is the common case, and the attribute comparison only runs when an artifact is among what is
     * borrowed.</p>
     */
    public static void tick(ServerPlayerEntity wearer, MorphLoadout loadout) {
        if (!TrinketsCompat.present() || !loadout.coversTrinkets()) return;

        TrinketsApi.getTrinketComponent(wearer).ifPresent(component -> {
            boolean artifacts = ArtifactsCompat.present()
                    && loadout.trinkets().values().stream().anyMatch(ArtifactsCompat::isArtifact);
            Map<EntityAttribute, Set<UUID>> before = artifacts ? modifierIds(wearer) : null;

            try {
                component.forEach((reference, ignored) -> {
                    String key = TrinketsCompat.key(reference.inventory().getSlotType(), reference.index());
                    ItemStack borrowed = loadout.trinketIn(key);
                    if (borrowed.isEmpty()) return;

                    if (artifacts && ArtifactsCompat.isArtifact(borrowed)) {
                        ArtifactsCompat.wornTick(wearer, borrowed);
                        return;
                    }

                    Trinket trinket = TrinketsApi.getTrinket(borrowed.getItem());
                    if (trinket == null) return;

                    trinket.tick(borrowed, reference, wearer);
                });
            } finally {
                // In a finally so that an artifact throwing mid-tick cannot leave a persistent modifier
                // on the wearer for the tick after, which is a tick in which a save can happen.
                if (before != null) adopt(wearer, before);
            }
        });
    }

    /**
     * Applies the attribute modifiers of every borrowed trinket, replacing anything applied before.
     *
     * <p>Removal happens first and unconditionally, so putting on a second face cannot leave the first
     * one's modifiers behind. That ordering is the whole safety of this: <b>every path that changes what
     * is worn goes through a removal</b>, and a removal of nothing is free.</p>
     */
    public static void applyModifiers(ServerPlayerEntity wearer, MorphLoadout loadout) {
        strip(wearer);

        if (!TrinketsCompat.present() || !loadout.coversTrinkets()) {
            clampHealth(wearer);
            return;
        }

        TrinketsApi.getTrinketComponent(wearer).ifPresent(component ->
                component.forEach((reference, ignored) -> {
                    String key = TrinketsCompat.key(reference.inventory().getSlotType(), reference.index());
                    ItemStack borrowed = loadout.trinketIn(key);
                    if (borrowed.isEmpty()) return;

                    Trinket trinket = TrinketsApi.getTrinket(borrowed.getItem());
                    if (trinket == null) return;

                    // The uuid a trinket derives its modifiers from is normally the slot's, so the
                    // wearer's own reference gives the same answer the real item would.
                    Multimap<EntityAttribute, EntityAttributeModifier> modifiers =
                            trinket.getModifiers(borrowed, reference, wearer, modifierUuid(reference));

                    modifiers.forEach((attribute, modifier) -> {
                        EntityAttributeInstance instance = wearer.getAttributeInstance(attribute);
                        if (instance == null || instance.hasModifier(modifier)) return;

                        instance.addTemporaryModifier(modifier);
                        record(wearer.getUuid(), attribute, modifier);
                    });
                }));

        // An artifact's modifiers arrive through its tick, so one runs now rather than waiting for the
        // next: the strip above took the old face's hearts away, and clamping health before the new
        // face's are back would cost a wearer health the new face entitles them to.
        tick(wearer, loadout);
        clampHealth(wearer);
    }

    /**
     * Puts the right half of the kit on, re-applying only when the half has actually changed.
     *
     * <h2>Why this is a separate door from {@link #applyModifiers}</h2>
     * <p>The stage advances once, mid-change, and this is called every tick. Applying unconditionally
     * would mean stripping and re-adding every borrowed modifier twenty times a second — and a
     * max-health modifier that is absent even for an instant is a clamp, which is how the hearts were
     * lost the first time. So the expensive path runs on the tick the stage flips and the cheap one on
     * every tick after it.</p>
     *
     * <p>Within one transformation the change is only ever <b>early to late</b>, so the set of
     * modifiers grows and never shrinks. That direction is the safe one: nothing is taken off a wearer
     * part-way through, and there is nothing for a clamp to catch.</p>
     */
    public static void advance(ServerPlayerEntity wearer, @Nullable UUID face, MorphLoadout loadout) {
        if (java.util.Objects.equals(face, WORN.get(wearer.getUuid()))) {
            if (face != null) tick(wearer, loadout);
            return;
        }

        if (face == null) {
            removeModifiers(wearer);
        } else {
            applyModifiers(wearer, loadout);
            WORN.put(wearer.getUuid(), face);
        }

        Cataclysm.LOGGER.info("[MorphKit] {} now wearing {}", wearer.getGameProfile().getName(),
                face == null ? "their own kit" : face);
    }

    /** Whose kit is on each wearer, so a handover is acted on once rather than every tick. */
    private static final Map<UUID, UUID> WORN = new HashMap<>();

    /**
     * Takes back exactly what was applied.
     *
     * <p>Safe to call for a player who has nothing applied, which is what makes it safe to call from
     * every path — morphing, unmorphing, disconnecting — without asking first.</p>
     */
    public static void removeModifiers(ServerPlayerEntity wearer) {
        strip(wearer);
        WORN.remove(wearer.getUuid());
        clampHealth(wearer);
    }

    /** Forgets a player entirely, for a disconnect where the entity is about to stop existing. */
    public static void forget(UUID wearer) {
        APPLIED.remove(wearer);
        WORN.remove(wearer);
    }

    // -------------------------------------------------------------------------
    // Bookkeeping
    // -------------------------------------------------------------------------

    private static void record(UUID wearer, EntityAttribute attribute, EntityAttributeModifier modifier) {
        APPLIED.computeIfAbsent(wearer, ignored -> new HashMap<>())
                .put(new Key(attribute, modifier.getId()), modifier);
    }

    /** Removes every recorded modifier that is still the object recorded, and forgets the rest. */
    private static void strip(ServerPlayerEntity wearer) {
        Map<Key, EntityAttributeModifier> applied = APPLIED.remove(wearer.getUuid());
        if (applied == null) return;

        applied.forEach((key, modifier) -> {
            // Looked up fresh rather than held: a respawn gives the player new attribute instances
            // carrying the same modifier objects, and a held instance would be the dead one's.
            EntityAttributeInstance instance = wearer.getAttributeInstance(key.attribute());
            if (instance != null && instance.getModifier(key.id()) == modifier) {
                instance.removeModifier(modifier);
            }
        });
    }

    /**
     * Max health is the one attribute where removing the modifier is not the whole job: current health
     * is not clamped for us, so a player who gained hearts from a borrowed trinket would keep standing at
     * more health than they now have room for.
     */
    private static void clampHealth(ServerPlayerEntity wearer) {
        if (wearer.getHealth() > wearer.getMaxHealth()) {
            wearer.setHealth(wearer.getMaxHealth());
        }
    }

    // -------------------------------------------------------------------------
    // Adopting what a borrowed artifact's tick pinned to the wearer
    // -------------------------------------------------------------------------

    /** The ids of every modifier on every attribute instance the wearer currently has. */
    private static Map<EntityAttribute, Set<UUID>> modifierIds(ServerPlayerEntity wearer) {
        Map<EntityAttribute, Set<UUID>> ids = new HashMap<>();

        for (EntityAttributeInstance instance : instancesOf(wearer)) {
            Set<UUID> present = new HashSet<>();
            for (EntityAttributeModifier modifier : instance.getModifiers()) {
                present.add(modifier.getId());
            }
            ids.put(instance.getAttribute(), present);
        }

        return ids;
    }

    /**
     * Re-adds as temporary, and records, every modifier that appeared during the borrowed tick.
     *
     * <p>An instance that did not exist before the tick counts as entirely new, which is right: an
     * artifact for an attribute the wearer had never touched creates the instance and the modifier
     * together.</p>
     */
    private static void adopt(ServerPlayerEntity wearer, Map<EntityAttribute, Set<UUID>> before) {
        for (EntityAttributeInstance instance : instancesOf(wearer)) {
            Set<UUID> known = before.getOrDefault(instance.getAttribute(), Set.of());

            for (EntityAttributeModifier added : instance.getModifiers()) {
                if (known.contains(added.getId())) continue;

                EntityAttributeModifier temporary = new EntityAttributeModifier(
                        added.getId(), added.getName(), added.getValue(), added.getOperation());

                instance.removeModifier(added);
                instance.addTemporaryModifier(temporary);
                record(wearer.getUuid(), instance.getAttribute(), temporary);
            }
        }
    }

    /**
     * A copy of the wearer's attribute instances, so that an update fired by a removal cannot disturb
     * the walk.
     */
    private static List<EntityAttributeInstance> instancesOf(ServerPlayerEntity wearer) {
        return List.copyOf(wearer.getAttributes().custom.values());
    }

    /**
     * The uuid a slot's modifiers are keyed under.
     *
     * <p>Derived from the slot rather than invented, so two trinkets in different slots do not collide
     * and the same trinket in the same slot is stable across ticks.</p>
     */
    private static UUID modifierUuid(SlotReference reference) {
        return UUID.nameUUIDFromBytes(
                ("cataclysm:borrowed/" + reference.inventory().getSlotType().getGroup()
                        + "/" + reference.inventory().getSlotType().getName()
                        + "/" + reference.index()).getBytes(StandardCharsets.UTF_8));
    }
}
