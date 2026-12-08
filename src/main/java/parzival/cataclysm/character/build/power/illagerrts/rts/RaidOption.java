package parzival.cataclysm.character.build.power.illagerrts.rts;

public enum RaidOption {
    FREE("Free Raid"), LESSER("Lesser Raid"), MID("Mid Raid"), BIG("Big Raid"), KINGS("King's Raid");
    public final String title;
    RaidOption(String title) { this.title=title; }
    public int cost() { return ordinal()==0?0:RtsConfig.INSTANCE.raidCosts[ordinal()]; }
    public int waves() { return RtsConfig.INSTANCE.raidWaves[ordinal()]; }
    public int population() { return ordinal()==0?0:RtsConfig.INSTANCE.raidPopulation[ordinal()]; }
}
