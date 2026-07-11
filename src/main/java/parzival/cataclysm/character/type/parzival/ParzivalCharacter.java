package parzival.cataclysm.character.type.parzival;

import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.character.CharacterSpellBookAssigner;
import parzival.cataclysm.character.ability.KineticDeathProtection;
import parzival.cataclysm.character.type.parzival.ability.Effects;
import parzival.cataclysm.character.type.parzival.ability.MagicDamageReduction;
import parzival.cataclysm.character.type.parzival.ability.SwimmingDisablility;

public final class  ParzivalCharacter {
    public static final String BOOK_KEY = "parzival";

    private ParzivalCharacter() {
    }

    public static void register() {
        MagicDamageReduction.register(ParzivalCharacter::isOwner);
        KineticDeathProtection.register(ParzivalCharacter::isOwner);
    }

    public static void tick(ServerPlayerEntity player) {
        SwimmingDisablility.applyTo(player);
        Effects.applyTo(player);
    }

    public static void onUseEntity(ServerPlayerEntity player, Entity entity) {
    }

    private static boolean isOwner(ServerPlayerEntity player) {
        return CharacterSpellBookAssigner.hasEquippedAssignedBook(player, BOOK_KEY);
    }
}