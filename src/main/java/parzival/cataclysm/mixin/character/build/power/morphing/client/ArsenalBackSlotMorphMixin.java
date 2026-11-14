package parzival.cataclysm.mixin.character.build.power.morphing.client;

import com.mojang.authlib.GameProfile;
import dev.doctor4t.arsenal.client.render.feature.BackWeaponFeatureRenderer;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import parzival.cataclysm.character.build.power.morphing.MorphLoadout;
import parzival.cataclysm.character.build.power.morphing.MorphState;
import parzival.cataclysm.character.build.power.morphing.client.ClientMorphs;
import parzival.cataclysm.character.build.power.morphing.client.render.MorphRenderScopes;
import parzival.cataclysm.character.build.power.morphing.MorphHolder;

/**
 * Hangs the imitated player's weapon on a disguise's back.
 *
 * <h2>Why the equipment mixin does not reach this</h2>
 * <p>Arsenal's back slot is not an {@code EquipmentSlot}. It lives in a Cardinal Components component
 * and the renderer asks for it through two statics, so {@code PlayerEntityMorphEquipmentMixin} — which
 * only answers {@code getEquippedStack} — never sees the question. The same is true of trinkets and
 * artifacts, and it is why each of them needs its own seam rather than one shared one.</p>
 *
 * <h2>Illusion, on the same terms as the rest</h2>
 * <p>Client-side only, so the server never runs it and nothing this returns can reach what is actually
 * carried, drawn or dropped. Scoped to {@code MorphRenderScopes} as well, so it answers only while a
 * body is being drawn — without that the borrowed weapon would leak into Arsenal's own keybind and HUD,
 * and the wearer would find themselves reaching for somebody else's scythe.</p>
 *
 * <p>Pressing {@code R} still draws <b>your</b> weapon. The disguise is worn for other people's benefit,
 * and a wearer who cannot use their own kit has been given a disadvantage rather than a costume.</p>
 *
 * <p>An empty borrowed stack is a real answer: the person being imitated carries nothing on their back,
 * so neither do you, and {@code isHoldingBackWeapon} is told the same so the arm pose matches.</p>
 */
@Mixin(BackWeaponFeatureRenderer.class)
public class ArsenalBackSlotMorphMixin {

    @Redirect(
            method = "render",
            at = @At(value = "INVOKE",
                    target = "Ldev/doctor4t/arsenal/cca/BackWeaponComponent;"
                            + "getBackWeapon(Lnet/minecraft/entity/player/PlayerEntity;)Lnet/minecraft/item/ItemStack;"))
    private ItemStack cataclysm$borrowedBackWeapon(PlayerEntity player) {
        MorphLoadout loadout = cataclysm$loadoutFor(player);

        return loadout != null && loadout.coversBack()
                ? loadout.backOrEmpty()
                : dev.doctor4t.arsenal.cca.BackWeaponComponent.getBackWeapon(player);
    }

    /**
     * Whether the wearer has drawn it. A borrowed weapon is never in the disguise's hands, because the
     * wearer's own hands are doing something of their own.
     */
    @Redirect(
            method = "render",
            at = @At(value = "INVOKE",
                    target = "Ldev/doctor4t/arsenal/cca/BackWeaponComponent;"
                            + "isHoldingBackWeapon(Lnet/minecraft/entity/player/PlayerEntity;)Z"))
    private boolean cataclysm$borrowedIsHolding(PlayerEntity player) {
        MorphLoadout loadout = cataclysm$loadoutFor(player);

        return loadout != null && loadout.coversBack()
                ? false
                : dev.doctor4t.arsenal.cca.BackWeaponComponent.isHoldingBackWeapon(player);
    }

    /**
     * The disguise this draw belongs to, or null when there is none to apply.
     *
     * <p>{@code MorphRenderScopes} is consulted first because a transformation draws two bodies at once
     * and each is wearing a different loadout — without it both passes would hang the same weapon on
     * both backs and a change between two players would have nothing to cross over.</p>
     */
    private static MorphLoadout cataclysm$loadoutFor(PlayerEntity player) {
        if (!MorphRenderScopes.isRendering()) return null;
        if (!(player instanceof MorphHolder holder)) return null;

        MorphState override = MorphRenderScopes.formOverride();
        MorphState state = override != null ? override : holder.cataclysm$getMorph();

        if (state.kind() != MorphState.Kind.PLAYER || state.profile() == null) return null;

        GameProfile profile = state.profile();
        return ClientMorphs.loadoutFor(profile.getId());
    }
}
