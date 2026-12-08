package parzival.cataclysm.character.build.power.illagerrts;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.Power;

/**
 * The Illager RTS as a power of a character's build (2026-12-08: "move the illagers rts system into the build system
 * as a single power, technically its not really a power, but well just classify it as one"): commanding a raid, its
 * captains (the Beast Tamer, the Duskbinder, the Illusioner), the Royal Guards, ravager riding, the Pillager Plus
 * book and the Pillager aura. Everything it is made of is started by {@link IllagerRts}.
 *
 * <p>It has no hotbar powers: it is worked with its own keys and screen ({@code rts/}). Who may use it is still the
 * worn Illager book ({@link IllagerBook#isWearing}), as Rafiu made it, not the character alone.</p>
 */
public final class IllagerRtsPower extends Power {

    public static final IllagerRtsPower INSTANCE = new IllagerRtsPower();

    private IllagerRtsPower() {
        super(new Identifier(Cataclysm.MOD_ID, "power/illager_rts"));
    }

    @Override
    public Text name() {
        return Text.literal("Illager RTS");
    }
}
