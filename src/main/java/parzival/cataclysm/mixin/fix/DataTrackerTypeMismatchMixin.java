package parzival.cataclysm.mixin.fix;

import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.entity.Entity;
import net.minecraft.entity.data.DataTracker;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.Cataclysm;

/**
 * Downgrades a tracked-data type mismatch from a fatal throw to a skipped entry, so one desynced
 * field can no longer take the rest of the packet down with it.
 *
 * <h2>The bug</h2>
 * <p>{@link DataTracker#registerData} hands out <em>positional</em> ids: the numeric id a
 * {@code TrackedData} key gets depends on how many keys were already registered against that class
 * when its holder was class-initialised. Vanilla's own keys are fixed, but every mod-registered key
 * lands wherever the load order happens to put it — so client and server only agree if they load the
 * exact same set of mods that register keys on that class.</p>
 *
 * <p>When they disagree, the ids shift and the server starts writing field <i>N</i> with a value the
 * client's field <i>N</i> cannot hold. Vanilla's {@code copyToFrom} answers that by throwing
 * {@code IllegalStateException: Invalid entity data item type for field N on entity ...}.</p>
 *
 * <h2>Why the throw is worse than the desync</h2>
 * <p>{@code copyToFrom} is called from inside {@code writeUpdatedEntries}' loop over the entries in
 * one {@code EntityTrackerUpdateS2CPacket}. The throw escapes that loop, so <b>every remaining entry
 * in the packet is discarded</b> — and {@code DataTracker.entries} is an {@code Int2ObjectOpenHashMap},
 * whose iteration order is hash order, not id order. Which fields survive is therefore luck.</p>
 *
 * <p>Observed on the server: a mod-added player field collided with the second-skin-layer bitmask
 * ({@code PlayerEntity.PLAYER_MODEL_PARTS}) in the same packet, so players spawned in with their hat
 * and jacket layers missing and stayed that way until the next reconnect. The mismatched field is
 * unrecoverable either way; the fields riding along with it are not.</p>
 *
 * <p>Cancelling leaves {@code to} holding its previous value, which is exactly what a
 * {@code null}-entry lookup already does one frame earlier in {@code writeUpdatedEntries} when the
 * client has no such id at all. The caller's follow-up {@code onTrackedDataSet} still fires with the
 * unchanged value, so no listener sees a half-applied write.</p>
 *
 * <h2>Scope</h2>
 * <p>{@code writeUpdatedEntries} is only ever reached from {@code ClientPlayNetworkHandler}, so this
 * is registered client-side only — a dedicated server never runs the path.</p>
 *
 * <p>This is a seatbelt, not a repair: the mismatched field's value is still lost, so whichever mod
 * owns it stays broken. The warning names the field and entity so the offending pair can be tracked
 * down, and it fires once per (field, entity type) rather than per packet — the desync that prompted
 * this logged the same line 271 times in a single session.</p>
 */
@Mixin(DataTracker.class)
public class DataTrackerTypeMismatchMixin {

    @Shadow
    @Final
    private Entity trackedEntity;

    /** Already-reported (entity type, field id) pairs, so a per-tick desync warns once. */
    @Unique
    private static final Set<String> CATACLYSM$REPORTED = ConcurrentHashMap.newKeySet();

    @Inject(method = "copyToFrom", at = @At("HEAD"), cancellable = true)
    private void cataclysm$skipMismatchedEntry(DataTracker.Entry<?> to,
                                               DataTracker.SerializedEntry<?> from,
                                               CallbackInfo ci) {
        if (Objects.equals(from.handler(), to.getData().getType())) {
            return;
        }

        String entityType = this.trackedEntity == null
                ? "unknown"
                : this.trackedEntity.getType().toString();

        if (CATACLYSM$REPORTED.add(entityType + "#" + from.id())) {
            Cataclysm.LOGGER.warn(
                    "Dropping desynced tracked-data field {} on {}: this client holds a {} there but the "
                            + "server sent a {}. Some mod registers a TrackedData key on one side only, so every "
                            + "mod-registered key after it is offset. Applying it would throw and discard the rest "
                            + "of the packet, so it is being skipped instead — but the field's owner will stay "
                            + "broken until the client and server mod lists agree.",
                    from.id(), entityType, to.getData().getType(), from.handler());
        }

        ci.cancel();
    }
}
