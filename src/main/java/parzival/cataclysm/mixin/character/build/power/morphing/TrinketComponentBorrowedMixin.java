package parzival.cataclysm.mixin.character.build.power.morphing;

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
import parzival.cataclysm.character.build.power.morphing.MorphHolder;
import parzival.cataclysm.character.build.power.morphing.MorphLoadout;
import parzival.cataclysm.character.build.power.morphing.MorphState;
import parzival.cataclysm.character.build.power.morphing.client.render.MorphRenderScopes;

/**
 * Lets everything that asks "is this equipped?" see a disguise's borrowed trinkets.
 *
 * <h2>Why ticking them was not enough</h2>
 * <p>Borrowed trinkets are ticked directly, which is enough for anything whose effect lives in
 * {@code Trinket.tick}. <b>Artifacts does not work that way.</b> Its <em>checks</em> — fall damage, the
 * double jump, the toggles — are driven by asking the wearer's component whether an artifact is equipped:
 * {@code isEquipped}, {@code getEquipped}, and the defaults built on them. A borrowed artifact is not in
 * that component, because putting it there is exactly what must never happen. So it was drawn and did
 * nothing. (Its <em>ticks</em> bypass Trinkets altogether and are handled in
 * {@code MorphBorrowedTrinkets}; this mixin covers the questions, not the tick.)</p>
 *
 * <p>This answers those questions as though it were. <b>Read-only, and that is the entire safety
 * argument:</b> no item is moved, added or removed anywhere, so there is nothing a crash, a death or a
 * grave mod could take hold of. The worst a failure here can do is under-report what is equipped, which
 * is the state the game was already in.</p>
 *
 * <p>Common rather than client-side, because Artifacts resolves its effects on the server and answering
 * differently on each side is how a disguise ends up looking equipped and behaving unequipped.</p>
 *
 * <h2>Merged, not replaced</h2>
 * <p>The wearer's own trinkets stay in the answer and the borrowed ones are added to it. Hiding the
 * wearer's own was the first design, and it was only ever half true: this seam covers the
 * <em>questions</em>, but the <em>ticks</em> — Artifacts' own and Trinkets' own — walk the real inventory
 * and never asked. So a disguised player kept their own crystal heart and lost their own bunny hoppers,
 * which is neither rule. Making replacement consistent would mean hiding the tick paths too, and
 * {@code getInventory()} is the write path, so that is the one change this class must never make. Merging
 * is consistent for free, and the cost is nil: a trinket cannot be unequipped through a disguise, so
 * keeping its effect is what the wearer already expects.</p>
 *
 * <p>The one place the wearer's own are still hidden is <b>while a body is being drawn</b>
 * ({@code MorphRenderScopes}) — Artifacts asks {@code getAllEquipped} to decide what is visible on a
 * hand, and a disguise's hands should show the face's gloves, not both.</p>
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

        boolean drawing = MorphRenderScopes.isRendering();
        List<Pair<SlotReference, ItemStack>> borrowed =
                new ArrayList<>(drawing ? List.of() : cir.getReturnValue());

        forEach((reference, ignored) -> {
            ItemStack stack = loadout.trinketIn(
                    TrinketsCompat.key(reference.inventory().getSlotType(), reference.index()));

            if (!stack.isEmpty() && predicate.test(stack)) {
                borrowed.add(new Pair<>(reference, stack));
            }
        });

        cir.setReturnValue(borrowed);
    }

    @Inject(method = "isEquipped(Ljava/util/function/Predicate;)Z",
            at = @At("RETURN"), cancellable = true, remap = false)
    private void cataclysm$borrowedIsEquipped(Predicate<ItemStack> predicate,
                                              CallbackInfoReturnable<Boolean> cir) {
        MorphLoadout loadout = cataclysm$loadout();
        if (loadout == null) return;

        boolean drawing = MorphRenderScopes.isRendering();
        boolean borrowed = loadout.trinkets().values().stream().anyMatch(predicate);
        boolean equipped = borrowed || (!drawing && cir.getReturnValue());

        cir.setReturnValue(equipped);
    }

    /** The borrowed kit this component's owner is wearing, or null when they are not disguised. */
    private MorphLoadout cataclysm$loadout() {
        if (!TrinketsCompat.present()) return null;

        LivingEntity entity = getEntity();
        if (!(entity instanceof PlayerEntity player) || !(player instanceof MorphHolder holder)) return null;

        // The form override is consulted first, exactly as every other borrowed-gear seam does.
        //
        // Reading only the live state is what made artifacts on the first-person arm pop into
        // existence at the swap tick, whole, instead of dissolving in: a transformation draws three
        // passes and sets the form each one is for, but this answered all three with whatever was
        // mechanically in force, so every pass drew the same thing and the change happened in one
        // frame when the live state flipped. Third person never showed it because Trinkets' own
        // feature renderer is intercepted separately and that seam does consult the override.
        //
        // Client-only state, and it reads as null on the server, which is what keeps one class
        // correct on both sides.
        //
        // Without an override, the kit in force rather than the applied form, for the same reason as
        // the armour: the handover is at a quarter and the body swap at 83%, and a trinket's ability
        // asked in between must get the same answer as the armour beside it.
        MorphState override = MorphRenderScopes.formOverride();
        MorphState state = override != null
                ? override
                : parzival.cataclysm.character.build.power.morphing.MorphTransition.kitInForce(
                        holder.cataclysm$getTransition(), holder.cataclysm$getMorph());

        if (state.kind() != MorphState.Kind.PLAYER || state.profile() == null) return null;

        MorphLoadout loadout = holder.cataclysm$getLoadoutFor(state.profile().getId());
        return loadout.coversTrinkets() ? loadout : null;
    }
}
