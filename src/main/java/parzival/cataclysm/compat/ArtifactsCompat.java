package parzival.cataclysm.compat;

import artifacts.item.wearable.WearableArtifactItem;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;

/**
 * The one seam into Artifacts that borrowing needs: ticking an artifact the wearer does not hold.
 *
 * <h2>Why Trinkets' hooks were not enough</h2>
 * <p>On Fabric, Artifacts registers a {@code Trinket} for every wearable so that Trinkets will accept
 * it in a slot — but that {@code Trinket} carries <b>no {@code tick} and no {@code getModifiers}</b>.
 * Both fall through to the interface defaults, which is why every artifact in the trace reported
 * {@code count=0} and why ticking them through {@code Trinket.tick} did nothing at all. Artifacts drives
 * its effects from its own {@code LivingEntity} mixin instead: each tick it walks the wearer's
 * <em>real</em> trinket inventory and calls {@code wornTick} on whatever it finds. A borrowed artifact
 * is never in that inventory, so it was drawn and did nothing.</p>
 *
 * <p>The seam that answers {@code isEquipped} covers the <em>checks</em> — fall damage, the double jump —
 * but not the tick, and the tick is where jump boost, hunger, item attraction and every attribute
 * artifact live. Read out of the 9.5.17 jar rather than assumed; the class names are in the trace.</p>
 *
 * <h2>What {@code wornTick} does to the wearer</h2>
 * <p>Nothing to any inventory. Its side effects are potion effects with a forty-tick fuse, cooldowns
 * written onto the stack it is handed — the borrowed copy, never a real item — and attribute modifiers.
 * The attribute artifacts add those as <b>persistent</b> modifiers, which are saved with the player.
 * That is the one thing a borrowed tick cannot be allowed to leave behind, and it is dealt with by the
 * caller rather than here: see {@code MorphBorrowedTrinkets}.</p>
 *
 * <p>Every reference to an Artifacts class lives in this file. The class itself is safe to load without
 * Artifacts present — the references are resolved lazily, on the first call that reaches one — and
 * nothing makes such a call without asking {@link #present()} first.</p>
 */
public final class ArtifactsCompat {

    private static final String MOD = "artifacts";

    private ArtifactsCompat() {
    }

    public static boolean present() {
        return FabricLoader.getInstance().isModLoaded(MOD);
    }

    /** Whether Artifacts, rather than Trinkets, is the mod that makes this item do anything. */
    public static boolean isArtifact(ItemStack stack) {
        return stack.getItem() instanceof WearableArtifactItem;
    }

    /** Ticks a borrowed artifact exactly as Artifacts would tick a worn one. */
    public static void wornTick(LivingEntity wearer, ItemStack borrowed) {
        ((WearableArtifactItem) borrowed.getItem()).wornTick(wearer, borrowed);
    }
}
