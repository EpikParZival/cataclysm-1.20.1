package parzival.cataclysm.mixin.compat;

import com.mojang.authlib.GameProfile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Redirect;
import parzival.cataclysm.compat.GravesCompat;

/**
 * A grave's player model and head wear the face its owner died in.
 *
 * <p>Graves' model reads the skin through the block entity's {@code getGraveGameProfile}, which asks the grave
 * for its owner. That one read is answered with the face instead; the owner stays the owner everywhere
 * else. See {@link GravesCompat}.</p>
 */
@Pseudo
@Mixin(targets = "eu.pb4.graves.registry.GraveBlockEntity")
public abstract class GravesBlockEntityDisguiseMixin {

    @Redirect(method = "getGraveGameProfile",
            at = @At(value = "INVOKE", target = "Leu/pb4/graves/grave/Grave;getProfile()Lcom/mojang/authlib/GameProfile;"),
            remap = false, require = 0)
    private GameProfile cataclysm$shownProfile(@Coerce Object grave) {
        GameProfile face = GravesCompat.faceOf(grave);
        return face != null ? face : GravesCompat.ownerOf(grave);
    }
}
