package parzival.cataclysm.mixin.character.build.power.morphing.client;

import dev.emi.trinkets.TrinketFeatureRenderer;
import dev.emi.trinkets.api.TrinketComponent;
import dev.emi.trinkets.api.TrinketsApi;
import java.util.Optional;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import parzival.cataclysm.character.build.power.morphing.MorphHolder;
import parzival.cataclysm.character.build.power.morphing.MorphLoadout;
import parzival.cataclysm.character.build.power.morphing.MorphState;
import parzival.cataclysm.character.build.power.morphing.client.render.BorrowedTrinketComponent;
import parzival.cataclysm.character.build.power.morphing.client.render.MorphRenderScopes;

/**
 * Draws the imitated player's trinkets — and their artifacts — on a disguise.
 *
 * <h2>One seam covers both mods</h2>
 * <p>Artifacts has no feature renderer of its own on Fabric: it registers with
 * {@code TrinketRendererRegistry} and is drawn by this same renderer. The feature-renderer roll call
 * taken while chasing the eyes proves it — {@code TrinketFeatureRenderer} was in the list and no
 * Artifacts class was. So this one redirect borrows both.</p>
 *
 * <h2>Redirected at the lookup, not the iteration</h2>
 * <p>The stacks are read inside a lambda, and targeting {@code lambda$render$0} by name would break the
 * moment Trinkets is recompiled. The component lookup is an ordinary call in {@code render} itself, so
 * substituting a wrapper there reaches the same iteration without depending on a synthetic name.</p>
 *
 * <p>The wrapper keeps the wearer's real slot references and swaps only the stacks — see
 * {@link BorrowedTrinketComponent} for why that matters.</p>
 *
 * <h2>Visual, deliberately, unlike the armour</h2>
 * <p>Borrowed armour and enchantments are resolved by the server and genuinely apply. Trinkets are
 * <b>not</b>: this is a client-side renderer redirect, so a borrowed artifact is drawn and does nothing.
 * That is a real inconsistency and it is chosen rather than overlooked — an artifact's effect is granted
 * by its own component-driven tick, and moving that would mean writing to the wearer's real trinket
 * component and restoring it afterwards. Worth doing deliberately, not as a side effect of a renderer.</p>
 */
@Mixin(TrinketFeatureRenderer.class)
public class TrinketFeatureRendererMorphMixin {

    /**
     * Marks the whole trinket pass, so the transformation band can rim it.
     *
     * <p>Marked here rather than inside the borrowed component because the departing form of a
     * transformation may have no disguise at all — its trinkets are the wearer's own — and it still
     * needs a rim when they are about to be replaced.</p>
     */
    @org.spongepowered.asm.mixin.injection.Inject(method = "render", at = @At("HEAD"))
    private void cataclysm$markTrinketPass(
            net.minecraft.client.util.math.MatrixStack matrices,
            net.minecraft.client.render.VertexConsumerProvider vertexConsumers, int light,
            LivingEntity entity, float f, float g, float h, float j, float k, float l,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        parzival.cataclysm.character.build.power.morphing.client.render.MorphRenderScopes.pushTrinket();
    }

    @org.spongepowered.asm.mixin.injection.Inject(method = "render", at = @At("RETURN"))
    private void cataclysm$endTrinketPass(
            net.minecraft.client.util.math.MatrixStack matrices,
            net.minecraft.client.render.VertexConsumerProvider vertexConsumers, int light,
            LivingEntity entity, float f, float g, float h, float j, float k, float l,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        parzival.cataclysm.character.build.power.morphing.client.render.MorphRenderScopes.popTrinket();
    }

    @Redirect(
            method = "render",
            at = @At(value = "INVOKE",
                    target = "Ldev/emi/trinkets/api/TrinketsApi;"
                            + "getTrinketComponent(Lnet/minecraft/entity/LivingEntity;)Ljava/util/Optional;"))
    private Optional<TrinketComponent> cataclysm$borrowedTrinkets(LivingEntity entity) {
        Optional<TrinketComponent> own = TrinketsApi.getTrinketComponent(entity);
        if (own.isEmpty()) return own;

        if (!(entity instanceof PlayerEntity player) || !(player instanceof MorphHolder holder)) return own;

        MorphState override = MorphRenderScopes.formOverride();
        MorphState state = override != null ? override : holder.cataclysm$getMorph();
        if (state.kind() != MorphState.Kind.PLAYER || state.profile() == null) return own;

        MorphLoadout loadout = holder.cataclysm$getLoadoutFor(state.profile().getId());

        // A disguise with nothing recorded is one whose loadout has not arrived yet. Showing the
        // wearer's own trinkets for those few frames is better than stripping them and having them
        // pop back, which reads as a glitch rather than as a change.
        if (!loadout.coversTrinkets()) return own;

        return Optional.of(new BorrowedTrinketComponent(own.get(), loadout));
    }
}
