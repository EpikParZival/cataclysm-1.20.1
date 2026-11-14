package parzival.cataclysm.character.build.power.morphing.client.render;

import com.google.common.collect.Multimap;
import dev.emi.trinkets.api.SlotGroup;
import dev.emi.trinkets.api.SlotReference;
import dev.emi.trinkets.api.TrinketComponent;
import dev.emi.trinkets.api.TrinketInventory;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.Pair;
import parzival.cataclysm.compat.TrinketsCompat;
import parzival.cataclysm.character.build.power.morphing.MorphLoadout;

/**
 * The wearer's own trinket component, answering {@code forEach} with somebody else's trinkets.
 *
 * <h2>Why a wrapper rather than a component of our own</h2>
 * <p>Trinkets hands each trinket's renderer a {@link SlotReference}, which is a real
 * {@link TrinketInventory} bound to a real component — position, slot type, modifiers and all.
 * Fabricating one for a player who may be offline means building a component, its groups, its
 * inventories and their metadata, and getting any of it subtly wrong produces a renderer holding a
 * half-initialised object. There is no need: <b>the wearer already has slot references, and they are
 * the ones the trinket will be drawn in.</b> So the real ones are reused and only the stacks are
 * swapped.</p>
 *
 * <p>Everything except {@code forEach} delegates untouched. Modifiers especially: those are the
 * <em>wearer's</em> and are applied by the server, and a renderer has no business rewriting them.</p>
 *
 * <h2>What this can and cannot show</h2>
 * <p>Matching is by slot identity — {@code group/slot/index} — so a borrowed trinket appears in the slot
 * it belongs in rather than the slot that happens to be third. The consequence is that <b>a borrowed
 * trinket in a slot the wearer does not have cannot be drawn</b>: there is no reference to hang it on.
 * Every player has the same slots by default, so this only bites when a mod grants slots to some people
 * and not others, and the alternative — inventing a reference — is the thing worth avoiding.</p>
 *
 * <p>The wearer's own trinkets are hidden throughout, not merged. A disguise that showed both would be
 * displaying the wearer's kit in exactly the place somebody looks to check.</p>
 */
public record BorrowedTrinketComponent(TrinketComponent delegate, MorphLoadout loadout)
        implements TrinketComponent {

    @Override
    public void forEach(BiConsumer<SlotReference, ItemStack> consumer) {
        delegate.forEach((reference, ignored) -> {
            String key = TrinketsCompat.key(reference.inventory().getSlotType(), reference.index());
            ItemStack borrowed = loadout.trinketIn(key);

            // The slot is claimed around the hand-off, because this is the only point in Trinkets'
            // rendering where the slot and the draw are both in view: everything past here happens
            // inside a lambda. MorphRenderScopes is what lets a transformation rim the one
            // accessory that changed instead of all of them.
            MorphRenderScopes.pushTrinketSlot(key);
            try {
                // Empty is a real answer and is passed on rather than skipped: the renderer decides
                // what to do with an empty slot, and it is not this class's place to guess that
                // nothing means skip.
                consumer.accept(reference, borrowed);
            } finally {
                MorphRenderScopes.popTrinketSlot();
            }
        });
    }

    // -------------------------------------------------------------------------
    // Everything below is the wearer's own, untouched
    // -------------------------------------------------------------------------

    @Override
    public LivingEntity getEntity() {
        return delegate.getEntity();
    }

    @Override
    public Map<String, SlotGroup> getGroups() {
        return delegate.getGroups();
    }

    @Override
    public Map<String, Map<String, TrinketInventory>> getInventory() {
        return delegate.getInventory();
    }

    @Override
    public void update() {
        delegate.update();
    }

    @Override
    public void addTemporaryModifiers(Multimap<String, EntityAttributeModifier> modifiers) {
        delegate.addTemporaryModifiers(modifiers);
    }

    @Override
    public void addPersistentModifiers(Multimap<String, EntityAttributeModifier> modifiers) {
        delegate.addPersistentModifiers(modifiers);
    }

    @Override
    public void removeModifiers(Multimap<String, EntityAttributeModifier> modifiers) {
        delegate.removeModifiers(modifiers);
    }

    @Override
    public void clearModifiers() {
        delegate.clearModifiers();
    }

    @Override
    public Multimap<String, EntityAttributeModifier> getModifiers() {
        return delegate.getModifiers();
    }

    @Override
    public boolean isEquipped(Predicate<ItemStack> predicate) {
        return delegate.isEquipped(predicate);
    }

    @Override
    public List<Pair<SlotReference, ItemStack>> getEquipped(Predicate<ItemStack> predicate) {
        return delegate.getEquipped(predicate);
    }

    @Override
    public Set<TrinketInventory> getTrackingUpdates() {
        return delegate.getTrackingUpdates();
    }

    @Override
    public void clearCachedModifiers() {
        delegate.clearCachedModifiers();
    }

    @Override
    public void readFromNbt(NbtCompound nbt) {
        delegate.readFromNbt(nbt);
    }

    @Override
    public void writeToNbt(NbtCompound nbt) {
        delegate.writeToNbt(nbt);
    }
}
