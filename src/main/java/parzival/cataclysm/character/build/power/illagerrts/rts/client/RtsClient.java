package parzival.cataclysm.character.build.power.illagerrts.rts.client;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.InputUtil;
import net.minecraft.nbt.*;
import net.minecraft.text.Text;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;
import parzival.cataclysm.character.build.power.illagerrts.ability.RavagerRiding;
import parzival.cataclysm.character.build.power.illagerrts.rts.*;

public final class RtsClient {
    public static NbtCompound snapshot=new NbtCompound();
    private static int mode; // 0 none, 1 construction, area modes use their network action.
    private static BuildingKind selected;
    private static BlockPos first;
    private static boolean waitForRelease;
    private RtsClient(){}
    public static void register(){
        KeyBinding key=KeyBindingHelper.registerKeyBinding(new KeyBinding("key.cataclysm.rts",InputUtil.Type.KEYSYM,GLFW.GLFW_KEY_P,"category.cataclysm.rts"));
        ClientPlayNetworking.registerGlobalReceiver(RtsNetwork.SNAPSHOT,(client,handler,buf,sender)->{
            NbtCompound data=buf.readNbt();client.execute(()->{if(data!=null){snapshot=data;if(client.currentScreen instanceof RtsScreen screen)screen.refresh();}});
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->{snapshot=new NbtCompound();cancel();});
        ClientTickEvents.END_CLIENT_TICK.register(client->{
            if (!RavagerRiding.isOwnerWithBook(client.player)) {
                cancel();
                snapshot = new NbtCompound();
                if (client.currentScreen instanceof RtsScreen) client.setScreen(null);
            }
            if(!client.options.attackKey.isPressed()&&!client.options.useKey.isPressed())waitForRelease=false;
            while(key.wasPressed()){
                if(client.player==null||!RavagerRiding.isOwnerWithBook(client.player)){tell("Equip your Arch-Illager character book to open the command table.");continue;}
                if(!ClientPlayNetworking.canSend(RtsNetwork.ACTION)){tell("The server does not support the Illager Command Table.");continue;}
                cancel();request();client.setScreen(new RtsScreen());
                uiSound(SoundEvents.ITEM_BOOK_PAGE_TURN,.78F,.45F);
            }
            if(mode!=0&&(client.player==null||client.currentScreen!=null))cancel();
        });
        WorldRenderEvents.AFTER_ENTITIES.register(context->{
            if(mode==0||context.consumers()==null)return;BlockPos target=target();if(target==null)return;
            Box box=box(target);var camera=context.camera().getPos();var matrices=context.matrixStack();
            matrices.push();matrices.translate(-camera.x,-camera.y,-camera.z);
            WorldRenderer.drawBox(matrices,context.consumers().getBuffer(RenderLayer.getLines()),box,0.3F,0.9F,0.65F,1.0F);matrices.pop();
        });
        HudRenderCallback.EVENT.register((context,tickDelta)->{
            if(mode==0)return;var client=MinecraftClient.getInstance();
            String area = mode == RtsNetwork.SELECT_DEFENSE ? "Defense area" : "Settlement area";
            String hint = mode == 1 ? "Place " + selected.title + " | Left click: confirm | Right click: cancel"
                    : area + " | Left click: " + (first == null ? "first" : "second") + " corner | Right click: cancel";
            context.drawCenteredTextWithShadow(client.textRenderer,hint,context.getScaledWindowWidth()/2,context.getScaledWindowHeight()-65,0xA6FFD2);
        });
    }
    public static void request(){send(0,null,null,null,0);}
    public static void send(int action,BlockPos a,BlockPos b,String id,int value){
        if(!ClientPlayNetworking.canSend(RtsNetwork.ACTION))return;var packet=PacketByteBufs.create();packet.writeByte(action);
        if(action==1){packet.writeVarInt(value);packet.writeBlockPos(a);}else if(action==RtsNetwork.SELECT_SETTLEMENT || action==RtsNetwork.SELECT_DEFENSE){packet.writeBlockPos(a);packet.writeBlockPos(b);}
        else if(action==3||action==4)packet.writeString(id,64);else if(action==5||action==6||action==RtsNetwork.SUMMON_ROYAL_GUARDS)packet.writeVarInt(value);
        ClientPlayNetworking.send(RtsNetwork.ACTION,packet);
    }
    public static NbtCompound template(BuildingKind kind){for(var e:snapshot.getList("Templates",NbtElement.COMPOUND_TYPE)){var t=(NbtCompound)e;if(t.getInt("Kind")==kind.ordinal())return t;}return new NbtCompound();}
    private static void uiSound(SoundEvent event,float pitch,float gain){
        MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.master(event,pitch,gain));
    }
    public static void build(BuildingKind kind){uiSound(SoundEvents.BLOCK_WOOD_PLACE,.78F,.36F);selected=kind;mode=1;first=null;waitForRelease=true;MinecraftClient.getInstance().setScreen(null);}
    public static void area(boolean defense){uiSound(SoundEvents.ITEM_SPYGLASS_USE,1.12F,.32F);mode=defense ? RtsNetwork.SELECT_DEFENSE : RtsNetwork.SELECT_SETTLEMENT;first=null;waitForRelease=true;MinecraftClient.getInstance().setScreen(null);}
    public static void cancel(){mode=0;first=null;}
    public static boolean selecting(){return mode!=0||waitForRelease;}
    public static boolean click(boolean left){
        if(waitForRelease)return true;
        if(mode==0)return false;
        waitForRelease=true;
        if(!left){uiSound(SoundEvents.ITEM_BOOK_PAGE_TURN,.62F,.26F);cancel();return true;}BlockPos pos=target();if(pos==null){tell("Look at ground within 64 blocks.");return true;}
        if(mode==1){send(1,pos,null,null,selected.ordinal());cancel();}
        else if(first==null){first=pos;uiSound(SoundEvents.BLOCK_NOTE_BLOCK_HAT.value(),1.42F,.40F);tell("First corner selected. Choose the opposite corner.");}
        else{send(mode,first,pos,null,0);cancel();}return true;
    }
    private static BlockPos target(){var client=MinecraftClient.getInstance();if(client.player==null)return null;var hit=client.player.raycast(64,1,false);
        if(hit.getType()!=HitResult.Type.BLOCK)return null;BlockPos pos=((BlockHitResult)hit).getBlockPos();return mode==1?pos.up():pos;}
    private static Box box(BlockPos target){
        if(mode==1){var t=template(selected);return new Box(target,target.add(t.getInt("Width"),t.getInt("Height"),t.getInt("Length")));}
        BlockPos a=first==null?target:first;
        return new Box(Math.min(a.getX(),target.getX()),Math.min(a.getY(),target.getY())+1,Math.min(a.getZ(),target.getZ()),
                Math.max(a.getX(),target.getX())+1,Math.max(a.getY(),target.getY())+2,Math.max(a.getZ(),target.getZ())+1);
    }
    public static void tell(String text){var player=MinecraftClient.getInstance().player;if(player!=null)player.sendMessage(Text.literal(text),true);}
    public static void importFile(BuildingKind kind){
        var client=MinecraftClient.getInstance();
        try(MemoryStack stack=MemoryStack.stackPush()){
            Path directory=client.runDirectory.toPath().resolve("schematics");Files.createDirectories(directory);
            var filters=stack.mallocPointer(1);filters.put(stack.UTF8("*.litematic")).flip();
            String file=TinyFileDialogs.tinyfd_openFileDialog("Import "+kind.title,directory.toString()+"/",filters,"Litematica schematic",false);
            if(file==null)return;Path path=Path.of(file);
            if(!file.toLowerCase(java.util.Locale.ROOT).endsWith(".litematic")||Files.size(path)>RtsTemplate.MAX_FILE_BYTES){tell("Select a .litematic file no larger than 2 MiB.");return;}
            byte[] data=Files.readAllBytes(path);
            // Validate locally too, so unsupported files give feedback before upload.
            RtsTemplate.importLitematic(data);
            for(int offset=0;offset<data.length;offset+=RtsNetwork.CHUNK){var packet=PacketByteBufs.create();packet.writeVarInt(kind.ordinal());packet.writeVarInt(data.length);packet.writeVarInt(offset);
                packet.writeByteArray(Arrays.copyOfRange(data,offset,Math.min(data.length,offset+RtsNetwork.CHUNK)));ClientPlayNetworking.send(RtsNetwork.UPLOAD,packet);}
            tell("Uploading schematic...");
        }catch(Exception ex){tell("Import failed: "+(ex.getMessage()==null?"Invalid schematic.":ex.getMessage()));}
    }
}
