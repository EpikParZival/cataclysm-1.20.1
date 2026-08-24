package parzival.cataclysm.character.power.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.spell_engine.api.spell.SpellContainer;
import net.spell_engine.client.util.SpellRender;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.character.power.PowerSync;

/**
 * The client's copy of "which of my hotbar slots casts what", and the merge that puts it in front
 * of Spell Engine.
 *
 * <h2>Why the slot and not the item</h2>
 * <p>Spell Engine ties spells to what you are <em>holding</em>: {@code SpellHotbar.update} reads
 * {@code getMainHandStack()}, and a trinket spell book's spells are only folded in when that held
 * item's own container is marked {@code is_proxy}. That is the right model for a wand and the wrong
 * one for a god power — it means the power is locked behind carrying a particular item, and stops
 * existing the moment you pick up something else. Reading the selected <b>slot</b> instead keeps
 * the hotbar as what it already is, a row of nine things you switch between, and leaves the item in
 * that slot free to be whatever you like.</p>
 *
 * <p>The merge is here rather than in the mixin on purpose: the mixin should be the smallest
 * possible statement of <em>where</em> we interpose, and this is the <em>what</em>.</p>
 */
public final class ClientPowerSlots {

    private static final Map<Integer, Identifier> SLOTS = new HashMap<>();

    /**
     * The last container handed to Spell Engine, and the inputs it was built from.
     *
     * <p><b>Not an optimisation.</b> {@code SpellHotbar.update} runs every client tick and compares
     * what it built against what it had; handing it a fresh {@code SpellContainer} each time makes
     * every tick look like a change, so the hotbar is torn down and rebuilt continuously and a cast
     * never survives long enough to start — while the use key stays claimed, because the binding is
     * reapplied just as often. The symptom is precise and misleading: the icon says right-click, the
     * key is taken away from placing blocks, and pressing it does nothing.</p>
     */
    private static SpellContainer cached;
    private static SpellContainer cachedFrom;
    private static Identifier cachedSpell;

    private ClientPowerSlots() {}

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(PowerSync.POWER_SLOTS,
                (client, handler, buf, responseSender) -> {
                    // Decoded on the network thread; the buffer does not survive this callback.
                    int count = buf.readVarInt();
                    Map<Integer, Identifier> received = new HashMap<>();
                    for (int i = 0; i < count; i++) {
                        int slot = buf.readByte();
                        received.put(slot, buf.readIdentifier());
                    }

                    client.execute(() -> {
                        SLOTS.clear();
                        SLOTS.putAll(received);
                        invalidate();
                    });
                });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            SLOTS.clear();
            invalidate();
        });
    }

    /** The spell this hotbar slot casts, or null. */
    @Nullable
    public static Identifier spellFor(int slot) {
        return SLOTS.get(slot);
    }

    /** Whether this spell id belongs to one of our hotbar powers, rather than to a held item. */
    public static boolean isPowerSpell(Identifier spellId) {
        return spellId != null && SLOTS.containsValue(spellId);
    }

    /**
     * Whether this spell-hotbar <b>icon texture</b> belongs to one of our hotbar powers.
     *
     * <p>Takes the texture rather than the spell id because that is what the hotbar's view model
     * actually carries: it stores {@code SpellRender.iconTexture(spellId)}, i.e.
     * {@code namespace:textures/spell/path.png}, not {@code namespace:path}. Comparing spell ids
     * against it silently matches nothing — the first version of this did exactly that, applied
     * cleanly, and changed no icons.</p>
     *
     * <p>The expected texture is produced with Spell Engine's own {@code iconTexture} rather than
     * by assembling the string here, so a change to their naming cannot leave the two disagreeing.</p>
     */
    public static boolean isPowerSpellIcon(Identifier iconTexture) {
        if (iconTexture == null) return false;

        for (Identifier spellId : SLOTS.values()) {
            if (SpellRender.iconTexture(spellId).equals(iconTexture)) {
                return true;
            }
        }

        return false;
    }

    /**
     * Adds the selected slot's spell to whatever Spell Engine resolved from the held item.
     *
     * <p>Only ever acts on the local player. {@code getEquipped} is reached from the client's own
     * hotbar build, so that is already the only caller in practice — but the guard means a future
     * caller asking about somebody else cannot be answered with our player's powers.</p>
     *
     * <p>Unions rather than replaces, so a genuine spell weapon held in a power slot keeps its own
     * spells; a duplicate id is dropped because holding the item that grants a spell you already
     * have from the slot should not put it on the bar twice.</p>
     *
     * @return the container to use, or null to leave Spell Engine's answer alone
     */
    @Nullable
    public static SpellContainer merge(PlayerEntity player, @Nullable SpellContainer existing) {
        if (SLOTS.isEmpty()) return null;

        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || player != client.player) return null;

        Identifier slotSpell = spellFor(player.getInventory().selectedSlot);
        if (slotSpell == null) return null;

        // Same slot, same spell, same container underneath: hand back the very same object.
        if (cached != null && cachedFrom == existing && slotSpell.equals(cachedSpell)) {
            return cached;
        }

        String id = slotSpell.toString();

        List<String> ids = new ArrayList<>();
        if (existing != null && existing.spell_ids != null) {
            ids.addAll(existing.spell_ids);
        }
        if (!ids.contains(id)) {
            ids.add(id);
        }

        // is_proxy false: this is the final content, and re-running the book merge over it would
        // only re-add what the book already contributed through the slot.
        cached = new SpellContainer(
                existing != null && existing.content != null ? existing.content : SpellContainer.ContentType.MAGIC,
                false,
                existing != null ? existing.pool : null,
                Math.max(existing != null ? existing.max_spell_count : 0, ids.size()),
                ids);
        cachedFrom = existing;
        cachedSpell = slotSpell;
        return cached;
    }

    /** Drops the memoised container, so the next build starts clean. */
    private static void invalidate() {
        cached = null;
        cachedFrom = null;
        cachedSpell = null;
    }
}
