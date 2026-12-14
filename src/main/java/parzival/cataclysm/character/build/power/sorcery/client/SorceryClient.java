package parzival.cataclysm.character.build.power.sorcery.client;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.Ownable;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.spell_engine.api.spell.fx.ParticleGroup;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.character.build.power.PowerNetworking;
import parzival.cataclysm.character.build.power.client.ClientPowerSlots;
import parzival.cataclysm.character.build.power.client.PowerKeybindHandler;
import parzival.cataclysm.character.build.power.sorcery.EnergyBoltEntity;
import parzival.cataclysm.character.build.power.sorcery.Sorcery;
import parzival.cataclysm.character.build.power.sorcery.SorceryEffects;
import parzival.cataclysm.character.build.power.telekinesis.client.TelekinesisClient;
import parzival.cataclysm.combat.Combo;
import parzival.cataclysm.client.fx.CataclysmScreenShakeClient;

/**
 * Sorcery on the client: what each caster is doing ({@link Sorcery#STATE}) and each clash
 * ({@link Sorcery#CLASH}), as the server says; the right-click that parries and raises the shield; middle
 * mouse and the wheel, which charge a bolt held on X; the wheel, which resizes the bubble (and otherwise
 * scrolls the hotbar as ever);
 * being in a clash (a heavy, gliding view that the beam pulls back towards where it meets the others and
 * resists being hauled out from it, the ground slick under you, dragged as the meeting point is swung,
 * thrown apart as it starts, shaking hardest at the heavy parts); the casting arms; and being paralysed or
 * held yourself. Everything drawn in the world is {@link SorceryVisuals}, the glow on the casting arm
 * {@link SorceryArmGlow}, the clash's circles and the tug's arrow {@link SorceryClashGame}, the chain
 * {@link SorceryCombo}, the sound {@link SorceryAudio}, a clash of five's crystal {@link SorceryCrystal}. The mana bar
 * is the XP bar.
 */
public final class SorceryClient {

    /** Branches near the beam's tip. */
    static final int LEGS = 3;

    /** What a caster is doing, as last told, and what their visuals carry from one frame to the next. */
    static final class Seen {
        int flags;
        int colour = 0xB48CFF;
        /** Their accent: sparks, arcs and the pixels that flash. */
        int colour2 = 0xE0C8FF;
        float beamRange = 20.0F;
        float beamExtend = 2.0F;
        float bubbleRadius = 1.6F;
        /** Whether it last grew (1) or shrank (-1), for which way its sparks go while it changes size. */
        int resizeDirection = 1;
        /** The clash they are in, -1 for none; where its beams meet, as drawn this frame. */
        int clash = -1;
        @Nullable Vec3d clashPoint;
        /** The bolt in the hand's size as told, and as drawn, easing after it. */
        float charge;
        float shownCharge;
        /** What the beam is on; -1 for nothing living (the beam only clashes now). */
        int target = -1;
        /** What the bubble can still take, 0 to 1. (How it forms is the caster's style's: PowerStyle#formation.) */
        float integrity = 1.0F;
        /** Who a parry's answer is owed on, -1 for nobody, and until when (client ticks). */
        int riposte = -1;
        int riposteUntil;
        int chargeStart;
        int parryStart = -1000;
        /** Where the last parry struck, from their feet, and which way it came from; and when. */
        @Nullable Vec3d parryAt;
        @Nullable Vec3d parryNormal;
        int parryHit = -1000;
        int beamStart;
        int bubbleStart;
        /** When the bubble was let go of, for it to come apart; -1 while it is up, or once it broke. */
        int bubbleEnd = -1;
        /** Broken, told before the state that says it is down. */
        boolean shattered;
        int shieldFlashUntil;
        int mendStart;
        /**
         * The arm's flare (2026-10-21: "when you shoot a stun, or anything magic really, even a power-inflicted
         * punch, have the magic show in the arm briefly"): from when, how strong, and whether both arms.
         */
        float flareAt = -1000.0F;
        float flare;
        boolean flareBoth;

        /** The beam's tip as last drawn, a moment behind where it is aimed. */
        @Nullable Vec3d tip;
        long tipNanos;
        /** Where the beam holds on to a block, until the aim has moved far enough for it to step. */
        @Nullable Vec3d anchor;
        /** The beam as last drawn, hand to tip, and the two ways across it, for when it goes out. */
        @Nullable Vec3d[] path;
        @Nullable Vec3d pathSide;
        @Nullable Vec3d pathUp;
        boolean beamHit;

        /** The branches near the tip: how far along the beam each starts, where it holds on, until when. */
        final float[] legAlong = new float[LEGS];
        /** A point in the world, or from {@link #legOn}'s feet when it holds on to someone. */
        final Vec3d[] legFoot = new Vec3d[LEGS];
        final int[] legOn = {-1, -1, -1};
        final int[] legUntil = new int[LEGS];

        /** The last few hits on the bubble: which way they came from, and when. */
        final Vec3d[] rippleFrom = new Vec3d[4];
        final float[] rippleAt = new float[4];
        int nextRipple;
    }

    /** A clash, as the server last said: who is in it, where their beams meet, how hard it is fought. */
    static final class ClashSeen {
        final int id;
        int[] members = new int[0];
        /** How hard each member's beam is pushing, 0 to 1, in the members' order: bent beams push less. */
        float[] strengths = new float[0];
        Vec3d point = Vec3d.ZERO;
        /** Where it is drawn, easing after where it is, so it glides between the server's ticks. */
        @Nullable Vec3d shown;
        long shownNanos;
        /** Where it was when your own drag was last worked out. */
        @Nullable Vec3d dragFrom;
        float struggle;
        /** Ticks since five came into it, -1 for not; how many it takes to go off. */
        int overload = -1;
        int overloadTicks = 70;
        boolean wardBeam;
        int age;
        /** When this client first heard of it, and last did. */
        int firstSeen;
        int heard;

        ClashSeen(int id) {
            this.id = id;
        }

        // A ward channel has one caster, but the shield still pushes back against the beam.
        boolean isSoloBeam() {
            return members.length == 1 && !wardBeam;
        }

        boolean has(int entity) {
            for (int member : members) if (member == entity) return true;
            return false;
        }

        /** How hard {@code entity}'s beam is pushing, 1 for one not in it. */
        float strengthOf(int entity) {
            for (int i = 0; i < members.length && i < strengths.length; i++) if (members[i] == entity) return strengths[i];
            return 1.0F;
        }

        /** How far it has swelled towards going off, 0 to 1; 0 for a clash of fewer than five. */
        float overloaded(float tickDelta) {
            return overload < 0 ? 0.0F : MathHelper.clamp((overload + tickDelta) / Math.max(1, overloadTicks), 0.0F, 1.0F);
        }

        /**
         * How far into its breath it is, 0 to 1: the last moments before it goes off, when everything is
         * drawn into its heart and it goes quiet (see {@code Sorcery.tear}).
         */
        float breath(float tickDelta) {
            return MathHelper.clamp((overloaded(tickDelta) - 0.93F) / 0.07F, 0.0F, 1.0F);
        }

        /** Where it is drawn now, gliding after the server's point. */
        Vec3d shown() {
            long now = System.nanoTime();
            if (shown == null || shown.squaredDistanceTo(point) > 64.0D) {
                shown = point;
            } else {
                float seconds = Math.min(0.1F, (now - shownNanos) / 1.0E9F);
                shown = shown.lerp(point, 1.0D - Math.exp(-seconds / 0.06D));
            }
            shownNanos = now;
            return shown;
        }
    }

    static final Map<Integer, Seen> SEEN = new HashMap<>();
    static final Map<Integer, ClashSeen> CLASHES = new HashMap<>();

