package parzival.cataclysm.character.build.power.illagerrts.raid;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.PrioritizedGoal;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.IllusionerEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.PersistentState;
import net.minecraft.world.RaycastContext;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.sorcery.IllusionerCounterClash;
import parzival.cataclysm.character.build.power.illagerrts.rts.RaidAftermath;
import parzival.cataclysm.mixin.character.build.power.sorcery.MobEntityGoalsAccessor;

/** The captain owns the wind-up. Its released beam keeps ticking in the same chunk after its death. */
public final class StarfallLastStand {
    public static final double RADIUS = 1.5 * IllusionerCaptain.RADIUS, FINISH_RADIUS = IllusionerCaptain.RADIUS;
    public static final int BARRAGE = 64, STACK = 216, IMPACT = 344, DEATH = IMPACT + 144, SKY_HEIGHT = 112, PORTALS = 16;
    public static final int SACRIFICE = IMPACT + 8, WIND_TICKS = 24;
    public static final Identifier STATE_PACKET = new Identifier(Cataclysm.MOD_ID, "starfall_last_stand");
    public static final Identifier SHOT_PACKET = new Identifier(Cataclysm.MOD_ID, "starfall_last_ray");
    private static final int VIEW_DISTANCE = SKY_HEIGHT + 48;
    private static final Map<ServerWorld, Set<IllusionerEntity>> casting = new IdentityHashMap<>();
    private static final Map<ServerWorld, Set<MobEntity>> pulledMobs = new IdentityHashMap<>();
    private StarfallLastStand() {}

    public interface Holder {
        State cataclysm$getLastStand();
        void cataclysm$setLastStand(State state);
        void cataclysm$clearSpell();
    }

    /** Single source for both beam collision origins and client portal meshes. */
    public static Vec3d aperture(Vec3d center, int slot) {
        double angle = (slot + .25) * 2 * Math.PI / PORTALS;
        double radius = RADIUS * (.63 + .19 * (.5 + .5 * Math.sin(slot * 2.46)));
        double altitude = 13.5 + 9 * (.5 + .5 * Math.cos(slot * 1.74));
        return center.add(Math.cos(angle) * radius, altitude, Math.sin(angle) * radius);
    }

    /** Physical ground radius shared with the expanding inscription mesh. */
    public static double groundRadius(double age) {
        double t = Math.max(0, Math.min(1, age / (BARRAGE + 4.0)));
        return RADIUS * t * t * (3 - 2*t);
    }

    public static int shotSlot(int shotAge) {
        return Math.floorMod(((shotAge - BARRAGE) / 2) * 7, PORTALS);
    }

    public static boolean active(IllusionerEntity caster) {
        return ((Holder)caster).cataclysm$getLastStand() != null;
    }

    public static final class State {
        private int age;
        private Vec3d center;
        private boolean oldNoAi, oldNoGravity;
        private DamageSource original;
        private String type;
        private UUID attacker, direct, creditedPlayer;
        private List<LivingEntity> candidates;
        private final Set<UUID> windHits = new HashSet<>();
        private int lastId = Integer.MIN_VALUE;

        public NbtCompound write() {
            var n = new NbtCompound();
            n.putInt("Age", age); n.putInt("BeamDuration", DEATH - IMPACT);
            n.putDouble("X", center.x); n.putDouble("Y", center.y); n.putDouble("Z", center.z);
            n.putBoolean("NoAi", oldNoAi); n.putBoolean("NoGravity", oldNoGravity);
            n.putString("DamageType", type);
            if (!windHits.isEmpty() && age < IMPACT + WIND_TICKS) {
                var hits = new net.minecraft.nbt.NbtList();
                for (UUID id : windHits) hits.add(net.minecraft.nbt.NbtHelper.fromUuid(id));
                n.put("WindHits", hits);
            }
            if (attacker != null) n.putUuid("Attacker", attacker);
            if (direct != null) n.putUuid("Direct", direct);
            if (creditedPlayer != null) n.putUuid("Player", creditedPlayer);
            return n;
        }

