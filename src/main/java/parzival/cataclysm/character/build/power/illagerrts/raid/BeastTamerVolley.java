package parzival.cataclysm.character.build.power.illagerrts.raid;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.CrossbowAttackGoal;
import net.minecraft.entity.mob.PillagerEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.mixin.character.build.power.sorcery.MobEntityGoalsAccessor;

public final class BeastTamerVolley {
    public static final String ARROW = "cataclysm_beast_tamer_volley";
    public static final int REST = 64;
    private static final class State { long next, aimSince=-1; }
    private static final Map<PillagerEntity,State> states = new WeakHashMap<>();
    private BeastTamerVolley() {}

    static ItemStack crossbow(){
        var stack=new ItemStack(Items.CROSSBOW);
        stack.addEnchantment(net.minecraft.enchantment.Enchantments.FLAME,1);
        return stack;
    }

    static void tick(ServerWorld world, PillagerEntity rider) {
        State state=states.computeIfAbsent(rider,r->{
            // The vanilla single-shot goal would compete for this same item and hand.
            ((MobEntityGoalsAccessor)r).cataclysm$goals().clear(goal->goal instanceof CrossbowAttackGoal<?>);
            return new State();
        });
        ItemStack bow=rider.getMainHandStack();
        // Migrate old worlds and restore a worn-out captain weapon without touching other pillagers.
        if (bow.isOf(Items.BOW) || bow.isEmpty()) {
            rider.clearActiveItem(); rider.setCharging(false);
            bow=crossbow(); rider.equipStack(EquipmentSlot.MAINHAND,bow);
        } else if (bow.isOf(Items.CROSSBOW) && net.minecraft.enchantment.EnchantmentHelper.getLevel(net.minecraft.enchantment.Enchantments.FLAME,bow)==0){
            bow.addEnchantment(net.minecraft.enchantment.Enchantments.FLAME,1);
        }
        LivingEntity target = rider.getTarget();
        var mount = BeastTamer.mount(rider);
        if (target == null && mount != null) target = mount.getTarget();
        if (rider.isAiDisabled() || !bow.isOf(Items.CROSSBOW) || !canShoot(rider,target)) {
            if(rider.getActiveItem().isOf(Items.CROSSBOW)) rider.clearActiveItem();
            rider.setCharging(false); state.aimSince=-1;return;
        }
        rider.getLookControl().lookAt(target,40,35);
        if(CrossbowItem.isCharged(bow)){
            if(state.aimSince<0) state.aimSince=world.getTime();
            if(world.getTime()-state.aimSince < 5 || world.getTime()<state.next) return;
            if(rider.getTarget()!=target) rider.setTarget(target);
            fire(world,rider,bow);
            state.next=world.getTime()+REST; state.aimSince=-1;
        }else if(!rider.isUsingItem()){
            if(world.getTime()>=state.next){
                rider.setCurrentHand(Hand.MAIN_HAND); rider.setCharging(true);
                IllagerBattleSounds.play(rider,IllagerBattleSounds.Cue.BOW_DRAW);
            }
        }else if(rider.getActiveItem().isOf(Items.CROSSBOW) && rider.getItemUseTime()>=CrossbowItem.getPullTime(bow)){
            // Vanilla consumes ammo, stores ChargedProjectiles and plays the loading click.
            rider.stopUsingItem(); rider.setCharging(false); state.aimSince=world.getTime();
        }
    }

    private static boolean canShoot(PillagerEntity rider, LivingEntity target) {
        return target != null && RaidCaptains.canAttack(rider,target) && rider.squaredDistanceTo(target)<=32*32 && rider.canSee(target);
    }

    private static void fire(ServerWorld w, PillagerEntity rider, ItemStack bow) {
        // Vanilla fires the central physical bolt and consumes the load. Our volley hook
        // launches the four outer bolts from that same shot, once per real crossbow release.
        var ammo=new NbtList();ammo.add(new ItemStack(Items.ARROW).writeNbt(new NbtCompound()));
        bow.getOrCreateNbt().put("ChargedProjectiles",ammo);
        CrossbowItem.shootAll(w,rider,Hand.MAIN_HAND,bow,2.45f,0);
        CrossbowItem.setCharged(bow,false);rider.postShoot();
        IllagerBattleSounds.play(rider,IllagerBattleSounds.Cue.BOW_RELEASE);
    }

    public static boolean shoot(PillagerEntity rider, LivingEntity target, ProjectileEntity projectile){
        if(!BeastTamer.isCaptain(rider) || !(rider.getWorld() instanceof ServerWorld w)
                || !(projectile instanceof PersistentProjectileEntity center) || !canShoot(rider,target))return false;
        for(int i=-2;i<=2;i++){
            var arrow=i==0?center:new ArrowEntity(w,rider);
            Vec3d aim=new Vec3d(target.getX(),target.getBodyY(.52),target.getZ()).subtract(arrow.getPos());
            aim=aim.add(0,aim.horizontalLength()*.055,0).rotateY((float)Math.toRadians(i*3.5));
            arrow.setVelocity(aim.x,aim.y,aim.z,2.45f,0);
            arrow.setShotFromCrossbow(true);arrow.setSound(SoundEvents.ITEM_CROSSBOW_HIT);
            arrow.addCommandTag(ARROW);IncendiaryArrows.mark(arrow,rider);
            if(i!=0) w.spawnEntity(arrow);
        }
        return true;
    }
}
