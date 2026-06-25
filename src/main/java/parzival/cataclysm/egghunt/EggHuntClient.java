package parzival.cataclysm.egghunt;

import net.minecraft.client.item.CompassAnglePredicateProvider;
import net.minecraft.client.item.ModelPredicateProviderRegistry;
import net.minecraft.util.Identifier;
import parzival.cataclysm.egghunt.item.EggTrackerItem;

public final class EggHuntClient {
    private EggHuntClient() {
    }

    public static void register() {
        ModelPredicateProviderRegistry.register(
                EggHunt.EGG_TRACKER,
                new Identifier("angle"),
                new CompassAnglePredicateProvider((world, stack, entity) -> EggTrackerItem.readTarget(stack).orElse(null))
        );
    }
}
