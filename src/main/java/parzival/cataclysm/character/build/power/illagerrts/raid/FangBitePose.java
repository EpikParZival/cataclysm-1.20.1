package parzival.cataclysm.character.build.power.illagerrts.raid;

import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/** Coordinates of the opposing inner faces of the vanilla jaws, measured at the biting edge. */
public record FangBitePose(Vec3d forward, Vec3d hinge, Vec3d socket, double scale, double angle) {
    private static final double BITE_PIXELS = 9, PIVOT_X = 1.5, WIDTH = 3.90/16, LENGTH = 3.55/16;
    public static final float COLLAR_HEIGHT = .40f;
    private static final double SOCKET_DEPTH = 12*COLLAR_HEIGHT*LENGTH - .17;

    public static FangBitePose solve(Vec3d root, Vec3d normal, Vec3d along, Vec3d mouth,
                                    double desiredScale, double targetWidth, double closure) {
        Vec3d delta = mouth.subtract(root);
        double span = delta.length();
        Vec3d chord = span > .001 ? delta.multiply(1/span) : normal;
        // Steer relative to the stretched body, independently of the velocity of the mouth.
        // At the apex, on contact, and on reversal, head velocity may be zero or point backwards.
        Vec3d forward = chord.subtract(normal.multiply(.40)).add(along.multiply(.12)).normalize();
        // Leave room between the socket and the burrow when a target is directly over the exit.
        double scale = Math.min(desiredScale, Math.max(.035, .66*span/(BITE_PIXELS*LENGTH+SOCKET_DEPTH)));
        double aperture = (PIVOT_X+.5*.88*targetWidth/(WIDTH*scale))/BITE_PIXELS;
        double closed = Math.asin(MathHelper.clamp(aperture, .18, .86));
        double angle = MathHelper.lerp(MathHelper.clamp(closure,0,1), .35*Math.PI, closed);
        Vec3d hinge = mouth.subtract(forward.multiply(BITE_PIXELS*Math.cos(angle)*LENGTH*scale));
        return new FangBitePose(forward,hinge,hinge.subtract(forward.multiply(SOCKET_DEPTH*scale)),scale,angle);
    }

    /** Midpoint between the teeth at the contact station, using the vanilla cuboid transformations. */
    public Vec3d mouth() { return hinge.add(forward.multiply(BITE_PIXELS*Math.cos(angle)*LENGTH*scale)); }

    public double gap() { return 2*(BITE_PIXELS*Math.sin(angle)-PIVOT_X)*WIDTH*scale; }
}
