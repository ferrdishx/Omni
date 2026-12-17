import com.omni.app.ui.player.audio.TransitionMath;

public final class TransitionMathTest {
    static void check(boolean condition,String message) { if(!condition) throw new AssertionError(message); }
    public static void main(String[] args) {
        int cases=0;
        for(String curve:new String[]{"Linear","Equal power","S-curve"}) {
            for(float midpoint:new float[]{0.25f,0.5f,0.75f}) {
                float lastOut=1,lastIn=0;
                for(int i=-10;i<=110;i++) {
                    float[] g=TransitionMath.envelope(i/100f,curve,midpoint);
                    check(g[0]>=0 && g[1]>=0 && g[0]<=1 && g[1]<=1,"Bounds");
                    double sum=curve.equals("Linear") ? g[0]+g[1] : g[0]*g[0]+g[1]*g[1];
                    check(Math.abs(sum-1)<0.000001,"Envelope energy");
                    check(g[0]<=lastOut+0.000001 && g[1]>=lastIn-0.000001,"Monotonic fade");
                    lastOut=g[0];lastIn=g[1];cases++;
                }
                float[] start=TransitionMath.envelope(0,curve,midpoint), end=TransitionMath.envelope(1,curve,midpoint);
                check(start[0]==1 && start[1]==0 && end[0]<0.00001 && end[1]==1,"Endpoints");
                float[] center=TransitionMath.envelope(midpoint,curve,midpoint);
                check(Math.abs(center[0]-center[1])<0.000001,"Blend midpoint");
            }
        }
        float oldLow=20001,oldHigh=8001;
        for(int i=0;i<=100;i++) {
            float low=TransitionMath.cutoff(i/100f,false),high=TransitionMath.cutoff(i/100f,true);
            check(low<=oldLow && high<=oldHigh && low>=100 && high>=9,"Filter sweep");
            oldLow=low;oldHigh=high;
        }
        System.out.println("PASS: "+cases+" envelope cases, midpoint and filter sweep checks");
    }
}
