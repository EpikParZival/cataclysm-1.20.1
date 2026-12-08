package parzival.cataclysm.character.build.power.illagerrts.raid;

import java.util.Comparator;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.mob.EvokerEntity;
import net.minecraft.entity.passive.IronGolemEntity;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.EulerAngle;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.character.build.power.sorcery.DuskWardClash;

/** Operator entry points into the same server spells used by a Duskbinder in combat. */
final class DuskbinderEvents {
    private DuskbinderEvents() {}

    static void register(CaptainEventCommand.Group group) {
        DuskbinderDefenses.registerEvents(group);
        group.event("ward", (s,c) -> ward(s,(EvokerEntity)c));
        group.event("corruption", (s,c) -> corruption(s,(EvokerEntity)c));
        group.event("giant_fang", (s,c) -> {
            var target=CaptainEventCommand.target(s,c,24);
            return target!=null&&Duskbinder.commandFang(s.getWorld(),(EvokerEntity)c,target)
                    ||error(s,"The fangs need a target on solid ground and time to finish their previous bite.");
        });
        CaptainEventCommand.Action burrowingFangs = (s,c) -> {
            var caster=(EvokerEntity)c;
            var target=CaptainEventCommand.target(s,c,DuskSerpents.RANGE);
            if(target==null)return error(s,"The fangs need a nearby enemy and solid terrain.");
            // Allow the operator to stage the real broken-crown attack in an empty arena.
            if(!DuskSerpents.enabled(caster))Duskbinder.breakWardTotem(s.getWorld(),caster);
            return Duskbinder.commandFang(s.getWorld(),caster,target)
                    ||error(s,"The fangs need an exposed surface and time to finish their current bite.");
        };
        group.event("burrowing_fangs", burrowingFangs);
        group.event("serpent_ambush", burrowingFangs);
        group.event("phase_two", (s,c) -> {
            var e=(EvokerEntity)c;
            if(Duskbinder.isPhaseTwo(e))return error(s,"This Duskbinder has already entered phase two. Summon a fresh Duskbinder to replay it.");
            return Duskbinder.saveFromDeath(e,s.getWorld().getDamageSources().generic())
                    ||error(s,"This Duskbinder cannot enter phase two.");
        });
        group.event("totem_hit", (s,c) -> crown(s,(EvokerEntity)c,false));
        group.event("totem_break", (s,c) -> crown(s,(EvokerEntity)c,true));
        group.event("brimstone_reflect", (s,c) -> brimstone(s,(EvokerEntity)c));
        group.event("beam_clash", (s,c) -> beam(s,(EvokerEntity)c,1,Crown.CURRENT));
        group.event("two_beams", (s,c) -> beam(s,(EvokerEntity)c,2,Crown.CURRENT));
        group.event("three_beams", (s,c) -> beam(s,(EvokerEntity)c,3,Crown.CURRENT));
        group.event("shield_overload", (s,c) -> beam(s,(EvokerEntity)c,4,Crown.CURRENT));
        group.event("overload_with_totem", (s,c) -> beam(s,(EvokerEntity)c,4,Crown.INTACT));
        group.event("overload_without_totem", (s,c) -> beam(s,(EvokerEntity)c,4,Crown.BROKEN));
    }

    private static boolean crown(ServerCommandSource s,EvokerEntity e,boolean sequence){
        if(!Duskbinder.wardTotemEnabled(e))return error(s,"This Duskbinder's totem is already broken. Summon a fresh Duskbinder to replay it.");
        if(!ward(s,e))return false;
        return WardTotemEntity.playHits(s.getWorld(),e,sequence)
                ||error(s,"The ward totem is unavailable or its three-hit sequence is already playing.");
    }