        public static State read(NbtCompound n) {
            var s = new State();
            int age=n.getInt("Age");
            if (!n.contains("BeamDuration")) age=StarfallBeamRelease.migrateLegacyAge(age);
            s.age = Math.max(0, Math.min(DEATH - 1, age));
            s.center = new Vec3d(n.getDouble("X"), n.getDouble("Y"), n.getDouble("Z"));
            s.oldNoAi = n.getBoolean("NoAi"); s.oldNoGravity = n.getBoolean("NoGravity");
            s.type = n.getString("DamageType");
            for (var hit : n.getList("WindHits", net.minecraft.nbt.NbtElement.INT_ARRAY_TYPE))
                s.windHits.add(net.minecraft.nbt.NbtHelper.toUuid(hit));
            if (n.containsUuid("Attacker")) s.attacker = n.getUuid("Attacker");
            if (n.containsUuid("Direct")) s.direct = n.getUuid("Direct");
            if (n.containsUuid("Player")) s.creditedPlayer = n.getUuid("Player");
            return s;
        }

        private DamageSource source(ServerWorld world) {
            if (original != null) return original;
            var key = Identifier.tryParse(type);
            if (key == null) return world.getDamageSources().generic();
            var registry = world.getRegistryManager().get(RegistryKeys.DAMAGE_TYPE);
            return registry.getEntry(RegistryKey.of(RegistryKeys.DAMAGE_TYPE, key))
                .map(entry -> new DamageSource(entry, resolve(world, direct), resolve(world, attacker)))
                .orElse(world.getDamageSources().generic());
        }
    }

    private static Entity resolve(ServerWorld world, UUID id) {
        if (id == null) return null;
        var entity = world.getEntity(id);
        return entity != null ? entity : world.getServer().getPlayerManager().getPlayer(id);
    }

    public static void register() {
        ServerLivingEntityEvents.ALLOW_DEATH.register((victim, source, amount) ->
            !(victim instanceof IllusionerEntity c) || !start(c, source));
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((victim, source, amount) ->
            !(victim instanceof IllusionerEntity c) || !active(c));
        ServerEntityEvents.ENTITY_LOAD.register((entity, w) -> {
            // The attribute/effect can be in saved NBT; a nonpersistent tracking flag is rebuilt from live fields.
            if (entity instanceof LivingEntity living && living.hasStatusEffect(StarfallGravity.EFFECT))
                StarfallGravity.update(living, false);
            if (entity instanceof IllusionerEntity c && active(c)) {
                track(w,c);
                var state=((Holder)c).cataclysm$getLastStand();
                if (state.age>=IMPACT) resumeWind(w,c.getUuid(),state);
            }
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, w) -> {
            if (entity instanceof MobEntity mob) {
                var old = pulledMobs.get(w);
                if (old != null && old.remove(mob)) StarfallGravity.update(mob, false);
            }
            if (!(entity instanceof IllusionerEntity c) || !active(c)) return;
            var set = casting.get(w);
            if (set != null) set.remove(c);
            if (!w.getServer().isStopped()) {
                CaptainWinds.pauseStarfall(w,c.getUuid());
                broadcast(w, c, -1);
                syncGravity(w, set);
            }
            // Do not remove the entity state. It is still needed when the chunk serializes.
            ((Holder)c).cataclysm$getLastStand().candidates = null;
        });
        EntityTrackingEvents.START_TRACKING.register((entity, player) -> {
            if (entity instanceof IllusionerEntity c && active(c)) {
                var state = ((Holder)c).cataclysm$getLastStand();
                sendState(player, c.getId(), state, state.age);
            }
        });
        ServerTickEvents.END_WORLD_TICK.register(w -> {
            Afterglows.get(w).tick(w);
            var set = casting.get(w);
            // Also clear a saved aura when a player logs back in after the caster is gone.
            if (set == null) { syncGravity(w, null); return; }
            for (var c : List.copyOf(set)) {
                var s = ((Holder)c).cataclysm$getLastStand();
                if (s == null || c.isRemoved()) { set.remove(c); continue; }
                if (!c.isAlive() || dismissed(w,c)) {
                    CaptainWinds.pauseStarfall(w,c.getUuid());
                    broadcast(w, c, -1);
                    release(c,s); set.remove(c); continue;
                }
                tick(w, c, s);
                if (!active(c)) set.remove(c);
            }
            syncGravity(w, set);
            if (set.isEmpty()) casting.remove(w);
        });
        ServerWorldEvents.UNLOAD.register((server, w) -> {
            casting.remove(w);
            pulledMobs.remove(w);
        });
    }

