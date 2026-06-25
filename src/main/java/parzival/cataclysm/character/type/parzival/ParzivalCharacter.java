package parzival.cataclysm.character.type.parzival;

import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.character.type.parzival.ability.Effects;
import parzival.cataclysm.character.type.parzival.ability.SwimmingDisablility;

public final class  ParzivalCharacter {
    public static final String BOOK_KEY = "parzival";

    private ParzivalCharacter() {
    }

    public static void register() {
    }

    public static void tick(ServerPlayerEntity player) {
        SwimmingDisablility.applyTo(player);
        Effects.applyTo(player);
    }

    public static void onUseEntity(ServerPlayerEntity player, Entity entity) {
    }
}