package parzival.cataclysm.character.ability;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.spell_engine.internals.casting.SpellCasterEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.spell_engine.api.spell.SpellContainer;
import net.spell_engine.internals.SpellContainerHelper;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.CharacterSpellBookAssigner;
import parzival.cataclysm.character.power.CharacterPower;
import parzival.cataclysm.character.power.PowerNetworking;
import parzival.cataclysm.morph.MorphHolder;
import parzival.cataclysm.morph.MorphManager;
import parzival.cataclysm.morph.MorphPlayerRoster;
import parzival.cataclysm.morph.MorphState;

/**
 * Shapeshifting, as a god power on a hotbar slot.
 *
 * <p>Parzival, the god of mischief, and Kjenta, the goddess of chaos, carry it; each one's changes
 * are drawn as their own transformation (mischief and chaos, {@code MorphSwayConfig}). This is the
 * adapter that puts the morph system in a player's hands instead of an operator's console. It is deliberately <b>thin</b>: everything
 * below it is {@code parzival.cataclysm.morph}'s public surface, and nothing here reaches past it.
 * If this class ever needs something the morph package doesn't expose, the fix is to widen that
 * package's API — not to read its internals from here.</p>
 *
 * <h2>The two actions</h2>
 * <table>
 *   <tr><th>Trigger</th><th>Does</th></tr>
 *   <tr><td>Primary power key ({@code X})</td><td>Wears the chosen form, or takes it off if already worn</td></tr>
 *   <tr><td>Secondary power key ({@code Z})</td><td>Opens the form picker</td></tr>
 * </table>
 *
 * <p>The spell {@code cataclysm:shapeshift} exists to put an icon, a cooldown sweep and a key hint
 * on Spell Engine's hotbar — reached through the selected <em>slot</em> rather than through the book
 * (see {@link #removeFromBook}) — but it is <b>not</b> what fires the power. Both keys arrive through our own packet, and the cast's sound and cooldown are
 * reproduced here; see {@link #announce} and {@code PowerKeybindHandler} for why the hotbar cannot
 * do the firing itself. Choosing a form is deliberately not a cast either: it is opening a menu,
 * and giving it the same weight would mean a cooldown on making up your mind.</p>
 *
 * <p><b>Toggling matters more than it sounds.</b> The whole payload of a morph is the second
 * somebody spends deciding whether to run, which means the moment you stop being a creeper is part
 * of the trick — one that detonates and leaves Parzival standing in the smoke is the punchline. A
 * trigger you can only ever fire one way makes that an errand through a menu.</p>
 *
 * <p>A form's own abilities are not on this power's keys. They belong to the <em>form</em>, not to
 * the power that granted it, and since the rework a form simply is the mob (it burns, flies, breathes
 * water) rather than a mob with a button on it.</p>
 */
public final class ShapeshiftAbility implements CharacterPower {

    /** One instance; it holds no per-player state, which all lives in {@link ShapeshiftSelection}. */
    public static final ShapeshiftAbility INSTANCE = new ShapeshiftAbility();

    public static final Identifier SPELL_ID = Cataclysm.id("shapeshift");

    /** Names the menu the secondary key opens, for {@code PowerNetworking.POWER_MENU}. */
    public static final Identifier FORM_PICKER = Cataclysm.id("form_picker");

    /** The form selector's container on the spell hotbar. See {@link #secondaryIcon}. */
    public static final Identifier FORM_SELECTOR_ICON = Cataclysm.id("textures/spell/form_selector.png");

    private ShapeshiftAbility() {}

    @Override
    public Text name() {
        return Text.translatable("power.cataclysm.shapeshift");
    }

    /** Casting {@code cataclysm:shapeshift} is what fires {@link #onPrimary}. */
    @Override
    public Identifier spellId() {
        return SPELL_ID;
    }

    /** Picking a form gets its own container next to wearing one, on the secondary key. */
    @Override
    public Identifier secondaryIcon() {
        return FORM_SELECTOR_ICON;
    }

    /** Wear the chosen form, or take it off. */
    @Override
    public void onPrimary(ServerPlayerEntity player) {
        onPrimary(player, 0);
    }

