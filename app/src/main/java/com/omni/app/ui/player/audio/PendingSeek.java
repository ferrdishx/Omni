package com.omni.app.ui.player.audio;

/** Keeps the requested position visible until the asynchronous player acknowledges the seek. */
public final class PendingSeek {
    private String key;
    private long target, deadline;
    public void begin(String mediaKey,long position,long nowMs) { key=mediaKey;target=Math.max(0,position);deadline=nowMs+3000; }
    public void clear() { key=null; }
    public boolean pending() { return key!=null; }
    public long observe(String mediaKey,long actual,long nowMs,float speed) {
        if(key==null) return actual;
        long tolerance=Math.max(100,Math.round(Math.max(1,speed)*100));
        if(!key.equals(mediaKey) || nowMs>=deadline || Math.abs(actual-target)<=tolerance) {clear();return actual;}
        return target;
    }
}
