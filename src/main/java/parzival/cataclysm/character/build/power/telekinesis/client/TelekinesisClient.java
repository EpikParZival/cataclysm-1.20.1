package parzival.cataclysm.character.build.power.telekinesis.client;

import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.sound.MovingSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Arm;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.character.build.power.PowerNetworking;
import parzival.cataclysm.character.build.power.client.ClientPowerSlots;
import parzival.cataclysm.character.build.power.client.PowerKeybindHandler;
import parzival.cataclysm.character.build.power.sorcery.client.TelekinesisAura;
import parzival.cataclysm.character.build.power.sorcery.client.TelekinesisVisuals;
import parzival.cataclysm.character.build.power.telekinesis.Telekinesis;
import parzival.cataclysm.client.fx.CataclysmScreenShakeClient;
import parzival.cataclysm.combat.kinetic.KineticSounds;
import parzival.cataclysm.combat.kinetic.Kinetics;

/**
 * Telekinesis on the client: what everyone's is doing, as the server says ({@link Telekinesis#STATE}), and its
 * moments ({@link Telekinesis#EVENT}); the arm that holds, glowing softly ({@code SorceryArmGlow}), and what it holds
 * glowing as the arm does, in a fog of its holder's colour ({@link TelekinesisAura}, {@link TelekinesisVisuals}); all
 * of it felt on your own screen, holding or held ({@link TelekinesisFeel}); the hum of whatever is held; and the keys
 * on its slot that the power keys are not: right-click (the barrier), middle mouse (the slam) and the wheel (closer,
 * further).
 *
 * <p>And your own body stopped dead by a wall, told to the server ({@link Kinetics#IMPACT}), with a jolt.</p>
 */
public final class TelekinesisClient {

    /** What someone's telekinesis is doing: its flags, what it holds (an entity id, -1), its colours. */
    public static final class State {
        public int flags;
        public int target = -1;
        public int colour = 0xB48CFF;
        public int colour2 = 0xE0C8FF;
        /** When its flags or what it holds last changed, in {@link #now()}. */
        public int since;
    }

    public static final Map<Integer, State> STATES = new HashMap<>();
    private static final Map<Integer, Hum> HUMS = new HashMap<>();
    private static int ticks;
    private static boolean middleSent;