    private static boolean brimstone(ServerCommandSource s,EvokerEntity caster){
        if(!parzival.cataclysm.compat.BrimstoneWardCompat.available())
            return error(s,"Brimstone reflection requires the Enchancement mod.");
        if(!ward(s,caster))return false;
        var w=s.getWorld();var shell=Duskbinder.activeWard(caster);
        if(shell==null)return error(s,"The Duskbinder needs an active ward.");
        for(float angle:new float[]{35,-35,70,-70,0,110,-110,180}){
            var feet=CaptainEventCommand.placeNear(w,shell.center(),s.getRotation().y+angle,shell.radius()+9);
            if(feet==null)continue;
            var shooter=EntityType.HUSK.create(w);
            if(shooter==null)continue;
            shooter.setPosition(Vec3d.ofBottomCenter(feet));
            if(!w.isSpaceEmpty(shooter))continue;
            Vec3d muzzle=shooter.getEyePos().add(0,-.3,0);
            var toward=shell.center().subtract(muzzle).normalize();
            var hit=DuskbinderDefenses.firstContact(w,muzzle,muzzle.add(toward.multiply(256)));
            if(hit==null||hit.caster()!=caster||hit.crown()!=null||w.raycast(new net.minecraft.world.RaycastContext(muzzle,hit.point(),
                net.minecraft.world.RaycastContext.ShapeType.COLLIDER,net.minecraft.world.RaycastContext.FluidHandling.NONE,shooter)).getType()!=net.minecraft.util.hit.HitResult.Type.MISS)continue;
            shooter.setAiDisabled(true);
            float yaw=(float)Math.toDegrees(Math.atan2(-toward.x,toward.z));
            shooter.setYaw(yaw);shooter.setBodyYaw(yaw);shooter.setHeadYaw(yaw);
            var bow=new net.minecraft.item.ItemStack(net.minecraft.item.Items.CROSSBOW);
            var enchant=net.minecraft.registry.Registries.ENCHANTMENT.getOrEmpty(parzival.cataclysm.compat.BrimstoneWardCompat.ID);
            enchant.ifPresent(e->bow.addEnchantment(e,1));
            shooter.equipStack(net.minecraft.entity.EquipmentSlot.MAINHAND,bow);
            shooter.setEquipmentDropChance(net.minecraft.entity.EquipmentSlot.MAINHAND,0);
            shooter.setCustomName(Text.literal("Brimstone Marksman"));
            CaptainEventCommand.temporary(shooter,s,caster);
            if(!w.spawnEntity(shooter))continue;
            if(parzival.cataclysm.compat.BrimstoneWardCompat.fire(w,shooter,muzzle,toward,12)!=null){
                shooter.swingHand(net.minecraft.util.Hand.MAIN_HAND,true);
                return true;
            }
            shooter.discard();
        }
        return error(s,"The Brimstone marksman needs open ground and a clear shot at the ward.");
    }

    private static boolean ward(ServerCommandSource s,EvokerEntity e) {
        if(Duskbinder.wardShattered(e))return error(s,"This Duskbinder's ward has shattered. Summon a fresh Duskbinder to replay it.");
        return Duskbinder.commandWard(s.getWorld(),e)||error(s,"This Duskbinder cannot open its ward.");
    }