    /** A single status per creature, including where two captains' ground seals overlap. */
    private static void syncGravity(ServerWorld world, Set<IllusionerEntity> set) {
        for (var player : world.getPlayers()) {
            boolean inside = false;
            if (set != null && player.isAlive() && !player.isRemoved() && !player.isSpectator() && !player.isCreative()) {
                for (var caster : set) {
                    var state = ((Holder)caster).cataclysm$getLastStand();
                    if (state != null && caster.isAlive() && !caster.isRemoved() && StarfallGravity.contains(state.center, groundRadius(state.age), player)) {
                        inside = true;
                        break;
                    }
                }
            }
            StarfallGravity.update(player, inside);
        }
        Set<MobEntity> old = pulledMobs.get(world);
        if (set == null || set.isEmpty()) {
            if (old != null) {
                old.forEach(mob -> StarfallGravity.update(mob, false));
                pulledMobs.remove(world);
            }
            return;
        }

        // Query only entity sections intersecting this cast. No idle scan of all loaded mobs.
        Set<MobEntity> insideMobs = new HashSet<>();
        for (var caster : set) {
            var state = ((Holder)caster).cataclysm$getLastStand();
            if (state == null || !caster.isAlive() || caster.isRemoved()) continue;
            double radius = groundRadius(state.age);
            Box area = Box.of(state.center, 2*radius + .01, 2*StarfallGravity.HALF_HEIGHT + .01, 2*radius + .01);
            for (var mob : world.getEntitiesByClass(MobEntity.class, area,
                    m -> !m.isRemoved() && m.isAlive() && !insideMobs.contains(m)
                            && StarfallGravity.contains(state.center, radius, m) && StarfallGravity.enemy(caster, m))) {
                insideMobs.add(mob);
                StarfallGravity.update(mob, true);
            }
        }
        if (old != null) for (var mob : old) if (!insideMobs.contains(mob)) StarfallGravity.update(mob, false);
        if (insideMobs.isEmpty()) pulledMobs.remove(world);
        else pulledMobs.put(world, insideMobs);
    }

    private static void track(ServerWorld w, IllusionerEntity c) {
        casting.computeIfAbsent(w, ignored -> new LinkedHashSet<>()).add(c);
    }

    private static boolean dismissed(ServerWorld w, IllusionerEntity c) {
        return RaidAftermath.active(c) || StoppedRaids.get(w).shouldRemove(c);
    }

    static boolean start(IllusionerEntity c, DamageSource source) {
        if (!(c.getWorld() instanceof ServerWorld w) || c.isRemoved() || active(c)
                || !c.getCommandTags().contains(IllusionerCaptain.TAG) || dismissed(w, c)) return false;
        var holder = (Holder)c;
        var s = new State();
        s.original = source;
        s.type = source.getTypeRegistryEntry().getKey().map(k -> k.getValue().toString()).orElse("minecraft:generic");
        if (source.getAttacker() != null) s.attacker = source.getAttacker().getUuid();
        if (source.getSource() != null) s.direct = source.getSource().getUuid();
        if (source.getAttacker() instanceof PlayerEntity player) s.creditedPlayer = player.getUuid();
        else if (c.getPrimeAdversary() instanceof PlayerEntity player) s.creditedPlayer = player.getUuid();
        s.oldNoAi = c.isAiDisabled(); s.oldNoGravity = c.hasNoGravity();
        c.stopRiding();
        s.center = c.getPos();
        holder.cataclysm$setLastStand(s);
        c.setHealth(1);
        var goals = (MobEntityGoalsAccessor)c;
        goals.cataclysm$goals().getRunningGoals().toList().forEach(PrioritizedGoal::stop);
        goals.cataclysm$targets().getRunningGoals().toList().forEach(PrioritizedGoal::stop);
        IllusionerCaptain.recallWard(c);
        IllusionerCounterClash.interrupt(c);
        c.clearActiveItem(); c.getNavigation().stop(); c.setTarget(null);
        c.setSidewaysSpeed(0); c.setForwardSpeed(0); c.setVelocity(Vec3d.ZERO);
        c.setAiDisabled(true); c.setNoGravity(true);
        holder.cataclysm$clearSpell();
        c.removeStatusEffect(StatusEffects.INVISIBILITY); c.setInvisible(false);
        track(w, c); broadcast(w, c, 0); syncGravity(w, casting.get(w));
        return true;
    }

