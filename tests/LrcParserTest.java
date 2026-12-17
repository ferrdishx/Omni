import com.omni.app.data.lyrics.LrcParser;
public class LrcParserTest {
  static void check(boolean value) {if(!value) throw new AssertionError();}
  public static void main(String[] args) {
    var lines=LrcParser.parse("[ar:Test]\n[offset:250]\n[00:02.50][00:04.50]Test line\n[00:01.000]<00:01.000>One <00:01.500>two\n[00:99]Invalid");
    check(lines.size()==3);check(lines.get(0).timeMs==1250);check(lines.get(0).words.size()==2);check(lines.get(0).words.get(1).timeMs==1750);
    check(lines.get(2).timeMs==4750);check(LrcParser.activeIndex(lines,1249)==-1);check(LrcParser.activeIndex(lines,1250)==0);check(LrcParser.activeIndex(lines,9999)==2);
    check(LrcParser.parse("[00:01]A\n[00:01]B").get(0).text.equals("A\nB"));
    check(LrcParser.parse("[offset:-2000]\n[00:01]A").get(0).timeMs==0);
    check(LrcParser.parse("Plain words without timestamps").isEmpty());
    check(LrcParser.parse("[00:01][00:03]<00:01>One<00:02>two").get(1).words.get(1).timeMs==4000);
    System.out.println("LRC parser: timestamps, words, repeated lines, offsets and lookup passed");
  }
}
