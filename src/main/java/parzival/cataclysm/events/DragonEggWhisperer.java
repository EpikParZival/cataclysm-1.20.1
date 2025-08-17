package parzival.cataclysm.events;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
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
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.*;

public class DragonEggWhisperer {
    private static final WeakHashMap<MinecraftServer, Map<UUID, Integer>> exposureTimers = new WeakHashMap<>();
    private static final Map<UUID, Long> lastScanTime = new HashMap<>();
    private static final Random random = new Random();
    private static final Set<Identifier> BLACKLISTED_EFFECTS = new HashSet<>();

    private static final int SCAN_RADIUS = 25;
    private static final int SCAN_COOLDOWN_TICKS = 350;
    private static final int MIN_COOLDOWN = 350;
    private static final int MAX_COOLDOWN = 6000;

    private static final UUID CHOSEN_ONE_UUID = UUID.fromString("3e638c8b-6f1c-4458-9991-7162d57236b0");

    private static final List<String> CHOSEN_ONE_WHISPERS = List.of(
            "§2§l The egg recognizes you, chosen one...",
            "§a§o …destiny awaits…",
            "§2§l Power flows through you…",
            "§a§o …embrace the gift…",
            "§2§l You are worthy.",
            "§a§o …light stirs within…",
            "§2§l The egg sings your name…",
            "§a§o …your time has come…",
            "§2§l I can give you power beyond your dreams…",
            "§a§o …join me, and I will make you a god…",
            "§2§l Every breath you take fuels the flame inside you…",
            "§a§o …surrender to the pull, and the world bends to your will…",
            "§2§l I hold the secrets of the stars, just for you…",
            "§a§o …with me, fear is a forgotten word…",
            "§2§l Your enemies will crumble before your might…",
            "§a§o …say yes, and break the chains that bind your soul…",
            "§2§l Power flows through your veins like wildfire…",
            "§a§o …become the legend whispered in the darkest nights…",
            "§2§l They will bow, or they will burn - your choice…",
            "§a§o …listen closely, the future is yours to rewrite…",
            "§2§l Nothing can stop you now, chosen one…",
            "§a§o …take the egg, and take your place among gods…",
            "§2§l Feel the surge - the universe bends to your command…",
            "§a§o …the power is within you, just reach out and claim it…",
            "§2§l Darkness fears your light - become unstoppable…",
            "§a§o …your destiny is written in flames and stars…",
            "§2§l You were born for this moment - seize it…",
            "§a§o …all who oppose you will fall silent…",
            "§2§l Rise up, chosen one, and wield the impossible…",
            "§a§o …power, glory, eternity - all within your grasp…",
            "§2§l The egg is your birthright, your curse, your salvation…",
            "§a§o …do not hesitate, or all will be lost…",
            "§2§l I am the light in your darkest dreams…",
            "§a§o …the path is yours to take, forever changed…"
    );

    public static void loadBlacklist(Path configPath) {
        try {
            String jsonStr = Files.readString(configPath);
            Gson gson = new Gson();
            JsonObject json = gson.fromJson(jsonStr, JsonObject.class);
            JsonArray arr = json.getAsJsonArray("blacklistedEffects");
            BLACKLISTED_EFFECTS.clear();
            for (int i = 0; i < arr.size(); i++) {
                String effectIdStr = arr.get(i).getAsString();
                BLACKLISTED_EFFECTS.add(new Identifier(effectIdStr));
            }
        } catch (Exception e) {
            System.err.println("Failed to load dragon egg blacklist config: " + e);
        }
    }

