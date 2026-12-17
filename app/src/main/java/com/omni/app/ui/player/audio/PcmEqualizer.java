package com.omni.app.ui.player.audio;

import java.util.Arrays;

/** Ten peaking biquads per channel. Settings are published by the UI, state belongs to audio thread. */
public final class PcmEqualizer {
    public static final int[] CENTERS = {31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000};
    private static final class Settings {
        final double[] gains;
        final double volume;
        Settings(boolean enabled, int[] levels, int bass, int gain, float preamp) {
            gains = new double[10];
            for (int i = 0; i < 10; i++) {
                gains[i] = enabled ? Math.max(-15, Math.min(15, levels[i] / 100.0)) : 0;
                if (enabled && i < 3) gains[i] += bass / 1000.0 * (i == 2 ? 3 : 6);
            }
            volume = Math.pow(10, (preamp + (enabled ? gain / 100.0 : 0)) / 20.0);
        }
    }
    private volatile Settings settings = new Settings(false, new int[10], 0, 0, 0);
    private Settings applied;
    private static final class Filter {
        final int type; final float hz;
        Filter(int type,float hz) { this.type=type; this.hz=hz; }
    }
    private volatile Filter transitionFilter = new Filter(0,20000);
    private Filter appliedFilter;
    private final double[] filterCoefficients = {1,0,0,0,0};
    private double[] filterZ1 = new double[0], filterZ2 = new double[0];
    public void setTransitionFilter(int type,float cutoffHz) { transitionFilter=new Filter(type,cutoffHz); }

    private final double[][] coefficients = new double[10][5];
    private double[][] z1 = new double[0][0], z2 = new double[0][0];
    private int sampleRate, channels;
    private double volume = 1;
    public void update(boolean enabled, int[] levels, int bass, int gain, float preamp) {
        if (levels.length != 10) throw new IllegalArgumentException("Ten bands required");
        settings = new Settings(enabled, levels.clone(), bass, gain, preamp);
    }
    public void configure(int rate, int channelCount) {
        sampleRate = rate;
        channels = channelCount;
        z1 = new double[channels][10];
        z2 = new double[channels][10];
        applied = null; appliedFilter=null;
        filterZ1 = new double[channels]; filterZ2 = new double[channels];
        volume = settings.volume;
    }
    public void reset() {
        Arrays.fill(filterZ1,0); Arrays.fill(filterZ2,0);
        for (double[] row : z1) Arrays.fill(row, 0);
        for (double[] row : z2) Arrays.fill(row, 0);
    }
    public void beginBuffer() {
        Settings next = settings;
        if (next != applied) {
        for (int i = 0; i < 10; i++) {
            double[] c = coefficients[i];
            coefficients(c, CENTERS[i], next.gains[i], sampleRate);
            if (c[0] == 1 && c[1] == 0 && c[2] == 0) {
                for (int channel = 0; channel < channels; channel++) z1[channel][i] = z2[channel][i] = 0;
            }
        }
        applied = next;
        }
        Filter filter = transitionFilter;
        if (filter != appliedFilter) {
            double[] c = filterCoefficients;
            if(filter.type==0) {
                c[0]=1; c[1]=c[2]=c[3]=c[4]=0;
                Arrays.fill(filterZ1,0); Arrays.fill(filterZ2,0);
            } else {
                double hz=Math.max(10,Math.min(filter.hz,sampleRate*0.45));
                double w=2*Math.PI*hz/sampleRate, cos=Math.cos(w), alpha=Math.sin(w)/Math.sqrt(2), a0=1+alpha;
                double b=filter.type==1 ? 1-cos : 1+cos;
                c[0]=b/2/a0; c[1]=(filter.type==1 ? b : -b)/a0; c[2]=c[0];
                c[3]=-2*cos/a0; c[4]=(1-alpha)/a0;
            }
            appliedFilter=filter;
        }
    }
    private static void coefficients(double[] c, int center, double gain, int rate) {
        if (center >= rate * 0.45 || gain == 0) {
            c[0] = 1; c[1] = c[2] = c[3] = c[4] = 0;
            return;
        }
        double a = Math.pow(10, gain / 40);
        double w = 2 * Math.PI * center / rate;
        double alpha = Math.sin(w) / (2 * 1.4);
        double a0 = 1 + alpha / a;
        c[0] = (1 + alpha * a) / a0;
        c[1] = -2 * Math.cos(w) / a0;
        c[2] = (1 - alpha * a) / a0;
        c[3] = c[1];
        c[4] = (1 - alpha / a) / a0;
    }
    /** Same coefficients as processing, evaluated on the unit circle for the response plot. */
    public static double responseDb(double frequency, int rate, boolean enabled, int[] levels, int bass, int gain, float preamp) {
        Settings settings = new Settings(enabled, levels, bass, gain, preamp);
        double w = 2 * Math.PI * frequency / rate;
        double real1 = Math.cos(w), imag1 = -Math.sin(w);
        double real2 = Math.cos(2*w), imag2 = -Math.sin(2*w);
        double db = 20 * Math.log10(settings.volume);
        double[] c = new double[5];
        for (int i = 0; i < 10; i++) {
            coefficients(c, CENTERS[i], settings.gains[i], rate);
            double nr = c[0] + c[1]*real1 + c[2]*real2;
            double ni = c[1]*imag1 + c[2]*imag2;
            double dr = 1 + c[3]*real1 + c[4]*real2;
            double di = c[3]*imag1 + c[4]*imag2;
            db += 10 * Math.log10((nr*nr + ni*ni) / (dr*dr + di*di));
        }
        return db;
    }
    public short process(short input, int channel) {
        double x = input / 32768.0;
        for (int i = 0; i < 10; i++) {
            double[] c = coefficients[i];
            double y = c[0] * x + z1[channel][i];
            z1[channel][i] = c[1] * x - c[3] * y + z2[channel][i];
            z2[channel][i] = c[2] * x - c[4] * y;
            x = y;
        }
        double[] f = filterCoefficients;
        double filtered = f[0]*x + filterZ1[channel];
        filterZ1[channel]=f[1]*x-f[3]*filtered+filterZ2[channel];
        filterZ2[channel]=f[2]*x-f[4]*filtered;
        x=filtered;
        // Smooth volume changes over roughly 5 ms; saturate rather than wrap integer PCM.
        volume += (applied.volume - volume) / Math.max(1, sampleRate * channels * 0.005);
        return (short) Math.max(-32768, Math.min(32767, Math.round(x * volume * 32768)));
    }
}
