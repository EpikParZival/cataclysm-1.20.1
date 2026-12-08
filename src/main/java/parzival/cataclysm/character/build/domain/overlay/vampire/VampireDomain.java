package parzival.cataclysm.character.build.domain.overlay.vampire;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.domain.Domain;
import parzival.cataclysm.character.build.domain.Perk;

import java.util.List;

/**
 * The vampire, an overlay domain.
 *
 * <p>Its perks are done beside it: {@link Nyctophilia}, {@link UndeadAura}, {@link ThresholdCurse} (with the
 * threshold itself in {@code threshold/}) and {@link GrandVampireBlood}; the Photoderm Capsules, the belt trinket
 * against the sun, are in {@code item/}. Scott's character still switches them on itself, as before.</p>
 */
public final class VampireDomain extends Domain {

    public static final Perk NYCTOPHILIA = new Perk(
            new Identifier(Cataclysm.MOD_ID, "perk/nyctophilia"),
            Text.literal("Nyctophilia"),
            Text.literal("Strong at night, weak by day"),
            Perk.Kind.PHYSICAL);

    public static final Perk UNDEAD_AURA = new Perk(
            new Identifier(Cataclysm.MOD_ID, "perk/undead_aura"),
            Text.literal("Undead Aura"),
            Text.literal("Ignored by the undead unless one is attacked, and then only that one fights back"),
            Perk.Kind.PHYSICAL);

    public static final Perk THRESHOLD_CURSE = new Perk(
            new Identifier(Cataclysm.MOD_ID, "perk/threshold_curse"),
            Text.literal("Threshold Curse"),
            Text.literal("Can't cross a threshold, or enter the home behind it, uninvited"),
            Perk.Kind.PHYSICAL);

    public static final Perk GRAND_VAMPIRE_BLOOD = new Perk(
            new Identifier(Cataclysm.MOD_ID, "perk/grand_vampire_blood"),
            Text.literal("Grand Vampire Blood"),
            Text.literal("With Bewitchment: healing is free, and blood is a boost that runs out"),
            Perk.Kind.PHYSICAL);

    private static final List<Perk> PERKS = List.of(NYCTOPHILIA, UNDEAD_AURA, THRESHOLD_CURSE, GRAND_VAMPIRE_BLOOD);

    public static final VampireDomain INSTANCE = new VampireDomain();

    private VampireDomain() {
        super(new Identifier(Cataclysm.MOD_ID, "domain/vampire"), Layer.OVERLAY);
    }

    @Override
    public Text name() {
        return Text.literal("Vampire");
    }

    @Override
    public List<Perk> perks() {
        return PERKS;
    }
}
