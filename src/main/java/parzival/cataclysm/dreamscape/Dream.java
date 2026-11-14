package parzival.cataclysm.dreamscape;

import dev.emi.trinkets.api.TrinketInventory;
import dev.emi.trinkets.api.TrinketsApi;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.character.CharacterSpellBookAssigner;
import parzival.cataclysm.character.build.power.morphing.MorphManager;
import parzival.cataclysm.character.build.power.morphing.MorphState;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * A dream in progress: which scene, where the dreamer will wake, and everything that was theirs before
 * it — inventory, trinkets, experience, effects, health, hunger, game mode and form.
 *
 * <p><b>It lives on the player and is saved in their own player file</b>
 * ({@code ServerPlayerEntityDreamMixin}). That is the whole of the protection against losing anything:
 * the emptied inventory and what was taken out of it are always written together, by the same save, so
 * no crash can keep one without the other. Whatever ends a dream — waking, dying, logging out, a server
 * stopping, being teleported away — finds this on the player and puts it back.</p>
 */
public final class Dream {

    static final String NBT_KEY = "CataclysmDream";

    final String scene;
    final RegistryKey<World> returnWorld;
    final Vec3d returnPos;
    final float returnYaw;
    final float returnPitch;
    /** Overworld time when it began, which keeps counting through a restart. */
    final long startedAt;
    private final NbtCompound kept;

    private Dream(String scene, RegistryKey<World> returnWorld, Vec3d returnPos, float returnYaw, float returnPitch,
                  long startedAt, NbtCompound kept) {
        this.scene = scene;
        this.returnWorld = returnWorld;
        this.returnPos = returnPos;
        this.returnYaw = returnYaw;
        this.returnPitch = returnPitch;
        this.startedAt = startedAt;
        this.kept = kept;
    }

    /** Takes a reading of the player as they are. Changes nothing. */
    static Dream of(ServerPlayerEntity player, DreamScene scene) {
        NbtCompound kept = new NbtCompound();
        kept.put("Inventory", player.getInventory().writeNbt(new NbtList()));
        kept.put("Trinkets", writeTrinkets(player));

        NbtList effects = new NbtList();
        for (StatusEffectInstance effect : player.getStatusEffects()) effects.add(effect.writeNbt(new NbtCompound()));
        kept.put("Effects", effects);

        kept.putFloat("Health", player.getHealth());
        NbtCompound hunger = new NbtCompound();
        player.getHungerManager().writeNbt(hunger);
        kept.put("Hunger", hunger);
        kept.putInt("XpLevel", player.experienceLevel);
        kept.putFloat("XpProgress", player.experienceProgress);
        kept.putInt("XpTotal", player.totalExperience);
        kept.putInt("GameMode", player.interactionManager.getGameMode().getId());

        MorphState form = MorphManager.get(player.getUuid());
        if (form.isActive()) kept.put("Morph", form.toNbt());

        return new Dream(scene.id(), player.getWorld().getRegistryKey(), player.getPos(), player.getYaw(),
                player.getPitch(), player.getServer().getOverworld().getTime(), kept);
    }

    /** Leaves the dreamer with nothing of theirs: no items, no effects, no form, no experience. */
    void strip(ServerPlayerEntity player) {
        player.getInventory().clear();
        clearTrinkets(player);
        player.clearStatusEffects();
        if (MorphManager.get(player.getUuid()).isActive()) MorphManager.clear(player);
        setExperience(player, 0, 0.0F, 0);
        player.setHealth(player.getMaxHealth());
        player.getHungerManager().setFoodLevel(20);
        player.getHungerManager().setSaturationLevel(5.0F);
        player.setFireTicks(0);
        player.setFrozenTicks(0);
        player.setAir(player.getMaxAir());
        player.fallDistance = 0.0F;
        player.changeGameMode(GameMode.ADVENTURE);
        player.playerScreenHandler.sendContentUpdates();
    }

    /** Whatever the dream gave is gone, and everything taken is back. */
    void restore(ServerPlayerEntity player) {
        player.getInventory().clear();
        clearTrinkets(player);
        player.clearStatusEffects();

        player.getInventory().readNbt(kept.getList("Inventory", NbtElement.COMPOUND_TYPE));
        restoreTrinkets(player, kept.getList("Trinkets", NbtElement.COMPOUND_TYPE));

        NbtList effects = kept.getList("Effects", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < effects.size(); i++) {
            StatusEffectInstance effect = StatusEffectInstance.fromNbt(effects.getCompound(i));
            if (effect != null) player.addStatusEffect(effect);
        }

        player.getHungerManager().readNbt(kept.getCompound("Hunger"));
        setExperience(player, kept.getInt("XpLevel"), kept.getFloat("XpProgress"), kept.getInt("XpTotal"));
        player.setFireTicks(0);
        player.setFrozenTicks(0);
        player.setAir(player.getMaxAir());
        player.fallDistance = 0.0F;
        GameMode mode = GameMode.byId(kept.getInt("GameMode"));
        player.changeGameMode(mode);

        if (kept.contains("Morph", NbtElement.COMPOUND_TYPE)) {
            MorphState form = MorphState.fromNbt(kept.getCompound("Morph"));
            if (form.isActive()) MorphManager.apply(player, form);
        }

        // Last, once everything that adds hearts is back on; Dreamscape sets it again a tick later, when
        // the trinkets' modifiers have landed.
        player.setHealth(Math.max(1.0F, kept.getFloat("Health")));
        player.playerScreenHandler.sendContentUpdates();
    }

