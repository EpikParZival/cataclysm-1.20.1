package parzival.cataclysm.character.build.domain.overlay.vampire.threshold;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.PersistentState;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Who has invited whom in, and <b>through which door</b>. Server-wide, kept with the overworld.
 *
 * <p>An invitation is to <b>one threshold</b>, and so to the home behind it: saying "come in" at the front
 * door opens that house and nothing else — not the cellar across the yard, not the other house in the next
 * valley. A home is open when any threshold of it has been offered to him, so a house with two doors is
 * opened by either, which is the room he was let into rather than a list of doors to remember.</p>
 *
 * <p>It was per <em>person</em> until 2026-09-21: one "come in" opened everything that player owned, for
 * ever. That is generous in a way nobody means when they answer the door.</p>
 */
public final class ThresholdInvitations extends PersistentState {

    private static final String KEY = "cataclysm_threshold_invitations";
    private static final String HOSTS = "Hosts";
    private static final String HOST = "Host";
    private static final String GUESTS = "Guests";
    private static final String GUEST = "Guest";
    private static final String DOORS = "Doors";

    /**
     * Stands for "every door of theirs", which is what invitations meant before they were per door. No block
     * packs to it — {@code BlockPos.asLong} would need an x far outside any world — so it cannot be a door.
     */
    public static final long ANY_DOOR = Long.MIN_VALUE;

    private final Map<UUID, Map<UUID, LongOpenHashSet>> hostsToGuests = new LinkedHashMap<>();

    public static ThresholdInvitations get(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager()
                .getOrCreate(ThresholdInvitations::fromNbt, ThresholdInvitations::new, KEY);
    }

    public static ThresholdInvitations fromNbt(NbtCompound nbt) {
        ThresholdInvitations state = new ThresholdInvitations();
        NbtList hosts = nbt.getList(HOSTS, NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < hosts.size(); i++) {
            NbtCompound host = hosts.getCompound(i);
            if (!host.containsUuid(HOST)) continue;
            Map<UUID, LongOpenHashSet> guests = new LinkedHashMap<>();

            for (NbtElement element : host.getList(GUESTS, NbtElement.COMPOUND_TYPE)) {
                NbtCompound guest = (NbtCompound) element;
                if (!guest.containsUuid(GUEST)) continue;
                LongOpenHashSet doors = new LongOpenHashSet(guest.getLongArray(DOORS));
                if (!doors.isEmpty()) guests.put(guest.getUuid(GUEST), doors);
            }

            // Saved before invitations were per door: those opened every door of the host.
            for (NbtElement element : host.getList(GUESTS, NbtElement.INT_ARRAY_TYPE)) {
                try {
                    guests.computeIfAbsent(NbtHelper.toUuid(element), ignored -> new LongOpenHashSet())
                            .add(ANY_DOOR);
                } catch (IllegalArgumentException malformed) {
                    // A hand-edited or corrupt entry: skip it rather than lose the rest.
                }
            }

            if (!guests.isEmpty()) state.hostsToGuests.put(host.getUuid(HOST), guests);
        }
        return state;
    }

    @Override
    public NbtCompound writeNbt(NbtCompound nbt) {
        NbtList hosts = new NbtList();
        hostsToGuests.forEach((hostId, guests) -> {
            NbtList guestList = new NbtList();
            guests.forEach((guestId, doors) -> {
                NbtCompound guest = new NbtCompound();
                guest.putUuid(GUEST, guestId);
                guest.putLongArray(DOORS, doors.toLongArray());
                guestList.add(guest);
            });
            NbtCompound host = new NbtCompound();
            host.putUuid(HOST, hostId);
            host.put(GUESTS, guestList);
            hosts.add(host);
        });
        nbt.put(HOSTS, hosts);
        return nbt;
    }

    /** Opens one threshold of this host's to this guest. False when it was already open to them. */
    public boolean invite(UUID host, UUID guest, long door) {
        boolean added = hostsToGuests.computeIfAbsent(host, ignored -> new LinkedHashMap<>())
                .computeIfAbsent(guest, ignored -> new LongOpenHashSet())
                .add(door);
        if (added) markDirty();
        return added;
    }

    /** Closes every door of this host's to this guest. */
    public boolean revoke(UUID host, UUID guest) {
        Map<UUID, LongOpenHashSet> guests = hostsToGuests.get(host);
        if (guests == null || guests.remove(guest) == null) return false;
        if (guests.isEmpty()) hostsToGuests.remove(host);
        markDirty();
        return true;
    }

    /** Whether this door of this host's stands open to this guest. */
    public boolean isInvited(UUID host, UUID guest, long door) {
        LongOpenHashSet doors = doorsOf(host, guest);
        return doors != null && (doors.contains(door) || doors.contains(ANY_DOOR));
    }

    /** Whether this host has opened anything at all to this guest. */
    public boolean hasInvited(UUID host, UUID guest) {
        return doorsOf(host, guest) != null;
    }

    /** How many of this host's doors stand open to this guest; {@link Integer#MAX_VALUE} for all of them. */
    public int doorCount(UUID host, UUID guest) {
        LongOpenHashSet doors = doorsOf(host, guest);
        if (doors == null) return 0;
        return doors.contains(ANY_DOOR) ? Integer.MAX_VALUE : doors.size();
    }

    public Set<UUID> guestsOf(UUID host) {
        Map<UUID, LongOpenHashSet> guests = hostsToGuests.get(host);
        return guests == null ? Set.of() : Set.copyOf(guests.keySet());
    }

    /** Everyone who has invited this guest in. Small — a handful of hosts on the whole server. */
    public Set<UUID> hostsOf(UUID guest) {
        Set<UUID> hosts = new HashSet<>();
        hostsToGuests.forEach((host, guests) -> {
            if (guests.containsKey(guest)) hosts.add(host);
        });
        return hosts;
    }

    /** Drops a door from every invitation that named it — for when the door itself is gone. */
    public void forgetDoor(long door) {
        boolean changed = false;
        for (Map<UUID, LongOpenHashSet> guests : hostsToGuests.values()) {
            changed |= guests.values().removeIf(doors -> doors.remove(door) && doors.isEmpty());
        }
        if (changed) {
            hostsToGuests.values().removeIf(Map::isEmpty);
            markDirty();
        }
    }

    @Nullable
    private LongOpenHashSet doorsOf(UUID host, UUID guest) {
        Map<UUID, LongOpenHashSet> guests = hostsToGuests.get(host);
        return guests == null ? null : guests.get(guest);
    }
}