    @Override
    public void onPrimary(ServerPlayerEntity player, int heldTicks) {
        // Somebody Kjenta holds wears what she chose until she lets go.
        if (parzival.cataclysm.character.type.kjenta.ability.ChaosMorph.isHeld(player)) {
            tell(player, Text.translatable("message.cataclysm.chaos_morph.held").formatted(Formatting.LIGHT_PURPLE));
            return;
        }

        // Enforced, not merely drawn. Setting a cooldown that nothing checks gives a sweeping icon
        // over a power that still fires every time the key is tapped — which is worse than no
        // cooldown, because it looks like a rule and behaves like none.
        if (player instanceof SpellCasterEntity caster
                && caster.getCooldownManager().isCoolingDown(SPELL_ID)) {
            return;
        }

        // A transformation already under way owns the next second; letting the key start a second
        // one would leave two dissolves racing and the loser's form applied last.
        if (((MorphHolder) player).cataclysm$getTransition().isRunning()) {
            return;
        }

        MorphState selected = ShapeshiftSelection.get(player.getUuid());
        MorphState current = MorphManager.get(player);

        // Wearing something, with nothing new chosen: change back. "Nothing new" means the picker
        // still shows what you already are — the selection is not cleared when it is worn, so that
        // choosing a form and then using the key twice is not two trips through your own body.
        //
        // Choosing a different form while wearing one goes straight there instead. The transformation
        // has always been able to draw two forms at once — that is what the crossfade is — so this is
        // a rule about which form is asked for, not new machinery.
        if (current.isActive() && (!selected.isActive() || isWornAlready(player, selected, current))) {
            MorphManager.beginTransition(player, MorphState.NONE, heldTicks);
            PUT_ON.remove(player.getUuid());
            announce(player);
            return;
        }

        if (!selected.isActive()) {
            tell(player, Text.translatable("message.cataclysm.shapeshift.no_selection").formatted(Formatting.GRAY));
            return;
        }

        // Refuses a form that doesn't fit where they're standing rather than granting suffocation
        // immunity, so the refusal has to be reported or the cast reads as broken. Checked before
        // the transformation starts, so nothing has to be unwound.
        if (!MorphManager.beginTransition(player, selected, heldTicks)) {
            tell(player, Text.translatable("message.cataclysm.shapeshift.no_room", selected.displayName())
                    .formatted(Formatting.RED));
            return;
        }

        PUT_ON.put(player.getUuid(), selected);
        announce(player);
    }

    /**
     * The choice each player's current form was put on from.
     *
     * <p>A worn block does not stay equal to the choice it came from: setting it down turns it,
     * sneak opens or lights it, redstone powers it. Compared with the choice, a dust form that had
     * been set down no longer matched, so the key "changed" into the chosen dust instead of back to
     * the wearer. What the key asks is whether anything new has been chosen since, and this is the
     * record of that. Kept in memory only; after a restart a block is matched by its block.</p>
     */
    private static final java.util.Map<java.util.UUID, MorphState> PUT_ON = new java.util.HashMap<>();

    /** Whether {@code selected} is what the wearer already has on, however it has changed since. */
    private static boolean isWornAlready(ServerPlayerEntity player, MorphState selected, MorphState current) {
        if (selected.equals(current)) return true;
        MorphState putOn = PUT_ON.get(player.getUuid());
        // Only while the record is still about this form: one put on by a command since is not.
        if (putOn != null && sameBlockAs(putOn, current)) return putOn.equals(selected);
        return sameBlockAs(selected, current);
    }

    /** Two block forms of the same block, or of blocks one item places (a sign and a wall sign). */
    private static boolean sameBlockAs(MorphState a, MorphState b) {
        if (a.kind() != MorphState.Kind.BLOCK || b.kind() != MorphState.Kind.BLOCK) return a.equals(b);
        net.minecraft.block.Block first = a.blockState().getBlock();
        net.minecraft.block.Block second = b.blockState().getBlock();
        return first == second || (first.asItem() != net.minecraft.item.Items.AIR && first.asItem() == second.asItem());
    }

    /**
     * The sound and the cooldown that a Spell Engine cast would have provided.
     *
     * <p>The power is fired by our own keybind rather than by Spell Engine's hotbar — see
     * {@code PowerKeybindHandler} for why — so none of a cast's trimmings come for free. These two
     * are worth reproducing: the sound is the tell that sells a transformation to everyone nearby,
     * and the cooldown is what stops the form being flickered on and off faster than anyone can
     * react to it. Set through Spell Engine's own cooldown manager rather than a private timer, so
     * the icon on the spell hotbar sweeps exactly as it would have.</p>
     */
    private static void announce(ServerPlayerEntity player) {
        player.getWorld().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ENTITY_ILLUSIONER_MIRROR_MOVE, SoundCategory.PLAYERS, 1.0F, 1.0F);

