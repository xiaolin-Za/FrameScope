package local.calmpad;
import java.util.*;

/** A single calculation path for comparisons and PDF/PNG exports. */
final class RunSummary implements java.io.Serializable {
 private static final long serialVersionUID=1L;
 static final int[] CHANNELS={0,1,2,4,5,6,7,8,9,3};
 static final String[] LABELS={"平均 FPS","最低 FPS","P95 帧时 (ms)","P99 帧时 (ms)","1% Low (FPS)","最高 CPU 温度 (°C)","最高 GPU 温度 (°C)","最高电池温度 (°C)","平均电池净功率 (W)","最长帧间隔 (ms)","有效帧率采样占比 (%)","有效帧间隔数"};
 final transient FrameWindow.Summary frame;
 final double[] metrics=new double[LABELS.length];
 final float[][] buckets=new float[CHANNELS.length][240];
 final long duration;
 final String title,app;
 final int count;
 RunSummary(String title,ArrayList<Sample> rows){
  if(rows.isEmpty())throw new IllegalArgumentException("记录没有样本");
  this.title=title;count=rows.size();duration=rows.get(count-1).time;
  frame=new FrameWindow.Summary(Math.max(1,duration*1000));
  int[][] hits=new int[CHANNELS.length][240];
  Arrays.fill(metrics,Double.NaN);
  int frames=0,powers=0;double fps=0,power=0;
  TreeSet<String> apps=new TreeSet<>();
  for(Sample s:rows){
   if(!s.app.isEmpty())apps.add(s.app);
   if(Float.isFinite(s.v[0])){
    fps+=s.v[0];frames++;
    if(!Double.isFinite(metrics[1])||metrics[1]>s.v[0])metrics[1]=s.v[0];
   }
   for(int k=5;k<=7;k++){
    float t=s.v[k+1];if(Float.isFinite(t)&&(!Double.isFinite(metrics[k])||t>metrics[k]))metrics[k]=t;
   }
   if(Float.isFinite(s.v[9])){power+=s.v[9];powers++;}
   frame.accept(s.intervals);
   int bin=Math.max(0,Math.min(239,(int)(s.time*240./Math.max(1,duration))));
   for(int j=0;j<CHANNELS.length;j++){
    float x=s.v[CHANNELS[j]];if(!Float.isFinite(x))continue;
    buckets[j][bin]+=x;hits[j][bin]++;
   }
  }
  app=apps.isEmpty()?"未记录应用":apps.size()>1?"多个应用":apps.first();
  frame.sort();
  if(frames>0)metrics[0]=fps/frames;
  metrics[2]=frame.percentile(.95);metrics[3]=frame.percentile(.99);metrics[4]=frame.low1();
  if(powers>0)metrics[8]=power/powers;
  if(frame.count>0)metrics[9]=frame.slowUs/1000.;
  metrics[10]=100.*frames/count;metrics[11]=frame.count;
  for(int i=0;i<buckets.length;i++)for(int j=0;j<240;j++)buckets[i][j]=hits[i][j]>0?buckets[i][j]/hits[i][j]:Float.NaN;
 }
 String display(int i){return Sample.fmt(metrics[i],i==11?0:i==0||i==1||i==10?1:2);}
 String delta(RunSummary before,int i){
  double d=metrics[i]-before.metrics[i];if(!Double.isFinite(d))return "—";
  return (d>0?"+":"")+Sample.fmt(d,i==11?0:2);
 }
}
