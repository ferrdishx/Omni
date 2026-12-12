package com.omni.app.ui.player.audio;

public final class TransitionMath {
    private TransitionMath() {}
    public static float[] gains(float progress, boolean equalPower) {
        float p = Math.max(0, Math.min(1, progress));
        return equalPower ? new float[]{(float)Math.cos(p*Math.PI/2), (float)Math.sin(p*Math.PI/2)} : new float[]{1-p,p};
    }
    public static float[] envelope(float progress, String curve, float midpoint) {
        float p=Math.max(0,Math.min(1,progress));
        float mid=Math.max(0.25f,Math.min(0.75f,midpoint));
        p=p<=mid ? p*0.5f/mid : 0.5f+(p-mid)*0.5f/(1-mid);
        if("S-curve".equals(curve)) p=p*p*(3-2*p);
        return gains(p,!"Linear".equals(curve));
    }
    public static float cutoff(float progress, boolean incoming) {
        double p=Math.max(0,Math.min(1,progress));
        return (float)(incoming ? 8000*Math.pow(10.0/8000,p) : 20000*Math.pow(120.0/20000,p));
    }
}
