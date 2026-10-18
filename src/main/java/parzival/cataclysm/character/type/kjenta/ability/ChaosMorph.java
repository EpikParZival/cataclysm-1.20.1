package parzival.cataclysm.character.type.kjenta.ability;

import com.mojang.authlib.GameProfile;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.spell_engine.internals.casting.SpellCasterEntity;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.CharacterFaces;
import parzival.cataclysm.character.CharacterSelectionManager;
import parzival.cataclysm.character.ability.GodAbility;
import parzival.cataclysm.character.ability.ShapeshiftAbility;
import parzival.cataclysm.character.ability.ShapeshiftSelection;
import parzival.cataclysm.character.power.CharacterPower;
import parzival.cataclysm.character.power.PowerNetworking;
import parzival.cataclysm.character.power.PowerSlots;
import parzival.cataclysm.morph.MorphHolder;
import parzival.cataclysm.morph.MorphManager;
import parzival.cataclysm.morph.MorphPlayerRoster;
import parzival.cataclysm.morph.MorphState;
import parzival.cataclysm.morph.config.MorphSwayConfig;

/**
 * Kjenta's second morph power: she changes <em>other</em> players.
 *
 * <ul>
 *   <li><b>Primary, looking at a player:</b> they become a form at random from the ones she has
 *       chosen, and stay it until she lets go; again on somebody she holds rolls again. With nothing
 *       chosen, it brings them back into themselves and lets them go. Within {@value #REACH} blocks,
 *       not through walls.</li>
 *   <li><b>Sneak and primary:</b> a glitching shockwave from her, {@value #WAVE_RADIUS} blocks across
 *       in every direction; everybody it reaches becomes a form at random of their own, the ones she
 *       already holds re-rolled; with nothing chosen, everybody it reaches is brought back into
 *       themselves. Drawn by {@code ChaosWaveEffect} on every client nearby.</li>
 *   <li><b>Secondary:</b> the picker, in its choosing mode: any mix of mobs (each variant chosen on
 *       its own), blocks and players, kept here per Kjenta and saved with the world. Deselecting all
 *       of it is how she lets people go.</li>
 * </ul>
 *
 * <p>Somebody held cannot change themselves back: Shapeshift refuses while {@link #isHeld}. Only she
 * lets go (with nothing chosen), or an operator clears the form; being thrown out of a block form clears it too, and a
 * hold whose form is gone is dropped. A form survives death, so a hold does as well. Players only,
 * and never a god ({@link GodAbility#isGod}). Her changes, and her victims', are drawn as her own
 * transformation (chaos, by the look config's character map).</p>
 */
public final class ChaosMorph implements CharacterPower {

    public static final ChaosMorph INSTANCE = new ChaosMorph();

    public static final Identifier SPELL_ID = Cataclysm.id("chaos_morph");
    /** S2C: open the picker in its choosing mode. */
    public static final Identifier PICKER = Cataclysm.id("chaos_picker");
    /**
     * C2S: what she chose, sent when the picker closes. In parts, because a few thousand blocks are
     * far more than one packet from a client may carry: each part is {@code first, forms, players,
     * last}, and the parts are kept here until the last one arrives.
     */
    public static final Identifier CHOOSE = Cataclysm.id("chaos_choose");
    /** S2C: a shockwave went off; draw it. */
    public static final Identifier WAVE = Cataclysm.id("chaos_wave");

    /** How far she can reach somebody she is looking at, in blocks. */
    private static final double REACH = 48.0D;
    /** How far the shockwave reaches, in blocks. */
    public static final float WAVE_RADIUS = 10.0F;

    private static final int COOLDOWN_TICKS = 20;
    private static final int WAVE_COOLDOWN_TICKS = 20 * 8;
    /** More than every mob, variant and block there is, so a "select all" is never cut short. */
    private static final int MAX_CHOICES = 8192;
    /** Forms tried before giving up on somebody when the ones drawn do not fit where they stand. */
    private static final int PICK_ATTEMPTS = 8;

    private static final String DATA_FILE = "cataclysm/chaos_morph.dat";
    private static final int SAVE_DEBOUNCE_TICKS = 20 * 10;

