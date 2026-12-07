package parzival.cataclysm.character.type.illager.raid;

import parzival.cataclysm.character.build.power.sorcery.IllusionerCounterClash;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import java.util.ArrayList;
import java.util.Comparator;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.command.argument.BlockPosArgumentType;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.IllusionerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.TypeFilter;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.village.raid.Raid;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.type.illager.rts.RaidAftermath;
import parzival.cataclysm.character.type.illager.rts.RtsActors;
import parzival.cataclysm.character.type.illager.rts.RtsEngine;
import parzival.cataclysm.index.CataclysmEntities;

public final class IllusionerCaptain {
    public static final String TAG = "cataclysm_illusioner_captain";
    public static final Identifier WARD_PACKET = new Identifier(Cataclysm.MOD_ID, "captain_ward_bow");
    public static final int WARD_DRAW = 14, WARD_RECALL = 14, WARD_REFORM = 10, DOMAIN_RECALL = 25;
    public static final Identifier DOMAIN_PACKET = new Identifier(Cataclysm.MOD_ID, "captain_domain");
    public static final Identifier BURST_PACKET = new Identifier(Cataclysm.MOD_ID, "captain_burst");
    public static final int RADIUS = 27, OPEN = 36, FIRST_ARROW = 80, SHOT_GAP = 6, BOWS = 18, BOW_DRAW = 32;
    public static final int CHARGE = FIRST_ARROW + (BOWS - 1) * SHOT_GAP + 14;
    public static final int LOCK = CHARGE + 36, RELEASE = LOCK + 24, END = RELEASE + 1;
    public static final double BURST_RADIUS = 6;

    private IllusionerCaptain() {}

    public static void register() {
        StarfallLastStand.register();
        net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents.START_TRACKING.register((entity, player) -> {
            if (entity instanceof IllusionerEntity caster && caster.getCommandTags().contains(TAG) && !StarfallLastStand.active(caster) && !RaidAftermath.active(caster))
                sendWard(player, caster, 0, 0);
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) ->
                dispatcher.register(CommandManager.literal("illagerrts").then(
                        CommandManager.literal("summon_captain")
                                .requires(source -> source.hasPermissionLevel(2)
                                        || source.getEntity() instanceof ServerPlayerEntity player && RtsEngine.authorized(player))
                                .executes(ctx -> summon(ctx.getSource(), null))
                                .then(CommandManager.argument("position", BlockPosArgumentType.blockPos())
                                        .executes(ctx -> summon(ctx.getSource(),
                                                BlockPosArgumentType.getLoadedBlockPos(ctx, "position")))))));
    }

    private static int summon(ServerCommandSource source, BlockPos position) {
        ServerWorld world = source.getWorld();
        if (position == null) {
            Vec3d forward = Vec3d.fromPolar(0, source.getRotation().y);
            position = RtsActors.standingPosition(world, BlockPos.ofFloored(source.getPosition().add(forward.multiply(4))).down());
        }
        if (position == null || !world.getWorldBorder().contains(position)) {
            source.sendError(Text.literal("No safe ground for the Illusioner Captain."));
            return 0;
        }
        IllusionerEntity captain = EntityType.ILLUSIONER.create(world);
        if (captain == null) return 0;
        captain.refreshPositionAndAngles(position.getX()+0.5, position.getY(), position.getZ()+0.5, source.getRotation().y, 0);
        if (!world.isSpaceEmpty(captain)) {
            source.sendError(Text.literal("The Illusioner Captain needs more space."));
            return 0;
        }
        captain.initialize(world, world.getLocalDifficulty(position), SpawnReason.COMMAND, null, null);
        equip(captain);
        if (!world.spawnEntity(captain)) return 0;
        source.sendFeedback(() -> Text.literal("Summoned the Illusioner Captain."), false);
        return 1;
    }

