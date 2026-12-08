package parzival.cataclysm.character.build.power.illagerrts.raid;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.UUID;
import net.minecraft.block.AbstractFireBlock;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.Tameable;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.mob.Angerable;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.passive.*;
import net.minecraft.entity.mob.PillagerEntity;
import net.minecraft.entity.mob.VexEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.character.build.power.illagerrts.rts.RtsActors;
import parzival.cataclysm.character.build.power.illagerrts.rts.RtsProtection;

public final class RoyalGuards {
    public static final String TAG = "cataclysm_royal_guard";
    public static final String AXE = "cataclysm_royal_axe";
    private static final String OWNER = "cataclysm_royal_owner_";
    private static final int SIZE = 7;

    private RoyalGuards() {}

    public static boolean isGuard(RaiderEntity mob) { return mob.getCommandTags().contains(TAG); }

    private static final String AUX = "cataclysm_royal_mount", SQUAD = "cataclysm_royal_squad_";
    public static boolean isEscortMember(RaiderEntity e) { return isGuard(e) || e.getCommandTags().contains(AUX); }
    private static UUID taggedId(RaiderEntity e,String prefix) {
        for(String tag:e.getCommandTags()) if(tag.startsWith(prefix)) {
            try {return UUID.fromString(tag.substring(prefix.length()));}catch(IllegalArgumentException ignored){}
        }
        return null;
    }
    static UUID squadId(RaiderEntity e) { return taggedId(e,SQUAD); }
    public static UUID ownerId(RaiderEntity e) { return taggedId(e,OWNER); }
    public static boolean isDeparting(net.minecraft.entity.Entity entity) {
        return entity.getCommandTags().contains(RoyalDismissal.TAG);
    }
    public static int dismiss(ServerPlayerEntity owner) { return RoyalDismissal.order(owner); }
    static boolean superseded(ServerWorld world,RaiderEntity e) {
        return !isDeparting(e) && RoyalEscortState.get(world).superseded(e);
    }
    private static void mark(RaiderEntity e,UUID owner,UUID captain,boolean mount) {
        e.addCommandTag(mount?AUX:TAG);e.addCommandTag(OWNER+owner);e.addCommandTag(SQUAD+captain);
        e.addCommandTag(SeekHornRaid.RAIDER_TAG);e.setPersistent();e.setCanPickUpLoot(false);e.setAbleToJoinRaid(false);
    }
    public static CaptainKind selected(ServerPlayerEntity player) {
        return RoyalEscortState.get(player.getServerWorld()).choice(player.getUuid());
    }
    public static int summon(ServerCommandSource source) {
        return summon(source,source.getEntity() instanceof ServerPlayerEntity player ? selected(player):CaptainKind.ILLUSIONER);
    }
    public static int summon(ServerCommandSource source,CaptainKind kind) {
        if (!(source.getEntity() instanceof ServerPlayerEntity player)) {
            source.sendError(Text.literal("Royal Guards must be summoned by a player."));
            return 0;
        }
        ServerWorld world=source.getWorld();
        var positions=spawnPositions(world,source.getPosition());
        if (positions.size()<SIZE) {
            source.sendError(Text.literal("The Royal Guards need open ground nearby to assemble."));return 0;
        }
        RaiderEntity captain=null;
        for(int i=positions.size()-1;i>=0 && captain==null;i--) {
            captain=RaidCaptains.create(kind,world,Vec3d.ofBottomCenter(positions.get(i)));
            if(captain!=null)positions.remove(i);
        }
        if(captain==null){source.sendError(Text.literal("The captain needs more open ground."));return 0;}
        var spawned=new ArrayList<RaiderEntity>();spawned.add(captain);
        var leader=captain.getUuid();
        mark(captain,player.getUuid(),leader,false);
        if(captain.getVehicle() instanceof RaiderEntity mount) {
            mark(mount,player.getUuid(),leader,true);spawned.add(mount);
        }
        for(int i=0;i<SIZE-1;i++) {
            var guard=EntityType.PILLAGER.create(world);var pos=positions.get(i);
            if(guard!=null) {
                guard.refreshPositionAndAngles(pos.getX()+.5,pos.getY(),pos.getZ()+.5,source.getRotation().y,0);
                guard.initialize(world,world.getLocalDifficulty(pos),SpawnReason.COMMAND,null,null);
                equipPillager(guard,i);mark(guard,player.getUuid(),leader,false);
                if(world.spawnEntity(guard)){spawned.add(guard);continue;}
            }
            spawned.forEach(RaiderEntity::discard);
            source.sendError(Text.literal("The Royal Guards could not assemble."));return 0;
        }
        var escortState=RoyalEscortState.get(world);
        escortState.replace(player.getUuid(),leader,kind);
        spawned.forEach(escortState::remember);
        RaidCaptains.retirePrevious(world,player.getUuid());
        parzival.cataclysm.character.build.power.illagerrts.rts.RtsSounds.emit(world,player.getPos(),
                parzival.cataclysm.character.build.power.illagerrts.rts.RtsSounds.Cue.GUARD_SUMMON);
        source.sendFeedback(()->Text.literal("Summoned the Royal Guards with "+kind.title+"."),false);
        return SIZE;
    }

