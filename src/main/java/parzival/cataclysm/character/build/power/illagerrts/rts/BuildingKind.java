package parzival.cataclysm.character.build.power.illagerrts.rts;

public enum BuildingKind {
    CAMP("Pillager Camp", 150, 5, "Haste I / 2x nearby construction"),
    OUTPOST("Pillager Outpost", 300, 15, "Strength I / veteran garrison"),
    BIG_OUTPOST("Big Pillager Outpost", 500, 30, "Strength I / Regeneration I");
    public final String title, effect;
    public final int cost, minutes;
    BuildingKind(String title, int cost, int minutes, String effect) {
        this.title = title; this.cost = cost; this.minutes = minutes; this.effect = effect;
    }
    public int ticks() { return minutes * 1200; }
    public int workers() { return 4 + ordinal(); }
}
