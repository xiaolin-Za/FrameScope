package local.calmpad;
import java.util.*;
public final class ReportTest {
 public static void main(String[] args)throws Exception{
  ArrayList<Sample> rows=new ArrayList<>();
  Sample before=new Sample();before.app="local.test";before.time=100;before.v[0]=60;before.v[8]=31;before.v[9]=-2;before.intervals="60000:10000;90000:30000";
  Sample after=new Sample();after.app="local.test";after.time=200;after.v[0]=30;after.v[8]=33;after.v[9]=-4;
  rows.add(before);rows.add(after);
  RunSummary r=new RunSummary("A",rows);
  assert r.metrics[0]==45&&r.metrics[1]==30&&r.metrics[2]==30&&Double.isNaN(r.metrics[4]);
  assert r.metrics[7]==33&&r.metrics[8]==-3&&r.metrics[9]==30&&r.metrics[10]==100;
  assert r.buckets[0][239]==30&&Float.isNaN(r.buckets[0][0]);
  rows.add(new Sample());
  RunSummary second=new RunSummary("B",rows);
  assert second.metrics[0]==45&&Math.abs(second.metrics[10]-200./3)<.001;
  assert second.delta(r,2).equals("0.00")&&second.delta(r,5).equals("—");
  ArrayList<Sample> missing=new ArrayList<>();missing.add(new Sample());
  assert new RunSummary("empty",missing).display(0).equals("—");
  java.io.ByteArrayOutputStream buffer=new java.io.ByteArrayOutputStream();
  try(java.io.ObjectOutputStream out=new java.io.ObjectOutputStream(buffer)){out.writeObject(r);}
  assert buffer.size()<32000;
  RunSummary restored=(RunSummary)new java.io.ObjectInputStream(new java.io.ByteArrayInputStream(buffer.toByteArray())).readObject();
  assert restored.display(2).equals(r.display(2))&&restored.buckets[0][239]==30;
  Sample channels=new Sample();channels.v[17]=2480;channels.v[19]=3080;CpuClusters.update(channels.v);assert channels.v[4]==3080&&Float.isNaN(channels.v[5]);
  System.out.println("PASS ReportTest including export restoration");
 }
}
