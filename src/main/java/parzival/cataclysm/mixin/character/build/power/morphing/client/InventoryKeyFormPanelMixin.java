package parzival.cataclysm.mixin.character.build.power.morphing.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import parzival.cataclysm.character.build.power.morphing.block.BlockFormPanelScreenHandler;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import parzival.cataclysm.character.build.power.morphing.MorphHolder;
import parzival.cataclysm.character.build.power.morphing.MorphState;

/**
 * The inventory key opens the block's panel beside the inventory while the player is a crafting
 * table or a furnace ({@code BlockFormPanelScreenHandler}).
 *
 * <p>The vanilla inventory opens on the client alone, with nothing asked of the server, and the
 * panel's slots are the server's. So the key asks the server for the panel screen instead, and that
 * screen is the inventory, panel and all. Only where the key is read: nothing else that opens an
 * inventory screen is touched.</p>
 */
@Mixin(MinecraftClient.class)
public abstract class InventoryKeyFormPanelMixin {

    @WrapOperation(method = "handleInputEvents",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/MinecraftClient;setScreen(Lnet/minecraft/client/gui/screen/Screen;)V"))
    private void cataclysm$openFormPanel(MinecraftClient client, Screen screen, Operation<Void> original) {
        if (screen instanceof InventoryScreen && client.player instanceof MorphHolder holder) {
            MorphState worn = holder.cataclysm$getMorph();
            if (worn != null && worn.kind() == MorphState.Kind.BLOCK && BlockFormPanelScreenHandler.hasPanel(worn.blockState())
                    && ClientPlayNetworking.canSend(BlockFormPanelScreenHandler.OPEN)) {
                ClientPlayNetworking.send(BlockFormPanelScreenHandler.OPEN, PacketByteBufs.empty());
                return;
            }
        }
        original.call(client, screen);
    }
}
