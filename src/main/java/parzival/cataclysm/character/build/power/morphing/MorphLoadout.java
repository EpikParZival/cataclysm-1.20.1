package parzival.cataclysm.character.build.power.morphing;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.PacketByteBuf;
import org.jetbrains.annotations.Nullable;

/**
 * What a borrowed body appears to be wearing and holding.
 *
 * <h2>Illusion only</h2>
 * <p>None of this touches the wearer's inventory, and none of it is ever read by the server for
 * anything that matters. It replaces what is <b>drawn</b> and nothing else: morphing into somebody
 * in netherite does not make you tougher, and their sword does not become yours. The whole point of
 * the disguise is the reaction it gets, exactly as with every other morph trait — advantages are
 * real, but a borrowed appearance is not an advantage.</p>
 *
 * <h2>Empty slots are part of the disguise</h2>
 * <p>A missing piece is a value, not an absence. If the person being imitated has nothing in their
 * off-hand, then neither do you for as long as you wear their face — your totem stops being drawn.
 * Treating empty as "keep your own" would leak the wearer's kit through the illusion in exactly the
 * places somebody would look to check.</p>
 *
 * <p>Stacks are carried whole, so enchantment glint, dyed leather, trims, custom names and any
 * modded NBT come along for free rather than needing a rule each.</p>
 */
