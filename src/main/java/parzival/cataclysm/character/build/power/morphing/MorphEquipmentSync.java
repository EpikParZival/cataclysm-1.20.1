package parzival.cataclysm.character.build.power.morphing;

import com.mojang.datafixers.util.Pair;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.EntityEquipmentUpdateS2CPacket;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.jetbrains.annotations.Nullable;

/**
 * Keeps borrowed armour out of the equipment packet, so what every client holds <em>underneath</em> a
 * disguise is the wearer's real gear.
 *
 * <h2>The bug this closes</h2>
 * <p>Borrowed armour is resolved by the server through {@code getEquippedStack}, and vanilla builds the
 * equipment packet from the same call — so every other client was told the disguised player was
 * <em>wearing</em> the borrowed armour, and stored it as their inventory. A transformation draws two
 * bodies: the one leaving reads its loadout and was right, the one arriving reads the synced inventory
 * and got the borrowed armour again. Borrowed chestplate dissolving into borrowed chestplate, whole for
 * the whole crossfade, and then a hard cut when the server finally synced the real gear back.</p>
 *
 * <p>The clients never needed the borrowed armour in the packet. Their own copy of the equipment
 * override draws it from the loadout, per body, already. What they need in the inventory is the truth,
 * so that the body arriving — and the rim comparison, which reads the inventory on purpose — has the
 * wearer's own gear to work from.</p>
 *
 * <h2>Two things, and why both</h2>
 * <ol>
 *   <li><b>Every packet is made honest</b> ({@link #honest}): armour entries for a disguised player
 *   are swapped for their real gear as the packet is built — both the change packet and the one sent
 *   when somebody starts tracking them.</li>
 *   <li><b>Real gear changes are sent at all</b> ({@link #tick}): vanilla decides whether to send by
 *   diffing what {@code getEquippedStack} answers, and under a disguise that answer is the borrowed
 *   armour, which does not change when the wearer swaps their own. Without this, a player who put on
 *   diamond while disguised would still be iron to everyone else after unmorphing, until the next time
 *   vanilla happened to notice.</li>
 * </ol>
 *
 * <p>Nothing here touches what the server <em>resolves</em>: armour points, enchantments and the
 * attribute modifiers of the borrowed gear all still come from the override, exactly as before. This is
 * only about what gets said on the wire.</p>
 */
public final class MorphEquipmentSync {

    private static final EquipmentSlot[] ARMOUR = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    /** The real armour last told to the clients, per disguised player, so a change can be noticed. */
    private static final Map<UUID, ItemStack[]> LAST_SENT = new HashMap<>();

    private MorphEquipmentSync() {
    }

    /** The wearer's real armour, read from the inventory underneath the override. */
    public static ItemStack real(PlayerEntity player, EquipmentSlot slot) {
        return player.getInventory().armor.get(slot.getEntitySlotId());
    }

    /**
     * What is really in {@code slot}, for code that reads a slot and then writes it.
     *
     * <p>Armour on a player comes from the inventory, underneath any borrowed piece. Every other slot is
     * answered as usual, because the server never borrows a hand. See {@code PlayerEntityMorphEquipmentMixin}
     * for why a write must never be decided by the borrowed answer.</p>
     */
    public static ItemStack underneath(LivingEntity entity, EquipmentSlot slot) {
        return slot.getType() == EquipmentSlot.Type.ARMOR && entity instanceof PlayerEntity player
                ? real(player, slot)
                : entity.getEquippedStack(slot);
    }

    /**
     * The same equipment list with a disguised player's borrowed armour replaced by their real gear.
     *
     * <p>Anybody not borrowing armour gets the list back untouched, object and all, so the common case
     * costs one lookup.</p>
     */
    public static List<Pair<EquipmentSlot, ItemStack>> honest(LivingEntity entity,
                                                               List<Pair<EquipmentSlot, ItemStack>> equipment) {
        MorphLoadout loadout = borrowing(entity);
        if (loadout == null) return equipment;

        PlayerEntity player = (PlayerEntity) entity;
        List<Pair<EquipmentSlot, ItemStack>> honest = new ArrayList<>(equipment.size());

        for (Pair<EquipmentSlot, ItemStack> entry : equipment) {
            EquipmentSlot slot = entry.getFirst();
            honest.add(slot.getType() == EquipmentSlot.Type.ARMOR && loadout.covers(slot)
                    ? Pair.of(slot, real(player, slot).copy())
                    : entry);
        }

        return honest;
    }

    /**
     * Sends the wearer's real armour when it has changed underneath a disguise.
     *
     * <p>Called after vanilla's own equipment sync each tick. The first tick a face is worn only records
     * what the clients already have — if the borrowed armour differed from the real, vanilla has just
     * sent a packet and {@link #honest} made it true; if it did not, nothing changed for them.</p>
     */
    public static void tick(ServerPlayerEntity player) {
        if (borrowing(player) == null) {
            LAST_SENT.remove(player.getUuid());
            return;
        }

        ItemStack[] now = new ItemStack[ARMOUR.length];
        for (int i = 0; i < ARMOUR.length; i++) {
            now[i] = real(player, ARMOUR[i]).copy();
        }

        ItemStack[] last = LAST_SENT.put(player.getUuid(), now);
        if (last == null) return;

        boolean changed = false;
        for (int i = 0; i < ARMOUR.length && !changed; i++) {
            changed = !ItemStack.areEqual(last[i], now[i]);
        }
        if (!changed) return;

        List<Pair<EquipmentSlot, ItemStack>> equipment = new ArrayList<>(ARMOUR.length);
        for (int i = 0; i < ARMOUR.length; i++) {
            equipment.add(Pair.of(ARMOUR[i], now[i].copy()));
        }

        ((ServerWorld) player.getWorld()).getChunkManager()
                .sendToOtherNearbyPlayers(player, new EntityEquipmentUpdateS2CPacket(player.getId(), equipment));
    }

    /** Forgets a player, for a disconnect where the entity is about to stop existing. */
    public static void forget(UUID player) {
        LAST_SENT.remove(player);
    }

    /**
     * The loadout whose armour this entity is currently answering with, or null when it is its own.
     *
     * <h2>The kit in force, not the applied form — the same question the equipment mixin asks</h2>
     * <p>This read the applied form, which was the same thing until the kit handover moved to a quarter
     * of the way through a change. The body still swaps at 83%. So from 25% to 83% the server was
     * answering {@code getEquippedStack} with borrowed armour while this said nobody was borrowing, and
     * the packet went out dishonest: every other client stored the borrowed armour as the wearer's own.
     * The body leaving then wore it — a hidden helmet flashing onto it — and it stayed stored for the
     * whole disguise, so unmorphing drew the borrowed armour on the wearer's returning body until the
     * handover finally sent the truth and it vanished with no edge on it. <b>Whatever decides what the
     * server resolves must be what decides what the wire is told.</b></p>
     */
    @Nullable
    private static MorphLoadout borrowing(LivingEntity entity) {
        if (!(entity instanceof PlayerEntity player) || !(player instanceof MorphHolder holder)) return null;

        MorphState state = MorphTransition.kitInForce(holder.cataclysm$getTransition(), holder.cataclysm$getMorph());
        if (state.kind() != MorphState.Kind.PLAYER || state.profile() == null) return null;

        MorphLoadout loadout = holder.cataclysm$getLoadoutFor(state.profile().getId());
        for (EquipmentSlot slot : ARMOUR) {
            if (loadout.covers(slot)) return loadout;
        }

        return null;
    }
}
