package parzival.cataclysm.mixin.dreamscape;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.dreamscape.DreamHolder;
import parzival.cataclysm.dreamscape.Dreamscape;
import parzival.cataclysm.dreamscape.Dream;

/**
 * Keeps a dream in the player's own file, beside the inventory it emptied, so the two are only ever saved
 * together. See {@link Dream}.
 */
@Mixin(ServerPlayerEntity.class)
public abstract class ServerPlayerEntityDreamMixin implements DreamHolder {

    @Unique
    @Nullable
    private Dream cataclysm$dream;

    @Unique
    private final IntSet cataclysm$dreamsVisited = new IntOpenHashSet();

    @Override
    @Nullable
    public Dream cataclysm$getDream() {
        return cataclysm$dream;
    }

    @Override
    public void cataclysm$setDream(@Nullable Dream dream) {
        this.cataclysm$dream = dream;
    }

    @Override
    public IntSet cataclysm$getDreamsVisited() {
        return cataclysm$dreamsVisited;
    }

    @Inject(method = "writeCustomDataToNbt", at = @At("TAIL"))
    private void cataclysm$writeDream(NbtCompound nbt, CallbackInfo ci) {
        Dreamscape.writeTo(this, nbt);
    }

    @Inject(method = "readCustomDataFromNbt", at = @At("TAIL"))
    private void cataclysm$readDream(NbtCompound nbt, CallbackInfo ci) {
        Dreamscape.readFrom(this, nbt);
    }
}
