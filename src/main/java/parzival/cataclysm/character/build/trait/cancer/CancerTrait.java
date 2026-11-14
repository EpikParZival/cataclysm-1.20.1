package parzival.cataclysm.character.build.trait.cancer;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.trait.Trait;

/**
 * Cancer, a physical trait acquired later (Grand's). Descriptive only: the coughing fits are {@link CancerAttack},
 * which {@code GrandCharacter} still registers and ticks itself.
 */
public final class CancerTrait extends Trait {

    public static final CancerTrait INSTANCE = new CancerTrait();

    private CancerTrait() {
        super(new Identifier(Cataclysm.MOD_ID, "trait/cancer"), Kind.PHYSICAL, Origin.ACQUIRED);
    }

    @Override
    public Text name() {
        return Text.literal("Cancer");
    }

    @Override
    public Text description() {
        return Text.literal("Has cancer, which brings on sudden coughing fits");
    }
}
