package parzival.cataclysm.mixin.character.build.power.morphing;

import com.mojang.datafixers.util.Pair;
import java.util.List;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.EntityTrackerEntry;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import parzival.cataclysm.character.build.power.morphing.MorphEquipmentSync;

/**
 * The other place an equipment packet is born: the one sent to a player who has just started seeing
 * an entity. Made honest the same way as the change packet, so a client that walks up to a disguise
 * holds the real gear underneath it from the first frame. See {@link MorphEquipmentSync}.
 */
@Mixin(EntityTrackerEntry.class)
public abstract class EntityTrackerEntryEquipmentSyncMixin {

    @Shadow
    @Final
    private Entity entity;

    @ModifyArg(method = "sendPackets",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/network/packet/s2c/play/EntityEquipmentUpdateS2CPacket;"
                            + "<init>(ILjava/util/List;)V"),
            index = 1)
    private List<Pair<EquipmentSlot, ItemStack>> cataclysm$honestEquipment(
            List<Pair<EquipmentSlot, ItemStack>> equipment) {
        return entity instanceof LivingEntity living
                ? MorphEquipmentSync.honest(living, equipment)
                : equipment;
    }
}