    private static void release(IllusionerEntity c, State s) {
        ((Holder)c).cataclysm$setLastStand(null);
        c.setAiDisabled(s.oldNoAi); c.setNoGravity(s.oldNoGravity);
    }

    private static void tick(ServerWorld w, IllusionerEntity c, State s) {
        c.setVelocity(Vec3d.ZERO);
        if (c.squaredDistanceTo(s.center) > 1e-8) c.setPosition(s.center);
        if (c.isInvisible()) { c.removeStatusEffect(StatusEffects.INVISIBILITY); c.setInvisible(false); }
        ++s.age;
        // The outer apertures can be visible before vanilla begins tracking this mob.
        if (s.age % 20 == 0) broadcast(w, c, s.age);
        if (s.age >= BARRAGE && s.age < STACK && (s.age - BARRAGE) % 2 == 0) fire(w,c,s);
        if (s.age == STACK) s.candidates = null;
        if (s.age == IMPACT) CaptainWinds.starfall(w, c.getUuid(), s.center, RADIUS, DEATH - IMPACT);
        if (s.age >= IMPACT && s.age < DEATH) tickBeam(w,c,s);
        if (s.age >= SACRIFICE) {
            // Transfer the remaining cast before vanilla death can untrack the entity or award loot.
            // A save made by an older build late in the ritual resumes from its stored age.
            Afterglows.get(w).take(c,s);
            broadcast(w,c,s.age);
            DamageSource source = s.source(w);
            s.original = null; // Posthumous ticks must not retain the killer or projectile.
            release(c,s);
            if (source.getAttacker() instanceof LivingEntity attacker) c.setAttacker(attacker);
            if (source.getAttacker() instanceof PlayerEntity player) c.setAttacking(player);
            else if (resolve(w,s.creditedPlayer) instanceof PlayerEntity player) c.setAttacking(player);
            // Complete the postponed vanilla death with its original source. No second damage
            // calculation, armor check or interception of the same fatal hit.
            c.setHealth(0);
            c.onDeath(source);
        }
    }

    private static void tickBeam(ServerWorld world, IllusionerEntity caster, State state) {
        if ((state.age - IMPACT) % 10 == 0) burnInsideBeam(world, caster, state);
        if (state.age - IMPACT < WIND_TICKS) pushWindFront(world, caster, state);
    }

    private static void resumeWind(ServerWorld w,UUID caster,State state) {
        CaptainWinds.resumeStarfall(w,caster,state.center,RADIUS,DEATH-IMPACT,state.age-IMPACT);
    }

