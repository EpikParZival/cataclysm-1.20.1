package parzival.cataclysm.character.build.trait.perfectionism;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.trait.Trait;

/** Perfectionism, a mental trait one is born with. Descriptive only. */
public final class PerfectionismTrait extends Trait {

    public static final PerfectionismTrait INSTANCE = new PerfectionismTrait();

    private PerfectionismTrait() {
        super(new Identifier(Cataclysm.MOD_ID, "trait/perfectionism"), Kind.MENTAL, Origin.BORN);
    }

    @Override
    public Text name() {
        return Text.literal("Perfectionism");
    }

    @Override
    public Text description() {
        return Text.literal("Can't settle for anything less than perfect");
    }
}