        if (player instanceof SpellCasterEntity caster) {
            caster.getCooldownManager().set(SPELL_ID, COOLDOWN_TICKS);
        }
    }

    /** Matches {@code cooldown_duration} in {@code spells/shapeshift.json}. */
    private static final int COOLDOWN_TICKS = 20 * 2;

    /**
     * Opens the picker, sending the current selection with it so the menu shows what is already
     * chosen without having to ask a second time.
     */
    @Override
    public void onSecondary(ServerPlayerEntity player) {
        MorphState selected = ShapeshiftSelection.get(player.getUuid());

        // The roster rides along with the menu rather than being asked for afterwards: the picker
        // cannot draw its Players tab without it, and a second round trip would mean the tab is
        // briefly empty every time it opens.
        List<MorphPlayerRoster.Entry> roster = player.getServer() == null
                ? List.of()
                : MorphPlayerRoster.knownPlayers(player.getServer());

        // The characters ride along as well, and are listed before the accounts: a character is how the
        // account behind it is offered, so the roster leaves that account out rather than offering the
        // same person twice under two names.
        //
        // All but the one this player is: that is the face they already wear, and wearing your own is the
        // disguise that fools nobody. Their *other* characters stay — somebody who holds two is two
        // people here, and turning into the other one is the whole point of keeping a look for each.
        java.util.UUID own = parzival.cataclysm.character.CharacterFaces.activeFace(player.getUuid())
                .map(com.mojang.authlib.GameProfile::getId)
                .orElse(null);

        List<parzival.cataclysm.character.CharacterFaces.Listing> characters =
                parzival.cataclysm.character.CharacterFaces.listing().stream()
                        .filter(character -> !character.face().equals(own))
                        .toList();

        PowerNetworking.openMenu(player, FORM_PICKER, buf -> {
            selected.write(buf);
            MorphPlayerRoster.write(buf, roster);
            buf.writeVarInt(characters.size());
            characters.forEach(character -> character.write(buf));
        });
    }

    /**
     * Strips the spell back out of the book, if an older build put it there.
     *
     * <h2>Why it must not be on the book</h2>
     * <p>An earlier version wrote {@code cataclysm:shapeshift} into the book's NBT container, copying
     * {@code ScorchedEarth.ensureGrantedOnBook}. That was cargo-culted rather than reasoned: Scorched
     * Earth needs it because its trigger <em>is</em> a Spell Engine cast from a held sword, and this
     * one's is a hotbar slot. The icon here comes from {@code SpellContainerSlotPowerMixin} injecting
     * the selected slot's spell, which never consults the book at all.</p>
     *
     * <p>And putting it on the book actively broke things. The sword {@code spell_assignments} that
     * exist for Scorched Earth are {@code is_proxy}, and a proxy container <b>unions the equipped
     * book's spell list</b> — so drawing any diamond or netherite sword put the shapeshift icon on
     * the spell hotbar, on any slot, advertising a power that slot could not fire.</p>
     *
     * <p>Transitional, like {@code BlockMorphHandler.onJoin}'s {@code NoGravity} clear: books stamped
     * by that earlier build still carry the id in their NBT, and nothing else would ever take it out.
     * Delete once no book predates the change.</p>
     */
    public static void removeFromBook(ServerPlayerEntity player) {
        ItemStack book = CharacterSpellBookAssigner.getEquippedSpellBookStack(player).orElse(null);
        if (book == null || book.isEmpty()) return;

        SpellContainer container = SpellContainerHelper.containerFromItemStack(book);
        if (container == null || container.spell_ids == null) return;

        List<String> ids = new ArrayList<>(container.spell_ids);
        if (!ids.remove(SPELL_ID.toString())) return;

        SpellContainerHelper.addContainerToItemStack(
                new SpellContainer(container.content, container.is_proxy, container.pool,
                        container.max_spell_count, ids),
                book);
        CharacterSpellBookAssigner.markSpellBookSlotDirty(player);

        Cataclysm.LOGGER.info("[Shapeshift] removed the stale book grant from {}'s book",
                player.getName().getString());
    }

    /** Action bar rather than chat: this is feedback on a keypress, not a conversation. */
    private static void tell(ServerPlayerEntity player, Text message) {
        player.sendMessage(message, true);
    }
}
