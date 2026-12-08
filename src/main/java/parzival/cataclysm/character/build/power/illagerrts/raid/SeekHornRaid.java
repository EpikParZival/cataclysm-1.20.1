package parzival.cataclysm.character.build.power.illagerrts.raid;

import java.util.Comparator;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityGroup;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.TntEntity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.mob.PillagerEntity;
import net.minecraft.entity.passive.IronGolemEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.village.raid.Raid;
import net.minecraft.village.raid.RaidManager;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameRules;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.character.build.power.illagerrts.ability.PillagerAura;
import parzival.cataclysm.character.build.power.illagerrts.ability.RavagerRiding;
import parzival.cataclysm.mixin.character.build.power.illagerrts.raid.RaidManagerAccessor;

public final class SeekHornRaid {
    public static final String RAIDER_TAG = "cataclysm_seek_raider";
    public static final String FIRESTARTER_TAG = "cataclysm_raid_firestarter";
    public static final String BOMBER_TAG = "cataclysm_raid_bomber";
    public static final String TNT_TAG = "cataclysm_raid_tnt";

    private SeekHornRaid() {}

    public static void register() {
        SeekRaidCommand.register();
        // Keep membership protection for primed TNT even after its igniter dies or a reload.
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
                !(entity instanceof ServerPlayerEntity player && isProtected(player)
                        && source.getSource() instanceof TntEntity tnt && isRaidTnt(tnt)));
    }

    public static boolean isSeekHorn(ItemStack stack) {
        return stack.isOf(Items.GOAT_HORN) && stack.hasNbt()
                && "minecraft:seek_goat_horn".equals(stack.getNbt().getString("instrument"));
    }

    /** Called only after vanilla has successfully played the horn, on the logical server. */
    @Nullable
    public static Raid soundHorn(ServerPlayerEntity player, ItemStack stack) {
        if (!isSeekHorn(stack) || !RavagerRiding.isOwnerWithBook(player)) return null;
        if (!parzival.cataclysm.character.build.power.illagerrts.rts.RtsArmy.canSummon(player)) return null;
        ServerWorld world = player.getServerWorld();
        if (world.getDifficulty() == Difficulty.PEACEFUL || world.getGameRules().getBoolean(GameRules.DISABLE_RAIDS)) {
            player.sendMessage(Text.literal("Raids are disabled in this world."), true);
            return null;
        }
        for (ServerWorld other : player.getServer().getWorlds()) {
            for (Raid raid : ((RaidManagerAccessor) other.getRaidManager()).cataclysm$getRaids().values()) {
                if (!raid.hasStopped() && !raid.isFinished()
                        && ((CommandedRaid) raid).cataclysm$getCommander() != null) {
                    player.sendMessage(Text.literal("You already have an active Seek raid."), true);
                    return null;
                }
            }
        }
        Raid nearby = world.getRaidAt(player.getBlockPos());
        if (nearby != null && !nearby.isFinished() && !nearby.hasStopped()) {
            player.sendMessage(Text.literal("A raid is already active here."), true);
            return null;
        }
        if (findSpawnGround(world, player.getBlockPos(), 80) == null) {
            player.sendMessage(Text.literal("No clear, solid ground for your raid was found nearby."), true);
            return null;
        }
        RaidManager manager = world.getRaidManager();
        RaidManagerAccessor access = (RaidManagerAccessor) manager;
        Raid raid = new Raid(access.cataclysm$nextRaidId(), world, player.getBlockPos());
        ((CommandedRaid) raid).cataclysm$setCommander(player.getUuid());
        ((CommandedRaid)raid).cataclysm$setDefensive(parzival.cataclysm.character.build.power.illagerrts.rts.RtsState.get(player.getServer()).defensiveRaid);
        raid.setBadOmenLevel(1);
        access.cataclysm$getRaids().put(raid.getRaidId(), raid);
        parzival.cataclysm.character.build.power.illagerrts.rts.RtsArmy.commit(player, raid);
        manager.markDirty();
        player.sendMessage(Text.literal("Your Seek raid is gathering. The first wave is on its way!"), false);
        return raid;
    }

    /** Search around the caller's elevation as well as the surface: caves and Nether work too. */
    @Nullable
    public static BlockPos findSpawnGround(ServerWorld world, BlockPos center, int tries) {
        for (int i = 0; i < tries; i++) {
            double angle = world.random.nextDouble() * Math.PI * 2.0;
            int radius = 8 + world.random.nextInt(25);
            int x = center.getX() + (int) (Math.cos(angle) * radius);
            int z = center.getZ() + (int) (Math.sin(angle) * radius);
            for (int dy = 0; dy <= 16; dy++) {
                for (int sign : new int[]{1, -1}) {
                    BlockPos feet = new BlockPos(x, center.getY() + dy * sign, z);
                    if (!world.isChunkLoaded(feet) || !world.getWorldBorder().contains(feet)
                            || feet.getY() <= world.getBottomY() || feet.getY() + 3 >= world.getTopY()) continue;
                    if (!world.getBlockState(feet.down()).isSideSolidFullSquare(world, feet.down(), Direction.UP)
                            || !world.getFluidState(feet).isEmpty()) continue;
                    Box space = new Box(x - 0.5, feet.getY(), z - 0.5, x + 1.5, feet.getY() + 2.5, z + 1.5);
                    if (world.isSpaceEmpty(null, space)) return feet.down(); // Raid.addRaider adds one to Y.
                }
            }
        }
        return null;
    }

    public static void addSpecialists(Raid raid, ServerWorld world, BlockPos ground) {
        if (((CommandedRaid) raid).cataclysm$getCommander() == null||((CommandedRaid)raid).cataclysm$isDefensive()) return;
        for (String role : new String[]{FIRESTARTER_TAG, BOMBER_TAG}) {
            PillagerEntity pillager = EntityType.PILLAGER.create(world);
            if (pillager == null) continue;
            pillager.addCommandTag(role);
            raid.addRaider(raid.getGroupsSpawned(), pillager, ground, false);
            equipSword(pillager); // initialize() equips a crossbow, so replace it afterwards.
            pillager.setCanPickUpLoot(false);
            pillager.setEquipmentDropChance(EquipmentSlot.MAINHAND, 0.0F);
        }
    }

    public static boolean isCommanded(Entity entity) { return entity.getCommandTags().contains(RAIDER_TAG); }
    public static boolean isSpecialist(Entity entity) {
        return entity instanceof PillagerEntity && (entity.getCommandTags().contains(FIRESTARTER_TAG)
                || entity.getCommandTags().contains(BOMBER_TAG));
    }
    public static boolean isRaidTnt(Entity entity) { return entity.getCommandTags().contains(TNT_TAG); }
    public static void equipSword(RaiderEntity mob) {
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        if (mob.getRaid() instanceof parzival.cataclysm.character.build.power.illagerrts.rts.RtsArmy.ArmyRaid army && army.cataclysm$armyOption() > 0)
            sword.addEnchantment(net.minecraft.enchantment.Enchantments.SHARPNESS, army.cataclysm$armyOption());
        mob.equipStack(EquipmentSlot.MAINHAND, sword);
    }
    public static boolean isProtected(ServerPlayerEntity player) {
        return PillagerAura.isPillagerAlly(player);
    }

    public static boolean validTarget(RaiderEntity mob, LivingEntity target) {
        if (CaptainKind.of(mob)!=null || BeastTamer.isMount(mob)) return RaidCaptains.canAttack(mob,target);
        return orderAllows(mob,target);
    }
    static boolean orderAllows(RaiderEntity mob, LivingEntity target) {
        if (target == null || !target.isAlive() || target.isSpectator() || target == mob || !mob.canTarget(target)) return false;
        if (Duskbinder.isBoundGolem(target)) return false;
        if (RoyalGuards.isEscortMember(mob)) return RoyalGuards.canEngage(mob, target);
        if(RaidOrders.defensive(mob))return RaidOrders.defensiveTarget(mob,target);
        if (target instanceof ServerPlayerEntity player) return !player.isCreative() && !isProtected(player);
        return !(target instanceof PlayerEntity) && (target.getGroup() == EntityGroup.UNDEAD
                || target instanceof VillagerEntity || target instanceof IronGolemEntity);
    }

    @Nullable
    public static LivingEntity findTarget(RaiderEntity mob) {
        return mob.getWorld().getEntitiesByClass(LivingEntity.class, mob.getBoundingBox().expand(96),
                        target -> validTarget(mob, target) && mob.squaredDistanceTo(target) <= 96 * 96)
                .stream().min(Comparator.<LivingEntity>comparingInt(target -> target instanceof PlayerEntity ? 0 : 1)
                        .thenComparingDouble(mob::squaredDistanceTo)).orElse(null);
    }
}
