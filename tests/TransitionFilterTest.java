import com.omni.app.ui.player.audio.PcmEqualizer;

public final class TransitionFilterTest {
    static double response(int type,int frequency) {
        PcmEqualizer kernel=new PcmEqualizer();kernel.configure(48000,1);kernel.setTransitionFilter(type,1000);kernel.beginBuffer();
        double in=0,out=0;
        for(int n=0;n<48000;n++) {
            short x=(short)Math.round(4000*Math.sin(2*Math.PI*frequency*n/48000));
            short y=kernel.process(x,0);
            if(n>24000) {in+=x*(double)x;out+=y*(double)y;}
        }
        kernel.setTransitionFilter(0,20000);kernel.beginBuffer();kernel.reset();
        for(int x=-32768;x<=32767;x++) if(kernel.process((short)x,0)!=x) throw new AssertionError("Filter reset altered PCM");
        return 10*Math.log10(out/in);
    }
    public static void main(String[] args) {
        if(Math.abs(response(1,100))>0.03) throw new AssertionError("Low pass removed bass");
        if(response(1,8000)>-30) throw new AssertionError("Low pass did not remove highs");
        if(Math.abs(response(2,10000))>0.03) throw new AssertionError("High pass removed treble");
        if(response(2,60)>-40) throw new AssertionError("High pass did not remove bass");
        System.out.println("PASS: low/high-pass tone response and exact reset/bypass");
    }
}
