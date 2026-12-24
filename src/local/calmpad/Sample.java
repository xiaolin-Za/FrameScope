package local.calmpad;
import android.app.*;
import android.content.*;
import android.os.*;
import java.util.*;
import java.io.*;
final class Sample {
 static final String[] titles={"帧率","CPU 负载","GPU 负载","可用内存","核心 0–5","核心 6–7","CPU 温度","GPU 温度","电池温度","电池功率","电量","刷新率","平均帧时","外接电源","交换占用","核心 0","核心 1","核心 2","核心 3","核心 4","核心 5","核心 6","核心 7","核心 0 负载","核心 1 负载","核心 2 负载","核心 3 负载","核心 4 负载","核心 5 负载","核心 6 负载","核心 7 负载","电压","电流","机身温度","DDR 温度"};
 static final String[] units={"FPS","%","%","GiB","MHz","MHz","°C","°C","°C","W","%","Hz","ms","","GiB","MHz","MHz","MHz","MHz","MHz","MHz","MHz","MHz","%","%","%","%","%","%","%","%","V","mA","°C","°C"};
 static final int DEFAULT=(1<<0)|(1<<1)|(1<<2)|(1<<3)|(1<<4)|(1<<5)|(1<<7)|(1<<11);
 static final String columns="elapsed_ms,app,fps,cpu_pct,gpu_pct,available_GiB,cluster0_MHz,cluster6_MHz,cpu_C,gpu_C,battery_C,battery_W,battery_pct,display_Hz,mean_frame_ms,plugged,swap_GiB,core0_MHz,core1_MHz,core2_MHz,core3_MHz,core4_MHz,core5_MHz,core6_MHz,core7_MHz,core0_pct,core1_pct,core2_pct,core3_pct,core4_pct,core5_pct,core6_pct,core7_pct,voltage_V,current_mA,skin_C,ddr_C";
 static int interval(SharedPreferences p,int def){return p.getInt("interval",0)>0?p.getInt("interval",0):def;}
 static String fmt(double n,int digits){return Double.isFinite(n)?String.format(Locale.US,"%."+digits+"f",n):"—";}
 static String value(int i,float v){if(i==9&&Float.isFinite(v)&&Math.abs(v)<0.005f)return "<0.01W";return !Float.isFinite(v)?"—":i==13?(v>0?"已接入":"未接入"):fmt(v,i==3||i==9||i==14||i==31?2:i==0||i==12||i>=6&&i<=8||i>=33?1:0)+units[i];}
  long time;String app="",process="",thread="";float[] v=new float[titles.length];float p95Ms=Float.NaN,p99Ms=Float.NaN,low1Fps=Float.NaN,jitterMs=Float.NaN;int frameCount=0;
 Sample(){Arrays.fill(v,Float.NaN);}
 String csv(){StringBuilder b=new StringBuilder().append(time).append(",").append(app);for(float x:v){b.append(',');if(Float.isFinite(x))b.append(x);}return b.toString();}
 static Sample read(String row){String[] q=row.split(",",-1);if(q.length!=titles.length+2)return null;Sample s=new Sample();s.time=Long.parseLong(q[0]);s.app=q[1];for(int i=0;i<s.v.length;i++)if(!q[i+2].isEmpty())s.v[i]=Float.parseFloat(q[i+2]);return s;}
 static class Rank{
  Map<Integer,Double> old=new HashMap<>();long prev;
  String top(String rows){
   long now=SystemClock.elapsedRealtime();Map<Integer,Double> map=new HashMap<>();String[] names=new String[3];double[] vals=new double[3];
   for(String r:rows.split("\n"))try{
    String[] q=r.trim().split("\\s+",3);if(q.length<3)continue;int pid=Integer.parseInt(q[0]);double s=0;for(String t:q[1].split(":"))s=s*60+Double.parseDouble(t);
    map.put(pid,s);Double last=old.get(pid);if(last==null||now<=prev)continue;double rate=100000*(s-last)/(now-prev);if(rate>801||rate<=0)continue;
    for(int i=0;i<3;i++)if(rate>vals[i]){for(int k=2;k>i;k--){names[k]=names[k-1];vals[k]=vals[k-1];}vals[i]=rate;names[i]=q[2];break;}
   }catch(Exception ignored){}
   old=map;prev=now;StringBuilder b=new StringBuilder();for(int j=0;j<3;j++)if(names[j]!=null)b.append(names[j]).append('\t').append(fmt(vals[j],1)).append("%\n");return b.toString();
  }
 }
 static class Reader{
  Context c;Rank proc=new Rank(),threads=new Rank();long[] prev=new long[9],rest=new long[9];String last="";
  Reader(Context ctx){c=ctx;}
  Sample take(IBridge api,boolean procs,boolean th,boolean fps)throws Exception{
   Sample s=new Sample();float[] v=s.v;
    if(fps||th){
     String[] head=api.call(14,"",0).split("\n");if(head.length>1)s.app=head[1];
     try{v[0]=Float.parseFloat(head[0]);if(v[0]>0)v[12]=1000f/v[0];}catch(Exception ignored){}
     if(head.length>4)try{s.p95Ms=Float.parseFloat(head[2]);s.p99Ms=Float.parseFloat(head[3]);s.frameCount=Integer.parseInt(head[4]);}catch(Exception ignored){}
     if(head.length>6)try{s.low1Fps=Float.parseFloat(head[5]);s.jitterMs=Float.parseFloat(head[6]);}catch(Exception ignored){}
    }
   String[] raw=api.call(procs?13:15,"",0).split("===\n",2);
   if(procs&&raw.length>1)s.process=proc.top(raw[1]);
   if(th&&!s.app.isEmpty()){if(!last.equals(s.app))threads=new Rank();last=s.app;s.thread=threads.top(api.call(16,s.app,0));}
   float swap=0;
   for(String row:raw[0].split("\n"))try{
    String[] q=row.trim().split("\\s+");String k=q[0];
    if(k.startsWith("cpu")){
     int n=k.length()==3?0:Integer.parseInt(k.substring(3))+1;long total=0;for(int j=1;j<=8;j++)total+=Long.parseLong(q[j]);long idle=Long.parseLong(q[4])+Long.parseLong(q[5]);
     if(prev[n]>0&&total>prev[n])v[n==0?1:22+n]=Math.max(0,100f-100f*(idle-rest[n])/(total-prev[n]));prev[n]=total;rest[n]=idle;
    }else if(k.equals("freq"))v[15+Integer.parseInt(q[1])]=Float.parseFloat(q[2])/1000;
    else if(k.equals("gpu")&&Float.parseFloat(q[2])>0)v[2]=Math.min(100,100*Float.parseFloat(q[1])/Float.parseFloat(q[2]));
    else if(k.equals("thermal")){int i=6+Integer.parseInt(q[1]);float x=Float.parseFloat(q[2]);if(!Float.isFinite(v[i])||x>v[i])v[i]=x;}
    else if(k.equals("MemAvailable:"))v[3]=Float.parseFloat(q[1])/1048576;
    else if(k.equals("SwapTotal:"))swap=Float.parseFloat(q[1]);
    else if(k.equals("SwapFree:"))v[14]=(swap-Float.parseFloat(q[1]))/1048576;
    else if(k.equals("skin"))v[33]=Float.parseFloat(q[1]);else if(k.equals("ddr"))v[34]=Float.parseFloat(q[1]);
   }catch(Exception ignored){}
   v[4]=v[15];v[5]=v[21];
   // Use the same calibrated battery source as 算力测试, including HONOR
   // milli-unit correction, so overview, CSV columns and statistics agree.
   BatteryGauge.Reading battery=BatteryGauge.read(c);
   if(battery.temperatureC>=0)v[8]=battery.temperatureC;
   if(battery.percent>=0)v[10]=battery.percent;
   v[13]=battery.plugged==0?0:1;
   if(battery.voltageV>0)v[31]=battery.voltageV;
   if(Double.isFinite(battery.currentMa))v[32]=(float)battery.currentMa;
   if(Double.isFinite(battery.netW))v[9]=(float)battery.netW;
   v[11]=c.getSystemService(android.hardware.display.DisplayManager.class).getDisplay(0).getRefreshRate();
   return s;
  }
 }
}