    private static void equipPillager(PillagerEntity guard, int index) {
        var health = guard.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH);
        health.setBaseValue(34);
        guard.setHealth(guard.getMaxHealth());
        if (index >= 4) {
            guard.addCommandTag(AXE);
            guard.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE).setBaseValue(4);
            guard.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
            guard.setCustomName(Text.translatable("entity.cataclysm.royal_axe_guard"));
        } else {
            guard.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.CROSSBOW));
            if (index < 2) guard.addCommandTag(RaidFireSupport.TAG);
            guard.setCustomName(Text.translatable(index < 2 ? "entity.cataclysm.royal_fire_guard" : "entity.cataclysm.royal_crossbow_guard"));
        }
    }

    private static ArrayList<BlockPos> spawnPositions(ServerWorld world, Vec3d origin) {
        var positions = new ArrayList<BlockPos>(SIZE);
        for (int i = 0; i < 45 && positions.size() < SIZE; i++) {
            double angle = i * 2.399963;
            double radius = 3.5 + i / 9;
            BlockPos pos = RtsActors.standingPosition(world,
                    BlockPos.ofFloored(origin.add(Math.cos(angle) * radius, -1, Math.sin(angle) * radius)));
            if (pos == null || Math.abs(pos.getY() - origin.y) > 4 || positions.contains(pos)) continue;
            if (world.getBlockState(pos).getBlock() instanceof AbstractFireBlock) continue;
            if (world.isSpaceEmpty(null, Box.of(Vec3d.ofBottomCenter(pos).add(0, 0.95, 0), 0.66, 1.9, 0.66))) {
                positions.add(pos);
            }
        }
        return positions;
    }

    public static ServerPlayerEntity owner(RaiderEntity guard) {
        if (isDeparting(guard) || !(guard.getWorld() instanceof ServerWorld world)) return null;
        for (String tag : guard.getCommandTags()) {
            if (tag.startsWith(OWNER)) {
                try {
                    var entity = world.getPlayerByUuid(UUID.fromString(tag.substring(OWNER.length())));
                    return entity instanceof ServerPlayerEntity player && player.isAlive() && !player.isSpectator() ? player : null;
                } catch (IllegalArgumentException ignored) {
                    return null;
                }
            }
        }
        return null;
    }

    static LivingEntity findThreat(RaiderEntity guard) {
        ServerPlayerEntity player = owner(guard);
        if (player == null) return null;
        if (SeekHornRaid.validTarget(guard, player.getAttacker())) return player.getAttacker();
        if (SeekHornRaid.validTarget(guard, guard.getAttacker())) return guard.getAttacker();
        var leader=formationLeader(guard,player);
        if(leader!=null && SeekHornRaid.validTarget(guard,leader.getAttacker()))return leader.getAttacker();
        LivingEntity nearest = null;
        double distance = Double.POSITIVE_INFINITY;
        for (LivingEntity threat : guard.getWorld().getEntitiesByClass(MobEntity.class, player.getBoundingBox().expand(20),
                hostile -> canEngage(guard, player, hostile))) {
            double measured = guard.squaredDistanceTo(threat);
            if (measured < distance && guard.canSee(threat)) {
                nearest = threat;
                distance = measured;
            }
        }
        return nearest;
    }

    static boolean canEngage(RaiderEntity guard, LivingEntity target) {
        ServerPlayerEntity player = owner(guard);
        return player != null && canEngage(guard, player, target);
    }

    private static boolean canEngage(RaiderEntity guard, ServerPlayerEntity player, LivingEntity target) {
        if (target == null || !target.isAlive() || target.isSpectator() || target.getWorld()!=player.getWorld()
                || isDeparting(guard) || target == player || guard.isTeammate(target) || player.isTeammate(target)
                || target instanceof Tameable pet && pet.getOwnerUuid()!=null
                || target instanceof AbstractHorseEntity horse && horse.isTame()
                || target instanceof MerchantEntity || target instanceof IronGolemEntity golem && golem.isPlayerCreated()
                || RtsActors.isActor(target) || Duskbinder.isBoundGolem(target) || target instanceof RaiderEntity || target instanceof VexEntity
                || target.squaredDistanceTo(player) > 20 * 20 || RtsProtection.protects(target)) return false;
        boolean retaliating = (target == player.getAttacker() && player.age - player.getLastAttackedTime() < 200)
                || (target == guard.getAttacker() && guard.age - guard.getLastAttackedTime() < 200);
        var leader=formationLeader(guard,player);
        if(leader!=null && target==leader.getAttacker() && leader.age-leader.getLastAttackedTime()<200)retaliating=true;
        if (target instanceof ServerPlayerEntity enemy) {
            return retaliating && !enemy.isCreative() && !SeekHornRaid.isProtected(enemy)
                    && player.getServer().isPvpEnabled() && player.shouldDamagePlayer(enemy);
        }
        if (!(target instanceof MobEntity mob)) return false;
        // Monster includes ghasts, slimes and bosses outside the HostileEntity class hierarchy.
        // Angerable also covers wild neutral mobs before their first provocation.
        if (mob instanceof Monster || mob.getType().getSpawnGroup()==SpawnGroup.MONSTER || mob instanceof Angerable
                || mob instanceof LlamaEntity || mob instanceof DolphinEntity || mob instanceof PandaEntity
                || mob instanceof GoatEntity || mob instanceof PufferfishEntity) return true;
        // A modded animal with an actual attack target may defend itself. Grazing livestock remains peaceful.
        return retaliating && mob.getTarget()!=null;
    }

    private static LivingEntity formationLeader(RaiderEntity guard,ServerPlayerEntity owner) {
        // The formation gathers on the book wearer first, then guards the nearby captain.
        if(owner==null || guard.squaredDistanceTo(owner)>7*7)return owner;
        var id=taggedId(guard,SQUAD);
        if(id!=null && !id.equals(guard.getUuid()) && ((ServerWorld)guard.getWorld()).getEntity(id) instanceof RaiderEntity leader
                && leader.isAlive() && leader.squaredDistanceTo(owner)<6*6)return leader;
        return owner;
    }

    public static final class Escort extends Goal {
        private final RaiderEntity guard;
        private LivingEntity owner;
        private int retry;

        public Escort(RaiderEntity guard) {
            this.guard = guard;
            setControls(EnumSet.of(Control.MOVE));
        }

        @Override public boolean canStart() {
            if (!isGuard(guard) || guard.getTarget() != null) return false;
            owner = formationLeader(guard,owner(guard));
            return owner != null && guard.squaredDistanceTo(owner) > 25;
        }

        @Override public boolean shouldContinue() {
            return owner != null && owner == formationLeader(guard,owner(guard)) && guard.getTarget() == null && guard.squaredDistanceTo(owner) > 9;
        }
        @Override public void start() { retry = 0; }

        @Override public void tick() {
            if (retry-- > 0) return;
            retry = 9;
            double angle = (guard.getUuid().getLeastSignificantBits() & 255) * Math.PI / 128;
            Vec3d position = owner.getPos().add(Math.cos(angle) * 2.8, 0, Math.sin(angle) * 2.8);
            guard.getNavigation().startMovingTo(position.x, position.y, position.z, 1.15);
        }

        @Override public void stop() { guard.getNavigation().stop(); }
    }

    public static final class AxeCombat extends MeleeAttackGoal {
        private final PillagerEntity guard;
        public AxeCombat(PillagerEntity guard) {
            super(guard, 1.17, true);
            this.guard = guard;
        }
        @Override public boolean canStart() {
            return guard.getCommandTags().contains(AXE) && SeekHornRaid.validTarget(guard, guard.getTarget()) && super.canStart();
        }
        @Override public boolean shouldContinue() {
            return SeekHornRaid.validTarget(guard, guard.getTarget()) && super.shouldContinue();
        }
    }
}
