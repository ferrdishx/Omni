import com.omni.app.ui.player.audio.TransitionMath;

public final class TransitionMathTest {
    static void check(boolean condition, String message) { if(!condition) throw new AssertionError(message); }
    public static void main(String[] args) {
        for(boolean power:new boolean[]{false,true}) {
            for(int i=-10;i<=110;i++) {
                float p=Math.max(0,Math.min(1,i/100f));
                float[] gains=TransitionMath.gains(i/100f,power);
                check(gains[0]>=0 && gains[1]>=0 && gains[0]<=1 && gains[1]<=1,"Bounds");
                double sum=power ? gains[0]*gains[0]+gains[1]*gains[1] : gains[0]+gains[1];
                check(Math.abs(sum-1)<0.000001,"Curve continuity/energy");
                if(p==0) check(gains[0]==1 && gains[1]==0,"Start");
                if(p==1) check(gains[0]<0.00001 && gains[1]==1,"End");
            }
        }
        for(double bpm:new double[]{0,60,80,120,180,300}) {
            for(long max:new long[]{1000,3000,6000,12000}) {
                long duration=TransitionMath.autoDuration(bpm,0.1,0.1,max);
                check(duration>=1000 && duration<=max,"Duration clamp");
                check(TransitionMath.autoDuration(bpm,0.001,0.1,max)<=duration,"Quiet outro duration");
            }
        }
        check(TransitionMath.autoDuration(120,0.1,0.1,6000)==2000,"Tempo estimate duration");
        System.out.println("PASS: 242 curve points and 48 AutoMix duration cases");
    }
}
