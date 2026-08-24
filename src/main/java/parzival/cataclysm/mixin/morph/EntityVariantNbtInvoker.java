package parzival.cataclysm.mixin.morph;

import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Applies a variant written as NBT.
 *
 * <p>The escape hatch for mobs no amount of derivation can reach: a mod whose variant is stored in
 * a field with no interface, no registry and no setter we could find. <b>Every</b> entity
 * serialises its own state, though, so a datapack can describe the variant as the NBT vanilla
 * itself would have written, and this hands it back.</p>
 *
 * <p>Safe because the NBT is authored in a datapack, not received from a client — the wire only
 * ever carries the variant's key, and both sides look that key up in the same files.</p>
 */
@Mixin(Entity.class)
public interface EntityVariantNbtInvoker {

    @Invoker("readCustomDataFromNbt")
    void cataclysm$readCustomData(NbtCompound nbt);
}
