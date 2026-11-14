package parzival.cataclysm.character.build.power.morphing.client;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import com.mojang.authlib.GameProfile;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.CrossbowUser;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.mob.EndermanEntity;
import net.minecraft.entity.mob.GhastEntity;
import net.minecraft.entity.mob.IllagerEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.RavagerEntity;
import net.minecraft.entity.passive.IronGolemEntity;
import net.minecraft.entity.passive.SheepEntity;
import net.minecraft.entity.passive.SnifferEntity;
import net.minecraft.entity.passive.StriderEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.UseAction;
import net.minecraft.util.math.MathHelper;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.morphing.MorphHolder;
import parzival.cataclysm.character.build.power.morphing.MorphLoadout;
import parzival.cataclysm.character.build.power.morphing.MorphNetworking;
import parzival.cataclysm.character.build.power.morphing.MorphState;
import parzival.cataclysm.character.build.power.morphing.MorphTransition;
import parzival.cataclysm.character.build.power.morphing.MorphVariants;
import parzival.cataclysm.character.build.power.morphing.client.render.MorphRenderScopes;

/**
 * Client half of the morph system: receives sync packets and owns the proxy entities the renderer
 * draws in place of morphed players.
 *
 * <p>Proxies are cached per player and reused. Building a fresh entity every frame would allocate
 * hard and, worse, reset the animation state every frame so nothing would ever move.</p>
 */
public final class ClientMorphs {

    /**
     * Proxy entity per player <em>and form</em>, rebuilt only when that form is first asked for.
     *
     * <p><b>Per form, and it has to be.</b> There was one slot per player, on the reasoning that a
     * player wears one form — which is true right up until they change from one mob into another. A
     * crossfade draws both ends in the same frame, so the single slot was asked for a wolf, rebuilt as
     * a cat, asked for the wolf again, rebuilt again: two fresh entities every frame, each with no
     * animation state, which is what the violent flickering was. Changing between a mob and a player
     * never showed it, because a player form needs no proxy and so only ever asked once.</p>
     */
    private static final Map<ProxyKey, Entity> PROXIES = new HashMap<>();

    /** Which body belongs to whom. See {@link #PROXIES}. */
    private record ProxyKey(UUID player, MorphState form) {}

    /** Entity ids of chest forms somebody is looking into, so their lid is up. */
    private static final Set<Integer> LID_OPEN = new HashSet<>();

    /** Entity id → world tick a TNT form's fuse was lit, so its flashing can be counted down. */
    private static final Map<Integer, Long> PRIMED_SINCE = new HashMap<>();

    /**
     * When each lying morph lay down, by world tick. See {@code MorphResting}.
     *
     * <p>A moment rather than a flag, because settling is an animation: vanilla eases a cat into its
     * curl over about seven ticks and a proxy ticks nothing, so the progress is recomputed from the
     * clock.</p>
     */
    private static final Map<Integer, Long> LYING_SINCE = new HashMap<>();

    /** Vanilla's own step per tick, from {@code CatEntity#updateSleepAnimation}. */
    private static final float SETTLE_PER_TICK = 0.15F;

    /** Entity id → the age its dragon trail was last advanced at, so it advances once per tick. */
    private static final Map<Integer, Integer> DRAGON_LAST_AGE = new HashMap<>();

    /** Vanilla's hovering wingbeat. */
    private static final float DRAGON_WING_SPEED = 0.1F;

    /** Forms whose player hadn't spawned client-side yet. Retried for a few seconds, then dropped. */
    private static final Map<Integer, Pending> PENDING = new HashMap<>();

    /**
     * What each imitated player appears to be wearing.
     *
     * <p>Keyed by <b>their</b> uuid rather than by whoever is wearing their face: the appearance
     * belongs to the person being copied, so two imitators share one entry and a transformation
     * between two player forms needs both without either overwriting the other.</p>
     */
    private static final Map<java.util.UUID, MorphLoadout> LOADOUTS = new HashMap<>();

    private static final int PENDING_MAX_TICKS = 100;

    private ClientMorphs() {}

