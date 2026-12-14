import com.omni.app.data.ytdlp.MediaLinks;

public final class MediaLinksTest {
    static void same(String text,String expected) { String result=MediaLinks.extract(text);if(expected==null ? result!=null : !expected.equals(result)) throw new AssertionError(result+" expected "+expected); }
    public static void main(String[] args) {
        same("Olha esse vídeo: https://www.instagram.com/reel/abc/?igsh=123 legenda","https://www.instagram.com/reel/abc/?igsh=123");
        same("(https://x.com/user/status/123).","https://x.com/user/status/123");
        same("twitter.com/user/status/123","https://twitter.com/user/status/123");
        same("https://cdn.example.com/master.m3u8?token=a(b)&sig=abc.;","https://cdn.example.com/master.m3u8?token=a(b)&sig=abc.;");
        same("https://cdn.example.com/master.m3u8?token=a(b)","https://cdn.example.com/master.m3u8?token=a(b)");
        same("HTTPS://x.com/user/status/123","https://x.com/user/status/123");
        same("uma pesquisa normal",null);
        same("file:///storage/emulated/0/video.mp4",null);
        System.out.println("PASS: captions, social links and signed stream queries");
    }
}
