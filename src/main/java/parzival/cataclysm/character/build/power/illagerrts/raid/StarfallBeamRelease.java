package parzival.cataclysm.character.build.power.illagerrts.raid;

import static parzival.cataclysm.character.build.power.illagerrts.raid.StarfallLastStand.DEATH;
import static parzival.cataclysm.character.build.power.illagerrts.raid.StarfallLastStand.IMPACT;

/** Geometry shared by the shell, core and filaments. Height zero is the foot of the beam. */
public final class StarfallBeamRelease {
    private static final double LOWER_BREAK = .37, UPPER_BREAK = .66;
    private static final double LOWER_REMNANT = .16, MIDDLE_REMNANT = .51, UPPER_REMNANT = .84;

    private StarfallBeamRelease() {}

    public static final int HOLD_END = IMPACT + 42, THIN = IMPACT + 98, BREAK = IMPACT + 104;
    public static final double THIN_SCALE = .03;

    public static double radiusScale(double age) {
        double radius = towards(1, THIN_SCALE, ramp(age, HOLD_END, THIN));
        return radius * (1 - ramp(age, IMPACT + 128, DEATH));
    }

    public static double brightness(double age) {
        return (1 - .18 * ramp(age, HOLD_END, THIN)) * (1 - ramp(age, IMPACT + 126, DEATH));
    }

    /** Total emitted light for one section. Both the renderer and damage use its blackouts. */
    public static double partBrightness(double age, int part) {
        double t = age - IMPACT;
        double dark = switch (part) {
            case 0 -> Math.max(blackout(t,104,106), Math.max(blackout(t,108,112), blackout(t,124,127)));
            case 1 -> Math.max(blackout(t,115,117), Math.max(blackout(t,118,122), blackout(t,133,136)));
            case 2 -> Math.max(blackout(t,125,127), Math.max(blackout(t,128,132), blackout(t,137,140)));
            default -> throw new IllegalArgumentException("Invalid beam section: " + part);
        };
        return brightness(age) * (1 - dark);
    }

    private static double blackout(double t, double begin, double end) {
        return ramp(t,begin,begin+.5) * (1-ramp(t,end-.5,end));
    }

    private static double lowerBreak(double age) {
        return .44 * ramp(age, BREAK, IMPACT + 113) + .56 * ramp(age, IMPACT + 113, DEATH);
    }

    private static double upperBreak(double age) {
        return .46 * ramp(age, IMPACT + 115, IMPACT + 124) + .54 * ramp(age, IMPACT + 124, DEATH);
    }

    private static double endLoss(double age, int delay) {
        return .48 * ramp(age, IMPACT + 124 + delay, IMPACT + 131 + delay)
                + .52 * ramp(age, IMPACT + 134 + delay, DEATH);
    }

    /** Older 88-tick beams that already split must resume split, without a second impact. */
    static int migrateLegacyAge(int age) {
        int t=age-IMPACT;
        if(t<=24)return age; // Preserve the expanding pressure front and the captain's death tick.
        if(t<30)return HOLD_END+(int)Math.round((t-12)*56.0/76);
        if(t<43)return BREAK+(int)Math.round((t-30)*11.0/13);
        if(t<51)return IMPACT+115+(t-43);
        return IMPACT+123+(int)Math.round((t-51)*21.0/37);
    }

    public static double partLow(double age, int part) {
        return switch (part) {
            case 0 -> LOWER_REMNANT * endLoss(age, 3);
            case 1 -> towards(LOWER_BREAK, MIDDLE_REMNANT, lowerBreak(age));
            case 2 -> towards(UPPER_BREAK, UPPER_REMNANT, upperBreak(age));
            default -> throw new IllegalArgumentException("Invalid beam section: " + part);
        };
    }

    public static double partHigh(double age, int part) {
        return switch (part) {
            case 0 -> towards(LOWER_BREAK, LOWER_REMNANT, lowerBreak(age));
            case 1 -> towards(UPPER_BREAK, MIDDLE_REMNANT, upperBreak(age));
            case 2 -> towards(1, UPPER_REMNANT, endLoss(age, 0));
            default -> throw new IllegalArgumentException("Invalid beam section: " + part);
        };
    }

    /** The upper seals start dimming first, independently of the shape of the shaft. */
    public static double lens(double age, double normalizedHeight) {
        double begin = DEATH - 45 + 17 * (1 - normalizedHeight);
        return 1 - ramp(age, begin, begin + 28);
    }

    private static double towards(double from, double to, double progress) {
        return progress >= 1 ? to : from + (to - from) * progress;
    }

    private static double ramp(double age, double start, double end) {
        double t = Math.max(0, Math.min(1, (age - start) / (end - start)));
        return t * t * (3 - 2 * t);
    }
}