    float keptHealth() {
        return Math.max(1.0F, kept.getFloat("Health"));
    }

    private static void setExperience(ServerPlayerEntity player, int level, float progress, int total) {
        player.experienceLevel = level;
        player.experienceProgress = progress;
        player.totalExperience = total;
        // Marks the bar for a resend; the fields alone would not be noticed if the total came out the same.
        player.setExperienceLevel(level);
    }

    // -------------------------------------------------------------------------
    // Trinkets — the character's spell book among them, so through the book's own unlock
    // -------------------------------------------------------------------------

    private static NbtList writeTrinkets(ServerPlayerEntity player) {
        NbtList list = new NbtList();
        TrinketsApi.getTrinketComponent(player).ifPresent(component -> {
            for (Map.Entry<String, Map<String, TrinketInventory>> group : component.getInventory().entrySet()) {
                for (Map.Entry<String, TrinketInventory> slot : group.getValue().entrySet()) {
                    TrinketInventory inventory = slot.getValue();
                    for (int i = 0; i < inventory.size(); i++) {
                        ItemStack stack = inventory.getStack(i);
                        if (stack.isEmpty()) continue;
                        NbtCompound entry = new NbtCompound();
                        entry.putString("Group", group.getKey());
                        entry.putString("Slot", slot.getKey());
                        entry.putInt("Index", i);
                        entry.put("Item", stack.writeNbt(new NbtCompound()));
                        list.add(entry);
                    }
                }
            }
        });
        return list;
    }

    private static void clearTrinkets(ServerPlayerEntity player) {
        CharacterSpellBookAssigner.runInternalBookMutation(() -> TrinketsApi.getTrinketComponent(player).ifPresent(component -> {
            for (Map<String, TrinketInventory> group : component.getInventory().values()) {
                for (TrinketInventory inventory : group.values()) {
                    for (int i = 0; i < inventory.size(); i++) {
                        if (!inventory.getStack(i).isEmpty()) inventory.setStack(i, ItemStack.EMPTY);
                    }
                    inventory.markDirty();
                }
            }
        }));
    }

    /** Each back in its own slot; one whose slot is gone or taken goes to the inventory, or the floor. */
    private static void restoreTrinkets(ServerPlayerEntity player, NbtList list) {
        List<ItemStack> homeless = new ArrayList<>();
        CharacterSpellBookAssigner.runInternalBookMutation(() -> {
            Map<String, Map<String, TrinketInventory>> slots = TrinketsApi.getTrinketComponent(player)
                    .map(component -> component.getInventory())
                    .orElse(Map.of());
            for (int i = 0; i < list.size(); i++) {
                NbtCompound entry = list.getCompound(i);
                ItemStack stack = ItemStack.fromNbt(entry.getCompound("Item"));
                if (stack.isEmpty()) continue;
                Map<String, TrinketInventory> group = slots.get(entry.getString("Group"));
                TrinketInventory inventory = group == null ? null : group.get(entry.getString("Slot"));
                int index = entry.getInt("Index");
                if (inventory != null && index < inventory.size() && inventory.getStack(index).isEmpty()) {
                    inventory.setStack(index, stack);
                    inventory.markDirty();
                } else {
                    homeless.add(stack);
                }
            }
        });
        for (ItemStack stack : homeless) {
            if (!player.getInventory().insertStack(stack)) player.dropItem(stack, false);
        }
    }

    // -------------------------------------------------------------------------

    NbtCompound toNbt() {
        NbtCompound nbt = new NbtCompound();
        nbt.putString("Scene", scene);
        nbt.putString("ReturnWorld", returnWorld.getValue().toString());
        nbt.putDouble("ReturnX", returnPos.x);
        nbt.putDouble("ReturnY", returnPos.y);
        nbt.putDouble("ReturnZ", returnPos.z);
        nbt.putFloat("ReturnYaw", returnYaw);
        nbt.putFloat("ReturnPitch", returnPitch);
        nbt.putLong("StartedAt", startedAt);
        nbt.put("Kept", kept);
        return nbt;
    }

    @Nullable
    static Dream fromNbt(NbtCompound nbt) {
        Identifier world = Identifier.tryParse(nbt.getString("ReturnWorld"));
        if (world == null || !nbt.contains("Kept", NbtElement.COMPOUND_TYPE)) return null;
        return new Dream(nbt.getString("Scene"), RegistryKey.of(RegistryKeys.WORLD, world),
                new Vec3d(nbt.getDouble("ReturnX"), nbt.getDouble("ReturnY"), nbt.getDouble("ReturnZ")),
                nbt.getFloat("ReturnYaw"), nbt.getFloat("ReturnPitch"), nbt.getLong("StartedAt"),
                nbt.getCompound("Kept"));
    }
}
