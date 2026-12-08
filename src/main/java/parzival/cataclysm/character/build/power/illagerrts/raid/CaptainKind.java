package parzival.cataclysm.character.build.power.illagerrts.raid;

import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.raid.RaiderEntity;
import parzival.cataclysm.character.build.power.illagerrts.rts.RaidOption;

public enum CaptainKind {
    ILLUSIONER("illusioner", "Illusioner Captain", BossBar.Color.BLUE),
    BEAST_TAMER("beast_tamer", "The Beast Tamer", BossBar.Color.YELLOW),
    DUSKBINDER("duskbinder", "The Duskbinder", BossBar.Color.PURPLE);

    public final String id, title;
    public final BossBar.Color color;
    CaptainKind(String id, String title, BossBar.Color color) {
        this.id = id; this.title = title; this.color = color;
    }
    public static CaptainKind byId(String id) {
        for (var k : values()) if (k.id.equals(id)) return k;
        return null;
    }
    public static CaptainKind of(RaiderEntity e) {
        if (e.getCommandTags().contains(IllusionerCaptain.TAG)) return ILLUSIONER;
        if (BeastTamer.isCaptain(e)) return BEAST_TAMER;
        return Duskbinder.isCaptain(e) ? DUSKBINDER : null;
    }
    public static CaptainKind forWave(int tier, int wave, int last) {
        if (tier < 0 || tier >= RaidOption.values().length || wave < 1 || wave > last) return null;
        return switch (RaidOption.values()[tier]) {
            case FREE -> null;
            case LESSER -> wave == last ? BEAST_TAMER : null;
            case MID -> wave == last ? DUSKBINDER : null;
            case BIG -> wave == last ? ILLUSIONER : null;
            case KINGS -> wave == last ? ILLUSIONER : wave == (2*last+2)/3 ? DUSKBINDER :
                    wave == (last+2)/3 ? BEAST_TAMER : null;
        };
    }
}
