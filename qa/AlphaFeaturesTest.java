package local.calmpad;
import java.util.*;
public class AlphaFeaturesTest {
 public static void main(String[] args){
  ArrayList<Integer> ids=HudOrder.resolve(11,1,"3:3:88:a:0",35);
  assert ids.toString().equals("[1, 3, 0]");
  HudOrder.move(ids,2,0);assert HudOrder.save(ids).equals("0:1:3");
  assert HudOrder.mask(ids)==11;assert HudOrder.resolve(0,5,"",35).size()==1;
  ProcessHistory h=new ProcessHistory();
  for(int i=0;i<37;i++)h.push(i*1000,33,"a",1001,i,13,1024*i,0);
  assert h.series.get(33).count==30&&h.series.get(33).value(1,0)==7;
  assert h.push(37000,33,"b",1002,12,12,1000,0).count==1;
  h.end(40000);assert h.series.isEmpty();
  Stability x=new Stability();x.add(Double.NaN);assert Double.isNaN(x.variation());
  for(int i=0;i<6;i++)x.add(100);assert x.variation()==0;
  Stability y=new Stability();for(int i=0;i<6;i++)y.add(i%2==0?90:110);assert Math.abs(y.variation()-10)<.00001;
  String data="==> "+ClockSnapshot.path(7,0)+" <==\n4608000\n\n==> "+ClockSnapshot.path(0,2)+" <==\n3628800\n";
  String[] clocks=ClockSnapshot.parse(data);assert clocks[21].equals("4608000")&&clocks[2].equals("3628800")&&clocks[0].equals("-");
  assert ClockSnapshot.parse("100\n200\n300")==null;
  assert ClockSnapshot.parse("==> /unknown <==\n55")==null;
  StringBuilder out=new StringBuilder();ClockSnapshot.append(out,clocks);
  assert out.toString().contains("freq 7 4608000 - -")&&out.toString().contains("freq 0 - - 3628800");
  System.out.println("PASS AlphaFeaturesTest");
 }
}
