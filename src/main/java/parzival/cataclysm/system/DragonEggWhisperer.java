package parzival.cataclysm.system;

import dev.doctor4t.arsenal.cca.ArsenalComponents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.*;
import net.minecraft.entity.*;
import net.minecraft.entity.decoration.ItemFrameEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.inventory.EnderChestInventory;
import net.minecraft.entity.vehicle.ChestBoatEntity;
import net.minecraft.entity.vehicle.StorageMinecartEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import org.spongepowered.asm.logging.ILogger;
import parzival.cataclysm.index.CataclysmSounds;

import java.util.*;

public class DragonEggWhisperer {
    private static final WeakHashMap<MinecraftServer, Map<UUID, Integer>> exposureTimers = new WeakHashMap<>();
    private static final Random random = new Random();

    private static final int SCAN_RADIUS = 5;
    private static final int MIN_COOLDOWN = 200;
    private static final int MAX_COOLDOWN = 1000;

    // The Chosen One UUID - replace with your actual chosen player's UUID!
    private static final UUID CHOSEN_ONE_UUID = UUID.fromString("c37deccd-59ad-438a-9b97-7db2816b92ea");

    private static final List<String> ANGRY_VOICES = List.of(
            "§c§l⚡ You dare touch what isn't yours? ⚡",
            "§4§l☠ The egg rejects your presence! ☠",
            "§5§l✖ Your greed will be your end. ✖",
            "§c§l✦ I do not belong to you. ✦",
            "§4§l☣ Your soul trembles under my gaze. ☣",
            "§5§l☠ Begone, trespasser. ☠",
            "§c§l✖ You are not worthy. ✖",
            "§4§l☠ It watches. It hates. ☠",
            "§5§l⚡ Foolish mortal… ⚡",
            "§4§l✦ Your flesh will rot. ✦",
            "§c§l☣ You hear a whisper: Leave. ☣"
    );

    private static final List<String> WHISPERED_THOUGHTS = List.of(
            "§7§o… mine …",
            "§8§o… you are not the chosen …",
            "§7§o… it calls …",
            "§8§o… let go …",
            "§7§o… leave … now …",
            "§8§o… darkness stirs …",
            "§7§o… soon …",
            "§8§o… it watches …",
            "§7§o… stop …",
            "§8§o… not yours …"
    );