    /** What each Kjenta has chosen to turn people into. */
    private static final Map<UUID, List<MorphState>> CHOICES = new HashMap<>();
    /** Who is held, and by whom: victim to holder. */
    private static final Map<UUID, UUID> HELD = new HashMap<>();
    /** Parts of a choice still arriving, per Kjenta. */
    private static final Map<UUID, List<MorphState>> ARRIVING_FORMS = new HashMap<>();
    private static final Map<UUID, List<MorphPlayerRoster.Entry>> ARRIVING_PLAYERS = new HashMap<>();
    private static boolean dirty;
    private static long nextSaveTick;

    private ChaosMorph() {
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(ChaosMorph::load);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            save(server);
            CHOICES.clear();
            HELD.clear();
            dirty = false;
        });
        ServerTickEvents.END_SERVER_TICK.register(ChaosMorph::tick);

        ServerPlayNetworking.registerGlobalReceiver(CHOOSE, (server, player, handler, buf, sender) -> {
            // Read here in full: the buffer does not outlive this callback.
            boolean first = buf.readBoolean();
            int forms = Math.min(buf.readVarInt(), MAX_CHOICES);
            List<MorphState> chosen = new ArrayList<>(forms);
            for (int i = 0; i < forms; i++) chosen.add(MorphState.read(buf));
            int players = Math.min(buf.readVarInt(), MAX_CHOICES);
            List<MorphPlayerRoster.Entry> named = new ArrayList<>(players);
            for (int i = 0; i < players; i++) named.add(MorphPlayerRoster.Entry.read(buf));
            boolean last = buf.readBoolean();

            server.execute(() -> {
                UUID id = player.getUuid();
                if (first) {
                    ARRIVING_FORMS.put(id, new ArrayList<>());
                    ARRIVING_PLAYERS.put(id, new ArrayList<>());
                }
                List<MorphState> allForms = ARRIVING_FORMS.get(id);
                List<MorphPlayerRoster.Entry> allPlayers = ARRIVING_PLAYERS.get(id);
                if (allForms == null || allPlayers == null) return;
                if (allForms.size() + chosen.size() <= MAX_CHOICES) allForms.addAll(chosen);
                if (allPlayers.size() + named.size() <= MAX_CHOICES) allPlayers.addAll(named);
                if (last) {
                    ARRIVING_FORMS.remove(id);
                    ARRIVING_PLAYERS.remove(id);
                    choose(player, allForms, allPlayers);
                }
            });
        });
    }

    // -------------------------------------------------------------------------
    // The power
    // -------------------------------------------------------------------------

    @Override
    public Text name() {
        return Text.translatable("power.cataclysm.chaos_morph");
    }

    @Override
    public Identifier spellId() {
        return SPELL_ID;
    }

    @Override
    public Identifier secondaryIcon() {
        return ShapeshiftAbility.FORM_SELECTOR_ICON;
    }

    @Override
    public void onPrimary(ServerPlayerEntity caster) {
        if (caster instanceof SpellCasterEntity spells && spells.getCooldownManager().isCoolingDown(SPELL_ID)) {
            return;
        }

        if (caster.isSneaking()) {
            wave(caster);
            return;
        }

        ServerPlayerEntity target = lookedAt(caster);
        if (target == null) {
            tell(caster, Text.translatable("message.cataclysm.chaos_morph.no_target").formatted(Formatting.GRAY));
            return;
        }

        if (GodAbility.isGod(target)) {
            tell(caster, Text.translatable("message.cataclysm.chaos_morph.immune", target.getDisplayName())
                    .formatted(Formatting.GRAY));
            return;
        }


        int result = transform(caster, target);
        if (result == NO_ROOM) {
            tell(caster, Text.translatable("message.cataclysm.chaos_morph.no_room", target.getDisplayName())
                    .formatted(Formatting.RED));
            return;
        }
        if (result == CHANGED) sound(caster.getServerWorld(), target.getPos(), false);
        cooldown(caster, COOLDOWN_TICKS);
    }

    @Override
    public void onSecondary(ServerPlayerEntity caster) {
        List<MorphState> chosen = choicesOf(caster);
        List<MorphPlayerRoster.Entry> roster = caster.getServer() == null
                ? List.of()
                : MorphPlayerRoster.knownPlayers(caster.getServer());
        // As Shapeshift lists them: the characters, all of them here, since turning somebody else into
        // her own face is a perfectly good joke.
        List<CharacterFaces.Listing> characters = CharacterFaces.listing();

        PowerNetworking.openMenu(caster, PICKER, buf -> {
            buf.writeVarInt(chosen.size());
            chosen.forEach(form -> form.write(buf));
            MorphPlayerRoster.write(buf, roster);
            buf.writeVarInt(characters.size());
            characters.forEach(character -> character.write(buf));
        });
    }

    // -------------------------------------------------------------------------
    // Changing people
    // -------------------------------------------------------------------------

    /** Whether somebody's form is being held by a Kjenta, so they cannot change it themselves. */
    public static boolean isHeld(ServerPlayerEntity player) {
        return HELD.containsKey(player.getUuid());
    }

    /**
     * The player {@code caster} is looking at within reach, or null. Blocks in the way stop the look,
     * so nobody is changed through a wall.
     */
    @Nullable
    private static ServerPlayerEntity lookedAt(ServerPlayerEntity caster) {
        Vec3d eyes = caster.getEyePos();
        Vec3d look = caster.getRotationVec(1.0F);
        double reach = REACH;

        HitResult block = caster.raycast(REACH, 1.0F, false);
        if (block.getType() != HitResult.Type.MISS) {
            reach = Math.min(reach, block.getPos().distanceTo(eyes));
        }

        Vec3d end = eyes.add(look.multiply(reach));
        Box sweep = caster.getBoundingBox().stretch(look.multiply(reach)).expand(1.0D);
        EntityHitResult hit = ProjectileUtil.raycast(caster, eyes, end, sweep,
                entity -> entity instanceof ServerPlayerEntity other && other != caster
                        && !other.isSpectator() && other.canHit(),
                reach * reach);
        Entity found = hit == null ? null : hit.getEntity();
        return found instanceof ServerPlayerEntity player ? player : null;
    }

    /**
     * Turns {@code target} into one of {@code caster}'s chosen forms at random, drawn as her
     * transformation, and holds them. Draws again when a form does not fit where they stand, or is what
     * they already are; false if nothing would.
     */
    /** What {@link #transform} did: changed somebody, found nothing to change, or found no room. */
    private static final int CHANGED = 0;
    private static final int UNCHANGED = 1;
    private static final int NO_ROOM = 2;

    private static int transform(ServerPlayerEntity caster, ServerPlayerEntity target) {
        List<MorphState> choices = choicesOf(caster);
        MorphState current = MorphManager.get(target);

        // Nothing chosen: back into themselves, and let go.
        if (choices.isEmpty()) {
            if (!current.isActive() && !HELD.containsKey(target.getUuid())) return UNCHANGED;
            release(target, caster);
            return CHANGED;
        }

        String look = lookOf(caster);
        for (int attempt = 0; attempt < PICK_ATTEMPTS; attempt++) {
            MorphState form = choices.get(caster.getRandom().nextInt(choices.size()));
            if (choices.size() > 1 && (form.equals(current) || isThemselves(form, target))) continue;

            if (MorphManager.beginTransition(target, form, 0, look)) {
                HELD.put(target.getUuid(), caster.getUuid());
                dirty = true;
                return CHANGED;
            }
        }
        return NO_ROOM;
    }

    private static boolean isThemselves(MorphState form, ServerPlayerEntity target) {
        return form.kind() == MorphState.Kind.PLAYER && form.profile() != null
                && form.profile().getId().equals(target.getUuid());
    }

    /** Lets {@code target} go, back into themselves, drawn as {@code caster}'s transformation. */
    private static void release(ServerPlayerEntity target, ServerPlayerEntity caster) {
        HELD.remove(target.getUuid());
        dirty = true;
        MorphManager.beginTransition(target, MorphState.NONE, 0, lookOf(caster));
        tell(caster, Text.translatable("message.cataclysm.chaos_morph.released", target.getDisplayName())
                .formatted(Formatting.LIGHT_PURPLE));
    }

    /**
     * The shockwave: everybody within {@value #WAVE_RADIUS} blocks who is not a god becomes a form at
     * random of their own. Nearby clients are told to draw it whether or not it caught anybody.
     */
    private static void wave(ServerPlayerEntity caster) {

        ServerWorld world = caster.getServerWorld();
        Vec3d centre = caster.getPos().add(0.0D, caster.getHeight() * 0.5D, 0.0D);
        int seed = caster.getRandom().nextInt();

        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeDouble(centre.x);
        buf.writeDouble(centre.y);
        buf.writeDouble(centre.z);
        buf.writeFloat(WAVE_RADIUS);
        buf.writeInt(seed);
        for (ServerPlayerEntity viewer : PlayerLookup.around(world, centre, 96.0D)) {
            ServerPlayNetworking.send(viewer, WAVE, PacketByteBufs.copy(buf));
        }
        sound(world, centre, true);

        double reach = WAVE_RADIUS * (double) WAVE_RADIUS;
        int caught = 0;
        for (ServerPlayerEntity other : world.getPlayers(player -> player != caster && !player.isSpectator()
                && player.squaredDistanceTo(centre) <= reach && !GodAbility.isGod(player))) {
            if (transform(caster, other) == CHANGED) caught++;
        }

        if (caught > 0) {
            tell(caster, Text.translatable("message.cataclysm.chaos_morph.wave", caught)
                    .formatted(Formatting.LIGHT_PURPLE));
        }
        cooldown(caster, WAVE_COOLDOWN_TICKS);
    }

    /** Her own transformation's look, for her victims' changes as well as hers. */
    private static String lookOf(ServerPlayerEntity caster) {
        return MorphSwayConfig.styleFor(CharacterSelectionManager.getActiveBookKey(caster.getUuid()).orElse(null));
    }

    private static void sound(ServerWorld world, Vec3d at, boolean wave) {
        world.playSound(null, at.x, at.y, at.z, SoundEvents.ENTITY_ILLUSIONER_MIRROR_MOVE,
                SoundCategory.PLAYERS, 1.0F, wave ? 0.6F : 1.3F);
        if (wave) {
            world.playSound(null, at.x, at.y, at.z, SoundEvents.ENTITY_GENERIC_EXPLODE,
                    SoundCategory.PLAYERS, 0.6F, 1.7F);
            world.playSound(null, at.x, at.y, at.z, SoundEvents.ENTITY_ENDERMAN_TELEPORT,
                    SoundCategory.PLAYERS, 1.0F, 0.5F);
        }
    }

    private static void cooldown(ServerPlayerEntity caster, int ticks) {
        if (caster instanceof SpellCasterEntity spells) {
            spells.getCooldownManager().set(SPELL_ID, ticks);
        }
    }

    private static void tell(ServerPlayerEntity player, Text message) {
        player.sendMessage(message, true);
    }

    // -------------------------------------------------------------------------
    // What she chose
    // -------------------------------------------------------------------------

    private static List<MorphState> choicesOf(ServerPlayerEntity caster) {
        return CHOICES.getOrDefault(caster.getUuid(), List.of());
    }

    /**
     * Keeps what the picker sent, checked as Shapeshift checks a choice: a mob or block anybody may
     * become, and a player only as somebody this server knows (a character, someone online, or someone
     * the world has a file for), so a hand-written packet cannot make up a face.
     */
    private static void choose(ServerPlayerEntity caster, List<MorphState> forms,
                               List<MorphPlayerRoster.Entry> players) {
        if (!PowerSlots.owns(caster, INSTANCE)) return;
        MinecraftServer server = caster.getServer();
        if (server == null) return;

        Set<MorphState> kept = new LinkedHashSet<>();
        for (MorphState form : forms) {
            if (form.kind() != MorphState.Kind.PLAYER && form.isActive()
                    && ShapeshiftSelection.isAllowedForm(form, caster.getWorld())) {
                kept.add(form);
            }
        }

        Map<UUID, String> known = new HashMap<>();
        MorphPlayerRoster.knownPlayers(server).forEach(entry -> known.put(entry.uuid(), entry.name()));
        for (MorphPlayerRoster.Entry entry : players) {
            GameProfile profile = resolve(server, entry, known);
            if (profile != null) kept.add(MorphState.ofPlayer(profile));
        }

        CHOICES.put(caster.getUuid(), List.copyOf(kept));
        dirty = true;
        tell(caster, (kept.isEmpty()
                ? Text.translatable("message.cataclysm.chaos_morph.none_chosen")
                : Text.translatable("message.cataclysm.chaos_morph.chosen", kept.size()))
                .formatted(Formatting.LIGHT_PURPLE));
    }

    @Nullable
    private static GameProfile resolve(MinecraftServer server, MorphPlayerRoster.Entry entry, Map<UUID, String> known) {
        var character = CharacterFaces.canonicalKey(entry.name());
        if (character.isPresent()) return CharacterFaces.profile(character.get());

        ServerPlayerEntity online = server.getPlayerManager().getPlayer(entry.uuid());
        if (online != null) return online.getGameProfile();

        String name = known.get(entry.uuid());
        return name == null ? null : new GameProfile(entry.uuid(), name);
    }

    // -------------------------------------------------------------------------
    // Upkeep and saving
    // -------------------------------------------------------------------------

    private static void tick(MinecraftServer server) {
        // Once a second: a hold whose form is gone (an operator cleared it, a block form was broken) is
        // dropped, so the player is not refused their own Shapeshift over a form they no longer wear.
        if (server.getTicks() % 20 == 0) {
            for (Iterator<Map.Entry<UUID, UUID>> it = HELD.entrySet().iterator(); it.hasNext(); ) {
                ServerPlayerEntity victim = server.getPlayerManager().getPlayer(it.next().getKey());
                if (victim != null && !MorphManager.get(victim).isActive()
                        && !((MorphHolder) victim).cataclysm$getTransition().isRunning()) {
                    it.remove();
                    dirty = true;
                }
            }
        }

        if (dirty && server.getTicks() >= nextSaveTick) {
            save(server);
            dirty = false;
            nextSaveTick = server.getTicks() + SAVE_DEBOUNCE_TICKS;
        }
    }

    private static Path pathOf(MinecraftServer server) {
        return server.getSavePath(WorldSavePath.ROOT).resolve(DATA_FILE);
    }

    private static void load(MinecraftServer server) {
        CHOICES.clear();
        HELD.clear();
        nextSaveTick = 0L;

        Path path = pathOf(server);
        if (!Files.exists(path)) return;
        try {
            NbtCompound root = NbtIo.read(path.toFile());
            if (root == null) return;

            NbtCompound choices = root.getCompound("choices");
            for (String key : choices.getKeys()) {
                List<MorphState> forms = new ArrayList<>();
                for (NbtElement element : choices.getList(key, NbtElement.COMPOUND_TYPE)) {
                    MorphState form = MorphState.fromNbt((NbtCompound) element);
                    if (form.isActive()) forms.add(form);
                }
                CHOICES.put(UUID.fromString(key), List.copyOf(forms));
            }

            NbtCompound held = root.getCompound("held");
            for (String key : held.getKeys()) {
                HELD.put(UUID.fromString(key), held.getUuid(key));
            }
        } catch (IOException | IllegalArgumentException failed) {
            Cataclysm.LOGGER.error("[ChaosMorph] Failed to load {}", path, failed);
        }
    }

    private static void save(MinecraftServer server) {
        NbtCompound root = new NbtCompound();

        NbtCompound choices = new NbtCompound();
        CHOICES.forEach((uuid, forms) -> {
            NbtList list = new NbtList();
            forms.forEach(form -> list.add(form.toNbt()));
            choices.put(uuid.toString(), list);
        });
        root.put("choices", choices);

        NbtCompound held = new NbtCompound();
        HELD.forEach((victim, holder) -> held.putUuid(victim.toString(), holder));
        root.put("held", held);

        Path path = pathOf(server);
        try {
            Files.createDirectories(path.getParent());
            NbtIo.write(root, path.toFile());
        } catch (IOException failed) {
            Cataclysm.LOGGER.error("[ChaosMorph] Failed to save {}", path, failed);
        }
    }
}
