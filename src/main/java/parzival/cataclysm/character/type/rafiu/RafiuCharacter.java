package parzival.cataclysm.character.type.rafiu;

import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.character.type.rafiu.ability.PillagerAura;

public final class RafiuCharacter {
    public static final String BOOK_KEY = "rafiu";

    private RafiuCharacter() {
    }

    public static void register() {
        PillagerAura.register();
    }

    public static void tick(ServerPlayerEntity player) {
        PillagerAura.tick(player);
    }

    public static void onUseEntity(ServerPlayerEntity player, Entity entity) {
        PillagerAura.onUseEntity(player, entity);
    }
}