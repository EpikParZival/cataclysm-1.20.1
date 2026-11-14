package parzival.cataclysm.character.build.skill.swimming;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.skill.Skill;

/**
 * Swimming. How well a character swims is given in their build: Parzival's is lacking ({@link SwimmingDisablility}),
 * Grand's exceptional ({@link SwiftSwimming}). Those two keep doing what they did, called by their characters as before;
 * this only names the skill.
 */
public final class SwimmingSkill extends Skill {

    public static final SwimmingSkill INSTANCE = new SwimmingSkill();

    private SwimmingSkill() {
        super(new Identifier(Cataclysm.MOD_ID, "skill/swimming"));
    }

    @Override
    public Text name() {
        return Text.literal("Swimming");
    }
}
