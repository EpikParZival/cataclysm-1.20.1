package parzival.cataclysm.character.build.power.morphing;

import java.io.File;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.WorldSavePath;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.compat.ArmorHideCompat;
import parzival.cataclysm.compat.ArsenalBackSlotCompat;
import parzival.cataclysm.compat.TrinketsCompat;

/**
 * Reads what a player looks like they are wearing — from the player if they are here, from their
 * save file if they are not.
 *
 * <h2>Offline is the interesting case</h2>
 * <p>Imitating somebody standing next to you is the least useful version of the trick, and the one
 * that fools nobody. The person worth wearing is usually offline, which means their appearance has
 * to come out of {@code playerdata/<uuid>.dat} — the same files {@link MorphPlayerRoster} lists.</p>
 *
 * <h2>The vanilla inventory layout, and why the slot numbers look arbitrary</h2>
 * <p>A player's {@code Inventory} tag is one flat list where each entry carries its own
 * {@code Slot} byte, and armour does not live at 0-3: {@code PlayerInventory.writeNbt} stores
 * {@code i + 100} for it, feet upward, precisely so it cannot collide with the 0-35 of the main
 * inventory. The off-hand is {@code i + 150}. Held items are just the main inventory read at
 * {@code SelectedItemSlot}.</p>
 *
 * <p>Every one of those is cast to a <b>byte</b> on the way out, so 150 is stored as -106 and the
 * same slot answers to either number depending on how it is read. Read unsigned here, which makes
 * armour 100-103 and the off-hand 150 — worth stating because a reader that mixes the two
 * conventions works right up until somebody touches it.</p>
 *
 * <p>Reading is done on demand and never cached: a player's kit changes, and a disguise built from
 * a snapshot taken an hour ago would show armour they have since lost.</p>
 */
public final class MorphLoadouts {

    /** Vanilla's armour slot numbering inside the flat {@code Inventory} list, feet first. */
    private static final int ARMOUR_BASE = 100;

    /**
     * Vanilla's off-hand slot number, read unsigned.
     *
     * <p>{@code PlayerInventory.writeNbt} stores {@code i + 150} and casts it to a <b>byte</b>, so
     * the value on disk is {@code -106} read signed and {@code 150} read unsigned. Both are the
     * same byte and either comparison happens to work, which is precisely why it is worth pinning
     * down: everything here reads unsigned, so the number that matters is 150.</p>
     */
    private static final int OFFHAND_SLOT = 150;

