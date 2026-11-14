package parzival.cataclysm.mixin.character.build.power.sorcery;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.entity.Entity;
import net.spell_engine.api.spell.fx.ParticleGroup;
import net.spell_engine.fx.ParticleGroupType;
import net.spell_engine.fx.ParticleHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import parzival.cataclysm.character.build.power.sorcery.client.SorceryClient;

/**
 * A sorcerer's spells come out in their colours (2026-10-21: "apply the colour theme to the sweep effect
 * if it has one"): every particle of Spell Engine's own a spell of theirs gives off, as it is made, the
 * sweep of a weapon's ability, its cast, its flight and what it leaves, tinted with their main colour
 * ({@link SorceryClient#spellTint}). Wrapped where each particle takes its look, both for what the
 * server sends and for what the client makes itself, so the spell's own look is copied, never changed.
 */
@Mixin(ParticleHelper.class)
public abstract class ParticleHelperSorceryMixin {

    @WrapOperation(method = "emit",
            at = @At(value = "INVOKE",
                    target = "Lnet/spell_engine/fx/ParticleGroupType;spawnable(Lnet/spell_engine/api/spell/fx/ParticleGroup$Appearance;Lnet/minecraft/entity/Entity;)Lnet/spell_engine/fx/ParticleGroupType;"),
            require = 0)
    private static ParticleGroupType cataclysm$inTheirColours(ParticleGroupType type, ParticleGroup.Appearance appearance,
                                                             Entity source, Operation<ParticleGroupType> original) {
        return original.call(type, SorceryClient.spellTint(appearance, source), source);
    }
}
