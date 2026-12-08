package parzival.cataclysm.character.build.power.illagerrts.raid;

/** Server ticks of uninterrupted four-caster pressure, shared with the client glass animation. */
public final class WardFractureTiming {
    public static final int FIRST_CRACK=30, SECOND_CRACK=100, THIRD_CRACK=175, COLLAPSE=240;
    private WardFractureTiming() {}
    public static int stageAt(int ticks) {
        return ticks>=THIRD_CRACK?3:ticks>=SECOND_CRACK?2:ticks>=FIRST_CRACK?1:0;
    }
    public static int startOfStage(int stage) {
        return switch(stage){case 1->FIRST_CRACK;case 2->SECOND_CRACK;case 3->THIRD_CRACK;default->0;};
    }
}