    private static final List<String> CHOSEN_ONE_WHISPERS = List.of(
            "§2§l✨ The egg recognizes you, chosen one... ✨",
            "§a§o… destiny awaits …",
            "§2§l⚡ Power flows through you… ⚡",
            "§a§o… embrace the gift …",
            "§2§l✨ You are worthy. ✨",
            "§a§o… light stirs within …",
            "§2§l⚡ The egg sings your name… ⚡",
            "§a§o… your time has come …"
    );

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(DragonEggWhisperer::onServerTick);
    }

    private static int getRandomCooldown() {
        return MIN_COOLDOWN + random.nextInt(MAX_COOLDOWN - MIN_COOLDOWN + 1);
    }

    private static void onServerTick(MinecraftServer server) {
        Map<UUID, Integer> worldTimer = exposureTimers.computeIfAbsent(server, s -> new HashMap<>());

        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            UUID id = player.getUuid();
            int cooldown = worldTimer.getOrDefault(id, getRandomCooldown());

            if (cooldown <= 0) {
                if (isNearAnyEgg(player)) {
                    if (random.nextInt(5) == 0) {
                        if (id.equals(CHOSEN_ONE_UUID)) {
                            applyRandomGoodEffect(player);
                            sendChosenOneWhisper(player);
                        } else {
                            applyRandomBadEffect(player);
                            sendRandomVoice(player);
                            sendRandomThought(player);
                        }
                        playWhisperSound(player);
                        worldTimer.put(id, getRandomCooldown());
                    } else {
                        worldTimer.put(id, 20);
                    }
                } else {
                    worldTimer.put(id, 0);
                }
            } else {
                worldTimer.put(id, cooldown - 1);
            }
        }
    }

    private static void applyRandomBadEffect(ServerPlayerEntity player) {
        List<StatusEffectInstance> badEffects = Registries.STATUS_EFFECT.stream()
                .filter(effect -> !effect.isBeneficial())
                .map(effect -> new StatusEffectInstance(effect,
                        (10 + random.nextInt(51)) * 20, // 10–60 seconds
                        random.nextInt(4))) // Amplifier 0–3
                .toList();

        if (!badEffects.isEmpty()) {
            StatusEffectInstance chosen = badEffects.get(random.nextInt(badEffects.size()));
            player.addStatusEffect(new StatusEffectInstance(chosen));
        }
    }

    private static void applyRandomGoodEffect(ServerPlayerEntity player) {
        List<StatusEffectInstance> goodEffects = Registries.STATUS_EFFECT.stream()
                .filter(effect -> !effect.isBeneficial())
                .map(effect -> new StatusEffectInstance(effect,
                        (10 + random.nextInt(51)) * 20, // 10–60 seconds
                        random.nextInt(2))) // Amplifier 0–1 (so it’s not OP)
                .toList();

        if (!goodEffects.isEmpty()) {
            StatusEffectInstance chosen = goodEffects.get(random.nextInt(goodEffects.size()));
            player.addStatusEffect(new StatusEffectInstance(chosen));
        }
    }

    private static void sendRandomVoice(ServerPlayerEntity player) {
        String voice = ANGRY_VOICES.get(random.nextInt(ANGRY_VOICES.size()));
        player.sendMessage(Text.literal(voice), false);
    }

    private static void sendRandomThought(ServerPlayerEntity player) {
        String thought = WHISPERED_THOUGHTS.get(random.nextInt(WHISPERED_THOUGHTS.size()));
        player.sendMessage(Text.literal(thought), false);
    }

    private static void sendChosenOneWhisper(ServerPlayerEntity player) {
        String whisper = CHOSEN_ONE_WHISPERS.get(random.nextInt(CHOSEN_ONE_WHISPERS.size()));
        player.sendMessage(Text.literal(whisper), false);
    }

    private static void playWhisperSound(ServerPlayerEntity player) {
        player.getWorld().playSound(null, player.getBlockPos(), CataclysmSounds.FOR_WHOM_INTRO, SoundCategory.PLAYERS, 1.6f, 0.4f + random.nextFloat() * 0.4f);
    }

    private static boolean isNearAnyEgg(ServerPlayerEntity player) {
        return playerHasEggAnywhere(player)
                || playerHasEggInBackSlot(player)
                || playerEnderChestHasEgg(player)
                || isNearbyDroppedEgg(player)
                || isNearbyDroppedContainerWithEgg(player)
                || isNearbyChestWithEgg(player)
                || isNearbyEnderChestWithEgg(player)
                || isNearbyItemFrameWithEgg(player)
                || isNearbyMinecartOrBoatWithEgg(player)
                || isNearbyShulkerBoxBlockWithEgg(player)
                || isNearbyPlacedDragonEgg(player)
                || isNearbyFurnaceWithEgg(player)
                || isNearbyEntityHoldingEgg(player);
    }


    private static boolean playerHasEggAnywhere(ServerPlayerEntity player) {
        return player.getInventory().main.stream().anyMatch(DragonEggWhisperer::containsDragonEgg)
                || containsDragonEgg(player.getOffHandStack());
    }

    private static boolean playerHasEggInBackSlot(ServerPlayerEntity player) {
        if (!ArsenalComponents.BACK_WEAPON_COMPONENT.isProvidedBy(player)) return false;
        ItemStack backStack = ArsenalComponents.BACK_WEAPON_COMPONENT.get(player).getBackWeapon();
        return containsDragonEgg(backStack);
    }

    private static boolean playerEnderChestHasEgg(ServerPlayerEntity player) {
        EnderChestInventory inventory = player.getEnderChestInventory();
        for (int i = 0; i < inventory.size(); i++) {
            if (containsDragonEgg(inventory.getStack(i))) return true;
        }
        return false;
    }

    private static boolean isNearbyDroppedEgg(ServerPlayerEntity player) {
        Box box = new Box(player.getBlockPos()).expand(SCAN_RADIUS);
        return !player.getWorld().getEntitiesByClass(ItemEntity.class, box,
                entity -> containsDragonEgg(entity.getStack())).isEmpty();
    }

    private static boolean isNearbyDroppedContainerWithEgg(ServerPlayerEntity player) {
        Box box = new Box(player.getBlockPos()).expand(SCAN_RADIUS);
        return !player.getWorld().getEntitiesByClass(ItemEntity.class, box,
                itemEntity -> containsDragonEgg(itemEntity.getStack()) && isContainerItem(itemEntity.getStack())).isEmpty();
    }

    private static boolean isNearbyChestWithEgg(ServerPlayerEntity player) {
        return isNearbyContainerWithEgg(player, false);
    }

    private static boolean isNearbyEnderChestWithEgg(ServerPlayerEntity player) {
        return isNearbyContainerWithEgg(player, true);
    }

    private static boolean isNearbyContainerWithEgg(ServerPlayerEntity player, boolean enderOnly) {
        BlockPos center = player.getBlockPos();
        Box box = new Box(center).expand(SCAN_RADIUS);

        for (BlockPos pos : BlockPos.iterate(
                BlockPos.ofFloored(box.minX, box.minY, box.minZ),
                BlockPos.ofFloored(box.maxX, box.maxY, box.maxZ))) {

            BlockEntity be = player.getWorld().getBlockEntity(pos);
            if (!(be instanceof LootableContainerBlockEntity container)) continue;

            boolean isEnder = be.getType() == BlockEntityType.ENDER_CHEST;
            if (enderOnly != isEnder) continue;

            for (int i = 0; i < container.size(); i++) {
                if (containsDragonEgg(container.getStack(i))) return true;
            }
        }
        return false;
    }

    private static boolean isNearbyItemFrameWithEgg(ServerPlayerEntity player) {
        Box box = new Box(player.getBlockPos()).expand(SCAN_RADIUS);
        return !player.getWorld().getEntitiesByClass(ItemFrameEntity.class, box,
                frame -> containsDragonEgg(frame.getHeldItemStack())).isEmpty();
    }

    private static boolean isNearbyMinecartOrBoatWithEgg(ServerPlayerEntity player) {
        Box box = new Box(player.getBlockPos()).expand(SCAN_RADIUS);

        boolean minecart = !player.getWorld().getEntitiesByClass(StorageMinecartEntity.class, box,
                cart -> cart.getInventory().stream().anyMatch(DragonEggWhisperer::containsDragonEgg)).isEmpty();

        boolean chestBoat = !player.getWorld().getEntitiesByClass(ChestBoatEntity.class, box,
                boat -> boat.getInventory().stream().anyMatch(DragonEggWhisperer::containsDragonEgg)).isEmpty();

        return minecart || chestBoat;
    }

    private static boolean isNearbyShulkerBoxBlockWithEgg(ServerPlayerEntity player) {
        BlockPos center = player.getBlockPos();
        Box box = new Box(center).expand(SCAN_RADIUS);

        for (BlockPos pos : BlockPos.iterate(
                BlockPos.ofFloored(box.minX, box.minY, box.minZ),
                BlockPos.ofFloored(box.maxX, box.maxY, box.maxZ))) {
            BlockEntity be = player.getWorld().getBlockEntity(pos);
            if (be instanceof ShulkerBoxBlockEntity shulker) {
                for (int i = 0; i < shulker.size(); i++) {
                    if (containsDragonEgg(shulker.getStack(i))) return true;
                }
            }
        }
        return false;
    }

    private static boolean isNearbyPlacedDragonEgg(ServerPlayerEntity player) {
        BlockPos center = player.getBlockPos();
        Box box = new Box(center).expand(SCAN_RADIUS);

        for (BlockPos pos : BlockPos.iterate(
                BlockPos.ofFloored(box.minX, box.minY, box.minZ),
                BlockPos.ofFloored(box.maxX, box.maxY, box.maxZ))) {
            if (player.getWorld().getBlockState(pos).isOf(Blocks.DRAGON_EGG)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isNearbyFurnaceWithEgg(ServerPlayerEntity player) {
        BlockPos center = player.getBlockPos();
        Box box = new Box(center).expand(SCAN_RADIUS);

        for (BlockPos pos : BlockPos.iterate(
                BlockPos.ofFloored(box.minX, box.minY, box.minZ),
                BlockPos.ofFloored(box.maxX, box.maxY, box.maxZ))) {
            BlockEntity be = player.getWorld().getBlockEntity(pos);
            if (be instanceof AbstractFurnaceBlockEntity furnace) {
                for (int i = 0; i < furnace.size(); i++) {
                    if (containsDragonEgg(furnace.getStack(i))) return true;
                }
            }
        }
        return false;
    }

    private static boolean isNearbyEntityHoldingEgg(ServerPlayerEntity player) {
        Box box = new Box(player.getBlockPos()).expand(SCAN_RADIUS);
        return !player.getWorld().getEntitiesByClass(LivingEntity.class, box,
                entity -> !entity.isSpectator() && (containsDragonEgg(entity.getMainHandStack()) || containsDragonEgg(entity.getOffHandStack()))
        ).isEmpty();
    }

    private static boolean containsDragonEgg(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (stack.getItem() == Items.DRAGON_EGG) return true;

        NbtCompound nbt = stack.getNbt();
        if (nbt == null) return false;

        if (nbt.contains("Items", 9)) {
            NbtList items = nbt.getList("Items", 10);
            for (int i = 0; i < items.size(); i++) {
                ItemStack nested = ItemStack.fromNbt(items.getCompound(i));
                if (containsDragonEgg(nested)) return true;
            }
        }

        if (nbt.contains("BlockEntityTag", 10)) {
            NbtCompound blockEntity = nbt.getCompound("BlockEntityTag");
            if (blockEntity.contains("Items", 9)) {
                NbtList items = blockEntity.getList("Items", 10);
                for (int i = 0; i < items.size(); i++) {
                    ItemStack nested = ItemStack.fromNbt(items.getCompound(i));
                    if (containsDragonEgg(nested)) return true;
                }
            }
        }

        return false;
    }

    private static boolean isContainerItem(ItemStack stack) {
        return stack.getItem() == Items.SHULKER_BOX
                || stack.getItem() == Items.BUNDLE
                || stack.getItem() == Items.ENDER_CHEST;
    }

    public static void resetTimer(ServerPlayerEntity player, MinecraftServer server) {
        exposureTimers.computeIfAbsent(server, s -> new HashMap<>()).put(player.getUuid(), 0);
    }
}