public record MorphLoadout(Map<EquipmentSlot, ItemStack> stacks, @Nullable ItemStack back,
                           Set<EquipmentSlot> hidden, Map<String, ItemStack> trinkets) {

    /** Nothing borrowed: the wearer is drawn with their own kit. */
    public static final MorphLoadout NONE = new MorphLoadout(Map.of(), null, Set.of(), Map.of());

    /** Every slot, for decoding a slot ordinal off the wire. */
    private static final EquipmentSlot[] SLOTS = EquipmentSlot.values();

    public static MorphLoadout of(Map<EquipmentSlot, ItemStack> stacks) {
        return of(stacks, null);
    }

    public static MorphLoadout of(Map<EquipmentSlot, ItemStack> stacks, @Nullable ItemStack back) {
        return of(stacks, back, Set.of());
    }

    public static MorphLoadout of(Map<EquipmentSlot, ItemStack> stacks, @Nullable ItemStack back,
                                  Set<EquipmentSlot> hidden) {
        return of(stacks, back, hidden, Map.of());
    }

    public static MorphLoadout of(Map<EquipmentSlot, ItemStack> stacks, @Nullable ItemStack back,
                                  Set<EquipmentSlot> hidden, Map<String, ItemStack> trinkets) {
        return stacks.isEmpty() && back == null && trinkets.isEmpty()
                ? NONE
                : new MorphLoadout(Map.copyOf(stacks), back, Set.copyOf(hidden), Map.copyOf(trinkets));
    }

    /**
     * What the disguise wears in one trinket slot, or empty for nothing.
     *
     * <p>Keyed by {@code group/slot/index} rather than by position, so a borrowed trinket lands in the
     * slot it belongs in rather than the slot that happens to be third. A slot the imitated player
     * leaves empty is simply absent from the map, which reads the same way: <b>a disguise wears what
     * they wear, including nothing.</b> The wearer's own trinkets are never mixed in — that would leak
     * their kit through the illusion exactly where somebody would look for it.</p>
     */
    public ItemStack trinketIn(String slotKey) {
        return trinkets.getOrDefault(slotKey, ItemStack.EMPTY);
    }

    /** Whether this disguise has any opinion about trinkets at all. */
    public boolean coversTrinkets() {
        return !trinkets.isEmpty();
    }

    /**
     * Whether the imitated player has chosen not to show what is in this slot.
     *
     * <h2>Hidden is not absent</h2>
     * <p>ArmorHide used to be applied by <b>blanking</b> the slot when the loadout was read, which was
     * right while a borrowed loadout was illusion: what the disguise did not show, it did not know, and
     * the hidden stack never reached a client to be inspected.</p>
     *
     * <p>That became a bug the moment borrowed gear turned real — a hidden piece is still <em>worn</em>,
     * and blanking it took away its armour points and its enchantments along with its appearance.
     * Somebody who hides their leggings still has leggings on. So the stack is carried in full and this
     * flag says only that it must not be <b>drawn</b>.</p>
     */
    public boolean isHidden(EquipmentSlot slot) {
        return hidden.contains(slot);
    }

    public boolean isEmpty() {
        return stacks.isEmpty() && back == null;
    }

    /**
     * Whether this disguise has an opinion about what hangs on the wearer's back.
     *
     * <p>The same distinction {@link #covers} draws for an equipment slot, and it matters for the same
     * reason: null means Arsenal's back slot is none of this disguise's business and the wearer keeps
     * their own scythe, while an <b>empty</b> stack means the person being imitated carries nothing
     * there and so, for as long as the face is worn, neither do you.</p>
     */
    public boolean coversBack() {
        return back != null;
    }

    /** What hangs on the back, once {@link #coversBack} has said there is an answer. */
    public ItemStack backOrEmpty() {
        return back == null ? ItemStack.EMPTY : back;
    }

    /**
     * Whether this loadout has anything to say about {@code slot}.
     *
     * <p>The distinction {@link #get} cannot make, and the one that matters: a slot the disguise
     * <b>covers but finds empty</b> means the imitated player is wearing nothing there and neither
     * should you, while a slot it does <b>not cover at all</b> is none of its business and must be
     * left to the wearer. Conflating the two blanked the main hand the moment it stopped being
     * borrowed — every held item vanished, because "not borrowed" was read as "borrowed as
     * nothing".</p>
     */
    public boolean covers(EquipmentSlot slot) {
        return stacks.containsKey(slot);
    }

    /**
     * What this loadout shows in {@code slot}, once {@link #covers} has said it has an opinion.
     *
     * <p>Empty is a real answer here — the imitated player wearing nothing there — which is why it
     * must not be asked without checking {@code covers} first.</p>
     */
    public ItemStack get(EquipmentSlot slot) {
        return stacks.getOrDefault(slot, ItemStack.EMPTY);
    }

    // -------------------------------------------------------------------------
    // Wire and save formats
    // -------------------------------------------------------------------------

    public void write(PacketByteBuf buf) {
        buf.writeVarInt(stacks.size());
        stacks.forEach((slot, stack) -> {
            buf.writeByte(slot.ordinal());
            writeStack(buf, stack);
        });

        buf.writeBoolean(back != null);
        if (back != null) writeStack(buf, back);

        buf.writeVarInt(hidden.size());
        hidden.forEach(slot -> buf.writeByte(slot.ordinal()));

        buf.writeVarInt(trinkets.size());
        trinkets.forEach((slotKey, stack) -> {
            buf.writeString(slotKey, 128);
            writeStack(buf, stack);
        });
    }

    /**
     * A stack by its item's <b>name</b>, not by {@code writeItemStack}'s registry number.
     *
     * <p>On 1.20.1 Fabric the client only learns the server's item numbers from a packet sent in the
     * join event — the same event that sends the loadouts of everyone already disguised, and not always
     * first. A client whose mod list differs from the server's then read every number against its own
     * registry: lavizraPkipE's drinking hats and vampiric glove arrived as Malum prideweaves and a spirit
     * pouch, and the disguise showed nothing it should. The dev client never saw it because its mods
     * match the dev server's; on a live server with server-only mods, every client does.</p>
     */
    private static void writeStack(PacketByteBuf buf, ItemStack stack) {
        buf.writeNbt(stack.writeNbt(new NbtCompound()));
    }

    private static ItemStack readStack(PacketByteBuf buf) {
        NbtCompound nbt = buf.readNbt();
        return nbt == null ? ItemStack.EMPTY : ItemStack.fromNbt(nbt);
    }

    public static MorphLoadout read(PacketByteBuf buf) {
        int count = buf.readVarInt();
        Map<EquipmentSlot, ItemStack> stacks = new EnumMap<>(EquipmentSlot.class);

        for (int i = 0; i < count; i++) {
            int ordinal = buf.readByte();
            ItemStack stack = readStack(buf);

            // A slot ordinal that is out of range can only come from a hand-written packet or a
            // version mismatch; the stack is still consumed so the rest of the buffer stays aligned.
            if (ordinal >= 0 && ordinal < SLOTS.length) {
                stacks.put(SLOTS[ordinal], stack);
            }
        }

        ItemStack back = buf.readBoolean() ? readStack(buf) : null;

        int hiddenCount = buf.readVarInt();
        java.util.Set<EquipmentSlot> hidden = java.util.EnumSet.noneOf(EquipmentSlot.class);
        for (int i = 0; i < hiddenCount; i++) {
            int ordinal = buf.readByte();
            if (ordinal >= 0 && ordinal < SLOTS.length) hidden.add(SLOTS[ordinal]);
        }

        int trinketCount = buf.readVarInt();
        Map<String, ItemStack> trinkets = new java.util.LinkedHashMap<>();
        for (int i = 0; i < trinketCount; i++) {
            String slotKey = buf.readString(128);
            trinkets.put(slotKey, readStack(buf));
        }

        return of(stacks, back, hidden, trinkets);
    }

    public NbtCompound toNbt() {
        NbtCompound nbt = new NbtCompound();
        NbtList list = new NbtList();

        stacks.forEach((slot, stack) -> {
            NbtCompound entry = new NbtCompound();
            entry.putString("Slot", slot.getName());
            entry.put("Item", stack.writeNbt(new NbtCompound()));
            list.add(entry);
        });

        nbt.put("Loadout", list);
        if (back != null) nbt.put("Back", back.writeNbt(new NbtCompound()));

        NbtCompound worn = new NbtCompound();
        trinkets.forEach((slotKey, stack) -> worn.put(slotKey, stack.writeNbt(new NbtCompound())));
        nbt.put("Trinkets", worn);
        return nbt;
    }

    public static MorphLoadout fromNbt(NbtCompound nbt) {
        NbtList list = nbt.getList("Loadout", NbtCompound.COMPOUND_TYPE);
        Map<EquipmentSlot, ItemStack> stacks = new EnumMap<>(EquipmentSlot.class);

        for (int i = 0; i < list.size(); i++) {
            NbtCompound entry = list.getCompound(i);
            EquipmentSlot slot = slotByName(entry.getString("Slot"));
            if (slot == null) continue;

            stacks.put(slot, ItemStack.fromNbt(entry.getCompound("Item")));
        }

        NbtCompound worn = nbt.getCompound("Trinkets");
        Map<String, ItemStack> trinkets = new java.util.LinkedHashMap<>();
        for (String slotKey : worn.getKeys()) {
            trinkets.put(slotKey, ItemStack.fromNbt(worn.getCompound(slotKey)));
        }

        return of(stacks, nbt.contains("Back", NbtCompound.COMPOUND_TYPE)
                ? ItemStack.fromNbt(nbt.getCompound("Back"))
                : null, Set.of(), trinkets);
    }

    private static EquipmentSlot slotByName(String name) {
        for (EquipmentSlot slot : SLOTS) {
            if (slot.getName().equals(name)) return slot;
        }
        return null;
    }
}
