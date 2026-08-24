package parzival.cataclysm.morph;

import com.google.common.collect.Multimap;
import dev.emi.trinkets.api.SlotReference;
import dev.emi.trinkets.api.Trinket;
import dev.emi.trinkets.api.TrinketsApi;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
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
 * <p>So nothing moves. The borrowed stacks live only in the loadout, and their <em>effects</em> are
 * reproduced: each is ticked every server tick as if worn, and its attribute modifiers are applied to
 * the wearer while the face is on. There is no window in which a crash could strand an item, because
 * there is never an item anywhere it does not belong. <b>If this code stops running mid-morph, the
 * worst case is that a borrowed trinket stops working</b> — which is a cosmetic regression, not a lost
 * inventory.</p>
 *
 * <h2>The wearer's slot references are reused, never fabricated</h2>
 * <p>{@link Trinket#tick} wants a {@link SlotReference}, which wraps a real inventory bound to a real
 * component. Building one for somebody who may be offline is how the renderer's version of this problem
 * was solved, and the same answer applies: the wearer already has references, and they describe the
 * slot the borrowed trinket would occupy. A borrowed trinket in a slot the wearer does not have is
 * simply not ticked — there is nowhere to say it is worn.</p>
 *
 * <h2>What is deliberately not reproduced</h2>
 * <p>{@code onEquip} and {@code onUnequip} are not called. They exist for trinkets that grant something
 * persistent on being put on and take it away on removal, and calling them against a wearer who does not
 * hold the item invites exactly the asymmetry this class exists to avoid: an {@code onEquip} that runs
 * and an {@code onUnequip} that a crash prevents. Ticked effects and attribute modifiers cover what
 * artifacts actually use, and both stop cleanly on their own the moment this stops running.</p>
 */
public final class MorphBorrowedTrinkets {

    /**
     * The modifiers this mod has applied, per wearer, so exactly what was added can be taken away.
     *
     * <p>Recorded rather than rebuilt from the loadout at removal time: the loadout may already have
     * changed by then, and removing a modifier that was never added is how attributes drift.</p>
     *
     * <p><b>A list multimap, not a set one.</b> Two slots can hand back modifiers that compare equal,
     * and a set collapses them into one entry — so one of a pair of borrowed hearts was added and never
     * taken away. What is stored has to be exactly what was applied, duplicates included.</p>
     */
    private static final Map<UUID, Multimap<EntityAttribute, EntityAttributeModifier>> APPLIED = new HashMap<>();

    private MorphBorrowedTrinkets() {
    }

    /**
     * Ticks every borrowed trinket as though it were worn.
     *
     * <p>Called once per server tick for a player wearing a face. Cheap when there is nothing borrowed,
     * which is the common case.</p>
     */
    public static void tick(ServerPlayerEntity wearer, MorphLoadout loadout) {
        if (!TrinketsCompat.present() || !loadout.coversTrinkets()) return;

        TrinketsApi.getTrinketComponent(wearer).ifPresent(component ->
                component.forEach((reference, ignored) -> {
                    String key = TrinketsCompat.key(reference.inventory().getSlotType(), reference.index());
                    ItemStack borrowed = loadout.trinketIn(key);
                    if (borrowed.isEmpty()) return;

                    Trinket trinket = TrinketsApi.getTrinket(borrowed.getItem());
                    if (trinket == null) return;

                    MorphTrinketDiagnostics.once("tick item=" + borrowed.getItem()
                            + " slot=" + key + " trinket=" + trinket.getClass().getName());
                    trinket.tick(borrowed, reference, wearer);
                }));
    }

    /**
     * Applies the attribute modifiers of every borrowed trinket, replacing anything applied before.
     *
     * <p>Removal happens first and unconditionally, so putting on a second face cannot leave the first
     * one's modifiers behind. That ordering is the whole safety of this: <b>every path that changes what
     * is worn goes through a removal</b>, and a removal of nothing is free.</p>
     */
    public static void applyModifiers(ServerPlayerEntity wearer, MorphLoadout loadout) {
        removeModifiers(wearer);
        if (!TrinketsCompat.present() || !loadout.coversTrinkets()) return;

        Multimap<EntityAttribute, EntityAttributeModifier> applied =
                com.google.common.collect.ArrayListMultimap.create();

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

                    MorphTrinketDiagnostics.once("modifiers item=" + borrowed.getItem()
                            + " slot=" + key + " count=" + modifiers.size());

                    modifiers.forEach((attribute, modifier) -> {
                        EntityAttributeInstance instance = wearer.getAttributeInstance(attribute);
                        if (instance == null || instance.hasModifier(modifier)) return;

                        MorphTrinketDiagnostics.once("applied item=" + borrowed.getItem()
                                + " attr=" + attribute.getTranslationKey()
                                + " op=" + modifier.getOperation() + " value=" + modifier.getValue());

                        instance.addTemporaryModifier(modifier);
                        applied.put(attribute, modifier);
                    });
                }));

        if (!applied.isEmpty()) {
            APPLIED.put(wearer.getUuid(), applied);
        }
    }

    /**
     * Takes back exactly what was applied.
     *
     * <p>Safe to call for a player who has nothing applied, which is what makes it safe to call from
     * every path — morphing, unmorphing, disconnecting — without asking first.</p>
     */
    public static void removeModifiers(ServerPlayerEntity wearer) {
        Multimap<EntityAttribute, EntityAttributeModifier> applied = APPLIED.remove(wearer.getUuid());
        if (applied == null) return;

        applied.forEach((attribute, modifier) -> {
            EntityAttributeInstance instance = wearer.getAttributeInstance(attribute);
            if (instance != null) {
                instance.removeModifier(modifier);
            }
        });

        // Max health is the one attribute where removing the modifier is not the whole job: current
        // health is not clamped for us, so a player who gained hearts from a borrowed trinket would
        // keep standing at more health than they now have room for.
        if (wearer.getHealth() > wearer.getMaxHealth()) {
            wearer.setHealth(wearer.getMaxHealth());
        }
    }

    /** Forgets a player entirely, for a disconnect where the entity is about to stop existing. */
    public static void forget(UUID wearer) {
        APPLIED.remove(wearer);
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
                        + "/" + reference.index()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
}
