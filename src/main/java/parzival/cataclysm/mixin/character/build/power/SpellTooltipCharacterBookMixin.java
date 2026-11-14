package parzival.cataclysm.mixin.character.build.power;

import java.util.List;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.spell_engine.client.gui.SpellTooltip;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.CharacterSpellBookAssigner;

/**
 * A character book does not advertise a spell list it will never have.
 *
 * <h2>What it was saying</h2>
 * <p>Spell Engine ends every spell book's tooltip with <b>"Spells:"</b> and, when the list is empty,
 * <b>"(Use Spell Binding Table to add spells)"</b>. That is correct for one of its own books, which
 * is a container you learn spells into. A character book is not that: its powers live on hotbar
 * slots, deliberately — see {@code ShapeshiftAbility.removeFromBook} for what putting them on the
 * book actually did — so the container is empty by design and always will be. The result was a book
 * that named the character's power in one breath and told the player to go and find a Spell Binding
 * Table in the next.</p>
 *
 * <p>So the whole section is dropped for our books, and left alone for everybody else's. Cancelled
 * at the head rather than filtered afterwards because the lines are Spell Engine's to word: matching
 * them by text would break the moment it rephrased them or somebody played in another language.</p>
 *
 * <p><b>If a character book is ever given real book spells</b>, this is what will hide them. The
 * check is the stamped book key, so the fix is to ask whether the container has anything in it
 * rather than to widen the test.</p>
 */
@Mixin(SpellTooltip.class)
public abstract class SpellTooltipCharacterBookMixin {

    @Inject(method = "addSpellLines", at = @At("HEAD"), cancellable = true)
    private static void cataclysm$leaveCharacterBooksAlone(ItemStack stack, TooltipContext context, List<Text> lines,
                                                           CallbackInfo ci) {
        if (CharacterSpellBookAssigner.bookKeyOf(stack) != null) {
            ci.cancel();
        }
    }
}
