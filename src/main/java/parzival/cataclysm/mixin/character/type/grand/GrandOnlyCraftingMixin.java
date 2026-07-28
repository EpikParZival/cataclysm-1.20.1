package parzival.cataclysm.mixin.character.type.grand;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.CraftingResultSlot;
import net.minecraft.screen.slot.Slot;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.CharacterSpellBookAssigner;
import parzival.cataclysm.character.type.grand.GrandCharacter;
import parzival.cataclysm.index.CataclysmItems;

/**
 * Locks the Gerolstein helms to Grand.
 *
 * <p>Recipes are global — there is no per-player recipe visibility in vanilla, and a datapack
 * cannot express "only this character". The gate therefore has to sit on the act of taking
 * the result out of the crafting grid.</p>
 *
 * <p><b>Targets {@link Slot}, not {@code CraftingResultSlot}.</b> The obvious target declares
 * only {@code canInsert}, {@code takeStack}, {@code onCrafted} and {@code onTakeItem} —
 * {@code canTakeItems} is inherited from {@code Slot} and never overridden, so injecting into
 * the subclass fails to resolve. Hence the wider target plus an {@code instanceof} guard.</p>
 *
 * <p>{@code canTakeItems} is the right method rather than {@code onTakeItem}: it runs before
 * the pickup, so the result simply cannot be removed, and it covers shift-click and quick-move
 * as well as a plain click. Hooking the take itself would mean undoing a craft whose
 * ingredients had already been consumed.</p>
 *
 * <p>Ownership is the same check the powers use — the book must be equipped, assigned and
 * bound to this player, so a borrowed book will not do.</p>
 */
@Mixin(Slot.class)
public abstract class GrandOnlyCraftingMixin {

    @Inject(method = "canTakeItems", at = @At("HEAD"), cancellable = true)
    private void cataclysm$grandOnlyHelms(PlayerEntity player, CallbackInfoReturnable<Boolean> cir) {
        // Runs for every slot in every open screen, so bail on the cheapest test first.
        if (!((Object) this instanceof CraftingResultSlot slot)) return;

        ItemStack result = slot.getStack();
        if (!isGerolsteinHelm(result)) return;

        // Only the server can answer this; the client copy has no assignment data, and
        // letting it say "no" would grey the result out with no way to verify.
        if (!(player instanceof ServerPlayerEntity serverPlayer)) return;

        if (!CharacterSpellBookAssigner.hasEquippedAssignedBook(serverPlayer, GrandCharacter.BOOK_KEY)) {
            cir.setReturnValue(false);
        }
    }

    private static boolean isGerolsteinHelm(ItemStack stack) {
        return stack.isOf(CataclysmItems.GEROLSTEIN_HELM)
                || stack.isOf(CataclysmItems.GEROLSTEIN_FREIKORPS_HELM);
    }
}
