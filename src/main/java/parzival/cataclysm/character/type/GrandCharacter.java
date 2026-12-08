package parzival.cataclysm.character.type;

import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.character.CharacterSpellBookAssigner;
import parzival.cataclysm.character.build.domain.base.elf.ElfDomain;
import parzival.cataclysm.character.build.domain.base.human.HumanDomain;
import parzival.cataclysm.character.build.power.PowerSlots;
import parzival.cataclysm.character.build.power.godstrength.GodAbility;
import parzival.cataclysm.character.build.trait.cancer.CancerAttack;
import parzival.cataclysm.character.build.power.scorchedearth.ScorchedEarth;
import parzival.cataclysm.character.build.skill.swimming.SwiftSwimming;
import parzival.cataclysm.character.build.CharacterBuild;
import parzival.cataclysm.character.build.CharacterBuilds;
import parzival.cataclysm.character.build.domain.overlay.greekhero.GreekHeroDomain;
import parzival.cataclysm.character.build.domain.overlay.wargod.WarGodDomain;
import parzival.cataclysm.character.build.essence.Essence;
import parzival.cataclysm.character.build.lineage.Lineage;
import parzival.cataclysm.character.build.lineage.Standing;
import parzival.cataclysm.character.build.skill.Skill;
import parzival.cataclysm.character.build.skill.swimming.SwimmingSkill;
import parzival.cataclysm.character.build.trait.cancer.CancerTrait;
import parzival.cataclysm.character.build.power.scorchedearth.ScorchedEarthPower;

/**
 * Entry point for Grand: a hero with the War God's domain, not a god (canon, 2026-12-03).
 *
 * <p>Carries the shared {@link GodAbility} set (hidden Resistance I + Strength I,
 * half magic damage, kinetic death protection), swims far faster than normal
 * (see {@link SwiftSwimming}), and suffers random cancer attacks
 * (see {@link CancerAttack}).</p>
 */
public final class GrandCharacter {

    public static final String BOOK_KEY = "grand";

    private GrandCharacter() {
    }

    public static void register() {
        // On a hotbar slot, like Parzival's shapeshift. The spell id it declares is what puts the
        // icon and the cast bar on Spell Engine's hotbar; PowerSpellCasting fires it on release.
        PowerSlots.assign(BOOK_KEY, PowerSlots.LAST_SLOT, ScorchedEarth.INSTANCE);
        GodAbility.register(GrandCharacter::isOwner);
        CancerAttack.register();  // cancels cosmetic Wither's damage so deaths read as cancer

        // Spell Engine drives the trigger and the charge; this only listens for the
        // release. Nothing to tick — see the class javadoc.
        ScorchedEarth.register();

        // What he is built from (CharacterBuild). Their powers take these domains' style (Domain#style);
        // one of their own goes here too: .style(...) on top of it, .styleInstead(...) in place of it.
        // A hero with the War God's powers, not a god (2026-12-07): the War God's domain, which woke in him from the
        // essence in Mhór's old body, and the Greek hero's on top of it. No god strength: his strength and toughness
        // are the divine essence trained far past manifesting in that body; GodAbility still gives him the set for
        // now, until essence gives the body its toughness itself.
        CharacterBuilds.define(BOOK_KEY, CharacterBuild.builder()
                .base(HumanDomain.INSTANCE)
                .overlay(WarGodDomain.INSTANCE)
                .overlay(GreekHeroDomain.INSTANCE)
                .lineage(new Lineage(Lineage.Pantheon.GREEK, Lineage.Origin.TERRA,
                        "Mhór's father's family, far down the line, with a trace of Zeus's blood"))
                .standing(Standing.HERO)
                .essence(Essence.of(Essence.Kind.DIVINE, Essence.Level.FAR_PAST))
                .power(ScorchedEarthPower.INSTANCE)
                .skill(SwimmingSkill.INSTANCE, Skill.Proficiency.EXCEPTIONAL)
                .trait(CancerTrait.INSTANCE)
                .build());
    }

    public static void tick(ServerPlayerEntity player) {
        GodAbility.tick(player);
        SwiftSwimming.applyTo(player);
        CancerAttack.applyTo(player);

        // Writes the ultimate into the book's NBT if absent — see the method's javadoc for
        // why a spell_assignments file cannot do this. No-ops once the spell is present.
    }

    public static void onUseEntity(ServerPlayerEntity player, Entity entity) {
    }

    private static boolean isOwner(ServerPlayerEntity player) {
        return CharacterSpellBookAssigner.hasEquippedAssignedBook(player, BOOK_KEY);
    }
}
