package local.calmpad;
public class FrameFeedTest {
 static String reply(String app,String times){
  return "60\n"+app+"\n16.6\n23.2\n3\n42.0\n0.7\n"+times;
 }
 public static void main(String[] args){
  FrameFeed feed=new FrameFeed();
  assert feed.drain(new Sample(),0)==null;
  assert feed.accept(reply("game","1000000000;1016000000;1032000000"),1040000000L,40000);
  assert feed.accept(reply("game","1016000000;1032000000;1092000000"),1100000000L,100000);
  Sample first=feed.drain(new Sample(),105000);
  assert first.intervals.equals("16000:16000;32000:16000;92000:60000"):first.intervals;
  assert first.v[0]==60&&first.p99Ms>23&&first.frameTimes.length==0;
  assert feed.drain(null,105001)==null;
  assert feed.accept(reply("game","2000000000;2016000000"),2020000000L,1020000);
  assert !feed.accept(reply("other","2016000000;2026000000"),2030000000L,1030000);
  Sample tail=feed.drain(null,feed.stamp());assert tail.intervals.equals("1016000:16000")&&tail.app.equals("game");
  assert !Float.isFinite(feed.drain(new Sample(),3020000).v[0]);
  System.out.println("PASS FrameFeedTest");
 }
}
