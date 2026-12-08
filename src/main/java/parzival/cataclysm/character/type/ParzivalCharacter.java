package parzival.cataclysm.character.type;

import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.character.CharacterSpellBookAssigner;
import parzival.cataclysm.character.build.power.godstrength.GodAbility;
import parzival.cataclysm.character.build.power.morphing.ShapeshiftAbility;
import parzival.cataclysm.character.build.power.PowerSlots;
import parzival.cataclysm.character.build.skill.swimming.SwimmingDisablility;
import parzival.cataclysm.character.build.CharacterBuild;
import parzival.cataclysm.character.build.CharacterBuilds;
import parzival.cataclysm.character.build.domain.overlay.mischiefgod.MischiefGodDomain;
import parzival.cataclysm.character.build.domain.base.wolf.WolfDomain;
import parzival.cataclysm.character.build.power.conjuration.ConjurationPower;
import parzival.cataclysm.character.build.power.godstrength.GodStrengthPower;
import parzival.cataclysm.character.build.power.hexing.HexingPower;
import parzival.cataclysm.character.build.power.illusion.IllusionPower;
import parzival.cataclysm.character.build.power.invisibility.InvisibilityPower;
import parzival.cataclysm.character.build.power.morphing.MorphingPower;
import parzival.cataclysm.character.build.power.pocketspace.PocketSpacePower;
import parzival.cataclysm.character.build.power.sorcery.SorceryPower;
import parzival.cataclysm.character.build.power.telekinesis.TelekinesisPower;
import parzival.cataclysm.character.build.power.teleportation.TeleportationPower;
import parzival.cataclysm.character.build.power.theft.TheftPower;
import parzival.cataclysm.character.build.skill.Skill;
import parzival.cataclysm.character.build.skill.swimming.SwimmingSkill;
import parzival.cataclysm.character.build.trait.perfectionism.PerfectionismTrait;

public final class  ParzivalCharacter {
    public static final String BOOK_KEY = "parzival";

    private ParzivalCharacter() {
    }

    public static void register() {
        GodAbility.register(ParzivalCharacter::isOwner);

        // The god of mischief shapeshifts (and Kjenta, with chaos for a transformation). On the last
        // hotbar slot: the two power keys there pick a form and wear it, and the slot stays usable for
        // whatever item is sitting in it. His changes are drawn as mischief: the Mischief God's style
        // (MischiefGodDomain#style).
        PowerSlots.assign(BOOK_KEY, PowerSlots.LAST_SLOT, ShapeshiftAbility.INSTANCE);
        // Sorcery on the first slot: bolts, the beam, the parry and the bubble. See Sorcery.
        PowerSlots.assign(BOOK_KEY, 0, parzival.cataclysm.character.build.power.sorcery.Sorcery.INSTANCE);
        // Telekinesis on the second, beside it and on its chain (2026-10-22). See Telekinesis.
        PowerSlots.assign(BOOK_KEY, 1, parzival.cataclysm.character.build.power.telekinesis.Telekinesis.INSTANCE);
        // Mischief is green: the emerald his arm glowed when the lime was put through the charged creeper's
        // swirl, which he liked better than the lime (2026-10-19), so everything of his went that way.
        PowerSlots.colour(BOOK_KEY, 0x62EB69);

        // What he is built from (CharacterBuild). Their powers take these domains' style (Domain#style);
        // one of their own goes here too: .style(...) on top of it, .styleInstead(...) in place of it.
        CharacterBuilds.define(BOOK_KEY, CharacterBuild.builder()
                .base(WolfDomain.INSTANCE)
                .overlay(MischiefGodDomain.INSTANCE)
                .lineage(new parzival.cataclysm.character.build.lineage.Lineage(
                        parzival.cataclysm.character.build.lineage.Lineage.Pantheon.NORSE,
                        parzival.cataclysm.character.build.lineage.Lineage.Origin.TERRA, "Loki's line"))
                .standing(parzival.cataclysm.character.build.lineage.Standing.GOD)
                .essence(parzival.cataclysm.character.build.essence.Essence.of(
                        parzival.cataclysm.character.build.essence.Essence.Kind.DIVINE,
                        parzival.cataclysm.character.build.essence.Essence.Level.MANIFESTED))
                .power(GodStrengthPower.INSTANCE)
                .power(SorceryPower.INSTANCE)
                .power(TelekinesisPower.INSTANCE)
                .power(MorphingPower.INSTANCE)
                .power(IllusionPower.INSTANCE)
                .power(InvisibilityPower.INSTANCE)
                .power(TeleportationPower.INSTANCE)
                .power(TheftPower.INSTANCE)
                .power(HexingPower.INSTANCE)
                .power(ConjurationPower.INSTANCE)
                .power(PocketSpacePower.INSTANCE)
                .skill(SwimmingSkill.INSTANCE, Skill.Proficiency.LACKING)
                .trait(PerfectionismTrait.INSTANCE)
                .build());
    }

    public static void tick(ServerPlayerEntity player) {
        GodAbility.tick(player);
        SwimmingDisablility.applyTo(player);
        // Takes the spell back off the book if an older build wrote it there — leaving it on made
        // any proxy-assigned sword advertise the power. No-ops once clean.
        ShapeshiftAbility.removeFromBook(player);
    }

    public static void onUseEntity(ServerPlayerEntity player, Entity entity) {
    }

    private static boolean isOwner(ServerPlayerEntity player) {
        return CharacterSpellBookAssigner.hasEquippedAssignedBook(player, BOOK_KEY);
    }
}