package parzival.cataclysm.mixin.loyalty;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.projectile.TridentEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.loyalty.LoyaltyReturnController;
import parzival.cataclysm.loyalty.LoyaltySlotReturnHelper;

@Mixin(TridentEntity.class)
public abstract class LoyaltyReturningProjectileMixin extends PersistentProjectileEntity implements LoyaltyReturnController {
    @Shadow
    @Final
    private static TrackedData<Byte> LOYALTY;

    @Shadow
    private boolean dealtDamage;

    protected LoyaltyReturningProjectileMixin(EntityType<? extends PersistentProjectileEntity> entityType, World world) {
        super(entityType, world);
    }

    @Shadow
    protected abstract ItemStack asItemStack();

    @Inject(method = "tick", at = @At("TAIL"))
    private void cataclysm$syncLoyaltyReturnPoseState(CallbackInfo ci) {
        ItemStack returningStack = this.asItemStack();
        if (!LoyaltySlotReturnHelper.isReturningProjectileStack(returningStack)) return;
        if (!(this.getOwner() instanceof PlayerEntity owner)) return;

        boolean returning = this.cataclysm$isLoyaltyReturning();
        if (!this.getWorld().isClient && returning) {
            LoyaltySlotReturnHelper.markMatchingPlaceholderReturning(owner, returningStack, true);
        }
    }

    @Inject(method = "tryPickup", at = @At("HEAD"), cancellable = true)
    private void cataclysm$returnLoyaltyItemToOriginalThrownSlot(PlayerEntity player, CallbackInfoReturnable<Boolean> cir) {
        ItemStack returningStack = this.asItemStack();
        if (!LoyaltySlotReturnHelper.isReturningProjectileStack(returningStack)) return;
        if (this.getOwner() instanceof PlayerEntity owner && !owner.getUuid().equals(player.getUuid())) return;

        if (!this.getWorld().isClient && LoyaltySlotReturnHelper.returnToOriginalThrownSlot(player, returningStack)) {
            cir.setReturnValue(true);
        }
    }

    @Override
    @Unique
    public void cataclysm$forceLoyaltyReturn() {
        this.dealtDamage = true;
        this.inGround = false;
        this.inGroundTime = 5;
        this.setNoClip(true);
        this.pickupType = PickupPermission.DISALLOWED;
        this.setVelocity(0.0D, 0.0D, 0.0D);
        this.velocityDirty = true;
    }

    @Override
    @Unique
    public boolean cataclysm$isLoyaltyReturning() {
        return this.dealtDamage || this.isNoClip();
    }

    @Override
    @Unique
    public ItemStack cataclysm$getLoyaltyProjectileStack() {
        return this.asItemStack();
    }

    @Override
    @Unique
    public void cataclysm$setLoyaltyReturnLevel(byte level) {
        if (level <= 0) return;
        this.getDataTracker().set(LOYALTY, level);
    }
}
