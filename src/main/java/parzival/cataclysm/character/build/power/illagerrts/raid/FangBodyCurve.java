package parzival.cataclysm.character.build.power.illagerrts.raid;

import net.minecraft.util.math.Vec3d;

/** Leaves the burrow along its normal and enters the rigid jaw collar with a straight neck. */
public final class FangBodyCurve {
    private FangBodyCurve() {}
    public static Vec3d center(Vec3d root, Vec3d normal, Vec3d socket, Vec3d forward,
                               Vec3d lateral, double t, double phase) {
        if (t <= 0) return root;
        if (t >= 1) return socket;
        double span = root.distanceTo(socket);
        final double neck = .32, back = 1-neck;
        if (t >= back) return socket.subtract(forward.multiply((1-t)*span));
        Vec3d shoulder = socket.subtract(forward.multiply(neck*span));
        double u=t/back, v=1-u;
        // The cubic arrives at the shoulder at the same speed and direction as the straight neck.
        double leave = 3*v*v*u * Math.min(1.95, .48*span);
        double enter = v*u*u * back*span;
        double envelope = Math.sin(Math.PI*u);
        envelope *= envelope;
        double arch = envelope*Math.min(.68,.23*span);
        double wave = envelope*Math.min(.59,.19*span)*Math.sin(phase-1.7*Math.PI*u);
        return root.lerp(shoulder, u*u*(3-2*u)).add(normal.multiply(leave+arch))
                .subtract(forward.multiply(enter)).add(lateral.multiply(wave));
    }
}
