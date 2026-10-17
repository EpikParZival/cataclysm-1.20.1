package parzival.cataclysm.compat.speech;

import java.util.Arrays;

/**
 * Voice Chat's 48 kHz down to the 16 kHz a speech model listens at: a low-pass filter, then every third
 * sample. Without the filter, everything between 8 and 24 kHz — hiss, sibilants, a fan — would fold down
 * into the band the model hears. Keeps its history between packets, so one speaker's packets make one
 * continuous signal.
 */
final class Decimator {

    static final int IN_RATE = 48_000;
    static final int OUT_RATE = 16_000;
    private static final int FACTOR = IN_RATE / OUT_RATE;
    private static final float[] TAPS = lowPass(47, 7_200.0D / IN_RATE);

    /** The last {@code TAPS.length - 1} input samples, oldest first. */
    private final float[] history = new float[TAPS.length - 1];
    /** Input samples to pass over before the next output. */
    private int skip;

    short[] process(short[] in) {
        int kept = history.length;
        float[] signal = new float[kept + in.length];
        System.arraycopy(history, 0, signal, 0, kept);
        for (int i = 0; i < in.length; i++) signal[kept + i] = in[i];

        short[] out = new short[(in.length - skip + FACTOR - 1) / FACTOR];
        int written = 0;
        int newest = kept + skip;
        for (; newest < signal.length; newest += FACTOR) {
            float sum = 0.0F;
            for (int tap = 0; tap < TAPS.length; tap++) {
                sum += TAPS[tap] * signal[newest - tap];
            }
            out[written++] = (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, Math.round(sum)));
        }
        skip = newest - signal.length;
        System.arraycopy(signal, signal.length - kept, history, 0, kept);
        return written == out.length ? out : Arrays.copyOf(out, written);
    }

    /** A new utterance: forget the last one's tail. */
    void reset() {
        Arrays.fill(history, 0.0F);
        skip = 0;
    }

    /** Windowed-sinc low-pass, Hamming window, unity gain at DC. {@code cutoff} is a fraction of the rate. */
    private static float[] lowPass(int length, double cutoff) {
        double[] taps = new double[length];
        double middle = (length - 1) / 2.0D;
        double sum = 0.0D;
        for (int i = 0; i < length; i++) {
            double x = i - middle;
            double sinc = x == 0.0D ? 2.0D * cutoff : Math.sin(2.0D * Math.PI * cutoff * x) / (Math.PI * x);
            double window = 0.54D - 0.46D * Math.cos(2.0D * Math.PI * i / (length - 1));
            taps[i] = sinc * window;
            sum += taps[i];
        }
        float[] normalized = new float[length];
        for (int i = 0; i < length; i++) normalized[i] = (float) (taps[i] / sum);
        return normalized;
    }
}
