package parzival.cataclysm.loyalty;

import net.minecraft.item.ItemStack;

public interface LoyaltyReturnController {
    void cataclysm$forceLoyaltyReturn();

    boolean cataclysm$isLoyaltyReturning();

    ItemStack cataclysm$getLoyaltyProjectileStack();

    void cataclysm$setLoyaltyReturnLevel(byte level);
}
