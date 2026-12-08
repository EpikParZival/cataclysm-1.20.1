package parzival.cataclysm.character.build.power.illagerrts.raid;

import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.mob.IllusionerEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;
import parzival.cataclysm.character.build.power.sorcery.IllusionerCounterClash;
import parzival.cataclysm.mixin.character.build.power.sorcery.MobEntityGoalsAccessor;

/** Keep event playback on the same goal instances as a captain's normal attacks. */
final class IllusionerEvents {
    private IllusionerEvents() {}
    static void register(CaptainEventCommand.Group group) {
        group.event("last_stand", (s, r) -> {
            var c = (IllusionerEntity)r;
            return StarfallLastStand.start(c, c.getDamageSources().magic()) || fail(s, "The Illusioner Captain is already performing its last stand.");
        });
        for (var part : IllusionerCaptain.DomainGoal.Part.values()) {
            group.event(part.name().toLowerCase(java.util.Locale.ROOT), (s,r) -> domain(s,(IllusionerEntity)r,part));
        }
        group.event("ward_bow", (s,r) -> {
            var c=(IllusionerEntity)r;
            if(!ready(s,c))return false;
            var domain=goal(c,IllusionerCaptain.DomainGoal.class);
            if(domain.busy())return fail(s,"Wait until the Illusioner Captain finishes casting Starfall.");
            var target=CaptainEventCommand.target(s,c,23);
            if(target==null)return fail(s,"The ward bow needs a visible target and open ground nearby.");
            domain.pauseAutoCast(IllusionerCaptain.WARD_DRAW+12);
            goal(c,IllusionerCaptain.WardBowGoal.class).order(target);
            return true;
        });
        group.event("beam_clash", (s,r) -> {
            var c=(IllusionerEntity)r;
            if(IllusionerCounterClash.channeling(c))return fail(s,"The Illusioner Captain is already in a beam clash.");
            var opponent=CaptainEventCommand.dummy(s,c);
            if(opponent==null)return fail(s,"The beam clash needs open ground for its practice caster.");
            if(IllusionerCounterClash.play(c,opponent)){
                // The practice caster charges its beam first, and he readies his with it (2026-12-08).
                int charge=IllusionerCounterClash.practiceChargeTicks()+12;
                goal(c,IllusionerCaptain.WardBowGoal.class).pauseForClip(charge);
                goal(c,IllusionerCaptain.DomainGoal.class).pauseAutoCast(charge);
                return true;
            }
            opponent.discard();
            return fail(s,"The Illusioner Captain needs a clear line of sight to the practice caster and no active duel.");
        });
    }
    private static boolean domain(ServerCommandSource s,IllusionerEntity c,IllusionerCaptain.DomainGoal.Part part) {
        if(!ready(s,c))return false;
        var goal=goal(c,IllusionerCaptain.DomainGoal.class);
        if(goal.busy())return fail(s,"The Illusioner Captain is already casting Starfall. Wait until it retracts.");
        var target=CaptainEventCommand.target(s,c,24);
        if(target==null)return fail(s,"Starfall needs a visible target and open ground nearby.");
        if(part!=IllusionerCaptain.DomainGoal.Part.DOMAIN)
            goal(c,IllusionerCaptain.WardBowGoal.class).pauseForClip(part.end-part.start+6);
        goal.order(part,target);
        return true;
    }
    private static boolean ready(ServerCommandSource source,IllusionerEntity c) {
        if(c.isAiDisabled())return fail(source,"This captain's AI must be enabled to play its bow and domain attacks.");
        return !IllusionerCounterClash.channeling(c) || fail(source,"Wait until the Illusioner Captain's beam clash ends.");
    }
    private static boolean fail(ServerCommandSource s,String message) { s.sendError(Text.literal(message)); return false; }
    private static <T extends Goal> T goal(RaiderEntity c,Class<T> type) {
        for(var entry:((MobEntityGoalsAccessor)c).cataclysm$goals().getGoals())
            if(type.isInstance(entry.getGoal()))return type.cast(entry.getGoal());
        throw new IllegalStateException("Missing Illusioner Captain goal: "+type.getSimpleName());
    }
}
