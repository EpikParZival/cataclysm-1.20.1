package parzival.cataclysm.mixin.compat;

import java.lang.reflect.Method;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.Cataclysm;

/**
 * Restores Let's Do Camping's backpack keybind by routing it to the mod's own finished handler.
 *
 * <h2>The bug</h2>
 * <p>Camping 2.0.0 ships <b>two</b> server-side handlers for the {@code camping:open_backpack}
 * packet, and wires up the wrong one. {@code FabricCampingNetwork.registerServerPacketReceivers}
 * calls {@code FabricOpenBackpackC2SPacket.receive}, which is half-written:</p>
 * <pre>{@code
 * public static void receive(ServerPlayer player) {
 *     ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
 *     if (isBackpack(chest)) { openPortable(player, chest); }
 *     else {
 *         ItemStack trinket = getTrinketBackpack();
 *         if (isBackpack(trinket)) { openPortable(player, trinket); }
 *     }
 * }
 *
 * private static ItemStack getTrinketBackpack() { return ItemStack.EMPTY; }  // stub
 * private static void loadFromItem() { }                                     // stub
 * }</pre>
 *
 * <p>{@code getTrinketBackpack()} is a stub that always returns {@code EMPTY}, so a backpack worn in
 * a <b>Trinkets</b> slot is never found and the key does nothing at all — no screen, no sound, no
 * log line. That's the symptom here: Trinkets is installed, so that's where the backpack lives.</p>
 *
 * <p>The chest-armour path isn't much better. {@code openPortable} builds a fresh empty 24-slot
 * {@code BackpackContainer} and calls {@code loadFromItem()}, which is also an empty method — so it
 * opens a permanently empty bag that never writes back. And {@code isBackpack} only accepts
 * {@code BackpackBlockItem}, so the Enderpack and Enderbag ({@code EnderpackBlockItem}) do nothing
 * either.</p>
 *
 * <h2>The fix</h2>
 * <p>The <em>complete</em> implementation is already in the jar and is simply orphaned — nothing in
 * Camping references {@code OpenBackpackC2SPacketHandler.handle}. It resolves the backpack through
 * {@code Services.PLATFORM.getEquippedBackpack} (chest slot, then {@code TrinketsHelper}), opens the
 * ender chest for the Enderpack/Enderbag, reads {@code BlockEntityTag} into the container so the bag
 * has its contents, and seeds that tag when the item has never been opened. Contents then persist
 * because {@code BackpackContainer.setChanged} writes back into the equipped stack.</p>
 *
 * <p>So this cancels the stub and delegates. Reached by reflection rather than a direct call because
 * Camping isn't on the compile classpath — adding it to {@code libs/} for a single static call with
 * a vanilla-only signature would couple the build to a jar it otherwise doesn't need. The lookup is
 * done once and cached; it only ever runs on a keypress.</p>
 *
 * <p>If the lookup fails — a Camping version that renamed or finished the handler — nothing is
 * cancelled and Camping's own {@code receive} runs unchanged, so this can only ever add behaviour
 * back, never remove it.</p>
 *
 * <p>{@code remap = false} because {@code receive} is Camping's own method name, not a mapped
 * Minecraft one. It is matched by name alone — Camping declares it exactly once.</p>
 */
@Pseudo
@Mixin(targets = "net.satisfy.camping.core.network.packet.FabricOpenBackpackC2SPacket")
public class CampingBackpackKeybindMixin {

    @Unique
    private static final String CATACLYSM$HANDLER =
            "net.satisfy.camping.core.network.packet.OpenBackpackC2SPacketHandler";

    @Unique
    private static Method cataclysm$handle;

    @Unique
    private static boolean cataclysm$lookedUp;

    @Inject(method = "receive", at = @At("HEAD"), cancellable = true, remap = false)
    private static void cataclysm$useCompleteBackpackHandler(ServerPlayerEntity player, CallbackInfo ci) {
        Method handler = cataclysm$resolveHandler();

        if (handler == null) {
            return;
        }

        try {
            handler.invoke(null, player);
            ci.cancel();
        } catch (ReflectiveOperationException e) {
            // Leave the call uncancelled so Camping's own path still runs.
            cataclysm$handle = null;
            Cataclysm.LOGGER.warn("Camping's backpack handler threw; leaving its own handler in place", e);
        }
    }

    @Unique
    private static Method cataclysm$resolveHandler() {
        if (cataclysm$lookedUp) {
            return cataclysm$handle;
        }

        cataclysm$lookedUp = true;

        try {
            cataclysm$handle = Class.forName(CATACLYSM$HANDLER)
                    .getMethod("handle", ServerPlayerEntity.class);
        } catch (ReflectiveOperationException e) {
            Cataclysm.LOGGER.warn(
                    "Could not find {}#handle — leaving Camping's backpack keybind as-is. "
                            + "If the backpack key works on its own now, this compat fix can be dropped.",
                    CATACLYSM$HANDLER);
        }

        return cataclysm$handle;
    }
}
