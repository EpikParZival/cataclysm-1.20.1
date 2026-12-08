package parzival.cataclysm.mixin.character.build.power.illagerrts.raid;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.mob.EvokerEntity;
import net.minecraft.entity.mob.SpellcastingIllagerEntity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import parzival.cataclysm.character.build.power.illagerrts.raid.Duskbinder;

@Mixin(EvokerEntity.class)
public abstract class DuskbinderPoseMixin extends SpellcastingIllagerEntity implements Duskbinder.Pose {
    protected DuskbinderPoseMixin(EntityType<? extends SpellcastingIllagerEntity> type, World world){super(type,world);}
    @Unique private Spell cataclysm$ritual;
    @Override public void cataclysm$pose(int kind) {
        if(kind<0){
            if(cataclysm$ritual!=null && !isSpellcasting() && getSpell()==cataclysm$ritual)setSpell(Spell.NONE);
            cataclysm$ritual=null;
        }else if(!isSpellcasting()){
            cataclysm$ritual=kind==Duskbinder.ECLIPSE?Spell.BLINDNESS:kind==Duskbinder.FANG_WARN?Spell.FANGS:Spell.SUMMON_VEX;
            setSpell(cataclysm$ritual);
        }
    }
}
