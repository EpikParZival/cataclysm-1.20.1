package parzival.cataclysm.character.build.power.illagerrts.rts;

import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.item.AxeItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.SwordItem;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.village.raid.Raid;

public final class RtsArmy {
    public interface ArmyRaid {
        void cataclysm$configureArmy(int option,int population);
        int cataclysm$armyOption();
        int cataclysm$armyPopulation();
    }
    private RtsArmy(){}
    public static int waves(int option,int population){return Math.max(option==RaidOption.KINGS.ordinal()?3:1,Math.min(7,RtsConfig.INSTANCE.raidWaves[option]+Math.min(2,population/75)));}
    public static boolean canSummon(ServerPlayerEntity player){
        var state=RtsState.get(player.getServer());var option=state.selectedRaid;
        if(state.population()<option.population()){RtsEngine.message(player,"Insufficient population. "+option.title+" requires "+option.population()+". Free Raid is always available.");return false;}
        if(state.materials<option.cost()){RtsEngine.message(player,"Insufficient materials. Free Raid is always available.");return false;}
        return true;
    }
    public static void commit(ServerPlayerEntity player,Raid raid){
        var state=RtsState.get(player.getServer());int population=state.population();var option=state.selectedRaid;
        state.materials-=option.cost();state.markDirty();
        ((ArmyRaid)raid).cataclysm$configureArmy(option.ordinal(),population);
        if(option==RaidOption.KINGS)raid.setBadOmenLevel(2);
        boolean defensive=((parzival.cataclysm.character.build.power.illagerrts.raid.CommandedRaid)raid).cataclysm$isDefensive();
        if(!defensive)RtsVillageRewards.start(player.getServerWorld(),raid);
        RtsSounds.emit(player.getServerWorld(),player.getPos(),defensive?RtsSounds.Cue.DEFEND:RtsSounds.Cue.ATTACK);
        RtsNetwork.sync(player);
    }
    public static int count(Raid raid,int normal){
        var army=(ArmyRaid)raid;int option=army.cataclysm$armyOption();
        if(option<0||normal==0)return normal;
        double factor=RtsConfig.INSTANCE.raidSize[option]*(1.0+army.cataclysm$armyPopulation()/250.0);
        return Math.max(1,(int)Math.round(normal*factor));
    }
    public static void equip(Raid raid,RaiderEntity mob){
        var army=(ArmyRaid)raid;int option=army.cataclysm$armyOption();
        if(option<0||mob.getCommandTags().contains("rts_army_equipped"))return;
        mob.addCommandTag("rts_army_equipped");
        double extra=option*3.0+army.cataclysm$armyPopulation()/20.0;
        var health=mob.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH);if(health!=null){health.setBaseValue(health.getBaseValue()+extra);mob.setHealth(mob.getMaxHealth());}
        if(option==0)return;
        int level=Math.min(3,(option+1)/2);
        ItemStack hand=mob.getMainHandStack();
        if(hand.isOf(Items.CROSSBOW)){hand.addEnchantment(Enchantments.QUICK_CHARGE,level);if(option>=2)hand.addEnchantment(Enchantments.PIERCING,level);}
        else if(hand.getItem() instanceof SwordItem||hand.getItem() instanceof AxeItem)hand.addEnchantment(Enchantments.SHARPNESS,Math.min(5,option));
        if(option>=3){ItemStack chest=new ItemStack(option==4?Items.DIAMOND_CHESTPLATE:Items.IRON_CHESTPLATE);chest.addEnchantment(Enchantments.PROTECTION,level);
            mob.equipStack(EquipmentSlot.CHEST,chest);mob.setEquipmentDropChance(EquipmentSlot.CHEST,0);}
    }
}
