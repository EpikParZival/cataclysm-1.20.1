package parzival.cataclysm.morph.client;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.CrossbowUser;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.mob.GhastEntity;
import net.minecraft.entity.mob.IllagerEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.RavagerEntity;
import net.minecraft.entity.passive.SheepEntity;
import net.minecraft.entity.passive.SnifferEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.UseAction;
import net.minecraft.util.math.MathHelper;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.mixin.morph.client.CreeperFuseAccessor;
import parzival.cataclysm.mixin.morph.client.LimbAnimatorAccessor;
import parzival.cataclysm.mixin.morph.client.LivingEntityLeanAccessor;
import parzival.cataclysm.mixin.morph.client.LivingEntityUseAccessor;
import parzival.cataclysm.mixin.morph.client.RavagerAttackAccessor;
import parzival.cataclysm.morph.MorphHolder;
import parzival.cataclysm.morph.MorphLoadout;
import parzival.cataclysm.morph.MorphNetworking;
import parzival.cataclysm.morph.MorphState;
import parzival.cataclysm.morph.MorphTransition;
import parzival.cataclysm.morph.MorphVariants;
import parzival.cataclysm.morph.client.render.MorphFormOverride;
import parzival.cataclysm.morph.illusion.MorphIllusions;

/**
 * Client half of the morph system: receives sync packets and owns the proxy entities the renderer
 * draws in place of morphed players.
 *
 * <p>Proxies are cached per player and reused. Building a fresh entity every frame would allocate
 * hard and, worse, reset the animation state every frame so nothing would ever move.</p>
 */
public final class ClientMorphs {

    /** Proxy entity per morphed player, rebuilt only when their form actually changes. */
    private static final Map<UUID, Entity> PROXIES = new HashMap<>();

    /** What each proxy was built for, so a form change can be detected. */
    private static final Map<UUID, MorphState> PROXY_FORMS = new HashMap<>();

    /** Entity id → world tick the creeper fuse was lit, so the swell can be driven from elapsed time. */
    private static final Map<Integer, Long> FUSE_START_TICK = new HashMap<>();

    /** Entity ids of sheep morphs currently shorn. */
    private static final Set<Integer> SHEARED = new HashSet<>();

    /** Entity ids of ghast morphs mid-wind-up, which swaps them to the shooting face. */
    private static final Set<Integer> SHOOTING = new HashSet<>();

    /** Entity id → world tick a sniffer started searching, so its animation can be walked through. */
    private static final Map<Integer, Long> SNIFF_START_TICK = new HashMap<>();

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
        ClientPlayNetworking.registerGlobalReceiver(MorphNetworking.MORPH_SYNC, (client, handler, buf, sender) -> {
            int entityId = buf.readVarInt();
            MorphState state = MorphState.read(buf);

            client.execute(() -> {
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
                    Cataclysm.LOGGER.warn("[Morph] Gave up applying {} to entity {} — it never appeared",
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
                if (!transition.isRunning()) {
                    holder.cataclysm$setTransition(MorphTransition.NONE);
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
                            if (player instanceof parzival.cataclysm.morph.MorphHolder holder) {
                                holder.cataclysm$putLoadout(target, loadout);
                            }
                        }
                    });
                });

        ClientPlayNetworking.registerGlobalReceiver(MorphNetworking.MORPH_ILLUSION, (client, handler, buf, sender) -> {
            int entityId = buf.readVarInt();
            byte illusion = buf.readByte();
            boolean active = buf.readBoolean();

            client.execute(() -> {
                if (illusion == MorphNetworking.ILLUSION_FUSE) {
                    if (active) {
                        FUSE_START_TICK.put(entityId, client.world == null ? 0L : client.world.getTime());
                    } else {
                        FUSE_START_TICK.remove(entityId);
                    }
                } else if (illusion == MorphNetworking.ILLUSION_SHEARED) {
                    if (active) {
                        SHEARED.add(entityId);
                    } else {
                        SHEARED.remove(entityId);
                    }
                } else if (illusion == MorphNetworking.ILLUSION_SHOOTING) {
                    if (active) {
                        SHOOTING.add(entityId);
                    } else {
                        SHOOTING.remove(entityId);
                    }
                } else if (illusion == MorphNetworking.ILLUSION_SNIFFING) {
                    if (active) {
                        SNIFF_START_TICK.put(entityId, client.world == null ? 0L : client.world.getTime());
                    } else {
                        SNIFF_START_TICK.remove(entityId);
                    }
                }
            });
        });

        // Proxies hold a reference to the ClientWorld they were built in. Leaving a world without
        // dropping them would hand the renderer entities belonging to a world that no longer exists.
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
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
            player.calculateDimensions();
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
        LOADOUTS.clear();
        PROXIES.clear();
        PROXY_FORMS.clear();
        FUSE_START_TICK.clear();
        SHEARED.clear();
        SHOOTING.clear();
        SNIFF_START_TICK.clear();
        DRAGON_LAST_AGE.clear();
        PENDING.clear();
        // Measured off models, which a resource reload can replace.
        MorphEyes.clear();
    }