    static void equip(IllusionerEntity captain) {
        captain.addCommandTag(TAG);
        captain.addCommandTag(SeekHornRaid.RAIDER_TAG);
        captain.setCustomName(Text.translatable("entity.cataclysm.illusioner_captain"));
        captain.setPatrolLeader(true);
        captain.setPersistent();
        captain.setCanPickUpLoot(false);
        captain.equipStack(EquipmentSlot.HEAD, Raid.getOminousBanner());
        captain.equipStack(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        captain.equipStack(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        captain.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(64);
        captain.setHealth(captain.getMaxHealth());
    }

    /** The server fires from the same hovering position that the client renders. */
    public static Vec3d wardPosition(Vec3d feet, double height, double worldTime, int id) {
        double angle = worldTime * 0.065 + id * 0.73;
        return feet.add(Math.cos(angle) * 0.64, height + 1.87 + 0.13 * Math.sin(angle * 1.4),
                Math.sin(angle) * 0.64);
    }

    static void recallWard(IllusionerEntity caster) {
        for (var player : PlayerLookup.tracking(caster)) sendWard(player, caster, -1, 0);
    }

    private static void sendWard(ServerPlayerEntity player, IllusionerEntity caster, int target, long releasedAt) {
        if (!ServerPlayNetworking.canSend(player, WARD_PACKET)) return;
        var packet = PacketByteBufs.create();
        packet.writeVarInt(caster.getId());
        packet.writeVarInt(target);
        packet.writeVarLong(releasedAt);
        ServerPlayNetworking.send(player, WARD_PACKET, packet);
    }

    /** Runs alongside the usual illusion spells and the domain. Never owns LOOK, MOVE or TARGET. */
    public static final class WardBowGoal extends Goal {
        private final IllusionerEntity caster;
        private LivingEntity target;
        private int draw, cooldown, announce, quietUntil;
        void pauseForClip(int ticks) {
            quietUntil = caster.age + ticks;
            draw = 0; target = orderedTarget = null; orderedAim = null;
            update(0, 0);
        }
        private LivingEntity orderedTarget;
        private Vec3d orderedAim;

        void order(LivingEntity victim) {
            orderedTarget = victim;
            orderedAim = victim.getBoundingBox().getCenter();
        }
        public WardBowGoal(IllusionerEntity caster) { this.caster = caster; }
        @Override public boolean canStart() {
            return caster.getCommandTags().contains(TAG) && !StarfallLastStand.active(caster) && caster.isAlive() && !RaidAftermath.active(caster) && !IllusionerCounterClash.channeling(caster);
        }
        @Override public boolean shouldContinue() { return canStart(); }
        @Override public boolean shouldRunEveryTick() { return true; }
        @Override public void start() {
            // Existing captains saved by earlier versions can still carry their old hand bow.
            if (caster.getMainHandStack().isOf(Items.BOW) || caster.getMainHandStack().isOf(Items.CROSSBOW))
                caster.equipStack(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            update(0, 0);
            announce = 60;
        }
        private void update(int targetId, long release) {
            for (var player : PlayerLookup.tracking(caster)) sendWard(player, caster, targetId, release);
        }
        private boolean visible(LivingEntity e) {
            return e != null && caster.squaredDistanceTo(e) <= 23 * 23
                    && StarfallTargets.canEngage(caster, e) && caster.canSee(e);
        }
        private LivingEntity threat() {
            LivingEntity attacker = caster.getAttacker();
            if (caster.age - caster.getLastAttackedTime() < 140 && visible(attacker)) return attacker;
            // Another mob can attack from behind while the caster is busy aiming his domain.
            LivingEntity nearest = null;
            double distance = 23 * 23;
            for (var mob : caster.getWorld().getEntitiesByClass(net.minecraft.entity.mob.MobEntity.class,
                    caster.getBoundingBox().expand(23), mob -> mob.getTarget() == caster)) {
                double d = caster.squaredDistanceTo(mob);
                if (d < distance && visible(mob)) { nearest = mob; distance = d; }
            }
            if (nearest != null) return nearest;
            return visible(caster.getTarget()) ? caster.getTarget() : null;
        }
        @Override public void tick() {
            ServerWorld world = (ServerWorld) caster.getWorld();
            if (caster.age < quietUntil) return;
            if (--announce <= 0) {
                update(target == null ? 0 : target.getId(), target == null ? 0 : world.getTime() + draw);
                announce = 80;
            }
            if (orderedTarget != null || draw == 0) {
                if (orderedTarget == null && --cooldown > 0) return;
                target = orderedTarget != null ? orderedTarget : threat();
                orderedTarget = null;
                if (target == null) { cooldown = 9; return; }
                draw = WARD_DRAW;
                update(target.getId(), world.getTime() + draw);
                caster.playSound(SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, .65F, 1.54F);
            } else if (--draw == 0) {
                if (orderedAim != null || visible(target)) {
                    Vec3d from = wardPosition(caster.getPos(), caster.getHeight(), world.getTime(), caster.getId());
                    Vec3d aim = orderedAim != null && !visible(target) ? orderedAim : target.getBoundingBox().getCenter();
                    Vec3d side = wardSide(aim.subtract(from));
                    // Three separate flight paths. The wing arrows can catch flanking enemies while the
                    // middle one follows the original aim. Vanilla hurt immunity still applies per victim.
                    if (clearMuzzle(world, caster, from)) {
                        for (int lane = -1; lane <= 1; lane++) {
                            Vec3d muzzle = from.add(side.multiply(lane * .26));
                            if (lane != 0 && !clearMuzzle(world, caster, muzzle)) muzzle = from;
                            Vec3d end = aim.add(side.multiply(lane * Math.max(.58, Math.min(2.45, from.distanceTo(aim) * .112))));
                            var arrow = CataclysmEntities.CAPTAIN_ARROW.create(world);
                            if (arrow == null) continue;
                            arrow.launchWard(caster, muzzle, end);
                            if (caster.getRaid() != null) StoppedRaids.bind(arrow, caster.getRaid().getRaidId());
                            world.spawnEntity(arrow);
                        }
                        world.playSound(null,from.x,from.y,from.z,SoundEvents.ENTITY_ARROW_SHOOT,SoundCategory.HOSTILE,.85F,1.30F);
                    }
                }
                update(0, world.getTime());
                target = null;
                orderedAim = null;
                cooldown = 35;
            }
        }
        private static boolean clearMuzzle(ServerWorld w,IllusionerEntity caster,Vec3d to) {
            return w.raycast(new net.minecraft.world.RaycastContext(caster.getEyePos(),to,
                    net.minecraft.world.RaycastContext.ShapeType.COLLIDER,net.minecraft.world.RaycastContext.FluidHandling.NONE,caster))
                    .getType()==net.minecraft.util.hit.HitResult.Type.MISS;
        }
        @Override public void stop() { target = orderedTarget = null; orderedAim = null; draw = 0; update(-1, 0); }
    }

    public static Vec3d wardSide(Vec3d forward) {
        double n=Math.hypot(forward.x,forward.z);
        return n<.0001?new Vec3d(1,0,0):new Vec3d(-forward.z/n,0,forward.x/n);
    }

    public static Vec3d greatbowPosition(Vec3d origin, Vec3d aim) {
        Vec3d forward = horizontalDirection(origin, aim);
        return origin.add(0, 8.8, 0).add(forward.multiply(3.2));
    }

    private static Vec3d horizontalDirection(Vec3d origin, Vec3d aim) {
        Vec3d direction = aim.subtract(origin).multiply(1, 0, 1).normalize();
        return direction.lengthSquared() < 0.1 ? new Vec3d(0, 0, 1) : direction;
    }

    static void sendBurst(ServerWorld world, Vec3d center, boolean large) {
        for (var player : PlayerLookup.around(world, center, 80)) {
            if (!ServerPlayNetworking.canSend(player, BURST_PACKET)) continue;
            var packet = PacketByteBufs.create();
            writeVector(packet, center);
            packet.writeBoolean(large);
            ServerPlayNetworking.send(player, BURST_PACKET, packet);
        }
    }

    private static void writeVector(net.minecraft.network.PacketByteBuf packet, Vec3d vector) {
        packet.writeDouble(vector.x);
        packet.writeDouble(vector.y);
        packet.writeDouble(vector.z);
    }

    public static final class DomainGoal extends Goal {
        private final IllusionerEntity caster;
        private final Set<ServerPlayerEntity> viewers = new HashSet<>();
        private Vec3d origin, aim, lastAimSent;
        private StarfallVolley volley;
        private StarfallFissures fissures;
        private LivingEntity openingTarget;
        private int age, nextCast, nextOpeningScan;
        enum Part {
            DOMAIN(0, END), VOLLEY(FIRST_ARROW - BOW_DRAW - 1, FIRST_ARROW + (BOWS - 1) * SHOT_GAP + 1),
            FISSURE(OPEN + 25, OPEN + 26 + StarfallFissures.WARN_TICKS + StarfallFissures.BEAM_TICKS),
            FINISHER(CHARGE - 1, END);
            final int start, end;
            Part(int start, int end) { this.start = start; this.end = end; }
        }
        private Part ordered;
        boolean busy() { return volley != null || ordered != null; }
        void pauseAutoCast(int ticks) { nextCast = Math.max(nextCast, caster.age + ticks); }
        void order(Part part, LivingEntity target) { ordered = part; openingTarget = target; }

        public DomainGoal(IllusionerEntity caster) {
            this.caster = caster;
            setControls(EnumSet.of(Control.MOVE, Control.LOOK));
        }

        @Override public boolean canStart() {
            if (!caster.getCommandTags().contains(TAG) || StarfallLastStand.active(caster) || IllusionerCounterClash.channeling(caster) || RaidAftermath.active(caster)) return false;
            if (ordered != null) return true;
            if (caster.isSpellcasting() || caster.age < nextCast || caster.age < 55 || !caster.isOnGround()) return false;
            openingTarget = caster.getTarget();
            if (openingTarget != null && caster.squaredDistanceTo(openingTarget) <= 24 * 24
                    && StarfallTargets.canEngage(caster, openingTarget) && caster.canSee(openingTarget)) return true;
            openingTarget = null;
            if (caster.age < nextOpeningScan) return false;
            nextOpeningScan = caster.age + 20;
            var nearby = new ArrayList<LivingEntity>();
            caster.getWorld().collectEntitiesByType(TypeFilter.instanceOf(LivingEntity.class),
                    Box.of(caster.getPos(),48,48,48),
                    e -> caster.squaredDistanceTo(e) <= 24 * 24 && StarfallTargets.canEngage(caster,e), nearby, 24);
            nearby.sort(Comparator.comparingDouble(e -> caster.squaredDistanceTo(e)));
            for (var candidate : nearby) {
                if (caster.canSee(candidate)) { openingTarget = candidate; return true; }
            }
            return false;
        }

        @Override public boolean shouldContinue() {
            return age < (ordered == null ? END : ordered.end) && caster.isAlive() && !IllusionerCounterClash.channeling(caster) && !RaidAftermath.active(caster)
                    && caster.squaredDistanceTo(origin) < 6 * 6;
        }
        @Override public boolean shouldRunEveryTick() { return true; }

        @Override public void start() {
            age = ordered == null ? 0 : ordered.start;
            origin = caster.getPos();
            aim = openingTarget.getBoundingBox().getCenter();
            volley = StarfallVolley.create(caster, origin, ordered == null ? null : aim,
                    ordered == null || ordered == Part.DOMAIN || ordered == Part.VOLLEY);
            fissures = ordered == null || ordered == Part.DOMAIN || ordered == Part.FISSURE
                    ? StarfallFissures.create(caster, origin, openingTarget) : new StarfallFissures(java.util.List.of());
            viewers.clear();
            lastAimSent = aim;
            caster.clearActiveItem();
            stopWalking();
            caster.playSound(SoundEvents.BLOCK_RESPAWN_ANCHOR_CHARGE, 1.1F, 0.58F);
            sync(0, true);
        }

        @Override public void tick() {
            ++age;
            stopWalking();
            if (age >= CHARGE && age <= LOCK) {
                var target = caster.getTarget();
                if (target == null || !StarfallTargets.volleyTargetAllowed(caster, target)) target = openingTarget;
                if (target != null && StarfallTargets.volleyTargetAllowed(caster, target)
                        && target.squaredDistanceTo(origin) <= 30 * 30) aim = target.getBoundingBox().getCenter();
            }
            caster.getLookControl().lookAt(aim);
            ServerWorld world = (ServerWorld) caster.getWorld();
            fissures.tick(caster,age);
            if (age == OPEN) {
                caster.playSound(SoundEvents.BLOCK_BEACON_ACTIVATE, 2, 0.65F);
                caster.playSound(SoundEvents.BLOCK_CONDUIT_ACTIVATE, 1.3F, 0.72F);
            }
            if (age == CHARGE) {
                caster.playSound(SoundEvents.ENTITY_ILLUSIONER_PREPARE_BLINDNESS, 1.5F, 0.70F);
                soundAt(world, greatbowPosition(origin, aim), SoundEvents.ITEM_CROSSBOW_LOADING_START, 1.25F, 0.58F);
            }
            if (age == LOCK) soundAt(world, aim, SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, 1.4F, 1.62F);
            int dirty = 0, firing = -1;
            if ((ordered == null || ordered == Part.DOMAIN || ordered == Part.VOLLEY)
                    && age >= FIRST_ARROW - BOW_DRAW && age <= FIRST_ARROW + (BOWS - 1) * SHOT_GAP) {
                if ((age - FIRST_ARROW + BOW_DRAW) % 18 == 0) volley.scanTargets();
                for (int slot = 0; slot < BOWS; slot++) {
                    int remaining = FIRST_ARROW + SHOT_GAP * slot - age;
                    if (remaining < 0 || remaining > BOW_DRAW) continue;
                    boolean appearing = remaining == BOW_DRAW, releasing = remaining == 0;
                    if (!appearing && !releasing && (remaining % 7 != 0)) continue;
                    dirty |= volley.update(slot, appearing, releasing);
                    if (releasing && volley.canFire(slot)) firing = slot;
                }
            }
            boolean changedAim = age >= CHARGE && age <= LOCK && age % 4 == 0 && lastAimSent.squaredDistanceTo(aim) > 0.0225;
            boolean phase = age == OPEN || age == CHARGE || age == LOCK || age == RELEASE;
            if (phase || changedAim || dirty != 0 || age % 10 == 0) {
                sync(dirty, changedAim || phase);
                if (phase || changedAim || dirty != 0) lastAimSent = aim;
            }
            if (firing >= 0) {
                var bow = volley.bow(firing);
                shoot(world, bow.position(), bow.aim(), false);
                float fraction = (float) firing / (BOWS - 1);
                soundAt(world, bow.position(), SoundEvents.ENTITY_ARROW_SHOOT, 1.15F, 0.74F + 0.44F * fraction);
                soundAt(world, bow.position(), SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 0.78F, 0.85F + 0.72F * fraction);
            }
            if (age == RELEASE) {
                Vec3d from = greatbowPosition(origin, aim);
                shoot(world, from, aim, true);
                soundAt(world, from, SoundEvents.ENTITY_WARDEN_SONIC_BOOM, 1.6F, 1.17F);
                soundAt(world, from, SoundEvents.ITEM_TRIDENT_RETURN, 1.1F, 0.61F);
            }
        }

        /** Discover new viewers periodically, send the complete current plan only when they join. */
        private void sync(int dirty, boolean force) {
            var tracking = PlayerLookup.tracking(caster);
            viewers.removeIf(p -> !tracking.contains(p) || p.squaredDistanceTo(origin) > 80 * 80);
            for (var player : tracking) {
                if (player.squaredDistanceTo(origin) > 80 * 80 || !ServerPlayNetworking.canSend(player, DOMAIN_PACKET)) continue;
                boolean fresh = viewers.add(player);
                if (!fresh && !force && dirty == 0) continue;
                var packet = PacketByteBufs.create();
                packet.writeVarInt(caster.getId());
                packet.writeVarInt(age);
                writeVector(packet, origin);
                writeVector(packet, aim);
                volley.writeUpdates(packet, age >= RELEASE ? 0 : fresh ? StarfallVolley.ALL : dirty);
                fissures.writeSnapshot(packet,origin,fresh && age < RELEASE);
                ServerPlayNetworking.send(player, DOMAIN_PACKET, packet);
            }
        }

        private static void soundAt(ServerWorld world, Vec3d at, SoundEvent sound, float volume, float pitch) {
            world.playSound(null, at.x, at.y, at.z, sound, SoundCategory.HOSTILE, volume, pitch);
        }

        private void stopWalking() {
            caster.getNavigation().stop();
            // BowAttackGoal leaves its sideways input set even after MoveControl returns to WAIT.
            caster.setSidewaysSpeed(0);
            caster.setForwardSpeed(0);
            caster.getMoveControl().moveTo(caster.getX(), caster.getY(), caster.getZ(), 0);
        }

        private void shoot(ServerWorld world, Vec3d from, Vec3d to, boolean finisher) {
            CaptainArrowEntity arrow = CataclysmEntities.CAPTAIN_ARROW.create(world);
            if (arrow == null) return;
            arrow.launch(caster, from, to, finisher);
            if (caster.getRaid() != null) StoppedRaids.bind(arrow, caster.getRaid().getRaidId());
            world.spawnEntity(arrow);
        }

        @Override public void stop() {
            nextCast = caster.age + 310;
            age = END;
            sync(0, true);
            viewers.clear();
            volley = null;
            fissures = null;
            openingTarget = null;
            ordered = null;
        }
    }
}
