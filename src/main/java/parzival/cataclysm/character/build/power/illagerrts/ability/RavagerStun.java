package parzival.cataclysm.character.build.power.illagerrts.ability;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.*;
import net.minecraft.entity.effect.*;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.*;
import net.minecraft.server.world.ServerWorld;
import parzival.cataclysm.Cataclysm;

/** A short stagger: reduced movement with a visible dazed halo, without the vanilla Slowness effect. */
public final class RavagerStun extends StatusEffect {
    public static final StatusEffect EFFECT=new RavagerStun().addAttributeModifier(EntityAttributes.GENERIC_MOVEMENT_SPEED,
            "64d987dc-48ea-444d-9ad3-1b07755da1a2",-0.75,EntityAttributeModifier.Operation.MULTIPLY_TOTAL);
    public static final net.minecraft.util.Identifier STAGGER=Cataclysm.id("ravager_stagger");
    /** The server owns the movement effect. Send the visual cue once to the victim and its observers. */
    public static void apply(LivingEntity victim,int duration,LivingEntity source){
        if(!(victim.getWorld() instanceof ServerWorld) || !victim.isAlive() || duration<=0 ||
                !victim.addStatusEffect(new StatusEffectInstance(EFFECT,duration,0,false,false,true),source))return;
        var viewers=new java.util.HashSet<>(net.fabricmc.fabric.api.networking.v1.PlayerLookup.tracking(victim));
        if(victim instanceof net.minecraft.server.network.ServerPlayerEntity p)viewers.add(p);
        for(var viewer:viewers){
            if(viewer.networkHandler==null || !net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(viewer,STAGGER))continue;
            var buf=net.fabricmc.fabric.api.networking.v1.PacketByteBufs.create();buf.writeVarInt(victim.getId());buf.writeVarInt(duration);
            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(viewer,STAGGER,buf);
        }
    }
    private RavagerStun(){super(StatusEffectCategory.HARMFUL,0xDBCFA6);}
    public static void register(){Registry.register(Registries.STATUS_EFFECT,Cataclysm.id("ravager_stun"),EFFECT);}
    @Override public boolean canApplyUpdateEffect(int duration,int amplifier){return duration%4==0;}
    @Override public void applyUpdateEffect(LivingEntity entity,int amplifier){
        if(entity.getWorld() instanceof ServerWorld world){
            for(int i=0;i<3;i++){double angle=entity.age*0.3+i*Math.PI*2/3;
                world.spawnParticles(ParticleTypes.CRIT,entity.getX()+Math.cos(angle)*0.38,entity.getEyeY()+0.3,entity.getZ()+Math.sin(angle)*0.38,1,0,0,0,0);
            }
        }
    }
}