    /**
     * The slots a disguise borrows: worn armour, and nothing else.
     *
     * <p><b>The main hand is not borrowed.</b> What you are holding is what you are about to use, and
     * swapping its appearance means looking down at a sword you cannot swing.</p>
     *
     * <p><b>The off-hand is</b>, and it was not always. It came out once because both hands are read
     * constantly by things that are not drawing anything — the HUD's off-hand slot, Spell Engine
     * deciding what is equipped — and every one of those was a way for the illusion to reach somewhere
     * it did not belong. {@code MorphRenderScopes} closed that off by scoping the override to the
     * moment a body is actually being drawn, which removes the whole reason it was dropped. It earns
     * its place: the off-hand is worn rather than wielded, it is the first place anybody looks, and a
     * totem showing there through a disguise is the tell that gives it away.</p>
     *
     * <p>Armour is the easy case: worn, seen by everybody, and read by almost nothing outside the
     * renderer. The hotbar and inventory are untouched and are not read here at all.</p>
     */
    private static final EquipmentSlot[] BORROWED = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET,
            EquipmentSlot.OFFHAND
    };

    private MorphLoadouts() {
    }

    /**
     * The appearance of whoever {@code uuid} names, or {@link MorphLoadout#NONE} if it cannot be
     * read — an unknown player, or a save file that will not parse.
     */
    public static MorphLoadout of(MinecraftServer server, UUID uuid) {
        ServerPlayerEntity online = server.getPlayerManager().getPlayer(uuid);
        MorphLoadout worn = online != null ? fromLivePlayer(online) : fromSaveFile(server, uuid);

        return hideWhatTheyHide(uuid, worn);
    }

    /**
     * Blanks the slots the imitated player has chosen to hide.
     *
     * <p>ArmorHide is global — the server strips hidden pieces out of the equipment packets other
     * clients receive, so nobody has ever seen them. A borrowed appearance goes through none of
     * that: it is read from a save file and sent on our own channel, which that mod has never heard
     * of. Without this filter, wearing somebody's face would display armour they deliberately hid,
     * which is not a missing feature but a way to <b>see through</b> their setting.</p>
     *
     * <p><b>Marked rather than blanked, and that changed with the rest of it.</b> While a borrowed
     * loadout was illusion the hidden stack was replaced with nothing at the read, so it never reached
     * a client and there was nothing on the wire to inspect. Once the gear became real that stopped
     * being a filter and became a penalty: blanking a hidden piece took away its armour points and its
     * enchantments too, so imitating somebody who hides their leggings left you fighting in bare legs.
     * Somebody who hides their leggings is still wearing them. The stack is carried in full and the
     * slot is flagged, and only the renderer acts on the flag.</p>
     */
    private static MorphLoadout hideWhatTheyHide(UUID uuid, MorphLoadout worn) {
        if (worn.isEmpty()) return worn;

        java.util.Set<EquipmentSlot> hidden = java.util.EnumSet.noneOf(EquipmentSlot.class);
        for (EquipmentSlot slot : BORROWED) {
            if (worn.covers(slot) && ArmorHideCompat.isHidden(uuid, slot)) {
                hidden.add(slot);
            }
        }

        // ArmorHide has no opinion about Arsenal's back slot, so it passes through untouched.
        return MorphLoadout.of(worn.stacks(), worn.back(), hidden, worn.trinkets());
    }

    /**
     * Straight off the entity, which already keeps equipment resolved per slot.
     *
     * <p>Copied rather than referenced: these stacks are about to be sent to clients and held for
     * the length of a disguise, and the originals are still being mutated by whoever owns them.</p>
     */
    private static MorphLoadout fromLivePlayer(ServerPlayerEntity player) {
        Map<EquipmentSlot, ItemStack> stacks = new EnumMap<>(EquipmentSlot.class);

        for (EquipmentSlot slot : BORROWED) {
            stacks.put(slot, player.getEquippedStack(slot).copy());
        }

        return MorphLoadout.of(stacks, ArsenalBackSlotCompat.ofLive(player), java.util.Set.of(),
                TrinketsCompat.ofLive(player));
    }

    private static MorphLoadout fromSaveFile(MinecraftServer server, UUID uuid) {
        File file = server.getSavePath(WorldSavePath.PLAYERDATA)
                .resolve(uuid + ".dat").toFile();
        if (!file.exists()) return MorphLoadout.NONE;

        try {
            NbtCompound root = NbtIo.readCompressed(file);
            if (root == null) return MorphLoadout.NONE;

            return fromPlayerNbt(root);
        } catch (Exception unreadable) {
            // A save this server cannot parse costs one disguise its wardrobe, not the request.
            Cataclysm.LOGGER.warn("[Morph] Could not read the appearance of {}", uuid, unreadable);
            return MorphLoadout.NONE;
        }
    }

    private static MorphLoadout fromPlayerNbt(NbtCompound root) {
        NbtList inventory = root.getList("Inventory", NbtCompound.COMPOUND_TYPE);

        Map<EquipmentSlot, ItemStack> stacks = new EnumMap<>(EquipmentSlot.class);
        // Seeded empty so a slot the save never mentions is read as "wearing nothing" rather than
        // falling through to whatever the wearer has there. An empty slot is part of the disguise.
        for (EquipmentSlot slot : BORROWED) {
            stacks.put(slot, ItemStack.EMPTY);
        }

        for (int i = 0; i < inventory.size(); i++) {
            NbtCompound entry = inventory.getCompound(i);
            // Unsigned throughout: armour lands at 100-103 either way, and the off-hand is only
            // 150 rather than -106 when the sign is masked off.
            int number = entry.getByte("Slot") & 0xFF;

            ItemStack stack = ItemStack.fromNbt(entry);
            if (stack.isEmpty()) continue;

            if (number == OFFHAND_SLOT) {
                stacks.put(EquipmentSlot.OFFHAND, stack);
            } else if (number >= ARMOUR_BASE && number < ARMOUR_BASE + 4) {
                stacks.put(EquipmentSlot.fromTypeIndex(EquipmentSlot.Type.ARMOR, number - ARMOUR_BASE), stack);
            }
        }

        return MorphLoadout.of(stacks, ArsenalBackSlotCompat.ofSave(root), java.util.Set.of(),
                TrinketsCompat.ofSave(root));
    }
}
