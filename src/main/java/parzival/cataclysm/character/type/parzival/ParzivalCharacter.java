package parzival.cataclysm.character.type.parzival;

import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.character.CharacterSpellBookAssigner;
import parzival.cataclysm.character.ability.GodAbility;
import parzival.cataclysm.character.type.parzival.ability.SwimmingDisablility;

public final class  ParzivalCharacter {
    public static final String BOOK_KEY = "parzival";

    private ParzivalCharacter() {
    }

    public static void register() {
        GodAbility.register(ParzivalCharacter::isOwner);
    }

    public static void tick(ServerPlayerEntity player) {
        GodAbility.tick(player);
        SwimmingDisablility.applyTo(player);
    }

    public static void onUseEntity(ServerPlayerEntity player, Entity entity) {
    }

    private static boolean isOwner(ServerPlayerEntity player) {
        return CharacterSpellBookAssigner.hasEquippedAssignedBook(player, BOOK_KEY);
    }
}