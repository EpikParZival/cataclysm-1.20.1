package parzival.cataclysm.character.build.power.illagerrts.rts;

import java.util.EnumSet;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.item.*;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.*;
import net.minecraft.text.Text;
import net.minecraft.util.*;
import net.minecraft.village.*;

/** Vanilla merchant screen and real, persisted stock; only tagged settlement residents trade. */
public final class RtsTrades {
    public interface Holder { Data cataclysm$tradeData(); boolean cataclysm$isSettlementTrader(); void cataclysm$setSettlementTrader(boolean resident); int cataclysm$profession(); void cataclysm$setProfession(int profession); }
    public static final class Data {
        public TradeOfferList offers=new TradeOfferList();
        public PlayerEntity customer;
        public net.minecraft.screen.ScreenHandler screen;
        public long restock;
        public int experience;
        public RtsJobs.Job job, pending;
        public net.minecraft.util.math.BlockPos station;
        public String dimension="";
        public long searchAfter, claimUntil;
        public boolean traded;
        public NbtCompound save(){var n=new NbtCompound();n.put("Offers",offers.toNbt());n.putLong("Restock",restock);n.putInt("Experience",experience);RtsJobs.save(this,n);return n;}
        public void load(NbtCompound n){offers=new TradeOfferList(n.getCompound("Offers"));restock=n.getLong("Restock");experience=n.getInt("Experience");RtsJobs.load(this,n);}
    }
    private RtsTrades(){}
    public static Data data(RaiderEntity mob){return ((Holder)mob).cataclysm$tradeData();}
    public static boolean peaceful(RaiderEntity mob){var area=RtsActors.area(mob);return mob.isAlive()&&RtsActors.isResident(mob)&&area!=null&&area.threat==null;}
    public static TradeOfferList offers(RaiderEntity mob){
        Data data=data(mob);
        if(data.job==null)return new TradeOfferList();
        if(data.offers.isEmpty()){
            RtsJobs.fillOffers(data.job,data.offers);
            data.restock=mob.getWorld().getTime()+12000;
        }
        return data.offers;
    }
    public static void register(){
        UseEntityCallback.EVENT.register((player,world,hand,entity,hit)->{
            if(!(entity instanceof RaiderEntity mob)||hand!=Hand.MAIN_HAND||player.isSneaking())return ActionResult.PASS;
            if(world.isClient)return ((Holder)mob).cataclysm$isSettlementTrader()?ActionResult.SUCCESS:ActionResult.PASS;
            if(!RtsActors.isResident(mob))return ActionResult.PASS;
            if(!(player instanceof ServerPlayerEntity)||!peaceful(mob)||player.squaredDistanceTo(mob)>64)return ActionResult.FAIL;
            RtsJobs.tick(mob);
            Data data=data(mob);
            if(data.job==null){player.sendMessage(Text.literal("This resident needs a job site before trading."),true);return ActionResult.SUCCESS;}
            if(data.customer!=null&&data.customer!=player)return ActionResult.FAIL;
            offers(mob);data.customer=player;mob.setTarget(null);mob.getNavigation().stop();
            new Trader(mob).sendOffers(player,Text.literal("Settlement "+data.job.title),1);data.screen=player.currentScreenHandler;
            return ActionResult.SUCCESS;
        });
    }
    public static final class Trader implements Merchant {
        private final RaiderEntity mob;private final Data data;
        public Trader(RaiderEntity mob){this.mob=mob;this.data=data(mob);}
        public void setCustomer(PlayerEntity customer){data.customer=customer;}
        public PlayerEntity getCustomer(){return data.customer;}
        public TradeOfferList getOffers(){return offers(mob);}
        public void setOffersFromServer(TradeOfferList offers){data.offers=offers;}
        public void trade(TradeOffer offer){offer.use();data.traded=true;data.experience+=offer.getMerchantExperience();if(mob.getWorld() instanceof ServerWorld world)RtsSounds.emit(world,mob.getPos(),RtsSounds.Cue.TRADE);}
        public void onSellingItem(ItemStack stack){}
        public int getExperience(){return data.experience;}
        public void setExperienceFromServer(int experience){data.experience=experience;}
        public boolean isLeveledMerchant(){return false;}
        public SoundEvent getYesSound(){return SoundEvents.ENTITY_PILLAGER_AMBIENT;}
        public boolean isClient(){return mob.getWorld().isClient;}
    }
    public static final class Trading extends Goal {
        private final RaiderEntity mob;
        public Trading(RaiderEntity mob){this.mob=mob;setControls(EnumSet.of(Control.MOVE,Control.LOOK));}
        public boolean canStart(){return RtsActors.isResident(mob)&&data(mob).customer!=null;}
        public boolean shouldContinue(){return canStart();}
        public boolean shouldRunEveryTick(){return true;}
        public void tick(){
            var d=data(mob);var player=d.customer;if(player==null)return;
            if(!peaceful(mob)||!player.isAlive()||player.getWorld()!=mob.getWorld()||player.squaredDistanceTo(mob)>64||player.currentScreenHandler!=d.screen){
                if(player.currentScreenHandler==d.screen&&player instanceof ServerPlayerEntity serverPlayer)serverPlayer.closeHandledScreen();d.customer=null;return;
            }
            mob.getNavigation().stop();mob.setTarget(null);mob.getLookControl().lookAt(player,30,30);
        }
    }
}
