package parzival.cataclysm.character.build.power.illagerrts.rts;

import java.util.EnumSet;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.item.*;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.village.*;
import net.minecraft.world.poi.*;

/** Residents share vanilla POI tickets with villagers; employment requires a physical visit. */
public final class RtsJobs {
    private RtsJobs() {}
    public enum Job {
        FARMER("Farmer", PointOfInterestTypes.FARMER, Items.WHEAT,20,Items.BREAD,6),
        FLETCHER("Fletcher",PointOfInterestTypes.FLETCHER,Items.STICK,32,Items.ARROW,16),
        FISHERMAN("Fisherman",PointOfInterestTypes.FISHERMAN,Items.COD,15,Items.COOKED_COD,6),
        SHEPHERD("Shepherd",PointOfInterestTypes.SHEPHERD,Items.WHITE_WOOL,18,Items.SHEARS,1),
        ARMORER("Armorer",PointOfInterestTypes.ARMORER,Items.IRON_INGOT,4,Items.IRON_HELMET,1),
        TOOLSMITH("Toolsmith",PointOfInterestTypes.TOOLSMITH,Items.COAL,15,Items.STONE_PICKAXE,1),
        WEAPONSMITH("Weaponsmith",PointOfInterestTypes.WEAPONSMITH,Items.COAL,15,Items.IRON_SWORD,1),
        BUTCHER("Butcher",PointOfInterestTypes.BUTCHER,Items.CHICKEN,14,Items.COOKED_PORKCHOP,5),
        LEATHERWORKER("Leatherworker",PointOfInterestTypes.LEATHERWORKER,Items.LEATHER,6,Items.LEATHER_BOOTS,1),
        LIBRARIAN("Librarian",PointOfInterestTypes.LIBRARIAN,Items.PAPER,24,Items.BOOKSHELF,1),
        CARTOGRAPHER("Cartographer",PointOfInterestTypes.CARTOGRAPHER,Items.PAPER,24,Items.MAP,1),
        CLERIC("Cleric",PointOfInterestTypes.CLERIC,Items.ROTTEN_FLESH,32,Items.REDSTONE,2),
        MASON("Mason",PointOfInterestTypes.MASON,Items.CLAY_BALL,10,Items.BRICK,10);
        public final String title;
        final RegistryKey<PointOfInterestType> poi;
        final Item buy,sell;final int buyCount,sellCount;
        Job(String title,RegistryKey<PointOfInterestType> poi,Item buy,int buyCount,Item sell,int sellCount){this.title=title;this.poi=poi;this.buy=buy;this.buyCount=buyCount;this.sell=sell;this.sellCount=sellCount;}
        static Job of(RegistryEntry<PointOfInterestType> type){for(Job j:values())if(type.matchesKey(j.poi))return j;return null;}
        static Job parse(String name){try{return valueOf(name);}catch(IllegalArgumentException ex){return null;}}
    }
    public static void fillOffers(Job job,TradeOfferList offers){
        offers.add(new TradeOffer(new ItemStack(job.buy,job.buyCount),new ItemStack(Items.EMERALD),16,2,0.05F));
        int price=switch(job){case ARMORER,WEAPONSMITH,LIBRARIAN->5;case SHEPHERD,LEATHERWORKER,CARTOGRAPHER->3;default->1;};
        offers.add(new TradeOffer(new ItemStack(Items.EMERALD,price),new ItemStack(job.sell,job.sellCount),16,2,0.05F));
        if(job==Job.FLETCHER)offers.add(new TradeOffer(new ItemStack(Items.EMERALD,3),new ItemStack(Items.CROSSBOW),8,3,0.05F));
    }
    public static void save(RtsTrades.Data d,NbtCompound n){
        n.putBoolean("JobTraded",d.traded);
        if(d.job!=null)n.putString("Profession",d.job.name());
        if(d.pending!=null)n.putString("WorkType",d.pending.name());
        if(d.station!=null){n.putLong("Worksite",d.station.asLong());n.putString("WorkDimension",d.dimension);n.putLong("ClaimUntil",d.claimUntil);}
    }
    public static void load(RtsTrades.Data d,NbtCompound n){
        d.job=Job.parse(n.getString("Profession"));d.pending=Job.parse(n.getString("WorkType"));d.traded=n.getBoolean("JobTraded");
        d.station=n.contains("Worksite")?BlockPos.fromLong(n.getLong("Worksite")):null;
        d.dimension=n.getString("WorkDimension");d.claimUntil=n.getLong("ClaimUntil");
        // Old universal offers cannot be used without employment.
        if(d.job==null)d.offers.clear();
    }
    public static void register(){
        ServerEntityEvents.ENTITY_UNLOAD.register((entity,world)->{
            if(entity instanceof RaiderEntity mob&&mob.getRemovalReason()!=null&&
                (mob.getRemovalReason().shouldDestroy()||mob.getRemovalReason()==Entity.RemovalReason.CHANGED_DIMENSION))release(mob);
        });
    }
    public static void release(RaiderEntity mob){
        var d=RtsTrades.data(mob);
        if(d.station!=null&&d.pending!=null&&mob.getWorld() instanceof ServerWorld current){
            for(ServerWorld world:current.getServer().getWorlds())if(RtsEngine.dimension(world).equals(d.dimension)){
                var poi=world.getPointOfInterestStorage();
                if(poi.hasTypeAt(d.pending.poi,d.station)&&poi.getFreeTickets(d.station)==0)poi.releaseTicket(d.station);
            }
        }
        d.station=null;d.pending=null;
    }
    public static void tick(RaiderEntity mob){
        if(!(mob.getWorld() instanceof ServerWorld world)||!RtsActors.isResident(mob))return;
        var d=RtsTrades.data(mob);long now=world.getTime();
        if(d.station!=null){
            boolean sameDimension=d.dimension.equals(RtsEngine.dimension(world));
            if(!sameDimension||(world.isChunkLoaded(d.station)&&
                    (d.pending==null||!world.getPointOfInterestStorage().hasTypeAt(d.pending.poi,d.station)))
                    ||d.job==null&&now>d.claimUntil){
                release(mob);d.searchAfter=now+100;
                if(!d.traded){d.job=null;d.offers.clear();if(d.customer instanceof net.minecraft.server.network.ServerPlayerEntity player)player.closeHandledScreen();d.customer=null;}
            }
        }
        if(RtsTrades.peaceful(mob)&&d.customer==null){
            if(d.station==null&&now>=d.searchAfter){
                d.searchAfter=now+100;var area=RtsActors.area(mob);
                var found=world.getPointOfInterestStorage().getPosition(type->{Job j=Job.of(type);return j!=null&&(d.job==null||j==d.job);},
                    (type,pos)->{
                        if(!world.isChunkLoaded(pos)||!RtsActors.nearHome(area,pos.toCenterPos(),24))return false;
                        var path=mob.getNavigation().findPathTo(pos,1);return path!=null&&path.reachesTarget();
                    },mob.getBlockPos(),32);
                if(found.isPresent()){
                    d.station=found.get().toImmutable();d.pending=Job.of(world.getPointOfInterestStorage().getType(d.station).orElseThrow());
                    d.dimension=RtsEngine.dimension(world);d.claimUntil=now+1200;
                }
            }
            if(d.station!=null&&world.isChunkLoaded(d.station)&&mob.squaredDistanceTo(d.station.toCenterPos())<=6.25){
                boolean newJob=d.job==null;
            if(newJob){d.job=d.pending;d.offers.clear();}
            if(newJob || now>=d.restock && d.offers.stream().anyMatch(offer->offer.getUses()>0))RtsSounds.work(world,d.station,d.job);
                if(now>=d.restock){d.offers.forEach(TradeOffer::resetUses);d.restock=now+12000;}
            }
        }
        ((RtsTrades.Holder)mob).cataclysm$setProfession(d.job==null?0:d.job.ordinal()+1);
    }
    public static final class Worksite extends Goal {
        private final RaiderEntity mob;private int retry;
        public Worksite(RaiderEntity mob){this.mob=mob;setControls(EnumSet.of(Control.MOVE,Control.LOOK));}
        public boolean canStart(){var d=RtsTrades.data(mob);return RtsTrades.peaceful(mob)&&d.customer==null&&d.station!=null&&(d.job==null||mob.getWorld().getTime()>=d.restock);}
        public boolean shouldContinue(){return canStart();}
        public void start(){retry=0;}
        public void tick(){var d=RtsTrades.data(mob);if(d.station==null)return;mob.getLookControl().lookAt(d.station.getX()+0.5,d.station.getY()+0.5,d.station.getZ()+0.5);if(--retry<=0){var path=mob.getNavigation().findPathTo(d.station,1);mob.getNavigation().startMovingAlong(path,0.8);retry=20;}}
        public void stop(){mob.getNavigation().stop();}
    }
}
