package parzival.cataclysm.commands;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import parzival.cataclysm.components.RoleplayComponent;
import parzival.cataclysm.index.CataclysmComponents;

public class RoleplayCommands {
    public static void register(CommandDispatcher<ServerCommandSource> dispatcher) {

        // /ic
        dispatcher.register(CommandManager.literal("ic")
                .executes(ctx -> {
                    ServerPlayerEntity player = ctx.getSource().getPlayer();
                    assert player != null;
                    RoleplayComponent comp = CataclysmComponents.ROLEPLAY.get(player);
                    comp.setInCharacter(true);
                    player.sendMessage(Text.literal("§aYou are now in-character."), false);
                    return 1;
                })
        );

        // /ooc
        dispatcher.register(CommandManager.literal("ooc")
                .executes(ctx -> {
                    ServerPlayerEntity player = ctx.getSource().getPlayer();
                    assert player != null;
                    RoleplayComponent comp = CataclysmComponents.ROLEPLAY.get(player);
                    comp.setInCharacter(false);
                    player.sendMessage(Text.literal("§cYou are now out-of-character."), false);
                    return 1;
                })
        );
    }
}