    private TelekinesisClient() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(Telekinesis.STATE, (client, handler, buf, sender) -> {
            int id = buf.readVarInt();
            int flags = buf.readVarInt();
            int target = buf.readVarInt();
            int colour = buf.readInt();
            int colour2 = buf.readInt();
            client.execute(() -> state(id, flags, target, colour, colour2));
        });
        ClientPlayNetworking.registerGlobalReceiver(Telekinesis.EVENT, (client, handler, buf, sender) -> {
            int id = buf.readVarInt();
            byte kind = buf.readByte();
            Vec3d at = new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble());
            Vec3d way = new Vec3d(buf.readFloat(), buf.readFloat(), buf.readFloat());
            int power = buf.readVarInt();
            int colour = buf.readInt();
            int colour2 = buf.readInt();
            client.execute(() -> {
                TelekinesisVisuals.event(id, kind, at, way, power, colour, colour2);
                TelekinesisFeel.event(id, kind, at, way, power);
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(Telekinesis.MARK, (client, handler, buf, sender) -> {
            int id = buf.readVarInt();
            byte kind = buf.readByte();
            int ticks = buf.readVarInt();
            int power = buf.readVarInt();
            int colour = buf.readInt();
            int colour2 = buf.readInt();
            client.execute(() -> TelekinesisVisuals.mark(id, kind, ticks, power, colour, colour2));
        });
        ClientTickEvents.END_CLIENT_TICK.register(TelekinesisClient::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            STATES.clear();
            HUMS.values().forEach(Hum::end);
            HUMS.clear();
            TelekinesisVisuals.clear();
            TelekinesisFeel.clear();
            middleSent = false;
        });
        // What it has hold of glowing; felt on your own screen (under the struggle's prompt, so before it).
        TelekinesisAura.register();
        TelekinesisFeel.register();
        TelekinesisStruggle.register();
        // Your own body stopped dead by something: told to the server, and felt.
        Kinetics.clientImpacts = new Kinetics.ClientImpacts() {
            @Override
            public boolean isLocal(Entity entity) {
                return entity == MinecraftClient.getInstance().player;
            }

            @Override
            public void impact(double speed, Vec3d normal) {
                MinecraftClient client = MinecraftClient.getInstance();
                PacketByteBuf buf = PacketByteBufs.create();
                buf.writeFloat((float) speed);
                buf.writeFloat((float) normal.x);
                buf.writeFloat((float) normal.y);
                buf.writeFloat((float) normal.z);
                ClientPlayNetworking.send(Kinetics.IMPACT, buf);
                if (client.player != null) {
                    CataclysmScreenShakeClient.addShake(client.player.getEyePos(), (float) Math.min(1.6D, speed * 0.6D), 4.0F, 6);
                }
            }
        };
    }

    private static void state(int id, int flags, int target, int colour, int colour2) {
        State state = STATES.computeIfAbsent(id, unused -> new State());
        if (flags != state.flags || target != state.target) state.since = ticks;
        state.flags = flags;
        state.target = target;
        state.colour = colour;
        state.colour2 = colour2;
        if (flags == 0) STATES.remove(id);
    }

    private static void tick(MinecraftClient client) {
        ticks++;
        if (client.world == null) return;
        STATES.keySet().removeIf(id -> client.world.getEntityById(id) == null);
        TelekinesisVisuals.tick(client);
        // The hum of each thing held, where it is.
        for (Map.Entry<Integer, State> entry : STATES.entrySet()) {
            State state = entry.getValue();
            if ((state.flags & Telekinesis.HOLDING) == 0) continue;
            Hum hum = HUMS.get(entry.getKey());
            if (hum == null || hum.isDone() || hum.target != state.target) {
                if (hum != null) hum.end();
                Entity held = client.world.getEntityById(state.target);
                if (held == null) continue;
                hum = new Hum(entry.getKey(), state.target, held);
                HUMS.put(entry.getKey(), hum);
                client.getSoundManager().play(hum);
            }
        }
        HUMS.entrySet().removeIf(entry -> {
            State state = STATES.get(entry.getKey());
            boolean going = state != null && (state.flags & Telekinesis.HOLDING) != 0 && state.target == entry.getValue().target;
            if (!going) entry.getValue().end();
            return !going;
        });

        // Middle mouse, holding, on the slot: the slam.
        boolean middle = client.player != null && client.currentScreen == null && onSlot(client) && holding(client)
                && client.options.pickItemKey.isPressed();
        if (middle != middleSent) {
            middleSent = middle;
            PowerKeybindHandler.send(middle ? PowerNetworking.BUTTON_MIDDLE_DOWN : PowerNetworking.BUTTON_MIDDLE_UP, 0);
        }
    }

    /** Whether the selected slot is telekinesis's. */
    public static boolean onSlot(MinecraftClient client) {
        return client.player != null
                && Telekinesis.SPELL_ID.equals(ClientPowerSlots.spellFor(client.player.getInventory().selectedSlot));
    }

    /** Whether your own telekinesis holds something, as the server last said. */
    public static boolean holding(MinecraftClient client) {
        State state = client.player != null ? STATES.get(client.player.getId()) : null;
        return state != null && (state.flags & Telekinesis.HOLDING) != 0;
    }

    /** From {@code MouseSorceryMixin}: the wheel, holding something on the slot: closer or further. True if it was taken. */
    public static boolean scroll(double amount) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.currentScreen != null || !onSlot(client) || !holding(client)) return false;
        int steps = (int) amount;
        if (steps != 0) {
            PowerKeybindHandler.send(steps > 0 ? PowerNetworking.BUTTON_SCROLL_UP : PowerNetworking.BUTTON_SCROLL_DOWN, Math.abs(steps));
        }
        return true;
    }

    /** From {@code MinecraftClientSorceryMixin}: holding something on the slot, middle mouse slams it, and picks nothing. */
    public static boolean pickBlocked() {
        MinecraftClient client = MinecraftClient.getInstance();
        return onSlot(client) && holding(client);
    }

    /** Client ticks, as {@link State#since} is counted. */
    public static int now() {
        return ticks;
    }

    /** Whether {@code id}'s telekinesis is doing anything at all. */
    public static boolean active(int id) {
        return STATES.containsKey(id);
    }

    /** How brightly {@code player}'s arm on {@code arm} glows with it: the holding arm softly, both a little behind the barrier. */
    public static float armGlow(PlayerEntity player, Arm arm) {
        State state = STATES.get(player.getId());
        if (state == null) return 0.0F;
        if ((state.flags & Telekinesis.HOLDING) != 0 && arm == player.getMainArm()) return 0.55F;
        return (state.flags & Telekinesis.BARRIER) != 0 ? 0.4F : 0.0F;
    }

    /**
     * From {@code BipedEntityModelSorceryMixin}, before Sorcery's own: the holding arm reaching out at what it
     * holds (it is held where they look), trembling with the strain of it; behind the barrier, both out in front,
     * palms out.
     */
    public static void pose(LivingEntity entity, BipedEntityModel<?> model) {
        if (!(entity instanceof PlayerEntity player)) return;
        State state = STATES.get(player.getId());
        if (state == null) return;
        float time = ticks + MinecraftClient.getInstance().getTickDelta();
        float tremble = 0.025F * MathHelper.sin(time * 3.1F + player.getId());
        if ((state.flags & Telekinesis.BARRIER) != 0) {
            model.rightArm.pitch = -1.45F + model.head.pitch * 0.6F + tremble;
            model.rightArm.yaw = -0.3F;
            model.rightArm.roll = 0.0F;
            model.leftArm.pitch = -1.45F + model.head.pitch * 0.6F - tremble;
            model.leftArm.yaw = 0.3F;
            model.leftArm.roll = 0.0F;
        } else if ((state.flags & Telekinesis.HOLDING) != 0) {
            ModelPart arm = player.getMainArm() == Arm.LEFT ? model.leftArm : model.rightArm;
            arm.pitch = model.head.pitch - MathHelper.HALF_PI + tremble;
            arm.yaw = model.head.yaw;
            arm.roll = 0.0F;
        }
    }

    /** {@code player}'s telekinesis's main colour. */
    public static int colourOf(PlayerEntity player) {
        State state = STATES.get(player.getId());
        return state != null ? state.colour : 0xB48CFF;
    }

    /** The hum of something held, following it about, for as long as it is held. */
    private static final class Hum extends MovingSoundInstance {
        final int caster;
        final int target;
        private final Entity held;

        Hum(int caster, int target, Entity held) {
            super(KineticSounds.HOLD, SoundCategory.PLAYERS, SoundInstance.createRandom());
            this.caster = caster;
            this.target = target;
            this.held = held;
            this.repeat = true;
            this.repeatDelay = 0;
            this.volume = 0.7F;
            this.x = held.getX();
            this.y = held.getY();
            this.z = held.getZ();
        }

        @Override
        public void tick() {
            if (held.isRemoved()) {
                setDone();
                return;
            }
            x = held.getX();
            y = held.getY() + held.getHeight() * 0.5D;
            z = held.getZ();
            double speed = held.getVelocity().length();
            pitch = 0.85F + (float) Math.min(0.6D, speed * 0.4D);
        }

        void end() {
            setDone();
        }
    }
}
