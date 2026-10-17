package artifacts.item.wearable;

import net.minecraft.entity.LivingEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * COMPILE-TIME STUB of Artifacts' wearable base class. Not shipped — {@code build.gradle} excludes
 * {@code artifacts/**} from the jar, so at runtime this is Artifacts' own class and nothing else.
 *
 * <p>Same arrangement as the ETF stubs, for the same reason: Loom 1.9 refuses to remap a jar built with
 * a newer Loom (Artifacts 9.5.17 carries {@code Fabric-Loom-Version: 1.11}), so the jar cannot be a
 * compile dependency, and the one method this mod needs from it is declared here in Yarn names for the
 * build to remap — {@code LivingEntity} becomes {@code class_1309}, {@code ItemStack} becomes
 * {@code class_1799} — so the call genuinely lands on Artifacts' method rather than resembling it.</p>
 *
 * <p><b>Only what is called is declared.</b> The real class extends {@code ArtifactItem}; this one
 * extends {@code Item} directly because nothing here needs the step in between, and a stub that
 * declares more than it uses has more ways to drift from the jar it stands in for.</p>
 */
public abstract class WearableArtifactItem extends Item {

    protected WearableArtifactItem() {
        super(new Settings());
    }

    /**
     * Artifacts' per-tick hook for a worn artifact. Its own copy runs off the wearer's real trinket
     * inventory, so a borrowed artifact only ever reaches it through {@code ArtifactsCompat}.
     */
    public abstract void wornTick(LivingEntity entity, ItemStack stack);
}
