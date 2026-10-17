package parzival.cataclysm.mixin.compat;

import com.mojang.authlib.GameProfile;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.compat.GravesCompat;

/**
 * Universal Graves' {@code Grave} carries the face its owner died wearing, and shows it. See
 * {@link GravesCompat} for why the owner itself is left alone.
 *
 * <ul>
 *   <li>{@code createBlock} — remembers the face.</li>
 *   <li>{@code getPlaceholders} — the grave's text names the face ("Grave of …").</li>
 *   <li>{@code updateDisplay} — the grave's visual data, which the decorative grave left behind is drawn
 *       from, takes the face.</li>
 *   <li>{@code writeNbt} / {@code readNbt} — the face survives a restart. Read at the <em>head</em> of
 *       {@code readNbt}, because Graves rebuilds the visual data inside it.</li>
 * </ul>
 *
 * <p>Graves' own method names, so {@code remap = false}; Graves' own types appear only as {@code Object}
 * ({@code @Coerce}) or erased collections, since the mod is not on the compile path. {@code @Pseudo} and
 * {@code require = 0} throughout: without Graves, or with a version that has moved, nothing changes.</p>
 */
@Pseudo
@Mixin(targets = "eu.pb4.graves.grave.Grave")
public abstract class GravesGraveDisguiseMixin implements GravesCompat.DisguisedGrave {

    @Unique
    @Nullable
    private GameProfile cataclysm$face;

    @Override
    @Nullable
    public GameProfile cataclysm$face() {
        return cataclysm$face;
    }

    @Override
    public void cataclysm$setFace(@Nullable GameProfile face) {
        cataclysm$face = face;
    }

    @Inject(method = "createBlock", at = @At("RETURN"), remap = false, require = 0)
    private static void cataclysm$rememberFace(ServerPlayerEntity player, Identifier world, BlockPos pos, int xp,
                                               Text deathCause, Collection<UUID> allowedUuids,
                                               Collection<?> items, int minecraftDay,
                                               CallbackInfoReturnable<Object> cir) {
        if (cir.getReturnValue() != null) {
            GravesCompat.onGraveCreated(player, cir.getReturnValue());
        }
    }

    @Inject(method = "getPlaceholders", at = @At("RETURN"), remap = false, require = 0)
    private void cataclysm$borrowedName(MinecraftServer server, CallbackInfoReturnable<Map<String, Text>> cir) {
        if (cataclysm$face == null || cir.getReturnValue() == null) return;

        try {
            cir.getReturnValue().put("player", Text.literal(cataclysm$face.getName()));
        } catch (UnsupportedOperationException immutable) {
            // A Graves that builds these unmodifiable: the grave keeps its owner's name.
        }
    }

    @Redirect(method = "updateDisplay",
            at = @At(value = "INVOKE", target = "Leu/pb4/graves/grave/Grave;getProfile()Lcom/mojang/authlib/GameProfile;"),
            remap = false, require = 0)
    private GameProfile cataclysm$shownProfile(@Coerce Object grave) {
        return cataclysm$face != null ? cataclysm$face : GravesCompat.ownerOf(grave);
    }

    @Inject(method = "writeNbt", at = @At("RETURN"), remap = false, require = 0)
    private void cataclysm$writeFace(NbtCompound nbt, CallbackInfoReturnable<NbtCompound> cir) {
        NbtCompound written = cir.getReturnValue() != null ? cir.getReturnValue() : nbt;
        if (cataclysm$face != null) {
            written.put(GravesCompat.NBT_KEY, NbtHelper.writeGameProfile(new NbtCompound(), cataclysm$face));
        }
    }

    @Inject(method = "readNbt", at = @At("HEAD"), remap = false, require = 0)
    private void cataclysm$readFace(NbtCompound nbt, CallbackInfo ci) {
        cataclysm$face = nbt.contains(GravesCompat.NBT_KEY, NbtElement.COMPOUND_TYPE)
                ? NbtHelper.toGameProfile(nbt.getCompound(GravesCompat.NBT_KEY))
                : null;
    }
}
