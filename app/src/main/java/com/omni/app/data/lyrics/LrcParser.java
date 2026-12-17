package com.omni.app.data.lyrics;

import java.util.*;
import java.util.regex.*;

/** Standard LRC lines and optional enhanced-LRC word timestamps. */
public final class LrcParser {
    private static final Pattern STAMP=Pattern.compile("\\[(\\d{1,3}:\\d{2}(?:[.,]\\d{1,3})?)\\]");
    private static final Pattern WORD=Pattern.compile("<(\\d{1,3}:\\d{2}(?:[.,]\\d{1,3})?)>");
    private static final Pattern OFFSET=Pattern.compile("\\[offset:([+-]?\\d+)\\]",Pattern.CASE_INSENSITIVE);
    public static final class Word {
        public final long timeMs; public final String text;
        public Word(long timeMs,String text) { this.timeMs=timeMs;this.text=text; }
    }
    public static final class Line {
        public final long timeMs; public final String text; public final List<Word> words;
        public Line(long timeMs,String text,List<Word> words) { this.timeMs=timeMs;this.text=text;this.words=Collections.unmodifiableList(words); }
    }
    private static long time(String value) {
        String[] parts=value.replace(',','.').split(":");
        double seconds=Double.parseDouble(parts[1]);
        if(seconds>=60) return -1;
        return Long.parseLong(parts[0])*60000+Math.round(seconds*1000);
    }
    public static List<Line> parse(String source) {
        if(source==null || source.length()>1000000) return Collections.emptyList();
        long offset=0;
        Matcher tag=OFFSET.matcher(source);
        while(tag.find()) { try { offset=Math.max(-3600000,Math.min(3600000,Long.parseLong(tag.group(1)))); } catch(NumberFormatException ignored) {} }
        List<Line> result=new ArrayList<>();
        for(String raw:source.replace("\uFEFF","").split("\\r?\\n")) {
            Matcher stamps=STAMP.matcher(raw);List<Long> times=new ArrayList<>();int end=0;
            while(stamps.find()) {long value=time(stamps.group(1));if(value>=0) times.add(value);end=stamps.end();}
            if(times.isEmpty()) continue;
            String body=raw.substring(end).trim();
            Matcher word=WORD.matcher(body);List<Long> wordTimes=new ArrayList<>();List<Integer> starts=new ArrayList<>(),ends=new ArrayList<>();
            while(word.find()) {wordTimes.add(time(word.group(1)));starts.add(word.start());ends.add(word.end());}
            String text=WORD.matcher(body).replaceAll("");
            for(long lineTime:times) {
                List<Word> words=new ArrayList<>();
                for(int i=0;i<wordTimes.size();i++) {
                    if(wordTimes.get(i)<0) continue;
                    String fragment=body.substring(ends.get(i),i+1<starts.size()?starts.get(i+1):body.length());
                    words.add(new Word(Math.max(0,wordTimes.get(i)+(lineTime-times.get(0))+offset),fragment));
                }
                if(!starts.isEmpty() && starts.get(0)>0) words.clear();
                result.add(new Line(Math.max(0,lineTime+offset),text,words));
            }
        }
        result.sort(Comparator.comparingLong(line->line.timeMs));
        List<Line> merged=new ArrayList<>();
        for(Line line:result) {
            if(!merged.isEmpty() && merged.get(merged.size()-1).timeMs==line.timeMs) {
                Line previous=merged.remove(merged.size()-1);
                merged.add(new Line(line.timeMs,previous.text+"\n"+line.text,Collections.emptyList()));
            } else merged.add(line);
        }
        return Collections.unmodifiableList(merged);
    }
    public static int activeIndex(List<Line> lines,long positionMs) {
        int low=0,high=lines.size()-1,result=-1;
        while(low<=high) {int mid=(low+high)>>>1;if(lines.get(mid).timeMs<=positionMs) {result=mid;low=mid+1;} else high=mid-1;}
        return result;
    }
}