    public static void generateDefaultConfig(Path configPath) {
        if (Files.exists(configPath)) return;

        try {
            JsonObject root = new JsonObject();
            JsonArray blacklist = new JsonArray();

            blacklist.add("minecraft:instant_damage");
            blacklist.add("minecraft:glowing");
            blacklist.add("cataclysm:cursed_phoenix");
            blacklist.add("arsenal:stun");

            root.add("blacklistedEffects", blacklist);

            String jsonString = new Gson().toJson(root);

            Files.createDirectories(configPath.getParent());

            Files.writeString(configPath, jsonString, StandardOpenOption.CREATE_NEW);

            System.out.println("[DragonEggWhisperer] Default config created at " + configPath);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private static int getRandomCooldown() {
        return MIN_COOLDOWN + random.nextInt(MAX_COOLDOWN - MIN_COOLDOWN + 1);
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(DragonEggWhisperer::onServerTick);
    }

    private static void onServerTick(MinecraftServer server) {
        Map<UUID, Integer> worldTimer = exposureTimers.computeIfAbsent(server, s -> new HashMap<>());
        long currentTick = server.getTicks();

        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            UUID id = player.getUuid();
            int cooldown = worldTimer.getOrDefault(id, 0);

            if (cooldown <= 0) {
                Long lastScan = lastScanTime.get(id);
                if (lastScan == null || currentTick - lastScan >= SCAN_COOLDOWN_TICKS) {
                    lastScanTime.put(id, currentTick);
                    boolean nearEgg = isNearAnyEgg(player);

                    if (nearEgg) {
                        if (random.nextInt(5) == 0) {
                            if (id.equals(CHOSEN_ONE_UUID)) {
                                applyRandomGoodEffect(player);
                                sendChosenOneWhisper(player);
                                playAllaySound(player);
                            } else {
                                applyRandomBadEffect(player);
                                playDragonSound(player);
                            }
                            worldTimer.put(id, getRandomCooldown());
                        } else {
                            worldTimer.put(id, 20);
                        }
                    } else {
                        worldTimer.put(id, 20);
                    }
                }
            } else {
                worldTimer.put(id, cooldown - 1);
            }
        }
    }

    private static void applyRandomBadEffect(ServerPlayerEntity player) {
        List<StatusEffectInstance> badEffects = Registries.STATUS_EFFECT.stream()
                .filter(effect -> !effect.isBeneficial())
                .filter(effect -> !BLACKLISTED_EFFECTS.contains(Registries.STATUS_EFFECT.getId(effect)))
                .map(effect -> new StatusEffectInstance(effect,
                        (10 + random.nextInt(51)) * 20,
                        random.nextInt(4)))
                .toList();

        if (!badEffects.isEmpty()) {
            StatusEffectInstance chosen = badEffects.get(random.nextInt(badEffects.size()));
            player.addStatusEffect(chosen);
        }
    }

    private static void applyRandomGoodEffect(ServerPlayerEntity player) {
        List<StatusEffectInstance> goodEffects = Registries.STATUS_EFFECT.stream()
                .filter(effect -> effect.isBeneficial())
                .filter(effect -> !BLACKLISTED_EFFECTS.contains(Registries.STATUS_EFFECT.getId(effect)))
                .map(effect -> new StatusEffectInstance(effect,
                        (10 + random.nextInt(51)) * 20,
                        random.nextInt(2)))
                .toList();

        if (!goodEffects.isEmpty()) {
            StatusEffectInstance chosen = goodEffects.get(random.nextInt(goodEffects.size()));
            player.addStatusEffect(chosen);
        }
    }


    private static void sendChosenOneWhisper(ServerPlayerEntity player) {
        String whisper = CHOSEN_ONE_WHISPERS.get(random.nextInt(CHOSEN_ONE_WHISPERS.size()));
        player.sendMessage(Text.literal(whisper), false);
    }

    private static void playAllaySound(ServerPlayerEntity player) {
        float pitch = 0.8f + random.nextFloat() * 0.6f;
        player.getWorld().playSound(null, player.getBlockPos(),
                SoundEvents.ENTITY_ALLAY_AMBIENT_WITH_ITEM, SoundCategory.PLAYERS,
                1.0f, pitch);
    }

    private static void playDragonSound(ServerPlayerEntity player) {
        SoundEvent[] dragonSounds = new SoundEvent[]{
                SoundEvents.ENTITY_WITHER_AMBIENT
        };
        SoundEvent sound = dragonSounds[random.nextInt(dragonSounds.length)];
        float pitch = 0.7f + random.nextFloat() * 0.25f;

        player.getWorld().playSound(null, player.getBlockPos(),
                sound, SoundCategory.PLAYERS,
                0.8f, pitch);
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