    /** Client ticks since joining. Every animation runs off this. */
    static int ticks;
    private static boolean useSent;
    /** The slot right-click was taken on: changing slot lets go of it. */
    private static int useSlot;
    /** Middle mouse told down while a bolt is held, charging it; told up again when either is let go of. */
    private static boolean middleSent;

    /** Your view's own turning in a clash, degrees a second, and when it was last moved. */
    private static float cameraYaw;
    private static float cameraPitch;
    private static long cameraNanos;
    /** How slippery the ground is while you are in a clash: slick as it starts, heavy after. */
    private static final float CLASH_SLIP = 0.8F;
    private static final float OPENING_SLIP = 0.93F;
    private static final int OPENING_TICKS = 30;
    /**
     * How much of the meeting point's swing across your beam drags you with it: a touch (2026-10-20: at
     * 0.3, with the beam pulling the view after the point and an echo aiming after you, it spun players in
     * circles).
     */
    private static final double DRAG = 0.04D;

    private SorceryClient() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(Sorcery.STATE, (client, handler, buf, sender) -> {
            int id = buf.readVarInt();
            int flags = buf.readVarInt();
            int colour = buf.readInt();
            int colour2 = buf.readInt();
            float bubbleRadius = buf.readFloat();
            int clash = buf.readVarInt();
            float charge = buf.readFloat();
            float integrity = buf.readFloat();
            int riposte = buf.readVarInt();
            int riposteLeft = buf.readVarInt();
            client.execute(() -> state(client, id, flags, colour, colour2, bubbleRadius, clash, charge, integrity,
                    riposte, riposteLeft));
        });
        ClientPlayNetworking.registerGlobalReceiver(Sorcery.CLASH, (client, handler, buf, sender) -> {
            int id = buf.readVarInt();
            int count = buf.readVarInt();
            int[] members = new int[count];
            float[] strengths = new float[count];
            for (int i = 0; i < count; i++) {
                members[i] = buf.readVarInt();
                strengths[i] = (buf.readByte() & 0xFF) / 255.0F;
            }
            Vec3d point = new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble());
            float struggle = buf.readFloat();
            int overload = buf.readVarInt();
            int age = buf.readVarInt();
            int overloadTicks = buf.readVarInt();
            boolean wardBeam=buf.isReadable()&&buf.readBoolean();
            client.execute(() -> {
                if (count == 0) {
                    CLASHES.remove(id);
                    return;
                }
                ClashSeen clash = CLASHES.computeIfAbsent(id, key -> {
                    ClashSeen seen = new ClashSeen(key);
                    seen.firstSeen = ticks;
                    return seen;
                });
                clash.members = members;
                clash.strengths = strengths;
                clash.point = point;
                clash.struggle = struggle;
                clash.overload = overload;
                clash.age = age;
                clash.overloadTicks = overloadTicks;
                clash.wardBeam=wardBeam;
                clash.heard = ticks;
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(Sorcery.EVENT, (client, handler, buf, sender) -> {
            int id = buf.readVarInt();
            byte kind = buf.readByte();
            Vec3d at = new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble());
            Vec3d from = new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble());
            int other = buf.readVarInt();
            float power = buf.readFloat();
            int[] colours = new int[Math.min(64, buf.readVarInt())];
            for (int i = 0; i < colours.length; i++) colours[i] = buf.readInt();
            client.execute(() -> {
                // Drawn crackling or calm by whose moment it is (2026-12-12: SorceryVisuals.electric).
                SorceryVisuals.forMoment(id, other);
                try {
                    event(client, id, kind, at, from, other, power, colours);
                } finally {
                    SorceryVisuals.momentDone();
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(Sorcery.COMBO, (client, handler, buf, sender) -> {
            int chain = buf.readVarInt();
            float multiplier = buf.readFloat();
            byte move = buf.readByte();
            int left = buf.readVarInt();
            int window = buf.readVarInt();
            byte kind = buf.readByte();
            float dealt = buf.readFloat();
            boolean held = buf.readBoolean();
            boolean spun = buf.readBoolean();
            float waits = buf.readFloat();
            boolean aerial = buf.readBoolean();
            int primary = buf.readInt();
            int secondary = buf.readInt();
            byte finisher = buf.readByte();
            client.execute(() -> {
                SorceryCombo.told(chain, multiplier, move, left, window, kind, dealt, held, spun, waits, aerial, primary, secondary);
                if (finisher >= 0) SorceryCombo.finished(finisher);
            });
        });
        // A combo made of combos going off, anyone's: its burst, where it went off.
        ClientPlayNetworking.registerGlobalReceiver(Combo.FINISHER, (client, handler, buf, sender) -> {
            int id = buf.readVarInt();
            byte which = buf.readByte();
            Vec3d at = new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble());
            int primary = buf.readInt();
            int secondary = buf.readInt();
            client.execute(() -> SorceryVisuals.finisher(id, which, at, primary, secondary));
        });

        ClientPlayNetworking.registerGlobalReceiver(Combo.COOLDOWNS, (client, handler, buf, sender) -> {
            int count = Math.min(Combo.WAITS, buf.readVarInt());
            int[] ids = new int[count];
            int[] left = new int[count];
            int[] lengths = new int[count];
            for (int i = 0; i < count; i++) {
                ids[i] = buf.readByte();
                left[i] = buf.readVarInt();
                lengths[i] = buf.readVarInt();
            }
            int colour = buf.readInt();
            client.execute(() -> SorceryCooldowns.toldCombo(ids, left, lengths, colour));
        });

        ClientPlayNetworking.registerGlobalReceiver(Sorcery.COOLDOWNS, (client, handler, buf, sender) -> {
            int count = Math.min(Sorcery.WAITS, buf.readVarInt());
            int[] ids = new int[count];
            int[] left = new int[count];
            int[] lengths = new int[count];
            for (int i = 0; i < count; i++) {
                ids[i] = buf.readByte();
                left[i] = buf.readVarInt();
                lengths[i] = buf.readVarInt();
            }
            client.execute(() -> SorceryCooldowns.told(ids, left, lengths));
        });

        ClientTickEvents.END_CLIENT_TICK.register(SorceryClient::tick);
        // Last, after everything else in the world: see SorceryVisuals.
        WorldRenderEvents.BEFORE_ENTITIES.register(SorceryHand::view);
        WorldRenderEvents.LAST.register(SorceryVisuals::render);
        SorceryArmGlow.register();
        SorceryWeaponGlow.register();
        HudRenderCallback.EVENT.register(SorceryClashGame::render);
        HudRenderCallback.EVENT.register(SorceryCombo::render);
        HudRenderCallback.EVENT.register(SorceryCooldowns::render);
        Sorcery.clientSlip = SorceryClient::slip;
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            SEEN.clear();
            CLASHES.clear();
            FROZEN.clear();
            HIDDEN.clear();
            SorceryVisuals.clear();
            SorceryFall.clear();
            SorceryClashGame.clear();
            SorceryCombo.clear();
            SorceryCooldowns.clear();
            SorceryAudio.clear();
            useSent = false;
            middleSent = false;
            ticks = 0;
            cameraYaw = 0.0F;
            cameraPitch = 0.0F;
        });
    }

    private static void state(MinecraftClient client, int id, int flags, int colour, int colour2, float bubbleRadius, int clash,
                              float charge, float integrity, int riposte, int riposteLeft) {
        Seen seen = SEEN.computeIfAbsent(id, unused -> new Seen());
        int was = seen.flags;
        if (rose(was, flags, Sorcery.LOADED)) {
            seen.chargeStart = ticks;
            seen.shownCharge = 0.0F;
        }
        if (rose(was, flags, Sorcery.PARRY)) {
            flare(id, 0.7F, true);
            seen.parryStart = ticks;
            seen.parryAt = null;
        }
        if (rose(was, flags, Sorcery.BEAM)) {
            seen.beamStart = ticks;
            seen.tip = null;
            seen.tipNanos = 0L;
            seen.anchor = null;
            Arrays.fill(seen.legUntil, 0);
            if (client.world != null && client.world.getEntityById(id) instanceof LivingEntity caster) {
                SorceryVisuals.beamOut(seen, caster);
            }
        }
        if (fell(was, flags, Sorcery.BEAM)) SorceryVisuals.collapse(seen);
        if (rose(was, flags, Sorcery.BUBBLE)) {
            seen.bubbleStart = ticks;
            seen.bubbleEnd = -1;
        }
        if (fell(was, flags, Sorcery.BUBBLE)) {
            seen.bubbleEnd = seen.shattered ? -1 : ticks;
            seen.shattered = false;
        }
        if (rose(was, flags, Sorcery.MENDING)) seen.mendStart = ticks;
        if (Math.abs(bubbleRadius - seen.bubbleRadius) > 0.01F) seen.resizeDirection = bubbleRadius > seen.bubbleRadius ? 1 : -1;
        seen.flags = flags;
        seen.colour = colour;
        seen.colour2 = colour2;
        seen.bubbleRadius = bubbleRadius;
        seen.clash = clash;
        if (clash < 0) seen.clashPoint = null;
        seen.charge = charge;
        seen.integrity = integrity;
        seen.riposte = riposte;
        seen.riposteUntil = ticks + riposteLeft;
    }

    /** Whether any of {@code flag}'s bits came on, from none of them. */
    private static boolean rose(int was, int now, int flag) {
        return (now & flag) != 0 && (was & flag) == 0;
    }

    private static boolean fell(int was, int now, int flag) {
        return (now & flag) == 0 && (was & flag) != 0;
    }

    // -------------------------------------------------------------------------
    // Right-click, left-click, the wheel
    // -------------------------------------------------------------------------

    /**
     * From {@code MinecraftClientSorceryMixin}: right-click went through every hand without anything
     * using it. On the Sorcery slot, that parries at once, and held on raises the shield; on telekinesis's, held
     * on, it holds up the barrier.
     */
    public static void unclaimedUse() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (useSent || client.player == null || !claimsUse(client)) return;
        useSent = true;
        useSlot = client.player.getInventory().selectedSlot;
        PowerKeybindHandler.send(PowerNetworking.BUTTON_USE_DOWN, 0);
    }

    /** Whether right-click on the selected slot is a power's: Sorcery's parry and shield, telekinesis's barrier. */
    private static boolean claimsUse(MinecraftClient client) {
        return onSorcerySlot(client) || TelekinesisClient.onSlot(client);
    }

    /**
     * From {@code MouseSorceryMixin}: the wheel turned {@code amount} notches (up positive). While a bolt is
     * held on X it charges the bolt up or down (as middle mouse held does: either, 2026-10-21); with the
     * bubble up it makes the bubble bigger or smaller. Either way the hotbar does not scroll.
     */
    public static boolean scroll(double amount) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!holdingBolt(client) && !bubbleUp(client)) return false;
        int steps = (int) amount;
        if (steps == 0) return true;
        PowerKeybindHandler.send(steps > 0 ? PowerNetworking.BUTTON_SCROLL_UP : PowerNetworking.BUTTON_SCROLL_DOWN,
                Math.abs(steps));
        client.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME,
                steps > 0 ? 1.5F : 1.0F));
        return true;
    }

    /** The bubble up on the Sorcery slot, as the server last said. */
    private static boolean bubbleUp(MinecraftClient client) {
        if (client.player == null || client.currentScreen != null || !onSorcerySlot(client)) return false;
        Seen own = SEEN.get(client.player.getId());
        return own != null && (own.flags & Sorcery.BUBBLE) != 0;
    }

    /**
     * From {@code MinecraftClientSorceryMixin}: a left-click whose aim meets someone else's bubble, from
     * outside it, within reach and before anything else, strikes the bubble ({@link Sorcery#BUBBLE_STRIKE}).
     * A big one keeps everyone out of reach of who is in it, so the swing had nothing to land on (2026-10-21).
     * True if it did, and nothing else is attacked.
     */
    public static boolean strikeBubble(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || player.isSpectator() || client.attackCooldown > 0) return false;
        Vec3d eye = player.getCameraPosVec(client.getTickDelta());
        Vec3d look = player.getRotationVec(client.getTickDelta());
        double limit = player.isCreative() ? 5.0D : 3.0D;
        HitResult aimed = client.crosshairTarget;
        if (aimed != null && aimed.getType() != HitResult.Type.MISS) limit = Math.min(limit, aimed.getPos().distanceTo(eye));
        int struck = -1;
        double nearest = limit + 0.05D;
        for (Map.Entry<Integer, Seen> entry : SEEN.entrySet()) {
            Seen seen = entry.getValue();
            if ((seen.flags & Sorcery.BUBBLE) == 0 || seen.shattered || entry.getKey() == player.getId()) continue;
            if (!(client.world.getEntityById(entry.getKey()) instanceof PlayerEntity holder)) continue;
            Vec3d from = eye.subtract(holder.getBoundingBox().getCenter());
            double radius = seen.bubbleRadius;
            double outside = from.lengthSquared() - radius * radius;
            // From inside it, a swing lands on whoever it is at, as ever.
            if (outside <= 0.0D) continue;
            double along = from.dotProduct(look);
            double square = along * along - outside;
            if (square < 0.0D) continue;
            double distance = -along - Math.sqrt(square);
            if (distance < 0.0D || distance > nearest) continue;
            nearest = distance;
            struck = entry.getKey();
        }
        if (struck < 0) return false;
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(struck);
        ClientPlayNetworking.send(Sorcery.BUBBLE_STRIKE, buf);
        player.swingHand(Hand.MAIN_HAND);
        player.resetLastAttackedTicks();
        return true;
    }

    /** From {@code MinecraftClientSorceryMixin}: middle mouse charges a held bolt, so it picks no block meanwhile. */
    public static boolean pickBlocked() {
        return holdingBolt(MinecraftClient.getInstance());
    }

    /** X held on the Sorcery slot, with no screen open: a bolt in the hand. */
    private static boolean holdingBolt(MinecraftClient client) {
        return client.player != null && client.currentScreen == null && onSorcerySlot(client)
                && PowerKeybindHandler.primary() != null && PowerKeybindHandler.primary().isPressed();
    }

    public static boolean onSorcerySlot(MinecraftClient client) {
        return client.player != null
                && Sorcery.SPELL_ID.equals(ClientPowerSlots.spellFor(client.player.getInventory().selectedSlot));
    }

    // -------------------------------------------------------------------------
    // Every tick
    // -------------------------------------------------------------------------

    private static void tick(MinecraftClient client) {
        ticks++;
        if (useSent && (client.player == null || !client.options.useKey.isPressed() || !claimsUse(client)
                || client.player.getInventory().selectedSlot != useSlot || client.currentScreen != null)) {
            useSent = false;
            PowerKeybindHandler.send(PowerNetworking.BUTTON_USE_UP, 0);
        }

        // Hauling the view in a clash shakes it, as hard as it is hauled.
        if (client.player != null && strain > 4.0F && ownClash(client) != null) {
            CataclysmScreenShakeClient.addShake(client.player.getEyePos(), Math.min(1.2F, strain * STRAIN_SHAKE), 4.0F, 3);
        }
        boolean charging = client.player != null && holdingBolt(client) && client.options.pickItemKey.isPressed();
        if (charging != middleSent) {
            middleSent = charging;
            PowerKeybindHandler.send(charging ? PowerNetworking.BUTTON_MIDDLE_DOWN : PowerNetworking.BUTTON_MIDDLE_UP, 0);
        }

        if (client.world == null) return;
        SEEN.keySet().removeIf(id -> client.world.getEntityById(id) == null);
        CLASHES.values().removeIf(clash -> ticks - clash.heard > 40);
        for (Seen seen : SEEN.values()) seen.shownCharge += (seen.charge - seen.shownCharge) * 0.5F;
        FROZEN.keySet().removeIf(id -> !SorceryVisuals.stunnedNow(id));
        HIDDEN.values().removeIf(at -> ticks - at > 200);
        if (client.player != null) {
            feel(client, client.player);
            strain(client, client.player);
        }
        SorceryVisuals.tick(client);
        SorceryFall.tick(client);
        SorceryAudio.tick(client);
    }

    /** From {@code MinecraftClientSorceryMixin}: whether you are in a clash, where left-click strikes and does nothing else. */
    public static boolean inClash() {
        return ownClash(MinecraftClient.getInstance()) != null;
    }

    /** The clash you are in, if you are in one. */
    @Nullable
    static ClashSeen ownClash(MinecraftClient client) {
        if (client.player == null) return null;
        Seen own = SEEN.get(client.player.getId());
        if (own == null || own.clash < 0 || (own.flags & Sorcery.BEAM) == 0) return null;
        return CLASHES.get(own.clash);
    }

    /**
     * Being in a clash, felt. The meeting point swinging across your beam drags you with it over the slick
     * ground. The view shakes, and hard at the heavy parts (2026-10-21, asked for): the harder it is fought,
     * the more your own beam is bent, the nearer the point is to you, the further you are hauling your view
     * out against the beam, and most of all as it swells to go off. With the point on your side, a
     * heartbeat, faster the nearer it gets, each beat a thump of the view.
     */
    private static void feel(MinecraftClient client, ClientPlayerEntity player) {
        ClashSeen clash = ownClash(client);
        if (clash == null) {
            return;
        }
        if (clash.isSoloBeam()) {
            // A beam of one's own: it shakes the arm and the view, steadily, and drags nothing.
            CataclysmScreenShakeClient.addShake(player.getEyePos(), 0.32F, 3.0F, 2);
            return;
        }
        float strain = 1.0F - clash.strengthOf(player.getId());
        float danger = danger(client, player, clash);
        float lean = MathHelper.clamp(lean(player, clash.shown()) / 30.0F, 0.0F, 1.0F);
        if (danger > 0.3F && clash.overload < 0) {
            int every = Math.round(MathHelper.lerp((danger - 0.3F) / 0.7F, 15.0F, 6.0F));
            if (ticks - lastBeat >= every) {
                lastBeat = ticks;
                SorceryAudio.personal(SoundEvents.ENTITY_WARDEN_HEARTBEAT, 0.8F + 0.4F * danger, 0.8F + 0.5F * danger);
                CataclysmScreenShakeClient.addShake(player.getEyePos(), 0.45F + 0.8F * danger, 3.0F, 4);
            }
        }
        float heavy = 0.5F * clash.struggle + 0.75F * strain + 0.9F * danger * danger + 0.35F * lean;
        Vec3d point = clash.point;
        if (clash.dragFrom != null) {
            Vec3d moved = point.subtract(clash.dragFrom);
            Vec3d beam = point.subtract(player.getEyePos());
            if (beam.lengthSquared() > 1.0E-4D && moved.lengthSquared() < 1.0D) {
                Vec3d along = beam.normalize();
                Vec3d across = moved.subtract(along.multiply(moved.dotProduct(along)));
                player.addVelocity(across.x * DRAG, 0.0D, across.z * DRAG);
            }
        }
        clash.dragFrom = point;
        float turning = (Math.abs(cameraYaw) + Math.abs(cameraPitch)) / 40.0F;
        float shake = (0.18F + heavy + 0.25F * MathHelper.clamp(turning, 0.0F, 1.0F) + 1.6F * clash.overloaded(0.0F))
                * (1.0F - 0.8F * clash.breath(0.0F));
        CataclysmScreenShakeClient.addShake(player.getEyePos(), shake, 3.0F, 2);
    }

    private static int lastBeat;

    /**
     * How near a clash's meeting point is to {@code player}'s hand: 0 while it is in the middle or past it on
     * the others' side, rising to 1 at their hand.
     */
    static float danger(MinecraftClient client, PlayerEntity player, ClashSeen clash) {
        if (client.world == null) return 0.0F;
        double mine = Sorcery.handOf(player).distanceTo(clash.point);
        double theirs = 0.0D;
        int others = 0;
        for (int id : clash.members) {
            if (id == player.getId() || !(client.world.getEntityById(id) instanceof LivingEntity other)) continue;
            theirs += Sorcery.handOf(other).distanceTo(clash.point);
            others++;
        }
        if (others == 0) return 0.0F;
        theirs /= others;
        return (float) MathHelper.clamp(1.0D - mine / Math.max(0.01D, (mine + theirs) * 0.5D), 0.0D, 1.0D);
    }

    /** How far {@code player}'s view is turned off {@code point}, in degrees. */
    static float lean(PlayerEntity player, Vec3d point) {
        Vec3d to = point.subtract(player.getEyePos());
        if (to.lengthSquared() < 1.0E-4D) return 0.0F;
        double cos = MathHelper.clamp(to.normalize().dotProduct(player.getRotationVec(1.0F)), -1.0D, 1.0D);
        return (float) Math.toDegrees(Math.acos(cos));
    }

    /**
     * Pouring everything into the bubble: the view shakes the whole time, harder as it goes past whole.
     */
    private static void strain(MinecraftClient client, ClientPlayerEntity player) {
        Seen own = SEEN.get(player.getId());
        if (own == null || (own.flags & Sorcery.MENDING) == 0) return;
        float over = MathHelper.clamp(own.integrity - 1.0F, 0.0F, 1.0F);
        CataclysmScreenShakeClient.addShake(player.getEyePos(), 0.35F + 0.45F * over, 3.0F, 2);
    }

    /** {@link Sorcery#clientSlip}: your own ground slick in a clash, slicker as it starts. */
    private static float slip(LivingEntity entity, float normal) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (entity != client.player) return normal;
        ClashSeen clash = ownClash(client);
        if (clash == null || clash.isSoloBeam()) return normal;
        return ticks - clash.firstSeen < OPENING_TICKS ? OPENING_SLIP : Math.max(normal, CLASH_SLIP);
    }

    // -------------------------------------------------------------------------
    // Moments, as the server tells them
    // -------------------------------------------------------------------------

    private static int colour(int[] colours, int index, int fallback) {
        return index < colours.length ? colours[index] : fallback;
    }

    private static void event(MinecraftClient client, int id, byte kind, Vec3d at, Vec3d from, int otherId, float power,
                              int[] colours) {
        if (client.world == null) return;
        Seen seen = SEEN.get(id);
        int colour = seen != null ? seen.colour : colour(colours, 0, 0xFFFFFF);
        Seen other = otherId >= 0 ? SEEN.get(otherId) : null;
        int theirs = colour(colours, 0, other != null ? other.colour : 0xFFFFFF);
        int theirs2 = colour(colours, 1, other != null ? other.colour2 : 0xFFFFFF);
        Entity entity = client.world.getEntityById(id);
        ClientPlayerEntity player = client.player;
        switch (kind) {
            case Sorcery.EVENT_PARRIED -> {
                if (seen != null && entity != null) SorceryVisuals.parried(seen, entity, at, from);
                SorceryVisuals.flash(at, colour, 6, 1.4F);
                SorceryVisuals.burst(at, colour, 18, 0.22D);
            }
            case Sorcery.EVENT_SHIELD_HIT -> {
                if (seen != null && entity instanceof LivingEntity living) {
                    seen.shieldFlashUntil = ticks + 5;
                    SorceryVisuals.ripple(seen, living, at);
                }
            }
            case Sorcery.EVENT_SHATTER -> {
                SorceryVisuals.flash(at, colour, 8, 2.2F);
                if (seen != null) {
                    // Usually told before the state that says the bubble is down; it must not fade as well.
                    seen.shattered = (seen.flags & Sorcery.BUBBLE) != 0;
                    seen.bubbleEnd = -1;
                    SorceryVisuals.shatter(seen, at);
                }
            }
            case Sorcery.EVENT_BURNOUT -> {
                for (int i = 0; i < 12; i++) {
                    client.world.addParticle(ParticleTypes.SMOKE, at.x + (client.world.random.nextDouble() - 0.5D) * 0.6D,
                            at.y + client.world.random.nextDouble() * 0.6D, at.z + (client.world.random.nextDouble() - 0.5D) * 0.6D,
                            0.0D, 0.04D, 0.0D);
                }
            }
            case Sorcery.EVENT_DUEL_LOST -> {
                // Lightning in the winner's colour from where the beams met, into the loser.
                client.world.addParticle(ParticleTypes.EXPLOSION_EMITTER, at.x, at.y, at.z, 0.0D, 0.0D, 0.0D);
                SorceryVisuals.lost(at, from, theirs);
                if (entity == player) SorceryClashGame.flash(0.6F, 14.0F);
            }
            case Sorcery.EVENT_BEAM_STRUCK -> {
                // A clash let go of with the winner's beam pointed off whoever let go: it struck behind them instead.
                client.world.addParticle(ParticleTypes.EXPLOSION_EMITTER, at.x, at.y, at.z, 0.0D, 0.0D, 0.0D);
                SorceryVisuals.lost(at, from, theirs);
            }
            case Sorcery.EVENT_OBLITERATED -> {
                if (entity != null) SorceryVisuals.obliterated(entity, theirs);
                if (entity instanceof LivingEntity living && living != player) HIDDEN.put(id, ticks);
            }
            case Sorcery.EVENT_STUNNED -> {
                if (entity != null) SorceryVisuals.stunned(entity, theirs, theirs2, Math.max(1, Math.round(power)));
            }
            case Sorcery.EVENT_PLUMMET -> {
                if (entity != null) SorceryFall.started(client, entity, from, Math.max(1, Math.round(power)), theirs, theirs2);
            }
            case Sorcery.EVENT_CRASH -> {
                // The crash shattered the stun.
                SorceryVisuals.unstun(id);
                SorceryFall.crashed(client, entity, at, from, power, otherId, theirs, theirs2);
            }
            case Sorcery.EVENT_HELD -> {
                if (entity != null) SorceryVisuals.held(entity, theirs, theirs2, Math.max(1, Math.round(power)));
            }
            case Sorcery.EVENT_RELEASED -> {
                if (entity != null) SorceryVisuals.released(entity);
            }
            case Sorcery.EVENT_FIZZLE -> SorceryVisuals.fizzled(client, at, colour);
            case Sorcery.EVENT_COLLIDE_BOLTS, Sorcery.EVENT_COLLIDE_MIXED, Sorcery.EVENT_COLLIDE_STUNS,
                    Sorcery.EVENT_COLLIDE_PROJECTILE -> {
                SorceryVisuals.firework(at, kind, power, colours.length > 0 ? colours : new int[] {colour, 0xFFFFFF});
                SorceryAudio.later(at, SoundEvents.ENTITY_FIREWORK_ROCKET_TWINKLE, 1.4F, 1.0F + client.world.random.nextFloat() * 0.2F, 16);
                SorceryAudio.later(at, SoundEvents.ENTITY_FIREWORK_ROCKET_TWINKLE_FAR, 1.0F, 1.1F, 22);
            }
            case Sorcery.EVENT_CLASH_BROKEN -> SorceryVisuals.broken(at);
            case Sorcery.EVENT_CLASH -> {
                boolean opening = power >= 1.0F;
                SorceryVisuals.clashed(at, colours, opening);
                boolean mine = player != null && (id == player.getId() || otherId == player.getId());
                if (mine && opening) {
                    // Thrown apart, sliding away over the slick ground.
                    push(player, at, 0.45D, 0.12D);
                    SorceryClashGame.flash(0.85F, 18.0F);
                } else if (player != null) {
                    double distance = player.getEyePos().distanceTo(at);
                    if (distance < 32.0D) SorceryClashGame.flash(0.5F * (float) (1.0D - distance / 32.0D), 12.0F);
                }
            }
            case Sorcery.EVENT_CLASH_JOINED -> {
                SorceryVisuals.joined(at, from, colours);
                if (entity == player && player != null) {
                    push(player, at, 0.3D, 0.08D);
                    SorceryClashGame.flash(0.6F, 12.0F);
                }
            }
            case Sorcery.EVENT_STRIKE_GREEN, Sorcery.EVENT_STRIKE_YELLOW, Sorcery.EVENT_STRIKE_RED -> {
                int zone = kind == Sorcery.EVENT_STRIKE_GREEN ? 0 : kind == Sorcery.EVENT_STRIKE_YELLOW ? 1 : 2;
                SorceryVisuals.struck(at, from, zone, colour, power);
                // In it, every strike lands in your arms: a jolt of the view, hardest for a perfect one.
                ClashSeen own = ownClash(client);
                if (own != null && own.id == otherId && player != null) {
                    CataclysmScreenShakeClient.addShake(player.getEyePos(), zone == 0 ? 1.0F : zone == 1 ? 0.25F + 0.35F * power : 0.35F,
                            3.0F, zone == 0 ? 6 : 4);
                }
            }
            case Sorcery.EVENT_IMPACT -> {
                // Told before the bolt is gone, so it can still be asked its colour, size and momentum.
                float charge = 0.0F;
                float momentum = 0.0F;
                int boltColour = 0xFFFFFF;
                if (entity instanceof EnergyBoltEntity bolt) {
                    charge = bolt.charge();
                    momentum = bolt.momentum();
                    boltColour = bolt.kind() == EnergyBoltEntity.KIND_STUN ? bolt.colour2() : bolt.colour();
                    // A bolt that has flown far is small, and lands small.
                    if (bolt.kind() == EnergyBoltEntity.KIND_BOLT) {
                        float left = 1.0F - MathHelper.clamp(bolt.age / (float) bolt.lifeTicks(), 0.0F, 1.0F);
                        charge *= left;
                        momentum *= left;
                    }
                }
                float hit = charge + momentum * 0.6F;
                SorceryVisuals.flash(at, 0xFFFFFF, 3 + Math.round(hit * 3.0F), 0.7F + hit * 0.8F);
                SorceryVisuals.burst(at, boltColour, 8 + Math.round(hit * 20.0F), 0.12D + hit * 0.15D);
            }
            case Sorcery.EVENT_SLAIN_BOLT -> {
                if (entity instanceof LivingEntity living) {
                    SorceryVisuals.blownApart(living, from, colour(colours, 0, 0xFFFFFF), colour(colours, 1, 0xFFFFFF));
                    if (living != player) HIDDEN.put(id, ticks);
                }
            }
            case Sorcery.EVENT_SLAIN_STUN -> {
                if (entity instanceof LivingEntity living) {
                    SorceryVisuals.frozenAndShattered(living, colour(colours, 0, 0xFFFFFF), colour(colours, 1, 0xFFFFFF));
                    if (living != player) HIDDEN.put(id, ticks);
                    SorceryAudio.later(living.getBoundingBox().getCenter(), SoundEvents.BLOCK_GLASS_BREAK, 1.4F, 0.6F,
                            SorceryVisuals.STATUE_TICKS);
                    SorceryAudio.later(living.getBoundingBox().getCenter(), SorceryVisuals.voiced(SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT),
                            1.2F, 1.6F, SorceryVisuals.STATUE_TICKS);
                    SorceryAudio.later(living.getBoundingBox().getCenter(), SoundEvents.BLOCK_AMETHYST_CLUSTER_BREAK, 1.2F, 0.8F,
                            SorceryVisuals.STATUE_TICKS + 1);
                }
            }
            case Sorcery.EVENT_RIPOSTE -> {
                SorceryVisuals.riposte(at, from, power, colour(colours, 0, colour), colour(colours, 1, 0xFFFFFF));
                flare(otherId, 1.0F, false);
            }
            case Sorcery.EVENT_RIPOSTE_STUN -> {
                SorceryVisuals.riposteStun(at, from, colour(colours, 0, colour), colour(colours, 1, 0xFFFFFF));
                flare(otherId, 1.0F, false);
            }
            case Sorcery.EVENT_AIR_STEP -> {
                // Your own steps are drawn the moment you take them.
                if ((player == null || id != player.getId()) && entity != null) {
                    SorceryVisuals.airStep(at, entity.getYaw(), (ticks & 1) == 0 ? 1 : -1, colour(colours, 0, colour),
                            colour(colours, 1, 0xFFFFFF));
                }
            }
            case Sorcery.EVENT_RIPOSTE_FAILED -> SorceryVisuals.riposteFailed(at, from, colour(colours, 0, colour));
            case Sorcery.EVENT_MOVE -> {
                int move = Math.round(power);
                float multiplier = colour(colours, 2, 100) / 100.0F;
                float size = colour(colours, 3, 0) / 100.0F;
                Entity victim = client.world.getEntityById(otherId);
                // The sigil the server asks for, if the hitter's style has sigils (not plainly: 2026-12-07).
                SorceryVisuals.move(move, at, from, victim, colour(colours, 0, colour), colour(colours, 1, 0xFFFFFF), multiplier, size,
                        colour(colours, 4, 0) == 1 && SorceryVisuals.style(id).sigils());
                if (move == Sorcery.MOVE_SHATTER) {
                    SorceryVisuals.unstun(otherId);
                    FROZEN.remove(otherId);
                }
                // The arm that did it flares, whatever it was: a bolt's, a kick's, a punch's.
                flare(id, big(move) ? 1.0F : 0.75F, move == Sorcery.MOVE_BURST);
                // Hit by one, you feel it too: the big ones jar the view, and a pale flash for the biggest.
                if (player != null && otherId == player.getId()) {
                    CataclysmScreenShakeClient.addShake(player.getEyePos(), (big(move) ? 1.0F : 0.4F) * (0.8F + 0.4F * (multiplier - 1.0F)),
                            3.0F, big(move) ? 7 : 4);
                    if (big(move)) SorceryClashGame.flash(0.12F, 4.0F);
                }
                // Your own hit, felt: the big ones jolt the view.
                if (entity == player && player != null) {
                    float jolt = switch (move) {
                        case Sorcery.MOVE_KICKBACK, Sorcery.MOVE_RISING_KICK, Sorcery.MOVE_LAUNCHER -> 0.5F;
                        case Sorcery.MOVE_SKY_KICK, Sorcery.MOVE_SHATTER, Sorcery.MOVE_BOLT_PUNCH -> 0.8F;
                        case Sorcery.MOVE_SMASH, Sorcery.MOVE_BLOWOUT -> 1.2F;
                        default -> 0.15F;
                    };
                    CataclysmScreenShakeClient.addShake(player.getEyePos(), jolt * (0.8F + 0.4F * (multiplier - 1.0F)), 3.0F, 5);
                    // The hit's frame: the faintest flash as the big ones land.
                    if (big(move)) SorceryClashGame.flash(0.08F + 0.04F * (multiplier - 1.0F), 3.0F);
                }
            }
            case Sorcery.EVENT_SMASH_DIVE -> {
                SorceryVisuals.smashDive(at, colour(colours, 0, colour), colour(colours, 1, 0xFFFFFF));
                flare(id, 1.0F, true);
            }
            case Sorcery.EVENT_SMASH_LAND -> {
                SorceryVisuals.smashLand(client, at, power, otherId, colour(colours, 0, colour), colour(colours, 1, 0xFFFFFF));
                if (player != null) {
                    double distance = player.getPos().distanceTo(at);
                    float heavy = Math.min(1.0F, otherId / 12.0F);
                    if (entity == player) {
                        CataclysmScreenShakeClient.addShake(player.getEyePos(), 1.2F + 1.0F * heavy, 3.0F, 10);
                        SorceryClashGame.flash(0.25F + 0.25F * heavy, 6.0F);
                    } else if (distance < power * 3.0D) {
                        CataclysmScreenShakeClient.addShake(player.getEyePos(), (float) (1.0D - distance / (power * 3.0D)) * (0.8F + heavy), 3.0F, 8);
                    }
                }
            }
            case Sorcery.EVENT_BURST -> {
                SorceryVisuals.burstOut(at, power, colour(colours, 0, colour), colour(colours, 1, 0xFFFFFF));
                flare(id, 1.0F, true);
            }
            case Sorcery.EVENT_LASH -> {
                SorceryVisuals.lash(id, at, otherId, Math.max(1, Math.round(power)), colour(colours, 0, colour), colour(colours, 1, 0xFFFFFF));
            }
            case Sorcery.EVENT_FIREWORK -> {
                SorceryVisuals.fireworkShow(at, power, colours.length > 0 ? colours : new int[] {colour, 0xFFFFFF});
                float pitch = 1.0F - 0.25F * power;
                SorceryAudio.later(at, SoundEvents.ENTITY_FIREWORK_ROCKET_TWINKLE, 2.0F, pitch, 14);
                SorceryAudio.later(at, SoundEvents.ENTITY_FIREWORK_ROCKET_TWINKLE_FAR, 1.6F, pitch + 0.1F, 20);
                SorceryAudio.later(at, SoundEvents.ENTITY_FIREWORK_ROCKET_TWINKLE, 1.4F, pitch + 0.2F, 27);
                flare(id, 1.0F, true);
            }
            case Sorcery.EVENT_FLAIR -> {
                int main = colour(colours, 0, colour);
                int accent = colour(colours, 1, 0xFFFFFF);
                // Someone not seen casting yet is seen now, for the arm and the weapon to light in their colours.
                Seen flaring = SEEN.computeIfAbsent(id, unused -> new Seen());
                flaring.colour = main;
                flaring.colour2 = accent;
                Vec3d hand = entity == player && player != null && client.options.getPerspective().isFirstPerson()
                        && client.getCameraEntity() == player ? SorceryHand.tip(client, player.getMainArm(), client.getTickDelta()) : at;
                SorceryVisuals.flair(hand, from, main, accent);
                flare(id, 1.0F, false);
                client.world.playSound(hand.x, hand.y, hand.z, SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, SoundCategory.PLAYERS,
                        0.7F, 1.5F + client.world.random.nextFloat() * 0.3F, false);
                client.world.playSound(hand.x, hand.y, hand.z, SoundEvents.ENTITY_ILLUSIONER_CAST_SPELL, SoundCategory.PLAYERS,
                        0.35F, 1.7F, false);
            }
            case Sorcery.EVENT_DUMMY_HIT -> SorceryVisuals.dummyHit(at, power, otherId, colour(colours, 0, 0xFFFFFF));
            case Sorcery.EVENT_OVERLOAD -> SorceryVisuals.overload(at, colours);
            case Sorcery.EVENT_OVERLOAD_BLAST -> {
                SorceryVisuals.overloadBlast(at, colours);
                SorceryCrystal.blast(otherId, at, colours);
                if (player != null) {
                    double distance = player.getEyePos().distanceTo(at);
                    if (distance < 80.0D) SorceryClashGame.flash((float) Math.min(1.0D, 1.3D - distance / 80.0D), 40.0F);
                }
            }
            default -> { }
        }
    }

    /** Thrown back from {@code from}, on your own client, which moves you. */
    private static void push(ClientPlayerEntity player, Vec3d from, double strength, double up) {
        Vec3d away = player.getPos().subtract(from).multiply(1.0D, 0.0D, 1.0D);
        away = away.lengthSquared() < 1.0E-4D ? player.getRotationVec(1.0F).multiply(-1.0D, 0.0D, -1.0D) : away.normalize();
        player.addVelocity(away.x * strength, up, away.z * strength);
    }

    // -------------------------------------------------------------------------
    // Paralysed, held, and the view in a clash
    // -------------------------------------------------------------------------

    /**
     * From {@code KeyboardInputSorceryMixin}, after the keys are read: paralysed, nothing moves you, not
     * walking, jumping or sneaking (the effect has already taken your speed; this takes the rest). Held,
     * you may still jump: five jumps break a hold. Pinned by a beam (2026-12-07), no walking and no jumping, as
     * long as it is on you; you may still look round, sneak and fight back (parry it into a clash).
     */
    public static void lockInput(net.minecraft.client.input.Input input) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;
        SorceryStep.input(client, client.player, input);
        boolean stunned = client.player.hasStatusEffect(SorceryEffects.STUNNED);
        boolean held = client.player.hasStatusEffect(SorceryEffects.HELD);
        boolean pinned = client.player.hasStatusEffect(SorceryEffects.PINNED);
        if (!stunned && !held && !pinned) return;
        input.movementForward = 0.0F;
        input.movementSideways = 0.0F;
        input.pressingForward = false;
        input.pressingBack = false;
        input.pressingLeft = false;
        input.pressingRight = false;
        if (stunned || pinned) input.jumping = false;
        if (stunned) input.sneaking = false;
    }

    /**
     * How hard the mouse pushes the view in a clash (degrees a second for each degree it asks for), how fast
     * it slows, how hard the beam pulls it back (degrees a second, a second, for each degree off), how fast
     * it can turn at most, and how far out from the meeting point the mouse's push is halved (a third at
     * twice that, and so on).
     */
    private static final float CAMERA_GAIN = 0.32F;
    private static final float CAMERA_DAMPING = 2.4F;
    private static final float CAMERA_TENSION = 0.45F;
    private static final float CAMERA_MAX = 40.0F;
    private static final float LEAN_RESIST = 10.0F;
    /**
     * Hauling it, you shake (2026-10-22: "it doesn't feel tough... whenever you move you shake"): how far the
     * view trembles off its course for each degree a second it turns, and the most; how much of the effort
     * shakes the screen.
     */
    private static final float TREMBLE = 0.012F;
    private static final float TREMBLE_MAX = 0.9F;
    private static final float STRAIN_SHAKE = 0.035F;
    /** How hard the view is being hauled in a clash, degrees a second, eased; for the shaking. */
    private static float strain;

    /**
     * From {@code EntitySorceryMixin}, the mouse turning your view, every frame: true if it was dealt with
     * here (and vanilla's turn is skipped). Paralysed, it does not turn at all. In a clash it is heavy: the
     * mouse only pushes it, it glides on and slows, and the beam pulls it back towards where it meets the
     * others, so swinging it is slow, hard work, and letting go lets it come back. Hauling it out away from
     * the meeting point (the tug: see {@code Sorcery.step}) is harder the further out it already is; back
     * in, it comes as easily as ever.
     */
    public static boolean look(Entity entity, double cursorDeltaX, double cursorDeltaY) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (entity != client.player || client.player == null) return false;
        ClientPlayerEntity player = client.player;
        if (player.hasStatusEffect(SorceryEffects.STUNNED)) {
            cameraYaw = 0.0F;
            cameraPitch = 0.0F;
            return true;
        }
        ClashSeen clash = ownClash(client);
        long now = System.nanoTime();
        // A beam of one's own (a clash of one, 2026-12-06) is aimed freely: nothing to haul against.
        if (clash == null || clash.isSoloBeam()) {
            cameraNanos = 0L;
            cameraYaw = 0.0F;
            cameraPitch = 0.0F;
            strain = 0.0F;
            return false;
        }
        float seconds = cameraNanos == 0L ? 0.016F : MathHelper.clamp((now - cameraNanos) / 1.0E9F, 0.0F, 0.1F);
        cameraNanos = now;
        Vec3d to = clash.shown().subtract(player.getEyePos());
        double flat = Math.sqrt(to.x * to.x + to.z * to.z);
        float wantYaw = (float) (MathHelper.atan2(to.z, to.x) * MathHelper.DEGREES_PER_RADIAN) - 90.0F;
        float wantPitch = (float) -(MathHelper.atan2(to.y, flat) * MathHelper.DEGREES_PER_RADIAN);
        float offYaw = MathHelper.wrapDegrees(player.getYaw() - wantYaw);
        float offPitch = player.getPitch() - wantPitch;

        // What the mouse asked for this frame (vanilla's 0.15 a count) only pushes: it adds speed, the
        // same in all at any frame rate; outward, against the beam, less the further out it already is.
        float pushYaw = (float) cursorDeltaX * 0.15F * CAMERA_GAIN;
        float pushPitch = (float) cursorDeltaY * 0.15F * CAMERA_GAIN;
        if (pushYaw * offYaw > 0.0F) pushYaw /= 1.0F + Math.abs(offYaw) / LEAN_RESIST;
        if (pushPitch * offPitch > 0.0F) pushPitch /= 1.0F + Math.abs(offPitch) / LEAN_RESIST;
        cameraYaw += pushYaw;
        cameraPitch += pushPitch;

        cameraYaw -= offYaw * CAMERA_TENSION * seconds;
        cameraPitch -= offPitch * CAMERA_TENSION * seconds;
        float damping = (float) Math.exp(-CAMERA_DAMPING * seconds);
        cameraYaw = MathHelper.clamp(cameraYaw * damping, -CAMERA_MAX, CAMERA_MAX);
        cameraPitch = MathHelper.clamp(cameraPitch * damping, -CAMERA_MAX, CAMERA_MAX);

        // Hauled, it trembles: the harder it turns, the more it shakes off where it is going.
        float speed = Math.abs(cameraYaw) + Math.abs(cameraPitch);
        strain = MathHelper.lerp(Math.min(1.0F, seconds * 8.0F), strain, speed);
        float tremble = Math.min(TREMBLE_MAX, speed * TREMBLE);
        float yaw = cameraYaw * seconds + (float) (Math.random() - 0.5D) * tremble;
        float pitch = cameraPitch * seconds + (float) (Math.random() - 0.5D) * tremble;
        player.setPitch(MathHelper.clamp(player.getPitch() + pitch, -90.0F, 90.0F));
        player.setYaw(player.getYaw() + yaw);
        player.prevPitch = MathHelper.clamp(player.prevPitch + pitch, -90.0F, 90.0F);
        player.prevYaw += yaw;
        if (player.getVehicle() != null) player.getVehicle().onPassengerLookAround(player);
        return true;
    }

    // -------------------------------------------------------------------------
    // Bodies: limbs locked by a stun, bodies a blast took apart
    // -------------------------------------------------------------------------

    public static final int LIMB_SPEED = 0;
    public static final int LIMB_POS = 1;
    public static final int AGE = 2;
    public static final int SWING = 3;
    public static final int BODY_YAW = 4;
    public static final int HEAD_YAW = 5;

    /** What a paralysed body's pose was when it was struck, by entity id: limbs, age, swing, body and head. */
    private static final Map<Integer, float[]> FROZEN = new HashMap<>();
    /** Bodies blown apart or shattered, by entity id, and when: not drawn while they are dead. */
    private static final Map<Integer, Integer> HIDDEN = new HashMap<>();

    /**
     * From {@code LivingEntityRendererSorceryMixin}, for each part of a body's pose as it is about to be
     * drawn: while it is paralysed, what it was as the stun struck, so its limbs stay locked where they
     * were; otherwise as it is.
     */
    public static float frozen(LivingEntity entity, int slot, float live) {
        if (!SorceryVisuals.stunnedNow(entity.getId())) return live;
        float[] values = FROZEN.computeIfAbsent(entity.getId(), id -> {
            float[] fresh = new float[6];
            Arrays.fill(fresh, Float.NaN);
            return fresh;
        });
        if (Float.isNaN(values[slot])) values[slot] = live;
        return values[slot];
    }

    /** From {@code LivingEntityRendererSorceryMixin}: a body a blast took apart is not drawn while it lies dead. */
    public static boolean hidden(LivingEntity entity) {
        return HIDDEN.containsKey(entity.getId()) && (entity.isDead() || entity.getHealth() <= 0.0F);
    }

    // -------------------------------------------------------------------------
    // Arms
    // -------------------------------------------------------------------------

    /**
     * How strongly a player's {@code arm} crackles, 0 for not at all: the casting arm while a bolt is held
     * (more as it grows) or a beam is out, both arms while mending the bubble, faintly while it is up.
     */
    static float armGlow(PlayerEntity player, Arm arm) {
        Seen seen = SEEN.get(player.getId());
        if (seen == null) return 0.0F;
        boolean casting = arm == player.getMainArm();
        float flare = flareOf(seen, casting);
        if (seen.flags == 0) return flare;
        return Math.max(flare, steadyGlow(seen, casting));
    }

    /** What the arm's flare has left, 1 as it is cast to nothing eight ticks on. */
    static float flareOf(Seen seen, boolean casting) {
        if (!casting && !seen.flareBoth) return 0.0F;
        float since = ticks + MinecraftClient.getInstance().getTickDelta() - seen.flareAt;
        if (since < 0.0F || since > 8.0F) return 0.0F;
        float left = 1.0F - since / 8.0F;
        return seen.flare * left * left;
    }

    /** {@code id}'s casting arm (or both) flares, as something of Sorcery's is cast or struck with. */
    static void flare(int id, float strength, boolean both) {
        Seen seen = SEEN.get(id);
        if (seen == null) return;
        seen.flareAt = ticks;
        seen.flare = strength;
        seen.flareBoth = both;
    }

    /** The big moves of the chain, felt the most. */
    static boolean big(int move) {
        return move == Sorcery.MOVE_KICKBACK || move == Sorcery.MOVE_LAUNCHER || move == Sorcery.MOVE_SKY_KICK
                || move == Sorcery.MOVE_RISING_KICK || move == Sorcery.MOVE_SMASH || move == Sorcery.MOVE_SHATTER
                || move == Sorcery.MOVE_COUNTER || move == Sorcery.MOVE_BURST || move == Sorcery.MOVE_SKY_BOLT
                || move == Sorcery.MOVE_SPUN_BOLT || move == Sorcery.MOVE_BOLT_PUNCH || move == Sorcery.MOVE_BLOWOUT
                || move == Sorcery.MOVE_FIREWORK;
    }

    private static float steadyGlow(Seen seen, boolean casting) {
        if ((seen.flags & Sorcery.MENDING) != 0) return 0.9F;
        if (casting && (seen.flags & Sorcery.BEAM) != 0) return 1.0F;
        if (casting && (seen.flags & Sorcery.LOADED) != 0) return 0.45F + 0.55F * MathHelper.clamp(seen.shownCharge, 0.0F, 1.0F);
        if ((seen.flags & Sorcery.BUBBLE) != 0) return 0.3F;
        return 0.0F;
    }

    /** While a status effect's particles are made ({@code BuffParticleSpawnerSorceryMixin}): those keep their own colours. */
    public static boolean untinted;

    /**
     * Whether {@code player} has Sorcery, as far as this client can tell: your own by the effect on you,
     * anyone else's by their having been seen casting.
     */
    public static boolean sorcerer(PlayerEntity player) {
        if (player == MinecraftClient.getInstance().player) return player.hasStatusEffect(SorceryEffects.SORCERY);
        return SEEN.containsKey(player.getId());
    }

    /**
     * From {@code ParticleHelperSorceryMixin}: a particle's look, tinted with the caster's main colour when a
     * sorcerer made it (cast it, swung it, or owns the projectile or cloud it comes off), as a copy; as it
     * was for anyone else, or a status effect's.
     */
    public static ParticleGroup.Appearance spellTint(ParticleGroup.Appearance appearance, @Nullable Entity source) {
        if (untinted || source == null) return appearance;
        if (!MinecraftClient.getInstance().isOnThread()) return appearance;
        PlayerEntity caster = source instanceof PlayerEntity player ? player
                : source instanceof Ownable owned && owned.getOwner() instanceof PlayerEntity owner ? owner : null;
        if (caster == null || !sorcerer(caster)) return appearance;
        ParticleGroup.Appearance tinted = appearance != null ? appearance.copy() : new ParticleGroup.Appearance();
        long alpha = tinted.color >= 0 ? tinted.color & 0xFFL : 0xFFL;
        tinted.color = ((long) (colourOf(caster) & 0xFFFFFF) << 8) | alpha;
        return tinted;
    }

    /** A player's colour as last told, {@code 0xRRGGBB}. */
    static int colourOf(PlayerEntity player) {
        Seen seen = SEEN.get(player.getId());
        return seen != null ? seen.colour : 0xB48CFF;
    }

    /**
     * From {@code BipedEntityModelSorceryMixin}: a casting player's arms. The casting arm points where
     * they look while a bolt is held, or beaming; both come up in front while parrying, holding the bubble
     * or owing a parry's answer; mending the bubble, both go up, then out to the sides, pointing up at it.
     */
    public static void pose(LivingEntity entity, BipedEntityModel<?> model) {
        if (!(entity instanceof PlayerEntity player)) return;
        Seen seen = SEEN.get(player.getId());
        if (seen == null || seen.flags == 0) return;

        boolean left = player.getMainArm() == Arm.LEFT;
        if ((seen.flags & Sorcery.MENDING) != 0) {
            float time = ticks + MinecraftClient.getInstance().getTickDelta() - seen.mendStart;
            float up = MathHelper.clamp(time / 5.0F, 0.0F, 1.0F);
            float out = MathHelper.clamp((time - 3.0F) / 5.0F, 0.0F, 1.0F);
            up = up * up * (3.0F - 2.0F * up);
            out = out * out * (3.0F - 2.0F * out);
            float pitch = MathHelper.lerp(up, -1.35F, -2.65F);
            float tremble = 0.03F * MathHelper.sin(time * 2.7F);
            model.rightArm.pitch = pitch + tremble;
            model.rightArm.yaw = 0.0F;
            model.rightArm.roll = -0.6F * out;
            model.leftArm.pitch = pitch - tremble;
            model.leftArm.yaw = 0.0F;
            model.leftArm.roll = 0.6F * out;
        } else if ((seen.flags & (Sorcery.LOADED | Sorcery.BEAM)) != 0) {
            var arm = left ? model.leftArm : model.rightArm;
            arm.pitch = model.head.pitch - MathHelper.HALF_PI;
            arm.yaw = model.head.yaw;
            arm.roll = 0.0F;
        } else if ((seen.flags & (Sorcery.BUBBLE | Sorcery.PARRY | Sorcery.RIPOSTE)) != 0) {
            model.rightArm.pitch = -1.35F + model.head.pitch * 0.5F;
            model.rightArm.yaw = -0.45F;
            model.rightArm.roll = 0.0F;
            model.leftArm.pitch = -1.35F + model.head.pitch * 0.5F;
            model.leftArm.yaw = 0.45F;
            model.leftArm.roll = 0.0F;
        }
    }
}
