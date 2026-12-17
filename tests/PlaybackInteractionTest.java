import com.omni.app.ui.player.audio.PendingSeek;
import com.omni.app.ui.player.audio.TransportMath;

public final class PlaybackInteractionTest {
    static void check(boolean ok,String why) { if(!ok) throw new AssertionError(why); }
    public static void main(String[] args) {
        for(float start:new float[]{0,0.4f,1}) for(float target:new float[]{0,1}) {
            check(Math.abs(TransportMath.fade(start,target,0)-start)<0.000001,"Fade start");
            check(Math.abs(TransportMath.fade(start,target,1)-target)<0.000001,"Fade finish");
            for(int i=0;i<=100;i++) {
                float gain=TransportMath.fade(start,target,i/100f);
                check(gain>=0 && gain<=1,"Fade bounds");
                float a=TransportMath.combine(0.8f,gain),b=TransportMath.combine(0.6f,gain);
                check(Math.abs(a*a+b*b-gain*gain)<0.000001,"Pause fade preserves crossfade blend");
            }
        }
        PendingSeek seek=new PendingSeek();
        seek.begin("track-a",65000,0);
        check(seek.observe("track-a",15000,100,1)==65000,"Old sample snapped slider back");
        seek.begin("track-a",92000,200);
        check(seek.observe("track-a",65000,250,1)==92000,"Earlier seek beat newer request");
        check(seek.observe("track-a",92000,300,1)==92000 && !seek.pending(),"Seek acknowledgment");
        seek.begin("track-a",1000,400);
        check(seek.observe("track-b",0,450,1)==0 && !seek.pending(),"Track switch retained target");
        seek.begin("track-a",9000,500);
        check(seek.observe("track-a",1000,3500,1)==1000 && !seek.pending(),"Missing acknowledgment did not time out");
        seek.begin("short-video",1500,4000);
        check(seek.observe("short-video",1000,4050,1)==1500,"Small drag snapped to old sample");
        System.out.println("PASS: transport gain, crossfade composition and asynchronous seeks");
    }
}
