import com.omni.app.ui.player.audio.PcmEqualizer;

/** Run with javac/java, independent of Android hardware. */
public final class PcmEqualizerTest {
    static double measure(int rate, int frequency, int band, int gain, float preamp) {
        PcmEqualizer eq = new PcmEqualizer();
        int[] levels = new int[10];
        if (band >= 0) levels[band] = gain;
        eq.update(true, levels, 0, 0, preamp);
        eq.configure(rate, 2);
        eq.beginBuffer();
        double inputEnergy = 0, outputEnergy = 0;
        for (int n = 0; n < rate; n++) {
            short input = (short) Math.round(1000 * Math.sin(2 * Math.PI * frequency * n / rate));
            short output = eq.process(input, 0);
            if (eq.process((short) 0, 1) != 0) throw new AssertionError("Channel crosstalk");
            if (n > rate / 2) { inputEnergy += input * (double) input; outputEnergy += output * (double) output; }
        }
        return 10 * Math.log10(outputEnergy / inputEnergy);
    }
    static void near(double actual, double expected, double tolerance) {
        if (Math.abs(actual - expected) > tolerance) throw new AssertionError(actual + " expected " + expected);
    }
    public static void main(String[] args) {
        PcmEqualizer flat = new PcmEqualizer();
        flat.configure(48000, 1);
        flat.beginBuffer();
        for (int v = -32768; v <= 32767; v++) {
            if (flat.process((short)v, 0) != v) throw new AssertionError("Bypass changed PCM");
        }
        int cases = 0;
        for (int rate : new int[]{8000, 22050, 44100, 48000, 96000}) {
            for (int band = 0; band < 10; band++) {
                int frequency = PcmEqualizer.CENTERS[band];
                if (frequency >= rate * 0.45) continue;
                near(measure(rate, frequency, band, 600, 0), 6, 0.08);
                int[] responseBands = new int[10]; responseBands[band] = 600;
                near(PcmEqualizer.responseDb(frequency, rate, true, responseBands, 0, 0, 0), 6, 0.001);
                near(measure(rate, frequency, band, -600, 0), -6, 0.08);
                cases += 2;
            }
        }
        near(measure(48000, 1000, -1, 0, -6), -6, 0.03);
        PcmEqualizer changing = new PcmEqualizer();
        changing.configure(48000, 1);
        int[] bands = new int[10]; java.util.Arrays.fill(bands, 1500);
        changing.update(true, bands, 1000, 600, 0);
        changing.beginBuffer();
        for (int n = 0; n < 48000; n++) changing.process((short)(n % 2 == 0 ? 32000 : -32000), 0);
        changing.update(false, bands, 1000, 600, 0);
        changing.beginBuffer();
        changing.reset();
        for (int n = 0; n < 20000; n++) changing.process((short)0, 0);
        if (changing.process((short)1234, 0) != 1234) throw new AssertionError("Disable did not bypass");
        System.out.println("PASS: " + cases + " tone gain cases, bit-exact bypass, preamp, stereo isolation, live disable/reset");
    }
}
