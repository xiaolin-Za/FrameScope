package local.calmpad;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;
import java.util.ArrayList;

/** Large light-theme chart for either battery level or battery-side power. */
final class BatteryTrendView extends View {
 static final int POWER=0,LEVEL=1;
 private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
 private final BatteryHistory.Curve curve;private int accent;private final int kind;
 private long[] shownTimes=new long[64];
 private float[] shownValues=new float[64];
 private long lastArrivalWall,lastIntervalMs;
 BatteryTrendView(Context c,BatteryHistory.Curve curve,int accent,int kind){
  super(c);this.curve=curve;this.accent=accent;this.kind=kind;
  setContentDescription("实时电池"+(kind==LEVEL?"电量":"功率")+"趋势");
  ChartMotion.register(this);
 }
 void setAccent(int color){if(accent!=color){accent=color;invalidate();}}
 /** Records arrival cadence without changing the sampled curve itself. */
 void onDataArrived(){
  long now=SystemClock.elapsedRealtime();
  if(lastArrivalWall>0L){
   long gap=now-lastArrivalWall;
   // Battery live samples are one second apart. A much longer gap means the
   // monitor was paused; resume with one interval of buffer, not a five-second
   // replay of the gap.
   if(gap>0L)lastIntervalMs=gap>2500L?1000L:gap;
  }
  lastArrivalWall=now;invalidate();
 }
 private void ensureShown(int capacity){
  if(shownTimes.length>=capacity)return;
  int size=Math.max(capacity,shownTimes.length*2);
  long[] nt=new long[size];System.arraycopy(shownTimes,0,nt,0,shownTimes.length);
  float[] nv=new float[size];System.arraycopy(shownValues,0,nv,0,shownValues.length);
  shownTimes=nt;shownValues=nv;
 }
 @Override protected void onDraw(Canvas c){
  float u=getResources().getDisplayMetrics().density,w=getWidth()/u,h=getHeight()/u;
  c.save();c.scale(u,u);
  float l=52f,r=w-14f,t=16f,b=h-30f,plotW=Math.max(1f,r-l),plotH=Math.max(1f,b-t);
  int count=curve.times.size();
  boolean smooth=ChartMotion.smooth(getContext());
  long latest=count>0?curve.times.get(count-1):0L,cutoff=latest;
  if(count>0)ensureShown(count+1);
  if(smooth&&count>0){
   long now=SystemClock.elapsedRealtime();
   long anchor=lastArrivalWall>0L?lastArrivalWall:now;
   long elapsed=Math.max(0L,now-anchor);
   cutoff=Math.min(latest,latest+elapsed-ChartMotion.delayFor(lastIntervalMs));
   cutoff=Math.max(curve.times.get(0),cutoff);
  }
  int n=0;
  for(int i=0;i<count;i++){
   long when=curve.times.get(i);float v=value(i);
   if(!smooth||when<=cutoff){
    if(n==shownTimes.length)break;
    shownTimes[n]=when;shownValues[n]=v;n++;
   }else{
    if(smooth&&n>0){
     long prev=shownTimes[n-1];float before=shownValues[n-1];
     if(when>prev&&cutoff>prev&&Float.isFinite(before)&&Float.isFinite(v)&&when-prev<=12000L){
      shownTimes[n]=cutoff;
      shownValues[n]=ChartPlayback.lerp(before,v,(cutoff-prev)/(float)(when-prev));
      n++;
     }
    }
    break;
   }
  }
  float low=Float.MAX_VALUE,high=-Float.MAX_VALUE;
  for(int i=0;i<n;i++){float v=shownValues[i];if(Float.isFinite(v)){low=Math.min(low,v);high=Math.max(high,v);}}
  if(high<low){p.setColor(AppTheme.tone(0xff526760,0xffacbfb9));p.setTextSize(13);c.drawText("这一方向没有有效读数",l,t+30,p);c.restore();return;}
  double yMin,yMax;
  if(kind==LEVEL){
   double pad=Math.max(1.5,(high-low)*.28);yMin=Math.max(0,Math.floor(low-pad));yMax=Math.min(100,Math.ceil(high+pad));
   if(yMax-yMin<4){double mid=(high+low)/2;yMin=Math.max(0,Math.floor(mid-2));yMax=Math.min(100,yMin+4);if(yMax-yMin<4)yMin=Math.max(0,yMax-4);}
  }else{yMin=0;yMax=nice(high);}
  p.setTextAlign(Paint.Align.RIGHT);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1f);
  for(int j=0;j<=2;j++){
   float f=j/2f,y=t+(1f-f)*plotH;
   p.setColor(AppTheme.tone(0xffdce9e3,0xff243834));c.drawLine(l,y,r,y,p);
   p.setColor(AppTheme.tone(0xff526760,0xffacbfb9));p.setStyle(Paint.Style.FILL);p.setTextSize(11.5f);
   c.drawText(yLabel(yMin+(yMax-yMin)*f),l-8,y+4,p);p.setStyle(Paint.Style.STROKE);
  }
  ArrayList<Path> lines=new ArrayList<>(),fills=new ArrayList<>();
  Path line=null,fill=null;long prev=-1,lastSegTime=-1;float lastX=l,lastY=b;int step=Math.max(1,n/520);
  long span=Math.max(1L,smooth?cutoff:latest);
  for(int k=0;k<n;k++){
   int i=k==n-1?n-1:k;
   if(k>0&&k<n-1&&i%step!=0)continue;
   float v=shownValues[i];if(!Float.isFinite(v)){
    if(line!=null){fill.lineTo(lastSegX,b);fill.close();fills.add(fill);lines.add(line);}
    line=null;fill=null;prev=-1;continue;
   }
   long when=shownTimes[i];
   float x=l+plotW*(Math.max(0L,Math.min(when,span))/(float)span);
   float y=b-(float)(Math.max(yMin,Math.min(yMax,v))-yMin)/(float)(yMax-yMin)*plotH;
   lastX=x;lastY=y;
   if(line==null||prev<0||when-prev>12000){
    if(line!=null){fill.lineTo(lastSegX,b);fill.close();fills.add(fill);lines.add(line);}
    line=new Path();fill=new Path();line.moveTo(x,y);fill.moveTo(x,b);fill.lineTo(x,y);
   }else{line.lineTo(x,y);fill.lineTo(x,y);}
   prev=when;lastSegTime=when;lastSegX=x;
   if(k==n-1&&line!=null){fill.lineTo(x,b);fill.close();fills.add(fill);lines.add(line);}
  }
  Paint.Style old=p.getStyle();
  p.setStyle(Paint.Style.FILL);p.setShader(new LinearGradient(0,t,0,b,withAlpha(accent,78),withAlpha(accent,0),Shader.TileMode.CLAMP));
  for(Path f:fills)c.drawPath(f,p);
  p.setShader(null);p.setStyle(old);p.setColor(accent);p.setStrokeWidth(2.7f);p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeCap(Paint.Cap.ROUND);
  for(Path path:lines)c.drawPath(path,p);
  p.setStyle(Paint.Style.FILL);p.setColor(AppTheme.tone(0xfffdfefb,0xff1b2827));c.drawCircle(lastX,lastY,4.8f,p);p.setColor(accent);c.drawCircle(lastX,lastY,2.9f,p);
  p.setColor(AppTheme.tone(0xff526760,0xffacbfb9));p.setTextSize(11.5f);p.setStyle(Paint.Style.FILL);
  long displayEnd=smooth?cutoff:lastSegTime;
  p.setTextAlign(Paint.Align.LEFT);c.drawText("00:00",l,h-8,p);
  p.setTextAlign(Paint.Align.CENTER);c.drawText(Lab.duration(displayEnd/2),l+plotW/2,h-8,p);
  p.setTextAlign(Paint.Align.RIGHT);c.drawText(Lab.duration(displayEnd),r,h-8,p);
  c.restore();
  if(smooth&&count>0&&cutoff<latest)postInvalidateOnAnimation();
 }
 private float value(int i){return kind==LEVEL?curve.percent.get(i):curve.power.get(i);}
 private float lastSegX=0;
 private String yLabel(double v){
  if(kind==LEVEL)return Math.round(v)+"%";
  return v>=10?Sample.fmt(v,0)+"W":Sample.fmt(v,1)+"W";
 }
 private static int withAlpha(int color,int a){return (color&0x00ffffff)|(a<<24);}
 private static double nice(double raw){
  if(!Double.isFinite(raw)||raw<=0)return 1;
  double exp=Math.floor(Math.log10(raw)),base=Math.pow(10,exp),n=raw/base;
  double f=n<=1?1:n<=1.5?1.5:n<=2?2:n<=2.5?2.5:n<=3?3:n<=4?4:n<=5?5:n<=6?6:n<=8?8:10;
  return f*base;
 }
}