    public static void register() {
        // Every face in use on the server, for the tab list's heads.
        ClientDisguises.register();

        // The characters and the skins to draw them with — the one kind of face this client cannot
        // look up for itself, because its uuid is not one Mojang ever issued.
        ClientCharacterFaces.register();

        // A face somebody has chosen but is not wearing yet. It changes nothing on this client
        // and is allowed to be missed — its whole purpose is to start the download early, so it does
        // not even wait for the entity to exist.
        ClientPlayNetworking.registerGlobalReceiver(MorphNetworking.MORPH_PRELOAD, (client, handler, buf, sender) -> {
            buf.readVarInt();
            MorphState chosen = MorphState.read(buf);
            client.execute(() -> MorphSkins.becoming(chosen));
        });

        ClientPlayNetworking.registerGlobalReceiver(MorphNetworking.MORPH_SYNC, (client, handler, buf, sender) -> {
            int entityId = buf.readVarInt();
            MorphState state = MorphState.read(buf);

            client.execute(() -> {
                // Before anything else, and whether or not the entity is here yet: this is the
                // earliest moment this client knows the face exists, and the download wants every
                // millisecond it can get.
                MorphSkins.becoming(state);

                PlayerEntity player = resolve(entityId);
                if (player == null) {
                    // The entity isn't here yet — hold the form and try again shortly.
                    PENDING.put(entityId, new Pending(state, PENDING_MAX_TICKS));
                    return;
                }

                apply(player, state);
            });
        });

        // Retries forms that arrived before their player did. Without this a morph that loses that
        // race is dropped in silence and never comes back, which looks exactly like one client
        // seeing the morph and another seeing a plain player standing in the same spot.
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (PENDING.isEmpty()) return;

            if (client.world == null) {
                PENDING.clear();
                return;
            }

            PENDING.entrySet().removeIf(entry -> {
                PlayerEntity player = resolve(entry.getKey());
                if (player != null) {
                    apply(player, entry.getValue().state());
                    return true;
                }

                if (entry.getValue().ticksLeft() <= 0) {
                    // Says out loud what used to happen in silence: this client will show a plain
                    // player where everyone else sees a mob, and nothing will correct it.
                    Cataclysm.LOGGER.warn("[Morph] Gave up applying {} to entity {}, it never appeared",
                            entry.getValue().state(), entry.getKey());
                    return true;
                }
                return false;
            });
            PENDING.replaceAll((id, pending) -> new Pending(pending.state(), pending.ticksLeft() - 1));
        });

        // A transformation is dropped rather than held pending if its player isn't here yet. It
        // lasts a second, so by the time a retry found them it would be over — and unlike a form,
        // missing one costs nothing permanent: the MORPH_SYNC that lands at the midpoint still puts
        // them in the right shape. The dissolve is how it looks, not what it is.
        ClientPlayNetworking.registerGlobalReceiver(MorphNetworking.MORPH_TRANSITION, (client, handler, buf, sender) -> {
            int entityId = buf.readVarInt();
            MorphTransition transition = MorphTransition.read(buf);

            client.execute(() -> {
                // Both ends, because a transformation draws both and either may be a face this
                // client has never seen — but only the destination is read afresh. The form being
                // left keeps the face it was already wearing, or it changes skin halfway through
                // dissolving. See MorphSkins#becoming.
                MorphSkins.warm(transition.from());
                MorphSkins.becoming(transition.to());

                PlayerEntity player = resolve(entityId);
                if (player instanceof MorphHolder holder) {
                    holder.cataclysm$setTransition(transition);

                }
            });
        });

        // Both sides count their own ticks; the server sends the start and nothing after it.
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.world == null) return;

            for (PlayerEntity player : client.world.getPlayers()) {
                if (!(player instanceof MorphHolder holder)) continue;

                MorphTransition transition = holder.cataclysm$getTransition();
                if (!transition.isRunning()) continue;

                transition.advance();
                // The box is blended across the change and is only rebuilt when asked for. The
                // server does the same in tickTransitions; both sides have to, because both draw
                // and collide against their own copy.
                parzival.cataclysm.character.build.power.morphing.MorphManager.resize(player);

                if (!transition.isRunning()) {
                    holder.cataclysm$setTransition(MorphTransition.NONE);
                    parzival.cataclysm.character.build.power.morphing.MorphManager.resize(player);
                }
            }
        });

        // Keyed by the person being imitated, so two people wearing the same face share one entry
        // and a transformation between two player forms can hold both at once.
        ClientPlayNetworking.registerGlobalReceiver(MorphNetworking.MORPH_LOADOUT,
                (client, handler, buf, sender) -> {
                    java.util.UUID target = buf.readUuid();
                    MorphLoadout loadout = MorphLoadout.read(buf);

                    client.execute(() -> {
                        LOADOUTS.put(target, loadout);

                        // Also onto whoever is wearing that face, because the loadout is real now and
                        // common code reads it from the player rather than from this map. The map is
                        // still the answer for the picker, which asks about people nobody is wearing.
                        if (client.world == null) return;
                        for (net.minecraft.entity.player.PlayerEntity player : client.world.getPlayers()) {
                            if (player instanceof parzival.cataclysm.character.build.power.morphing.MorphHolder holder) {
                                holder.cataclysm$putLoadout(target, loadout);
                            }
                        }
                    });
                });

        ClientPlayNetworking.registerGlobalReceiver(MorphNetworking.MORPH_VARIANTS,
                (client, handler, buf, sender) -> {
                    // Read on the network thread: a PacketByteBuf is not valid once this returns.
                    net.minecraft.network.PacketByteBuf copy =
                            new net.minecraft.network.PacketByteBuf(buf.copy());
                    client.execute(() -> parzival.cataclysm.character.build.power.morphing.MorphVariantDefinitions.read(copy));
                });

        ClientPlayNetworking.registerGlobalReceiver(MorphNetworking.MORPH_ILLUSION, (client, handler, buf, sender) -> {
            int entityId = buf.readVarInt();
            byte illusion = buf.readByte();
            boolean active = buf.readBoolean();

            client.execute(() -> {
                if (illusion == MorphNetworking.ILLUSION_LYING) {
                    if (active) {
                        LYING_SINCE.putIfAbsent(entityId,
                                client.world == null ? 0L : client.world.getTime());
                    } else {
                        LYING_SINCE.remove(entityId);
                    }
                } else if (illusion == MorphNetworking.ILLUSION_LID_OPEN) {
                    if (active) {
                        LID_OPEN.add(entityId);
                    } else {
                        LID_OPEN.remove(entityId);
                    }
                } else if (illusion == MorphNetworking.ILLUSION_PRIMED) {
                    if (active) {
                        PRIMED_SINCE.put(entityId, client.world == null ? 0L : client.world.getTime());
                    } else {
                        PRIMED_SINCE.remove(entityId);
                    }
                } else if (illusion == MorphNetworking.ILLUSION_RUNG) {
                    parzival.cataclysm.character.build.power.morphing.client.render.BlockFormRenderer.ring(entityId);
                }
            });
        });

        // Proxies hold a reference to the ClientWorld they were built in. Leaving a world without
        // dropping them would hand the renderer entities belonging to a world that no longer exists.
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
    }

    /** Whether somebody is looking inside this player's chest form, so its lid is up. */
    public static boolean isLidOpen(int entityId) {
        return LID_OPEN.contains(entityId);
    }

    /** How many ticks ago this player's TNT form was lit, or -1 if it is not. */
    public static long primedFor(int entityId, net.minecraft.world.World world) {
        Long since = PRIMED_SINCE.get(entityId);
        return since == null ? -1L : Math.max(0L, world.getTime() - since);
    }

    private static PlayerEntity resolve(int entityId) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null) return null;
        return client.world.getEntityById(entityId) instanceof PlayerEntity player ? player : null;
    }

    private static void apply(PlayerEntity player, MorphState state) {
        if (player instanceof MorphHolder holder) {
            holder.cataclysm$setMorph(state);

            // The loadout may have arrived before this entity existed. Packets are not ordered against
            // entity spawning, so a viewer who receives the kit first has nobody to give it to, and the
            // holder is left empty while the map already knows the answer — which is why a disguise's
            // artifacts only appeared after a reconnect, when the order happened to come out the other
            // way round. Copied across here, where both are finally in hand.
            if (state.kind() == MorphState.Kind.PLAYER && state.profile() != null) {
                MorphLoadout loadout = LOADOUTS.get(state.profile().getId());
                if (loadout != null) {
                    holder.cataclysm$putLoadout(state.profile().getId(), loadout);
                }
            }
            // Same reason as the server side: without this the client keeps colliding with the old
            // box until something else forces a pose change.
            parzival.cataclysm.character.build.power.morphing.MorphManager.resize(player);
        }

        discardProxy(player.getUuid());
    }

    /** A form that arrived before its player, waiting for the entity to show up. */
    private record Pending(MorphState state, int ticksLeft) {}

    /** Drops every cached proxy. Called on world unload so entities don't outlive their world. */
    /**
     * The kit a borrowed face appears to be wearing, or empty until the server says otherwise.
     *
     * <p>Empty is a usable answer rather than a failure: it means "wearing nothing", which is a
     * perfectly ordinary thing for the person being imitated to be doing.</p>
     */
    public static MorphLoadout loadoutFor(java.util.UUID target) {
        return LOADOUTS.getOrDefault(target, MorphLoadout.NONE);
    }

    public static void clear() {
        MorphSkins.clear();
        ClientDisguises.clear();
        ClientCharacterFaces.clear();
        parzival.cataclysm.character.build.power.morphing.client.render.MorphTransitionRenderer.forget();
        LOADOUTS.clear();
        PROXIES.clear();
        LID_OPEN.clear();
        PRIMED_SINCE.clear();
        LYING_SINCE.clear();
        // Traits are cached per entity type and two of them now come from tags, which belong to the
        // server that was just left. The next one may answer differently.
        parzival.cataclysm.character.build.power.morphing.MorphTraits.invalidate();
        DRAGON_LAST_AGE.clear();
        PENDING.clear();
        // Measured off models, which a resource reload can replace.
        MorphEyes.clear();
    }

    private static void discardProxy(UUID playerId) {
        PROXIES.keySet().removeIf(key -> key.player().equals(playerId));
    }

    /**
     * The entity to draw in place of {@code player}, or {@code null} when there is nothing to build.
     *
     * <p>Two of the three forms need no proxy: a block is drawn directly by the renderer, and a
     * player form is the wearer's own entity wearing a borrowed skin. Only a mob form requires a
     * second body, because a zombie model has to read a zombie.</p>
     */
    public static Entity proxyFor(PlayerEntity player, MorphState state) {
        UUID id = player.getUuid();

        if (!state.isActive()
                || state.kind() == MorphState.Kind.BLOCK
                || state.kind() == MorphState.Kind.PLAYER) {
            discardProxy(id);
            return null;
        }

        ProxyKey key = new ProxyKey(id, state);

        Entity cached = PROXIES.get(key);
        // The world check catches a dimension change, which replaces the ClientWorld without ever
        // changing the form — a proxy still pointing at the old world would light and shadow itself
        // from terrain that is no longer loaded.
        if (cached != null && cached.getWorld() == MinecraftClient.getInstance().world) {
            return cached;
        }

        // Building is rare — once per form — so this is where the old bodies are swept up rather than
        // in the frame loop. A player needs the form they are wearing and, mid-change, the one they
        // are leaving; anything else is a body nobody will ask for again.
        PROXIES.keySet().removeIf(other -> other.player().equals(id) && !wanted(player, other.form()));

        Entity built = build(id, state);
        if (built == null) {
            return null;
        }

        PROXIES.put(key, built);
        return built;
    }

    /**
     * Whether this player still has any use for a body of this form.
     *
     * <p>The one they are wearing, and the one they are leaving while a change is running — a
     * crossfade needs both at once, which is the whole reason the cache is keyed by form.</p>
     */
    private static boolean wanted(PlayerEntity player, MorphState form) {
        if (!(player instanceof MorphHolder holder)) return false;
        if (form.equals(holder.cataclysm$getMorph())) return true;

        MorphTransition transition = holder.cataclysm$getTransition();
        return transition.isRunning()
                && (form.equals(transition.from()) || form.equals(transition.to()));
    }

    /**
     * The player wearing {@code candidate} as a form, or null if it is not one of our proxies.
     *
     * <p>A linear scan on purpose: only morphed players have proxies, so this map holds a handful
     * of entries at most, and a reverse map would be one more thing to keep in step on every form
     * change.</p>
     */
    public static PlayerEntity ownerOfProxy(Entity candidate) {
        if (candidate == null) return null;

        for (Map.Entry<ProxyKey, Entity> entry : PROXIES.entrySet()) {
            if (entry.getValue() == candidate) {
                MinecraftClient client = MinecraftClient.getInstance();
                if (client.world == null) return null;

                for (PlayerEntity player : client.world.getPlayers()) {
                    if (player.getUuid().equals(entry.getKey().player())) {
                        return player;
                    }
                }
                return null;
            }
        }

        return null;
    }

    private static Entity build(UUID wearer, MorphState state) {
        ClientWorld world = MinecraftClient.getInstance().world;
        if (world == null) return null;

        Entity proxy = switch (state.kind()) {
            case ENTITY -> withVariant(state.entityType().create(world), state, world);
            case PLAYER, BLOCK, NONE -> null;
        };

        if (proxy != null) {
            proxy.setUuid(proxyUuid(wearer, state));
        }

        return proxy;
    }

    /**
     * A proxy's identity, derived rather than rolled.
     *
     * <p>A fresh entity is given a random UUID, and a surprising amount of what a mob <em>looks
     * like</em> is decided from that number by other mods. Entity Texture Features picks a random
     * skin from it; Effective renders half of all allays gold on {@code getUuid().hashCode() % 2}.
     * A proxy is rebuilt whenever the form changes, the dimension changes or the client restarts, so
     * with a random UUID your allay was gold on Tuesday and white on Wednesday, and your ETF-skinned
     * cow was a different cow every time — which is not a variant system misbehaving, it is us
     * handing those mods a new coin to flip.</p>
     *
     * <p>Hashing the wearer and the form instead makes it stable: the same player in the same form
     * gets the same body every session, two players in that form get different ones, and none of it
     * requires knowing which mods are installed or what they read. Nothing is claimed to be a
     * variant — there is no such allay on the server and the picker rightly does not offer one — it
     * simply stops changing its mind.</p>
     */
    private static UUID proxyUuid(UUID wearer, MorphState state) {
        return UUID.nameUUIDFromBytes(
                ("cataclysm:morph-proxy/" + wearer + "/" + state)
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    /**
     * Dresses a freshly built proxy in the form's variant, if it has one.
     *
     * <p>Applied at build rather than in {@code syncProxy}: a variant is part of <em>which form this
     * is</em>, not part of what the wearer is doing this frame, and {@code MorphState} equality
     * already includes it — so changing variant rebuilds the proxy rather than mutating it.</p>
     */
    private static Entity withVariant(Entity proxy, MorphState state, ClientWorld world) {
        if (proxy == null || state.variant() == null) return proxy;

        MorphVariants.Variant variant = MorphVariants.byKey(state.entityType(), world, state.variant());
        if (variant != null) {
            MorphVariants.apply(proxy, variant);
        }

        return proxy;
    }

    /**
     * Gives a player proxy the two things vanilla would otherwise have supplied over the network:
     * a tab-list entry to resolve its skin from, and its second-layer flags.
     *
     * <p>Both are missing for the same underlying reason — a proxy has no client of its own to send
     * them — and both are visible immediately, as a default skin with no hat.</p>
     */
    /**
     * The borrowed identity for a player-form morph, or null if they are not wearing one.
     *
     * <p>A {@link PlayerListEntry} because it is vanilla's own skin holder: it resolves the texture,
     * the cape, and whether the model is slim or classic, all from a profile. Cached per uuid, so
     * the asynchronous fetch happens once and every later morph into the same person is instant.</p>
     */
    /**
     * The profile this player is disguised as, or null if they are not wearing a player form.
     *
     * <p>Returns the profile rather than a resolved skin so callers can ask {@link MorphSkins} per
     * frame — a texture that is still downloading answers with a placeholder and swaps itself in
     * later, so anything that snapshots it stays wrong forever.</p>
     */
    public static GameProfile disguise(PlayerEntity player) {
        if (!(player instanceof MorphHolder holder)) return null;

        // Mid-transformation the same player is drawn twice, once as each form, and the wearer's
        // own state is a single value — so without this both passes borrowed the same face and a
        // player-to-player change read as an instant swap with no crossfade at all.
        MorphState override = MorphRenderScopes.formOverride();
        MorphState state = override != null ? override : holder.cataclysm$getMorph();

        return state.kind() == MorphState.Kind.PLAYER ? state.profile() : null;
    }


    /**
     * Drags the proxy onto the player so it renders where the player is and animates with them.
     *
     * <p>Copying {@code age}, limb swing and the previous-tick rotations is what makes a morph walk
     * rather than slide: entity renderers interpolate from the previous values, so a proxy that
     * only had its current position set would sit in a permanent idle pose.</p>
     */
    public static void syncProxy(Entity proxy, PlayerEntity player, float tickDelta) {
        proxy.setPos(player.getX(), player.getY(), player.getZ());
        proxy.prevX = player.prevX;
        proxy.prevY = player.prevY;
        proxy.prevZ = player.prevZ;
        // The shadow is drawn from the last render position, not the tick position.
        proxy.lastRenderX = player.lastRenderX;
        proxy.lastRenderY = player.lastRenderY;
        proxy.lastRenderZ = player.lastRenderZ;

        proxy.setYaw(player.getYaw());
        proxy.prevYaw = player.prevYaw;

        // Pitch is damped rather than copied — see clampHeadPitch.
        boolean mobForm = player instanceof MorphHolder holder
                && holder.cataclysm$getMorph().kind() == MorphState.Kind.ENTITY;
        proxy.setPitch(mobForm ? clampHeadPitch(player.getPitch()) : player.getPitch());
        proxy.prevPitch = mobForm ? clampHeadPitch(player.prevPitch) : player.prevPitch;

        proxy.setVelocity(player.getVelocity());
        proxy.setOnGround(player.isOnGround());
        proxy.age = player.age;
        // Flames are drawn by the dispatcher from the entity it was handed, and the entity it was
        // handed is the proxy — so a burning zombie morph was alight in every way except the one
        // anybody could see. The damage was always real.
        //
        // The FLAG, not the fire ticks. Copying the ticks was the first attempt and did nothing,
        // because a client keeps no fire ticks: burning is a tracked flag on this side and the
        // counter behind it only exists on the server. So the player's own ticks read zero and the
        // proxy was handed a zero.
        proxy.setOnFire(player.isOnFire());

        if (proxy instanceof LivingEntity living) {
            // A form with no head part is turned entirely by its body — a ghast, a slime, a shulker
            // has no neck to crane. Handing those the player's body yaw leaves them staring off in
            // whatever direction their wearer last walked, ignoring where they are actually looking,
            // so the body is pointed at the look direction instead.
            // Mob forms only. MorphEyes reports "no head" for every non-entity form, so a
            // player morph used to fall in here and get its body pinned to its head yaw — which
            // is why one moved like a mannequin: a real player's body lags the head and swings
            // round to catch up, and that lag is most of what makes walking read as a person.
            // The body is the player's own, for every form.
            //
            // Vanilla already gives a player exactly the behaviour a mob has: turnHead keeps the body
            // within 75 degrees of the head and only swings it round when you walk or when you look
            // further than a neck allows. Copying that is the whole job.
            //
            // A headless form — a slime, a ghast — used to have its body pointed at the look direction
            // instead, so that it faced where its wearer looked. That is what the stiffness was: the body
            // tracking the mouse, with no neck to move first. A real slime turns its whole body when it
            // travels and stares straight ahead otherwise, which is what it now does.
            living.bodyYaw = player.bodyYaw;
            living.prevBodyYaw = player.prevBodyYaw;
            living.headYaw = player.headYaw;
            living.prevHeadYaw = player.prevHeadYaw;

            // All three limb fields are copied raw (opened in cataclysm.accesswidener). `pos` is what
            // the limb angle comes from and has no setter, and setSpeed shifts prevSpeed on every
            // call: run per frame against values that change per tick, that collapsed the swing part
            // way through each tick and made the legs twitch. The whole of this method has to be
            // idempotent, because it runs per frame against values that only change per tick.
            living.limbAnimator.pos = player.limbAnimator.pos;
            living.limbAnimator.speed = player.limbAnimator.speed;
            living.limbAnimator.prevSpeed = player.limbAnimator.prevSpeed;

            living.handSwinging = player.handSwinging;
            living.handSwingTicks = player.handSwingTicks;
            living.handSwingProgress = player.handSwingProgress;
            living.lastHandSwingProgress = player.lastHandSwingProgress;
            // Which arm actually swings. BipedEntityModel picks the arm from preferredHand, so
            // without this every punch came out of the main hand no matter which one threw it.
            living.preferredHand = player.preferredHand;
            living.setSneaking(player.isSneaking());

            // Swimming, crawling and elytra flight are all a body ROTATION, not a pose: the pose
            // picks the animation and getLeaningPitch says how far into it the body has leaned.
            // updateLeaningPitch() advances that from tickMovement, which a proxy never runs, so
            // every form swam bolt upright. Copied for all living forms, since a dolphin morph
            // wants the lean as much as a player one does.
            // roll is the elytra's lean, copied for the same reason.
            living.leaningPitch = player.leaningPitch;
            living.lastLeaningPitch = player.lastLeaningPitch;
            living.roll = player.roll;

            // The flags the models actually branch on. isInSwimmingPose() is the pose, but plenty
            // of vanilla and modded model code asks isSwimming()/isSprinting() instead, and those
            // are tracked-data bits that nothing sets on an entity that never ticks.
            living.setSwimming(player.isSwimming());
            living.setSprinting(player.isSprinting());

            // A form is drawn from its POSE as much as from any flag, and the proxy was never given
            // one — the comment saying it was had outlived the line that did it. Copying the pose
            // wholesale carries crouching, swimming, crawling, elytra and sleeping in one go, which
            // is what makes a morph lie down when its wearer does: the Incapacitated mod, and every
            // crawl mod, put the player into the swimming pose, and the flat body falls out of that
            // for nothing. Vanilla sets the pose in updatePose() during the entity tick, which a
            // proxy never runs.
            living.setPose(player.getPose());

            syncEquipment(living, player);
            syncUsePose(living, player);
        }

        if (proxy instanceof EnderDragonEntity dragon) {
            syncDragon(dragon, player);
        }

        if (proxy instanceof SnifferEntity sniffer) {
            syncSniffer(sniffer, player);
            return;
        }

        if (proxy instanceof EndermanEntity enderman) {
            enderman.setCarriedBlock(carriedBlock(player));
        }

        if (proxy instanceof IronGolemEntity golem) {
            syncGolemSlam(golem, player);
        }

        // A strider out of the lava shivers and goes purple, and a strider in it does not. Vanilla
        // sets this from its own tick, which a proxy never runs — so a strider morph walked out onto
        // the shore and stayed cheerfully warm.
        if (proxy instanceof StriderEntity strider) {
            strider.setCold(!player.isInLava());
        }

        // An armour stand's base plate is drawn at (180 - bodyYaw) + yaw, so its own yaw is a
        // *correction* applied on top of the body rather than a rotation of its own. Vanilla sets it
        // to the stand's yaw, which cancels the body exactly and leaves the plate square to the world
        // — right for a stand somebody placed, wrong for one that walks about.
        //
        // Three values, three results, all seen: the head yaw (what it used to get) turned the plate
        // under a body that had not moved; the body yaw cancelled it into a plate that never turned at
        // all; and zero leaves the plate with the body, which is the one that reads as a costume.
        if (proxy instanceof ArmorStandEntity stand) {
            stand.setYaw(0.0F);
            stand.prevYaw = 0.0F;
        }

        // Sneak settles the form — sitting, lying, puffing, whatever this mob does at rest.
        MorphPoses.apply(proxy, player, settling(player, tickDelta));
    }

    /**
     * The block this player is holding, or null if they are not holding one.
     *
     * <p>The default state rather than anything cleverer: an item knows which block it places and
     * nothing more, so a block placed from a hand loses its facing on the way in too.</p>
     */
    private static BlockState carriedBlock(PlayerEntity player) {
        ItemStack held = player.getMainHandStack();
        return held.getItem() instanceof BlockItem item ? item.getBlock().getDefaultState() : null;
    }

    // A taller form used to be lowered as it arrived, so that a bat turning back into a player hung
    // from its head instead of sprouting from its feet. Removed on 2026-09-27 after three attempts,
    // and the reasons are worth keeping so it is not tried a fourth time:
    //
    //   1. A server teleport at the swap was visible as a correction — the body grew upward and then
    //      snapped down against the floor.
    //   2. Spreading the move across the change turned the snap into a slow visible sink.
    //   3. Doing it all on the first tick could only take the room that was free *then*, so a partial
    //      drop left the rest owing and it tried again every tick for the length of the change. That
    //      is what the twitching was. It also fired for every form that grew, not just the small
    //      flying ones it was for.
    //
    // Whatever replaces it has to answer all three: the move must be complete before anything is
    // drawn, it must be attempted once, and it must be scoped to the case it was asked for — a flying
    // form of about two blocks or less, which should stay at the eye level it was hovering at rather
    // than reach for the floor. It is a nicety, not a fix, which is why it is out rather than pending.

    /** How far into lying down this morph is, 0 to 1. See {@code MorphPoses}. */
    private static float settling(PlayerEntity player, float tickDelta) {
        Long since = LYING_SINCE.get(player.getId());
        if (since == null) return 0.0F;

        float elapsed = player.getWorld().getTime() - since + tickDelta;
        return MathHelper.clamp(elapsed * SETTLE_PER_TICK, 0.0F, 1.0F);
    }

    /**
     * Gets an ender dragon moving, which needs two things nothing else does.
     *
     * <p><b>Wings.</b> {@code wingPosition} is advanced in {@code tickMovement}, which a proxy never
     * runs, so a dragon morph hangs in the air with its wings locked. It is recomputed from the
     * player's {@code age} rather than accumulated per frame — the render interpolates between
     * {@code prevWingPosition} and {@code wingPosition}, so the two have to sit exactly one tick
     * apart or the beat is framerate-dependent.</p>
     *
     * <p><b>And the body.</b> A dragon's neck and tail are not modelled — they are drawn from a ring
     * buffer of where the dragon has recently been, one entry per tick. On a proxy that buffer is
     * all zeros, so every segment renders at the world origin and the dragon collapses into a rigid
     * lump: that is the "sits in a single position". Seeding the whole buffer on first sight gets a
     * coherent dragon immediately, and advancing one entry per tick afterwards gives the neck and
     * tail their lag, so the body follows the head through a turn.</p>
     */
    private static void syncDragon(EnderDragonEntity proxy, PlayerEntity player) {
        proxy.prevWingPosition = (player.age - 1) * DRAGON_WING_SPEED;
        proxy.wingPosition = player.age * DRAGON_WING_SPEED;

        // Half a turn, and it is not a fudge. Every other mob is drawn by LivingEntityRenderer, which
        // rotates by (180 - bodyYaw); EnderDragonEntityRenderer is not a LivingEntityRenderer at all
        // and rotates by (-yaw) instead. Feeding it a yaw in the usual convention therefore points
        // the dragon exactly backwards — tail where the face should be.
        float trailYaw = player.bodyYaw + 180.0F;

        double[][] trail = proxy.segmentCircularBuffer;
        Integer seenAt = DRAGON_LAST_AGE.put(player.getId(), player.age);

        if (seenAt == null) {
            // Never seen before: fill the history so the tail starts behind the head, not at 0,0,0.
            for (double[] segment : trail) {
                segment[0] = trailYaw;
                segment[1] = player.getY();
            }
        } else if (seenAt != player.age) {
            if (++proxy.latestSegment == trail.length) {
                proxy.latestSegment = 0;
            }
            trail[proxy.latestSegment][0] = trailYaw;
            trail[proxy.latestSegment][1] = player.getY();
        }
    }

    /** A sniffer's rest: nose to the ground when settled, which is as close as one comes to lying down. */
    private static void syncSniffer(SnifferEntity proxy, PlayerEntity player) {
        proxy.startState(player.isSneaking() ? SnifferEntity.State.SCENTING : SnifferEntity.State.IDLING);
    }

    /**
     * Puts the player's gear on the morph.
     *
     * <p>A skeleton morph holding nothing while the player is visibly drawing a bow is the giveaway
     * that undoes the whole disguise — the form has to be holding what its wearer is holding.
     * {@code equipStack} is the one call that works for every proxy: mobs keep hand and armour
     * arrays, and {@code PlayerEntity} routes it into the inventory, so a player-form morph is
     * covered by the same line.</p>
     *
     * <p>Armour goes across too. Renderers that have no armour layer — a creeper, a squid — simply
     * ignore it, so there is nothing to special-case.</p>
     */
    /**
     * Hands the form what the wearer is holding — and, for one form only, what they are wearing.
     *
     * <p><b>Armour is the tell.</b> Every biped mob in the game has an armour layer, so a zombie morph
     * turned up in the wearer's own netherite and anybody who had seen them that morning knew exactly
     * who it was. Hands are different: an item is a thing you are carrying rather than a thing you are,
     * a mob can plausibly be holding anything, and hiding them would take the sword out of a skeleton's
     * grip as well.</p>
     *
     * <p>The armour stand is the exception, and it is the whole reason the slot is passed at all: a
     * stand's entire purpose is displaying a set of armour, so a stand that shows nothing is a stand
     * with the joke taken out.</p>
     */
    private static void syncEquipment(LivingEntity proxy, PlayerEntity player) {
        boolean showsArmour = proxy instanceof ArmorStandEntity;

        for (EquipmentSlot slot : EQUIPMENT_SLOTS) {
            boolean worn = slot.getType() == EquipmentSlot.Type.ARMOR;
            proxy.equipStack(slot, worn && !showsArmour ? ItemStack.EMPTY : player.getEquippedStack(slot));
        }
    }

    /**
     * Makes the morph do what the player is doing with the item in its hands.
     *
     * <p>This is the fix for a whole family of symptoms that looked unrelated — a pillager stuck in
     * the crossbow-ready pose it never left, a skeleton that never drew its bow, no shield block, no
     * spyglass — because they all come from one gap: <b>nothing told the proxy the player was using
     * an item.</b> Copying the held stack is not enough; the pose comes from the use <em>state</em>
     * beside it.</p>
     *
     * <p>Two layers are needed, and they answer different questions:</p>
     * <ul>
     *   <li><b>The generic use state</b> ({@code LIVING_FLAGS}, active stack, time left) is what
     *       biped arm poses are read from, and it also carries the charge progress — a crossbow's
     *       winding animation is driven by how long the use has run, not by a boolean.</li>
     *   <li><b>The mob's own flags</b>, because vanilla mobs do not aim by "using an item" at all.
     *       A skeleton raises its bow off {@code isAttacking()} and a pillager cranks its crossbow
     *       off {@code isCharging()} — both set by AI goals a proxy never runs. Driving those two
     *       from the player's use covers every mob that aims, by family: {@link MobEntity} for the
     *       archers and {@link CrossbowUser} for the illagers and piglins.</li>
     * </ul>
     */
    private static void syncUsePose(LivingEntity proxy, PlayerEntity player) {
        // Written directly: setCurrentHand skips the flags on the client, which is where a proxy
        // lives. LIVING_FLAGS goes across whole, so using-item, off-hand-active and spin-attack cross
        // in one assignment and a future flag needs no change here.
        TrackedData<Byte> flags = LivingEntity.LIVING_FLAGS;

        proxy.getDataTracker().set(flags, player.getDataTracker().get(flags));
        proxy.activeItemStack = player.getActiveItem();
        proxy.itemUseTimeLeft = player.getItemUseTimeLeft();

        boolean usingItem = player.isUsingItem();

        if (proxy instanceof MobEntity mob) {
            mob.setAttacking(usingItem || isIllagerShowingWeapon(proxy, player));
        }

        if (proxy instanceof RavagerEntity ravager) {
            syncRavagerCharge(ravager, player);
        }

        if (proxy instanceof CrossbowUser user) {
            // Charging is specifically the winding, not merely holding a loaded crossbow — vanilla
            // draws those as two different poses and conflating them is what made the pillager look
            // permanently mid-reload.
            user.setCharging(usingItem && player.getActiveItem().getUseAction() == UseAction.CROSSBOW);
        }
    }

    /**
     * Whether an illager morph should be posed as though mid-fight, so its weapon is visible.
     *
     * <p>Illagers are the one family whose <em>idle</em> pose hides what they are holding: a
     * vindicator stands with its arms crossed and its axe tucked away, and only
     * {@code IllagerEntity.State.ATTACKING} brings the weapon out and lets the arms swing. So unlike
     * every other mob — where "attacking" genuinely means using an item — an illager counts as
     * attacking whenever there is something in the player's hand to show off.</p>
     *
     * <p>Pillagers are unaffected: their crossbow states are chosen before this one is consulted.</p>
     */
    private static boolean isIllagerShowingWeapon(LivingEntity proxy, PlayerEntity player) {
        return proxy instanceof IllagerEntity
                && (!player.getMainHandStack().isEmpty() || player.handSwinging);
    }

    /**
     * Gives a ravager morph its head-bump.
     *
     * <p>A ravager doesn't swing an arm — the whole lunge is driven from {@code attackTick}, which
     * vanilla sets to a fixed value on a hit and counts down. A proxy never ticks, so the countdown
     * is reconstructed from the swing the player is actually playing: full at the start of the
     * swing, zero at the end.</p>
     */
    /**
     * Raises an iron golem morph's arms over its head and brings them down.
     *
     * <p>The ravager's problem exactly — see {@code syncRavagerCharge}. A golem's attack is both arms
     * rather than one, driven from a countdown vanilla sets on a hit and decrements each tick, and a
     * proxy runs neither. Rebuilt from the swing the player is actually playing.</p>
     */
    private static void syncGolemSlam(IronGolemEntity proxy, PlayerEntity player) {
        int attackTicks = player.handSwinging
                ? Math.round((1.0F - player.handSwingProgress) * GOLEM_ATTACK_TICKS)
                : 0;

        // The model slams from this countdown, which vanilla sets in tryAttack and ticks down; a proxy
        // runs neither, so it is written from the player's swing.
        proxy.attackTicksLeft = attackTicks;
    }

    private static void syncRavagerCharge(RavagerEntity proxy, PlayerEntity player) {
        int attackTick = player.handSwinging
                ? Math.round((1.0F - player.handSwingProgress) * RAVAGER_ATTACK_TICKS)
                : 0;

        // The model's whole lunge runs from this countdown; see the golem's above.
        proxy.attackTick = attackTick;
    }

    private static final EquipmentSlot[] EQUIPMENT_SLOTS = EquipmentSlot.values();

    /** What vanilla's {@code RavagerEntity#tryAttack} sets its attack countdown to. */
    private static final int RAVAGER_ATTACK_TICKS = 10;

    /** What IronGolemEntity#tryAttack sets, and what its model counts down from. */
    private static final int GOLEM_ATTACK_TICKS = 10;

    /**
     * How far a morph will tilt its head, in degrees.
     *
     * <p><b>This is a mitigation, not a cure, and the underlying mismatch is real.</b> A player
     * looks around by <em>rotating in place</em>: the eyes stay put and the view swings. A horse or
     * a camel looks around by swinging a long neck that pivots at the shoulder, so its head sweeps a
     * bowl — the eyes physically travel, and at full player pitch range the neck ends up somewhere
     * no horse has ever put it. Nothing about a neck can be made to behave like a swivel.</p>
     *
     * <p>Damping the pitch to a range mobs actually use keeps the sweep small enough to read as a
     * glance rather than a contortion. Yaw is left alone: vanilla already keeps a player's head
     * within a sane angle of their body, so the horizontal swing is fine as it is.</p>
     */
    private static final float MAX_HEAD_PITCH = 35.0F;

    private static float clampHeadPitch(float pitch) {
        return MathHelper.clamp(pitch, -MAX_HEAD_PITCH, MAX_HEAD_PITCH);
    }
}
