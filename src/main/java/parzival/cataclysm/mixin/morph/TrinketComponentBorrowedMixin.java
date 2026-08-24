package parzival.cataclysm.mixin.morph;

import dev.emi.trinkets.api.LivingEntityTrinketComponent;
import dev.emi.trinkets.api.SlotReference;
import dev.emi.trinkets.api.TrinketComponent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Pair;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.compat.TrinketsCompat;
import parzival.cataclysm.morph.MorphHolder;
import parzival.cataclysm.morph.MorphLoadout;
import parzival.cataclysm.morph.MorphState;

/**
 * Lets everything that asks "is this equipped?" see a disguise's borrowed trinkets.
 *
 * <h2>Why ticking them was not enough</h2>
 * <p>Borrowed trinkets are ticked directly, which is enough for anything whose effect lives in
 * {@code Trinket.tick}. <b>Artifacts does not work that way.</b> Its effects are driven by asking the
 * wearer's component whether an artifact is equipped — {@code isEquipped}, {@code getEquipped}, and the
 * defaults built on them — and a borrowed artifact is not in that component, because putting it there is
 * exactly what must never happen. So it was drawn and did nothing.</p>
 *
 * <p>This answers those questions as though it were. <b>Read-only, and that is the entire safety
 * argument:</b> no item is moved, added or removed anywhere, so there is nothing a crash, a death or a
 * grave mod could take hold of. The worst a failure here can do is under-report what is equipped, which
 * is the state the game was already in.</p>
 *
 * <p>Common rather than client-side, because Artifacts resolves its effects on the server and answering
 * differently on each side is how a disguise ends up looking equipped and behaving unequipped.</p>
 *
 * <p>The wearer's own trinkets are excluded while a face is worn, for the same reason the renderer
 * excludes them: a disguise that kept its wearer's effects <em>and</em> gained the imitated player's
 * would be strictly better than either, which is not what borrowing means.</p>
 */
@Mixin(LivingEntityTrinketComponent.class)
public abstract class TrinketComponentBorrowedMixin implements TrinketComponent {

    // Explicit descriptor with remap off: these are Trinkets' own methods, so there is no Minecraft
    // mapping for the name and letting mixin look for one fails the build. The descriptor is written
    // out for the same reason — nothing here needs remapping, so nothing should be looked up.
    @Inject(method = "getEquipped(Ljava/util/function/Predicate;)Ljava/util/List;",
            at = @At("RETURN"), cancellable = true, remap = false)
    private void cataclysm$borrowedEquipped(Predicate<ItemStack> predicate,
                                            CallbackInfoReturnable<List<Pair<SlotReference, ItemStack>>> cir) {
        MorphLoadout loadout = cataclysm$loadout();
        if (loadout == null) return;

        List<Pair<SlotReference, ItemStack>> borrowed = new ArrayList<>();

        // The wearer's own are dropped rather than kept alongside: while a face is worn, what is
        // equipped is theirs, not both.
        forEach((reference, ignored) -> {
            ItemStack stack = loadout.trinketIn(
                    TrinketsCompat.key(reference.inventory().getSlotType(), reference.index()));

            if (!stack.isEmpty() && predicate.test(stack)) {
                borrowed.add(new Pair<>(reference, stack));
            }
        });

        parzival.cataclysm.morph.MorphTrinketDiagnostics.once(
                "getEquipped intercepted: vanilla=" + cir.getReturnValue().size()
                        + " borrowed=" + borrowed.size()
                        + " items=" + borrowed.stream().map(pair -> pair.getRight().getItem().toString()).toList());

        cir.setReturnValue(borrowed);
    }

    @Inject(method = "isEquipped(Ljava/util/function/Predicate;)Z",
            at = @At("RETURN"), cancellable = true, remap = false)
    private void cataclysm$borrowedIsEquipped(Predicate<ItemStack> predicate,
                                              CallbackInfoReturnable<Boolean> cir) {
        MorphLoadout loadout = cataclysm$loadout();
        if (loadout == null) return;

        boolean equipped = loadout.trinkets().values().stream().anyMatch(predicate);

        parzival.cataclysm.morph.MorphTrinketDiagnostics.once(
                "isEquipped intercepted: vanilla=" + cir.getReturnValue() + " borrowed=" + equipped);

        cir.setReturnValue(equipped);
    }

    /** The borrowed kit this component's owner is wearing, or null when they are not disguised. */
    private MorphLoadout cataclysm$loadout() {
        if (!TrinketsCompat.present()) return null;

        LivingEntity entity = getEntity();
        if (!(entity instanceof PlayerEntity player) || !(player instanceof MorphHolder holder)) return null;

        MorphState state = holder.cataclysm$getMorph();
        if (state.kind() != MorphState.Kind.PLAYER || state.profile() == null) return null;

        MorphLoadout loadout = holder.cataclysm$getLoadoutFor(state.profile().getId());
        return loadout.coversTrinkets() ? loadout : null;
    }
}