    /** Per-dimension persistence is independent of the dead mob and never holds a chunk ticket. */
    private static final class Afterglows extends PersistentState {
        private record Beam(State state, int display, BlockPos block, WeakReference<IllusionerEntity> caster) {}
        private final Map<UUID,Beam> beams = new HashMap<>();
        private final Set<Integer> paused = new HashSet<>();
        // Restored displays cannot reuse another live entity's network ID after a server restart.
        private static int nextRestoredDisplay = -2;
        private static Afterglows get(ServerWorld w) {
            return w.getPersistentStateManager().getOrCreate(Afterglows::read, Afterglows::new, "cataclysm_starfall_beams");
        }
        private void take(IllusionerEntity caster, State state) {
            beams.put(caster.getUuid(),new Beam(state,caster.getId(),BlockPos.ofFloored(state.center),new WeakReference<>(caster)));
            markDirty();
        }
        private static Afterglows read(NbtCompound tag) {
            var store = new Afterglows();
            for (var entry : tag.getList("Beams", NbtElement.COMPOUND_TYPE)) {
                var n = (NbtCompound)entry;
                int savedEnd=IMPACT+(n.contains("BeamDuration")?n.getInt("BeamDuration"):88);
                if (!n.containsUuid("Caster") || n.getInt("Age")<SACRIFICE || n.getInt("Age")>=savedEnd) continue;
                var state = State.read(n);
                int display=nextRestoredDisplay--;
                store.beams.put(n.getUuid("Caster"),new Beam(state,display,BlockPos.ofFloored(state.center),new WeakReference<>(null)));
                store.paused.add(display);
            }
            return store;
        }
        @Override public NbtCompound writeNbt(NbtCompound nbt) {
            var saved = new NbtList();
            beams.forEach((id,beam)->{var n=beam.state.write();n.putUuid("Caster",id);saved.add(n);});
            nbt.put("Beams",saved);
            return nbt;
        }
        private void tick(ServerWorld world) {
            if (beams.isEmpty()) return;
            for (var iterator=beams.entrySet().iterator(); iterator.hasNext();) {
                var entry=iterator.next();var ownerId=entry.getKey();var beam=entry.getValue();
                var state=beam.state;
                if (!world.shouldTickEntity(beam.block)) {
                    if (paused.add(beam.display)) {
                        CaptainWinds.pauseStarfall(world,ownerId);
                        broadcast(world,beam.display,state,-1);
                    }
                    continue;
                }
                if (paused.remove(beam.display)) {
                    resumeWind(world,ownerId,state);
                    broadcast(world,beam.display,state,state.age);
                }
                if (++state.age >= DEATH) {
                    // The client still fades its rings and ground seal after the beam is gone.
                    broadcast(world,beam.display,state,DEATH);
                    iterator.remove();
                } else {
                    if (state.age % 10 == 0) broadcast(world,beam.display,state,state.age);
                    tickBeam(world,beam.caster.get(),state);
                }
                markDirty();
            }
        }
    }

    private static void burnInsideBeam(ServerWorld world, IllusionerEntity caster, State state) {
        double radius = FINISH_RADIUS * StarfallBeamRelease.radiusScale(state.age);
        var column = new Box(state.center.add(-radius, 0, -radius), state.center.add(radius, SKY_HEIGHT, radius));
        for (var target : world.getEntitiesByClass(LivingEntity.class, column, e -> eligible(caster, e))) {
            Box bounds = target.getBoundingBox();
            double dx = Math.max(0, Math.max(bounds.minX - state.center.x, state.center.x - bounds.maxX));
            double dz = Math.max(0, Math.max(bounds.minZ - state.center.z, state.center.z - bounds.maxZ));
            if (dx * dx + dz * dz > radius * radius) continue;
            for (int part = 0; part < 3; part++) {
                if (StarfallBeamRelease.partBrightness(state.age,part)<=0) continue;
                double low = state.center.y + SKY_HEIGHT * StarfallBeamRelease.partLow(state.age, part);
                double high = state.center.y + SKY_HEIGHT * StarfallBeamRelease.partHigh(state.age, part);
                if (high > low && bounds.maxY > low && bounds.minY < high) {
                    target.damage(caster == null ? world.getDamageSources().magic() : world.getDamageSources().indirectMagic(caster, caster), state.age == IMPACT ? 80 : 40);
                    break;
                }
            }
        }
    }

    /** Radius of the ground-hugging pressure wave. Shared by terrain dust and server knockback. */
    public static double windRadius(double elapsedTicks) {
        return RADIUS * Math.min(1, Math.max(0, elapsedTicks / WIND_TICKS));
    }

    private static void pushWindFront(ServerWorld world, IllusionerEntity caster, State state) {
        int elapsed = state.age - IMPACT;
        double inner = windRadius(elapsed), outer = windRadius(elapsed + 1);
        var front = new Box(state.center.add(-outer, -2, -outer), state.center.add(outer, 9, outer));
        for (var target : world.getEntitiesByClass(LivingEntity.class, front, e -> eligible(caster, e))) {
            double dx = target.getX() - state.center.x, dz = target.getZ() - state.center.z;
            double distance = Math.sqrt(dx * dx + dz * dz);
            if (distance < inner || distance >= outer || !state.windHits.add(target.getUuid())) continue;
            double force = (1 - target.getAttributeValue(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE))
                    * (1.7 - .65 * distance / RADIUS);
            if (force <= 0) continue;
            double angle = distance < .001 ? target.getId() : Math.atan2(dz, dx);
            target.addVelocity(Math.cos(angle)*force, .28*force, Math.sin(angle)*force);
            target.velocityModified = true;
        }
    }

