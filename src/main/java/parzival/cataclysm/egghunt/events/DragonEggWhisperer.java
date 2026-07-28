package parzival.cataclysm.egghunt.events;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

public class DragonEggWhisperer {
    private static final WeakHashMap<MinecraftServer, Map<UUID, Integer>> exposureTimers = new WeakHashMap<>();
    private static final Random random = new Random();
    private static final Set<Identifier> BLACKLISTED_EFFECTS = new HashSet<>();

    private static final int CHECK_INTERVAL_TICKS = 20;
    private static final int SCAN_RADIUS = 25;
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

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(DragonEggWhisperer::onServerTick);
    }

    public static void loadBlacklist(Path configPath) {
        try {
            String jsonStr = Files.readString(configPath);
            JsonObject json = new Gson().fromJson(jsonStr, JsonObject.class);
            JsonArray arr = json.getAsJsonArray("blacklistedEffects");

            BLACKLISTED_EFFECTS.clear();
            for (int i = 0; i < arr.size(); i++) {
                String effectIdStr = arr.get(i).getAsString();
                Identifier effectId = Identifier.tryParse(effectIdStr);
                if (effectId != null) {
                    BLACKLISTED_EFFECTS.add(effectId);
                }
            }
        } catch (Exception e) {
            Cataclysm.LOGGER.error("[DragonEggWhisperer] Failed to load blacklist config from {}", configPath, e);
        }
    }

    public static void generateDefaultConfig(Path configPath) {
        if (Files.exists(configPath)) return;

        try {
            JsonObject root = new JsonObject();
            JsonArray blacklist = new JsonArray();

            blacklist.add("minecraft:instant_damage");
            blacklist.add("minecraft:glowing");
            blacklist.add("minecraft:wither");
            blacklist.add("cataclysm:cursed_phoenix");
            blacklist.add("arsenal:stun");
            blacklist.add("vinery:explosion");
            blacklist.add("brewery:explosion");
            blacklist.add("brewery:combustion");
            blacklist.add("incapacitated:crippled");
            blacklist.add("incapacitated:defeated");

            root.add("blacklistedEffects", blacklist);

            Files.createDirectories(configPath.getParent());
            Files.writeString(configPath, new Gson().toJson(root), StandardOpenOption.CREATE_NEW);

            Cataclysm.LOGGER.info("[DragonEggWhisperer] Default config created at {}", configPath);
        } catch (IOException e) {
            Cataclysm.LOGGER.error("[DragonEggWhisperer] Failed to write default config to {}", configPath, e);
        }
    }

    private static int getRandomCooldown() {
        return MIN_COOLDOWN + random.nextInt(MAX_COOLDOWN - MIN_COOLDOWN + 1);
    }

    private static void onServerTick(MinecraftServer server) {
        if (server.getTicks() % CHECK_INTERVAL_TICKS != 0) return;

        Map<UUID, Integer> worldTimer = exposureTimers.computeIfAbsent(server, ignored -> new HashMap<>());

        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            UUID id = player.getUuid();
            int cooldown = worldTimer.getOrDefault(id, 0);

            if (cooldown > 0) {
                worldTimer.put(id, Math.max(0, cooldown - CHECK_INTERVAL_TICKS));
                continue;
            }

            boolean nearEgg = DragonEggTracker.isPlayerNearKnownEgg(player, SCAN_RADIUS);

            if (!nearEgg) {
                worldTimer.put(id, CHECK_INTERVAL_TICKS);
                continue;
            }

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
                worldTimer.put(id, CHECK_INTERVAL_TICKS);
            }
        }
    }

    private static void applyRandomBadEffect(ServerPlayerEntity player) {
        List<StatusEffect> badEffects = Registries.STATUS_EFFECT.stream()
                .filter(effect -> !effect.isBeneficial())
                .filter(effect -> {
                    Identifier effectId = Registries.STATUS_EFFECT.getId(effect);
                    return effectId == null || !BLACKLISTED_EFFECTS.contains(effectId);
                })
                .toList();

        if (!badEffects.isEmpty()) {
            StatusEffect chosen = badEffects.get(random.nextInt(badEffects.size()));
            player.addStatusEffect(new StatusEffectInstance(chosen, (10 + random.nextInt(51)) * 20, random.nextInt(4)));
        }
    }

    private static void applyRandomGoodEffect(ServerPlayerEntity player) {
        List<StatusEffect> goodEffects = Registries.STATUS_EFFECT.stream()
                .filter(StatusEffect::isBeneficial)
                .filter(effect -> {
                    Identifier effectId = Registries.STATUS_EFFECT.getId(effect);
                    return effectId == null || !BLACKLISTED_EFFECTS.contains(effectId);
                })
                .toList();

        if (!goodEffects.isEmpty()) {
            StatusEffect chosen = goodEffects.get(random.nextInt(goodEffects.size()));
            player.addStatusEffect(new StatusEffectInstance(chosen, (10 + random.nextInt(51)) * 20, random.nextInt(2)));
        }
    }

    private static void sendChosenOneWhisper(ServerPlayerEntity player) {
        String whisper = CHOSEN_ONE_WHISPERS.get(random.nextInt(CHOSEN_ONE_WHISPERS.size()));
        player.sendMessage(Text.literal(whisper), false);
    }

    private static void playAllaySound(ServerPlayerEntity player) {
        float pitch = 0.8F + random.nextFloat() * 0.6F;
        player.getWorld().playSound(null, player.getBlockPos(), SoundEvents.ENTITY_ALLAY_AMBIENT_WITH_ITEM, SoundCategory.PLAYERS, 1.0F, pitch);
    }

    private static void playDragonSound(ServerPlayerEntity player) {
        SoundEvent[] dragonSounds = new SoundEvent[]{SoundEvents.ENTITY_WITHER_AMBIENT};
        SoundEvent sound = dragonSounds[random.nextInt(dragonSounds.length)];
        float pitch = 0.7F + random.nextFloat() * 0.25F;
        player.getWorld().playSound(null, player.getBlockPos(), sound, SoundCategory.PLAYERS, 0.8F, pitch);
    }

    public static void resetTimer(ServerPlayerEntity player, MinecraftServer server) {
        exposureTimers.computeIfAbsent(server, ignored -> new HashMap<>()).put(player.getUuid(), 0);
    }
}
