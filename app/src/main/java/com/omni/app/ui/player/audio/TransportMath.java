package com.omni.app.ui.player.audio;

public final class TransportMath {
    private TransportMath() {}
    public static float fade(float start,float target,float fraction) {
        float t=Math.max(0,Math.min(1,fraction));
        return start+(target-start)*t*t*(3-2*t);
    }
    public static float combine(float deck,float transport) { return Math.max(0,Math.min(1,deck))*Math.max(0,Math.min(1,transport)); }
}