    private static boolean eligible(IllusionerEntity c, LivingEntity e) {
        return e != c && e.isAlive() && !e.isRemoved() && !e.isSpectator() && !e.isInvulnerable()
            && !(e instanceof PlayerEntity p && p.isCreative());
    }

    private static boolean inDomain(IllusionerEntity c, State s, LivingEntity e) {
        return eligible(c,e) && e.squaredDistanceTo(s.center) <= RADIUS*RADIUS;
    }

    private static void fire(ServerWorld w, IllusionerEntity c, State s) {
        if (s.candidates == null || (s.age-BARRAGE)%10 == 0) {
            s.candidates = new ArrayList<>(w.getEntitiesByClass(LivingEntity.class,
                Box.of(s.center, 2*RADIUS, 2*RADIUS, 2*RADIUS), e -> inDomain(c,s,e)));
            s.candidates.sort(Comparator.comparingInt(Entity::getId));
        }
        LivingEntity first = null, next = null;
        for (var e : s.candidates) {
            if (!inDomain(c,s,e)) continue;
            if (first == null) first = e;
            if (e.getId() > s.lastId) { next = e; break; }
        }
        if (next == null) next = first;
        int slot = shotSlot(s.age);
        Vec3d from = aperture(s.center, slot), end;
        if (next != null) {
            end = next.getBoundingBox().getCenter(); s.lastId = next.getId();
        } else {
            // An empty arena still displays the cast. Every endpoint lies inside its ground seal.
            double phase = (s.age-BARRAGE)*1.201, radius = RADIUS*(.22+.43*(.5+.5*Math.sin(phase*.37)));
            end = s.center.add(radius*Math.cos(phase),.12,radius*Math.sin(phase));
        }
        var hit = w.raycast(new RaycastContext(from,end,RaycastContext.ShapeType.COLLIDER,RaycastContext.FluidHandling.NONE,c));
        if (hit.getType() != HitResult.Type.MISS) end = hit.getPos();
        for (var e : w.getEntitiesByClass(LivingEntity.class, new Box(from,end).expand(.2), e -> inDomain(c,s,e))) {
            var box = e.getBoundingBox().expand(.16);
            if (box.contains(from) || box.contains(end) || box.raycast(from,end).isPresent())
                e.damage(w.getDamageSources().magic(), 1);
        }
        for (var player : PlayerLookup.around(w,s.center,VIEW_DISTANCE)) {
            if (!ServerPlayNetworking.canSend(player,SHOT_PACKET)) continue;
            var buf = PacketByteBufs.create();
            buf.writeVarInt(c.getId()); buf.writeVarInt(slot); buf.writeVarInt(s.age);
            buf.writeDouble(end.x); buf.writeDouble(end.y); buf.writeDouble(end.z);
            ServerPlayNetworking.send(player,SHOT_PACKET,buf);
        }
    }

    private static void broadcast(ServerWorld w, IllusionerEntity c, int age) {
        broadcast(w,c.getId(),((Holder)c).cataclysm$getLastStand(),age);
    }
    private static void broadcast(ServerWorld w,int display,State s,int age) {
        for (var player : PlayerLookup.around(w,s.center,VIEW_DISTANCE)) sendState(player,display,s,age);
    }

    private static void sendState(ServerPlayerEntity player, int display, State s, int age) {
        if (!ServerPlayNetworking.canSend(player,STATE_PACKET)) return;
        var buf = PacketByteBufs.create();
        buf.writeVarInt(display); buf.writeVarInt(age);
        buf.writeDouble(s.center.x); buf.writeDouble(s.center.y); buf.writeDouble(s.center.z);
        ServerPlayNetworking.send(player,STATE_PACKET,buf);
    }
}
