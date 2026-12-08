package parzival.cataclysm.character.build.power.illagerrts.raid;

import net.minecraft.entity.mob.PillagerEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;
import parzival.cataclysm.character.build.power.illagerrts.ability.RavagerMountControl;
import parzival.cataclysm.character.build.power.illagerrts.rts.RaidAftermath;

final class BeastTamerEvents {
    private BeastTamerEvents() {}

    static void register(CaptainEventCommand.Group group) {
        group.event("roar", (source, captain) -> roar(source, captain, true));
        group.event("ordinary_roar", (source, captain) -> roar(source, captain, false));
        group.event("dash", (source, captain) -> dash(source, captain, true));
        group.event("short_dash", (source, captain) -> dash(source, captain, false));
        group.event("stone_stun", (source, captain) -> {
            var beast = readyMount(source, captain);
            if (beast == null) return false;
            beast.stopSpecials();
            ((RavagerMountControl)(Object)beast).cataclysm$hitStone();
            return true;
        });
    }

    private static WarbeastEntity readyMount(ServerCommandSource source, RaiderEntity captain) {
        var beast = captain instanceof PillagerEntity p ? BeastTamer.mount(p) : null;
        if (beast == null || !beast.isAlive() || beast.isAiDisabled() || RaidAftermath.active(beast)) {
            source.sendError(Text.literal("The Beast Tamer needs a living, active warbeast to perform this event."));
            return null;
        }
        if (((RavagerMountControl)(Object)beast).cataclysm$stoneStunned()) {
            source.sendError(Text.literal("The warbeast is still recovering from a stone impact. Try again in two seconds."));
            return null;
        }
        return beast;
    }

    private static boolean roar(ServerCommandSource source, RaiderEntity captain, boolean enhanced) {
        var beast = readyMount(source, captain);
        if (beast == null) return false;
        beast.stopSpecials();
        if (enhanced) beast.beginBellow(source.getWorld());
        else beast.ordinaryRoar(source.getWorld());
        return true;
    }

    private static boolean dash(ServerCommandSource source, RaiderEntity captain, boolean enhanced) {
        var beast = readyMount(source, captain);
        if (beast == null) return false;
        var target = CaptainEventCommand.target(source, captain, 36);
        if (target == null) {
            source.sendError(Text.literal("The warbeast needs an enemy or clear ground for a practice target."));
            return false;
        }
        beast.stopSpecials();
        captain.setTarget(target);
        beast.setTarget(target);
        beast.beginDash(target, enhanced);
        return beast.isChargingUp();
    }
}
