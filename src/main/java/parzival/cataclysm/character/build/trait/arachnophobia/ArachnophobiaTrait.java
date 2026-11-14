package parzival.cataclysm.character.build.trait.arachnophobia;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.trait.Trait;

/** Arachnophobia, a mental trait. What it does is {@link SpiderWeakness}, which the characters that have it still switch on themselves. */
public final class ArachnophobiaTrait extends Trait {

    public static final ArachnophobiaTrait INSTANCE = new ArachnophobiaTrait();

    private ArachnophobiaTrait() {
        super(new Identifier(Cataclysm.MOD_ID, "trait/arachnophobia"), Kind.MENTAL, Origin.BORN);
    }

    @Override
    public Text name() {
        return Text.literal("Arachnophobia");
    }

    @Override
    public Text description() {
        return Text.literal("Scared of spiders: weakened and slowed near them, worse the more there are");
    }
}
