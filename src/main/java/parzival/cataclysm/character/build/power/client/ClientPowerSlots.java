package parzival.cataclysm.character.build.power.client;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.MinecraftClient;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.util.Identifier;
import net.spell_engine.client.util.SpellRender;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.CharacterPower;
import parzival.cataclysm.character.build.power.PowerSlots;
import parzival.cataclysm.character.build.power.PowerSpellSource;
import parzival.cataclysm.character.build.power.PowerSync;

/**
 * The client's copy of "which of my hotbar slots casts what", for Spell Engine's spell bar.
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
 * <p>Since Spell Engine 1.10 the server says what can be cast, and the client only predicts it until
 * the server's word arrives: this copy is what that prediction reads ({@link PowerSpellSource#clientSpell}),
 * so the bar changes the moment the slot does. The server's own answer comes from {@code PowerSlots}.</p>
 */
public final class ClientPowerSlots {

    private static final Map<Integer, Identifier> SLOTS = new HashMap<>();

    /*
     * Derived from SLOTS when it arrives, not per frame: the hotbar asks about every texture it
     * draws, several times a frame, and the answers only change when the server says so.
     */
    /** The icon texture of every power spell on this player's bar. */
    private static final Set<Identifier> POWER_ICONS = new HashSet<>();
    /** This player's power colour, {@code 0xRRGGBB}, or {@link PowerSlots#NO_COLOUR}. */
    private static int colour = PowerSlots.NO_COLOUR;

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
                    int receivedColour = buf.readInt();

                    client.execute(() -> {
                        SLOTS.clear();
                        SLOTS.putAll(received);
                        colour = receivedColour;
                        rebuildIcons();
                    });
                });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            SLOTS.clear();
            colour = PowerSlots.NO_COLOUR;
            rebuildIcons();
        });

        // What the local player's selected slot casts, for Spell Engine's prediction; nobody else's.
        PowerSpellSource.clientSpell = player -> player == MinecraftClient.getInstance().player
                ? spellFor(player.getInventory().selectedSlot) : null;

        // The coloured icons are copies of the files; a resource reload may have replaced a file,
        // so the copies go and are rebuilt from the new one on the next draw.
        ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES).registerReloadListener(
                new SimpleSynchronousResourceReloadListener() {
                    @Override
                    public Identifier getFabricId() {
                        return Cataclysm.id("power_icon_colours");
                    }

                    @Override
                    public void reload(ResourceManager manager) {
                        PowerIconColour.clear();
                    }
                });
    }

    private static void rebuildIcons() {
        POWER_ICONS.clear();
        for (Identifier spellId : SLOTS.values()) POWER_ICONS.add(SpellRender.iconTexture(spellId));
    }

    /**
     * The colour to draw this texture in, or {@link PowerSlots#NO_COLOUR} to leave it alone.
     *
     * <p>Only this player's power icons are ever tinted. The hotbar's own
     * frames and any held weapon's spells go through the same draw call and must come out
     * untouched.</p>
     */
    public static int tintFor(Identifier texture) {
        if (colour == PowerSlots.NO_COLOUR || texture == null) return PowerSlots.NO_COLOUR;
        return POWER_ICONS.contains(texture) ? colour : PowerSlots.NO_COLOUR;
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
        return iconTexture != null && POWER_ICONS.contains(iconTexture);
    }
}