    private static boolean corruption(ServerCommandSource s,EvokerEntity e) {
        var w=s.getWorld();
        boolean shattered=Duskbinder.wardShattered(e);
        if(!shattered && !ward(s,e))return false;
        var z=Duskbinder.activeWard(e);
        Vec3d center=z!=null?z.center():e.getPos();
        double radius=z!=null?z.radius():14;
        var candidates=w.getEntitiesByClass(IronGolemEntity.class, Box.of(center,2*radius,2*radius,2*radius),
                g->g.getBoundingBox().getCenter().squaredDistanceTo(center)<=radius*radius
                        &&!Duskbinder.isBoundGolem(g)&&RaidCaptains.canAttack(e,g));
        candidates.sort(Comparator.comparingDouble(e::squaredDistanceTo));
        for(var g:candidates)if(Duskbinder.commandCorruption(w,e,g))return true;
        // A ward can outlast the caster moving away, so place the stand-in inside the actual sphere.
        var feet=CaptainEventCommand.placeNear(w,center,s.getRotation().y,6);
        if(feet==null)return error(s,"Leave open, solid ground near the corruption spell for the demonstration golem.");
        var g=EntityType.IRON_GOLEM.create(w);
        if(g==null)return error(s,"The demonstration golem could not be created.");
        g.setPosition(Vec3d.ofBottomCenter(feet));
        if(!w.isSpaceEmpty(g)||g.getBoundingBox().getCenter().squaredDistanceTo(center)>radius*radius)
            return error(s,"The demonstration golem needs more room within the corruption spell.");
        CaptainEventCommand.temporary(g,s,e);
        if(!w.spawnEntity(g))return error(s,"The demonstration golem could not spawn.");
        if(Duskbinder.commandCorruption(w,e,g))return true;
        g.discard();
        return error(s,"This Duskbinder cannot corrupt a golem here. Try a standalone captain outside protected areas.");
    }

    private enum Crown{CURRENT,INTACT,BROKEN}
    private static boolean beam(ServerCommandSource s,EvokerEntity e,int count,Crown crown) {
        if(crown==Crown.INTACT&&!Duskbinder.wardTotemEnabled(e))return error(s,"Use a fresh Duskbinder to show the intact-totem overload.");
        if(DuskWardClash.busy(e))return error(s,"This Duskbinder is already in a beam clash.");
        if(!ward(s,e))return false;
        var z=Duskbinder.activeWard(e);var w=s.getWorld();
        if(z==null)return error(s,"The ward is no longer active.");
        Vec3d direction=s.getPosition().subtract(z.center()).multiply(1,0,1);
        if(direction.lengthSquared()<.01)direction=Vec3d.fromPolar(0,s.getRotation().y);
        direction=direction.normalize();
        // Slightly off-axis keeps both the caster and the meeting point visible from the command source.
        var echoes=new java.util.ArrayList<ArmorStandEntity>(count);
        for(int i=0;i<16&&echoes.size()<count;i++){
            // Start around the four compass points, then try rotated positions if terrain obstructs a beam.
            var ray=direction.rotateY((float)(.65+(i%4)*Math.PI/2+(i/4)*Math.PI/8));
            var pos=z.center().add(ray.multiply(z.radius()+5)).add(0,1.4,0);
            if(!w.isChunkLoaded(BlockPos.ofFloored(pos))||!w.getWorldBorder().contains(BlockPos.ofFloored(pos)))continue;
            var echo=new ArmorStandEntity(w,pos.x,pos.y,pos.z);
            if(!w.isSpaceEmpty(echo))continue;
            float yaw=(float)Math.toDegrees(Math.atan2(ray.x,-ray.z));
            echo.refreshPositionAndAngles(pos.x,pos.y,pos.z,yaw,0);
            echo.setBodyYaw(yaw);echo.setHeadYaw(yaw);echo.setShowArms(true);
            echo.setRightArmRotation(new EulerAngle(-82F,0,0));echo.setNoGravity(true);echo.setInvulnerable(true);
            echo.setCustomName(Text.translatable("entity.cataclysm.sorcery_echo"));echo.setCustomNameVisible(true);
            if(!DuskWardClash.canStage(w,echo,z))continue;
            CaptainEventCommand.temporary(echo,s,e);
            if(w.spawnEntity(echo))echoes.add(echo);
        }
        if(echoes.size()==count&&DuskWardClash.play(w,echoes,z,()->crown!=Crown.BROKEN||!Duskbinder.wardTotemEnabled(e)
                ||WardTotemEntity.playHits(w,e,true)))return true;
        echoes.forEach(ArmorStandEntity::discard);
        return error(s,"Leave clear space outside the ward for "+count+" echo beam"+(count==1?".":"s."));
    }

    private static boolean error(ServerCommandSource s,String message){
        s.sendError(Text.literal(message));
        return false;
    }
}