    private static void discardProxy(UUID playerId) {
        PROXIES.remove(playerId);
        PROXY_FORMS.remove(playerId);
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

        Entity cached = PROXIES.get(id);
        // The world check catches a dimension change, which replaces the ClientWorld without ever
        // changing the form — a proxy still pointing at the old world would light and shadow itself
        // from terrain that is no longer loaded.
        if (cached != null
                && state.equals(PROXY_FORMS.get(id))
                && cached.getWorld() == MinecraftClient.getInstance().world) {
            return cached;
        }

        Entity built = build(state);
        if (built == null) {
            return null;
        }

        PROXIES.put(id, built);
        PROXY_FORMS.put(id, state);
        return built;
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

        for (Map.Entry<UUID, Entity> entry : PROXIES.entrySet()) {
            if (entry.getValue() == candidate) {
                MinecraftClient client = MinecraftClient.getInstance();
                if (client.world == null) return null;

                for (PlayerEntity player : client.world.getPlayers()) {
                    if (player.getUuid().equals(entry.getKey())) {
                        return player;
                    }
                }
                return null;
            }
        }

        return null;
    }

    private static Entity build(MorphState state) {
        ClientWorld world = MinecraftClient.getInstance().world;
        if (world == null) return null;

        return switch (state.kind()) {
            case ENTITY -> withVariant(state.entityType().create(world), state, world);
            case PLAYER, BLOCK, NONE -> null;
        };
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
        MorphState override = MorphFormOverride.get();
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

        if (proxy instanceof LivingEntity living) {
            // A form with no head part is turned entirely by its body — a ghast, a slime, a shulker
            // has no neck to crane. Handing those the player's body yaw leaves them staring off in
            // whatever direction their wearer last walked, ignoring where they are actually looking,
            // so the body is pointed at the look direction instead.
            // Mob forms only. MorphEyes reports "no head" for every non-entity form, so a
            // player morph used to fall in here and get its body pinned to its head yaw — which
            // is why one moved like a mannequin: a real player's body lags the head and swings
            // round to catch up, and that lag is most of what makes walking read as a person.
            boolean turnsWithBody = mobForm && !MorphEyes.hasHead(player);

            living.bodyYaw = turnsWithBody ? player.headYaw : player.bodyYaw;
            living.prevBodyYaw = turnsWithBody ? player.prevHeadYaw : player.prevBodyYaw;
            living.headYaw = player.headYaw;
            living.prevHeadYaw = player.prevHeadYaw;

            // All three limb fields are copied raw rather than through setSpeed, which shifts
            // prevSpeed on every call and made the legs twitch once per tick. See
            // LimbAnimatorAccessor — the whole of this method has to be idempotent, because it runs
            // per frame against values that only change per tick.
            LimbAnimatorAccessor target = (LimbAnimatorAccessor) (Object) living.limbAnimator;
            LimbAnimatorAccessor source = (LimbAnimatorAccessor) (Object) player.limbAnimator;
            target.cataclysm$setPos(source.cataclysm$getPos());
            target.cataclysm$setSpeed(source.cataclysm$getSpeed());
            target.cataclysm$setPrevSpeed(source.cataclysm$getPrevSpeed());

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
            LivingEntityLeanAccessor targetLean = (LivingEntityLeanAccessor) living;
            LivingEntityLeanAccessor sourceLean = (LivingEntityLeanAccessor) player;
            targetLean.cataclysm$setLeaningPitch(sourceLean.cataclysm$getLeaningPitch());
            targetLean.cataclysm$setLastLeaningPitch(sourceLean.cataclysm$getLastLeaningPitch());
            targetLean.cataclysm$setRoll(sourceLean.cataclysm$getRoll());

            // The flags the models actually branch on. isInSwimmingPose() is the pose, but plenty
            // of vanilla and modded model code asks isSwimming()/isSprinting() instead, and those
            // are tracked-data bits that nothing sets on an entity that never ticks.
            living.setSwimming(player.isSwimming());
            living.setSprinting(player.isSprinting());

            // A player form is drawn from its POSE, not from that flag: PlayerEntityModel reads
            // isInSneakingPose(), which is getPose() == CROUCHING. Vanilla sets the pose in
            // updatePose() during the entity tick and a proxy never ticks, so a sneaking player
            // morph stood bolt upright while its wearer was visibly crouched. Copying the pose
            // wholesale carries swimming, crawling, elytra and sleeping along with it.

            syncEquipment(living, player);
            syncUsePose(living, player);
        }

        if (proxy instanceof CreeperEntity creeper) {
            syncFuse(creeper, player);
        }

        if (proxy instanceof SheepEntity sheep) {
            sheep.setSheared(SHEARED.contains(player.getId()));
        }

        // GhastEntityRenderer picks its texture off this, so the angry face is one flag.
        if (proxy instanceof GhastEntity ghast) {
            ghast.setShooting(SHOOTING.contains(player.getId()));
        }

        if (proxy instanceof EnderDragonEntity dragon) {
            syncDragon(dragon, player);
        }

        if (proxy instanceof SnifferEntity sniffer) {
            syncSniffer(sniffer, player);
            return;
        }

        // Sneak settles the form — sitting, lying, puffing, whatever this mob does at rest.
        MorphPoses.apply(proxy, player);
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

    /**
     * Walks a sniffer proxy through its real search animation.
     *
     * <p>{@code startState} is public and drives the whole thing — the model's animation states are
     * wired to it, so nothing needs animating by hand. Progress is recomputed from the world clock
     * because a proxy never ticks, the same as the creeper's fuse.</p>
     *
     * <p>Handled here rather than in {@code MorphPoses} because a sniffer's rest pose and its dig
     * are the same field: whichever was set last wins, so the dig has to take precedence and return
     * before the pose code can overwrite it.</p>
     */
    private static void syncSniffer(SnifferEntity proxy, PlayerEntity player) {
        Long startedAt = SNIFF_START_TICK.get(player.getId());

        if (startedAt != null) {
            long elapsed = player.getWorld().getTime() - startedAt;
            proxy.startState(
                    elapsed < MorphIllusions.SNIFF_SEARCH_AT ? SnifferEntity.State.SNIFFING
                    : elapsed < MorphIllusions.SNIFF_DIG_AT ? SnifferEntity.State.SEARCHING
                    : elapsed < MorphIllusions.SNIFF_RISE_AT ? SnifferEntity.State.DIGGING
                    : SnifferEntity.State.RISING);
            return;
        }

        // Nose to the ground when settled, which is as close as a sniffer comes to lying down.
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
    private static void syncEquipment(LivingEntity proxy, PlayerEntity player) {
        for (EquipmentSlot slot : EQUIPMENT_SLOTS) {
            proxy.equipStack(slot, player.getEquippedStack(slot));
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
        LivingEntityUseAccessor use = (LivingEntityUseAccessor) proxy;
        TrackedData<Byte> flags = LivingEntityUseAccessor.cataclysm$livingFlags();

        proxy.getDataTracker().set(flags, player.getDataTracker().get(flags));
        use.cataclysm$setActiveItemStack(player.getActiveItem());
        use.cataclysm$setItemUseTimeLeft(player.getItemUseTimeLeft());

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
    private static void syncRavagerCharge(RavagerEntity proxy, PlayerEntity player) {
        int attackTick = player.handSwinging
                ? Math.round((1.0F - player.handSwingProgress) * RAVAGER_ATTACK_TICKS)
                : 0;

        ((RavagerAttackAccessor) proxy).cataclysm$setAttackTick(attackTick);
    }

    /**
     * Drives a fusing creeper morph's swell and white flash.
     *
     * <p>The proxy is a real {@code CreeperEntity}, so vanilla's own fuse animation is already
     * sitting there wired to two private fields — writing them is the entire illusion, and it looks
     * exactly right because it is the same code path a real creeper uses. Nothing ticks a proxy, so
     * the progress is recomputed from the world clock instead of being counted up.</p>
     */
    private static void syncFuse(CreeperEntity proxy, PlayerEntity player) {
        Long litAt = FUSE_START_TICK.get(player.getId());
        CreeperFuseAccessor fuse = (CreeperFuseAccessor) proxy;

        if (litAt == null) {
            fuse.cataclysm$setLastFuseTime(0);
            fuse.cataclysm$setCurrentFuseTime(0);
            return;
        }

        int elapsed = (int) Math.min(player.getWorld().getTime() - litAt, MorphIllusions.FUSE_TICKS);
        fuse.cataclysm$setLastFuseTime(Math.max(elapsed - 1, 0));
        fuse.cataclysm$setCurrentFuseTime(elapsed);
    }

    private static final EquipmentSlot[] EQUIPMENT_SLOTS = EquipmentSlot.values();

    /** What vanilla's {@code RavagerEntity#tryAttack} sets its attack countdown to. */
    private static final int RAVAGER_ATTACK_TICKS = 10;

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
