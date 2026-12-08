package parzival.cataclysm.gametest;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import static parzival.cataclysm.character.build.power.illagerrts.raid.StarfallBeamRelease.*;
import static parzival.cataclysm.character.build.power.illagerrts.raid.StarfallLastStand.DEATH;
import static parzival.cataclysm.character.build.power.illagerrts.raid.StarfallLastStand.IMPACT;

public final class StarfallReleaseGameTest implements FabricGameTest {
    private static final double EPS = 1e-8;

    private static double gap(double time, int below) {
        return partLow(time, below + 1) - partHigh(time, below);
    }

    private static double visibleLength(double time, int part) {
        return Math.max(0, partHigh(time, part) - partLow(time, part));
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "starfall_last_stand")
    public void endingBeamNarrowsAndSplitsTwiceWhileRunesFadeContinuously(TestContext test) {
        test.assertTrue(Math.abs(radiusScale(IMPACT) - 1) < EPS && Math.abs(brightness(IMPACT) - 1) < EPS,
                "The full-width bright strike must still land before it starts shrinking");
        test.assertTrue(Math.abs(partLow(IMPACT, 0)) < EPS && Math.abs(partHigh(IMPACT, 2) - 1) < EPS
                && Math.abs(gap(IMPACT, 0)) < EPS && Math.abs(gap(IMPACT, 1)) < EPS,
                "The impact must reach unbroken from ground to sky");
        double radius = 1, light = 1, upperRune = 1, lowerRune = 1;
        double[] lengths = {1, 1, 1};
        for (double t = IMPACT; t <= DEATH + 2; t += .25) {
            double nextRadius = radiusScale(t), nextLight = brightness(t);
            test.assertTrue(nextRadius >= 0 && nextRadius <= radius + EPS && nextLight >= 0 && nextLight <= light + EPS,
                    "The emitted shaft must only shrink and dim, without bursting back on");
            double total = 0, litLength = 0;
            if(t<=IMPACT+42)test.assertTrue(Math.abs(1-nextRadius)<EPS,"Hold the full width for the first 42 ticks");
            if(t>=IMPACT+98 && t<=IMPACT+104)test.assertTrue(Math.abs(.03-nextRadius)<EPS,
                    "The unbroken laser must hold at three percent width before breaking");
            if(t<=IMPACT+104)test.assertTrue(Math.abs(gap(t,0))+Math.abs(gap(t,1))<EPS,
                    "Both breaks must wait for the full tightening and six-tick thin hold");
            for (int i = 0; i < lengths.length; i++) {
                double lo = partLow(t, i), hi = partHigh(t, i), length = visibleLength(t, i);
                test.assertTrue(lo >= -EPS && lo <= 1 + EPS && hi >= -EPS && hi <= 1 + EPS
                        && length <= lengths[i] + EPS && (i == 0 || gap(t, i - 1) >= -EPS),
                        "The remaining light must form ordered, shrinking sections within the shaft");
                double section=partBrightness(t,i);
                test.assertTrue(section>=0 && section<=nextLight+EPS
                                && (t>IMPACT+104 || Math.abs(section-nextLight)<EPS),
                        "No section may flicker before the tight unbroken hold is over");
                litLength+=length*section;
                lengths[i] = length;
                total += length;
            }
            if (t < DEATH) test.assertTrue(litLength > 0 && nextRadius > 0,
                    "Breaking a section of the shaft must not interrupt the entire beam");
            if (t >= DEATH) test.assertTrue(total <= EPS || nextRadius <= EPS || nextLight <= EPS,
                    "The completed cast must contain no visible beam");
            double top = lens(t, 1), bottom = lens(t, .075);
            test.assertTrue(top >= 0 && bottom >= 0 && top <= upperRune + EPS && bottom <= lowerRune + EPS
                    && top <= bottom + EPS, "Runes must fade smoothly from the top without relighting");
            radius = nextRadius;
            light = nextLight;
            upperRune = top;
            lowerRune = bottom;
        }
        test.assertTrue(radiusScale(IMPACT + 69) < 1 && radiusScale(DEATH - 10) < radiusScale(IMPACT + 69),
                "The column must visibly narrow before fragmenting and keep narrowing afterward");
        test.assertTrue(gap(IMPACT + 110, 0) > .005 && Math.abs(gap(IMPACT + 110, 1)) < EPS,
                "The first interior gap must open before the second");
        double split = IMPACT + 124;
        test.assertTrue(gap(split, 0) > .02 && gap(split, 1) > .02
                        && visibleLength(split, 0) > .03 && visibleLength(split, 1) > .03 && visibleLength(split, 2) > .03,
                "Two distinct gaps must separate three visible sections before the final decay");
        test.assertTrue(partLow(DEATH - 10, 0) > .02 && partHigh(DEATH - 10, 2) < .98,
                "Pieces must also disappear from the ground and sky ends");
        for(int part=0;part<3;part++){
            int t=IMPACT+110+10*part;
            test.assertTrue(partBrightness(t,part)==0 && partBrightness(t,(part+1)%3)>.1
                            && partBrightness(t+3,part)>0,
                    "Only the flickering section may turn black, and it must relight before it finally fades");
        }
        for(int elapsed : new int[]{8,24,31,45,75,87}){
            var legacy=new net.minecraft.nbt.NbtCompound();legacy.putInt("Age",IMPACT+elapsed);
            var upgraded=parzival.cataclysm.character.build.power.illagerrts.raid.StarfallLastStand.State.read(legacy).write();
            int age=upgraded.getInt("Age");
            test.assertTrue(age<DEATH && (elapsed<=24 ? age==IMPACT+elapsed : gap(age,0)>0)
                            && (elapsed<45 || gap(age,1)>0)
                            && parzival.cataclysm.character.build.power.illagerrts.raid.StarfallLastStand.State.read(upgraded).write().getInt("Age")==age,
                    "Legacy saves must resume their current stage and migrate only once");
        }
        test.assertTrue(upperRune == 0 && lowerRune == 0, "The runic stack must finish fading");
        test.complete();
    }
}
