package parzival.cataclysm.character.build.trait.tanker;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.trait.Trait;

/** Tanker, a physical trait acquired from an experiment gone wrong. What it does is {@link Tanker}, which the characters that have it still switch on themselves. */
public final class TankerTrait extends Trait {

    public static final TankerTrait INSTANCE = new TankerTrait();

    private TankerTrait() {
        super(new Identifier(Cataclysm.MOD_ID, "trait/tanker"), Kind.PHYSICAL, Origin.ACQUIRED);
    }

    @Override
    public Text name() {
        return Text.literal("Tanker");
    }

    @Override
    public Text description() {
        return Text.literal("Built like a tank since an experiment went wrong: tougher, but slower");
    }
}
