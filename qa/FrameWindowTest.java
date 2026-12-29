package local.calmpad;
import java.util.*;
public final class FrameWindowTest{
 public static void main(String[] args){
  long now=2400000000L;
  long[] t=FrameWindow.timestamps("16666666\n0 2330000000 0\nx bad z\n0 2400000000 0\n0 2330000000 0\n0 0 0\n0 9223372036854775807 0\n0 1000000 0",now);
  assert Arrays.equals(t,new long[]{2330000000L,2400000000L});
  assert Arrays.equals(t,FrameWindow.decode(FrameWindow.encode(t)));
  assert FrameWindow.timestamps("0 1800000000 0\n0 1810000000 0",now).length==0;
  FrameWindow.Cursor cursor=new FrameWindow.Cursor();
  String one=cursor.extract(t,now,80000);
  assert one.equals("80000:70000"):one;
  assert cursor.extract(t,now,80000).isEmpty();
  assert cursor.extract(new long[]{2330000000L,now,now+9000000L},now+9000000L,89000).equals("89000:9000");
  assert cursor.extract(new long[]{now+900000000L,now+916000000L},now+916000000L,996000).equals("996000:16000");
  assert new FrameWindow.Cursor().extract(t,now,20000).isEmpty();
  FrameWindow.Summary summary=new FrameWindow.Summary();
  summary.accept(one);assert Double.isNaN(summary.low1());
  for(int i=1;i<100;i++)summary.accept((80000+i*10000)+":10000");
  summary.sort();
  assert summary.peakUs[summary.closest(80000)]==70000;
  assert summary.count==100&&summary.longCount==1&&summary.slowAtUs==80000&&summary.percentile(.99)==10.;
  assert Math.abs(summary.low1()-1000./70)<.0001;
  Sample s=new Sample();s.time=2200;s.app="local.test";s.v[0]=60;s.p95Ms=17;s.p99Ms=36;s.frameCount=44;s.intervals=one;
  String row=s.csv();assert row.split(",",-1).length==Sample.columns.split(",").length;
  Sample r=Sample.read(row);assert r.intervals.equals(one)&&r.frameCount==44&&r.p99Ms==36&&Float.isNaN(r.jitterMs);
  String old=String.join(",",Arrays.copyOf(row.split(",",-1),s.v.length+2));
  r=Sample.read(old);assert r.v[0]==60&&Float.isNaN(r.p95Ms)&&r.intervals.isEmpty();
  assert Sample.read("bad,row")==null;
  System.out.println("PASS FrameWindowTest");
 }
}

