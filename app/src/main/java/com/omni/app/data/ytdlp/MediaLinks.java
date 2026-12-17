package com.omni.app.data.ytdlp;

import java.net.URI;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Accepts share captions without altering signed media query parameters. */
public final class MediaLinks {
    private static final Pattern LINK=Pattern.compile("https?://[^\\s<>\\\"']+",Pattern.CASE_INSENSITIVE);
    private static final Pattern BARE=Pattern.compile("^(?:www\\.)?(?:youtube\\.com|youtu\\.be|instagram\\.com|x\\.com|twitter\\.com|tiktok\\.com|vimeo\\.com|twitch\\.tv)/\\S+",Pattern.CASE_INSENSITIVE);
    private static long count(String text,char c) { return text.chars().filter(x->x==c).count(); }
    public static String extract(String text) {
        if(text==null) return null;
        String value=text.trim();
        if(BARE.matcher(value).matches()) value="https://"+value;
        Matcher match=LINK.matcher(value);
        if(!match.find()) return null;
        String result=match.group();
        while(!result.isEmpty()) {
            char end=result.charAt(result.length()-1);
            boolean wrapper=(end==')' && count(result,')')>count(result,'(')) || (end==']' && count(result,']')>count(result,'['));
            boolean punctuation=result.indexOf('?')<0 && ",;.".indexOf(end)>=0;
            if(!wrapper && !punctuation) break;
            result=result.substring(0,result.length()-1);
        }

        try {
            URI uri=new URI(result);
            if(uri.getHost()==null || uri.getHost().isEmpty()) return null;
            return uri.getScheme().toLowerCase(java.util.Locale.ROOT)+result.substring(result.indexOf(':'));
        } catch(Exception ignored) { return null; }
    }
}
