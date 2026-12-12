package com.omni.app.ui.player.audio;

public final class TransitionMath {
    private TransitionMath() {}
    public static float[] gains(float progress, boolean equalPower) {
        float p = Math.max(0, Math.min(1, progress));
        return equalPower ? new float[]{(float)Math.cos(p*Math.PI/2), (float)Math.sin(p*Math.PI/2)} : new float[]{1-p,p};
    }
    public static long autoDuration(double bpm, double tailRms, double headRms, long limitMs) {
        double bars = bpm >= 60 && bpm <= 190 ? 240000.0 / bpm : 4000;
        double energy = tailRms < 0.015 || headRms < 0.015 ? 0.75 : 1;
        return Math.max(1000, Math.min(limitMs, Math.round(bars * energy)));
    }
}
