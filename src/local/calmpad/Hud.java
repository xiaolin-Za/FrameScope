package local.calmpad;
import android.content.*;
import android.graphics.*;
import android.view.*;
import java.util.*;
public class Hud extends View{
  FloatMeter svc;SharedPreferences prefs;Paint p=new Paint(1);Sample sample=new Sample();float[] hist=new float[48];final long[] histStamps=new long[48];long lastHistWall,lastHistGap;int[] fields=new int[Sample.titles.length];int n,count,hero;final RectF gaugeRect=new RectF();
 final boolean[] alarms=new boolean[3];final long[] alarmAt=new long[3];
  float scale,w,h,alpha;boolean mini,proc,thread;String process="",threads="";
  Hud(FloatMeter s){
   super(s);svc=s;prefs=s.prefs;setContentDescription("帧迹监测面板");ChartMotion.register(this);
   tap=new GestureDetector(s,new GestureDetector.SimpleOnGestureListener(){
    @Override public boolean onDown(MotionEvent e){return true;}
    @Override public boolean onSingleTapConfirmed(MotionEvent e){
     if(svc.root==Hud.this&&!move&&!longFired){prefs.edit().putBoolean("compact",!mini).apply();configure();svc.fit();}
     return true;
    }
    @Override public boolean onDoubleTap(MotionEvent e){if(svc.root==Hud.this)post(svc::closeHud);return true;}
   });
   configure();
  }
 void configure(){
  long mask=prefs.getLong("fields",Sample.DEFAULT);n=0;for(int j=0;j<fields.length;j++)if((mask&(1L<<j))!=0)fields[n++]=j;
  if(n==0)fields[n++]=0;
  int lead=prefs.getInt("primary",0);for(int k=0;k<n;k++)if(fields[k]==lead){System.arraycopy(fields,0,fields,1,k);fields[0]=lead;break;}hero=fields[0];mini=prefs.getBoolean("compact",true);proc=prefs.getBoolean("process",false);thread=prefs.getBoolean("thread",false);
  alpha=prefs.getInt("opacity",75)/100f;
  w=mini?199:272;
  h=mini?87:88+((n-1+1)/2)*33+(proc?85:0)+(thread?85:0)+10;
  Rect bounds=svc.wm.getMaximumWindowMetrics().getBounds();
  scale=Math.min(getResources().getDisplayMetrics().density*prefs.getInt("scale",100)/100f,Math.min((bounds.width()-12)/w,(bounds.height()-svc.dp(60))/h));
  int newW=(int)Math.ceil(w*scale),newH=(int)Math.ceil(h*scale);
  if(svc.lp.width>0&&svc.lp.x+svc.lp.width/2>bounds.width()/2)svc.lp.x=svc.lp.x+svc.lp.width-newW;
  svc.lp.width=newW;svc.lp.height=newH;
  invalidate();
 }
  float cpuFreq(float[] v){
   float max=Float.NaN;for(int i=15;i<=22;i++)if(Float.isFinite(v[i]))max=Float.isFinite(max)?Math.max(max,v[i]):v[i];
   return max;
  }
  int tempTint(float t,float low,float high){
   if(!Float.isFinite(t))return mint;
   float k=Math.max(0f,Math.min(1f,(t-low)/(high-low)));
   return Color.rgb(Math.round(Color.red(mint)+(Color.red(warm)-Color.red(mint))*k),
    Math.round(Color.green(mint)+(Color.green(warm)-Color.green(mint))*k),
    Math.round(Color.blue(mint)+(Color.blue(warm)-Color.blue(mint))*k));
  }
  void drawCenter(Canvas c,String s,float x,float y,float size,int color){
   p.setTextSize(size);p.setTextAlign(Paint.Align.CENTER);p.setTypeface(Typeface.create("sans-serif-medium",0));float baseline=y-(p.ascent()+p.descent())/2;
   p.setStyle(Paint.Style.FILL);p.setColor(color);c.drawText(s,x,baseline,p);
  }
  void miniText(Canvas c,String s,float x,float y,float size){
   p.setTextAlign(Paint.Align.CENTER);p.setTypeface(Typeface.DEFAULT_BOLD);p.setTextSize(size);
   if(p.measureText(s)>59)p.setTextSize(59*size/p.measureText(s));
   float baseline=y-(p.ascent()+p.descent())/2;
   p.setStyle(Paint.Style.FILL);p.setColor(Color.WHITE);c.drawText(s,x,baseline,p);
  }
  void ring(Canvas c,int j,String caption,String value,float amount,int color){
   float x=36+63.5f*j;
   p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(7f);p.setStrokeCap(Paint.Cap.ROUND);
   p.setColor(0x22ffffff);c.drawCircle(x,36,22.5f,p);
   if(Float.isFinite(amount)&&amount>0){
    gaugeRect.set(x-22.5f,13.5f,x+22.5f,58.5f);p.setColor(color);c.drawArc(gaugeRect,-90,3.6f*Math.min(100,amount),false,p);
   }
   p.setStrokeCap(Paint.Cap.BUTT);miniText(c,caption,x,36.6f,12);miniText(c,value,x,72.5f,9.3f);
  }
 void push(Sample s){
  long now=android.os.SystemClock.elapsedRealtime();
  for(int k=0;k<3;k++){
   int id=6+k;float temperature=s.v[id];int limit=ThermalAlerts.threshold(prefs,id);
   if(!ThermalAlerts.enabled(prefs,id)||!Float.isFinite(temperature)){alarms[k]=false;continue;}
   if(alarms[k]){
    if(temperature<limit-ThermalAlerts.HYSTERESIS)alarms[k]=false;
   }else if(temperature>=limit){
    alarms[k]=true;
    if(now-alarmAt[k]>=ThermalAlerts.RETRIGGER_MS){
     alarmAt[k]=now;
     ThermalAlerts.appendLog(prefs,id,temperature,limit);
    }
   }
  }
  sample=s;
  if(lastHistWall>0L){long gap=now-lastHistWall;if(gap>0L)lastHistGap=gap>5000L?0L:gap;}
  lastHistWall=now;
  if(count==48){System.arraycopy(hist,1,hist,0,47);System.arraycopy(histStamps,1,histStamps,0,47);count--;}
  hist[count]=s.v[hero];histStamps[count]=now;count++;invalidate();
 }
  void drawText(Canvas c,String str,float x,float y,float size,int color,boolean right){
   p.setTextSize(size);p.setTextAlign(right?Paint.Align.RIGHT:Paint.Align.LEFT);p.setTypeface(Typeface.create("sans-serif-medium",0));float baseline=y-(p.ascent()+p.descent())/2;
   p.setStyle(Paint.Style.FILL);p.setColor(color);c.drawText(str,x,baseline,p);
  }
   final int dim=0xffe3e4e1,white=0xffffffff,mint=0xff05d98d,lime=0xff87cb00,warm=0xffffa078;
  boolean hot(int id){return id>=6&&id<=8&&alarms[id-6];}
  int valueColor(int id,float value,int normal){
   if(id==1||id==2)return SignalColors.loadOnHud(value);
   if(id==8)return SignalColors.batteryTemperatureOnHud(value);
   return hot(id)?warm:normal;
  }
 String alarmLabel(){
  int pick=-1;float worst=0;int total=0;
  for(int k=0;k<3;k++)if(alarms[k]){
   int id=6+k;float excess=sample.v[id]-ThermalAlerts.threshold(prefs,id);total++;
   if(pick<0||excess>worst){pick=k;worst=excess;}
  }
  if(pick<0)return "";
  return "高温 "+ThermalAlerts.shortName(pick+6)+" "+ThermalAlerts.formatTemperature(sample.v[pick+6])+(total>1?" +"+(total-1):"");
 }
 void rank(Canvas c,float y,String label,String data){
  p.setColor(0xffb1b3af);c.drawRect(13,y,w-13,y+1,p);drawText(c,label,14,y+14,11,white,false);
  if(data.isEmpty())drawText(c,"等待有效样本",14,y+36,11,dim,false);
  int j=0;for(String row:data.split("\n")){String[] q=row.split("\t");if(q.length!=2)continue;
   c.save();c.clipRect(12,y+23,w-63,y+84);drawText(c,q[0],14,y+33+17*j,11,white,false);c.restore();drawText(c,q[1],w-14,y+33+17*j,11,dim,true);j++;}
 }
  protected void onDraw(Canvas c){
  c.save();c.scale(scale,scale);
  boolean rec=svc.file!=null;int accent=hot(8)||hot(6)||hot(7)?warm:white;String alarm=alarmLabel();
  int a=(int)(255*alpha);
  if(mini){
    p.setStyle(Paint.Style.FILL);p.setColor(Color.argb(a,38,38,38));c.drawRoundRect(0,0,w,h,6,6,p);
    float f=cpuFreq(sample.v);
    ring(c,0,"CPU",Float.isFinite(f)?Math.round(f)+"MHz":"—",sample.v[1],SignalColors.loadOnHud(sample.v[1]));
    ring(c,1,"GPU","—",sample.v[2],SignalColors.loadOnHud(sample.v[2]));
    ring(c,2,Sample.value(10,sample.v[10])+(sample.v[13]>0?"+":""),Sample.value(8,sample.v[8]),sample.v[10],SignalColors.batteryTemperatureOnHud(sample.v[8]));
   if(rec){p.setColor(0xffff553e);c.drawCircle(w-8,8,3.4f,p);}
    c.restore();return;
  }
  p.setStyle(Paint.Style.FILL);p.setColor(Color.argb(a,38,38,38));c.drawRoundRect(0,0,w,h,6,6,p);
    if(rec){p.setStyle(Paint.Style.FILL);p.setColor(0xffff725d);c.drawCircle(w-63,21,3.5f,p);}
   drawText(c,rec?"长按停止":"长按录制",w-14,21,10,rec?white:dim,true);
   long sec=(android.os.SystemClock.elapsedRealtime()-svc.start)/1000;
   String title=rec?String.format(Locale.US,"REC   %02d:%02d",sec/60,sec%60):"帧迹    /    "+(prefs.getInt("interval",0)==0?"默认":prefs.getInt("interval",0)+" ms");
   if(!alarm.isEmpty())title=alarm;
    drawText(c,title,14,20,12,accent,false);
    drawText(c,Sample.value(hero,sample.v[hero]),13,53,20,valueColor(hero,sample.v[hero],accent),false);drawText(c,Sample.titles[hero],14,75,10,dim,false);
    boolean smooth=ChartMotion.smooth(getContext());
    long targetWall=0L;ChartPlayback.Frame frame=null;
    if(smooth&&count>0){targetWall=android.os.SystemClock.elapsedRealtime()-ChartMotion.delayFor(lastHistGap);frame=ChartPlayback.locate(histStamps,count,targetWall);}
    float max=1;int lastVisible=frame==null?count-1:frame.index;
    for(int i=0;i<=lastVisible;i++)if(Float.isFinite(hist[i]))max=Math.max(max,Math.abs(hist[i]));
    float headValue=Float.NaN;
    if(frame!=null&&frame.fraction>0f&&frame.index+1<count){headValue=ChartPlayback.lerp(hist[frame.index],hist[frame.index+1],frame.fraction);if(Float.isFinite(headValue))max=Math.max(max,Math.abs(headValue));}
    p.setStrokeWidth(1);p.setColor(0xffb1b3af);for(int k=0;k<3;k++)c.drawLine(135,43+17*k,256,43+17*k,p);
    p.setStrokeWidth(1.7f);p.setColor(mint);
    if(frame==null){
     for(int j=1;j<count;j++)if(Float.isFinite(hist[j])&&Float.isFinite(hist[j-1])){float x=255-(count-j-1)*2.5f;c.drawLine(x-2.5f,76-Math.abs(hist[j-1])/max*32,x,76-Math.abs(hist[j])/max*32,p);}
    }else{
     boolean hasPrevious=false;float px=0,py=0;
     for(int j=0;j<=frame.index;j++){
      if(!Float.isFinite(hist[j])){hasPrevious=false;continue;}
      float x=255-(frame.position-j)*2.5f,y=76-Math.abs(hist[j])/max*32;
      if(hasPrevious)c.drawLine(px,py,x,y,p);
      px=x;py=y;hasPrevious=true;
     }
     if(hasPrevious&&Float.isFinite(headValue))c.drawLine(px,py,255,76-Math.abs(headValue)/max*32,p);
    }
   for(int j=1;j<n;j++){int id=fields[j];float x=9+128*((j-1)%2),y=88+33*((j-1)/2);
     p.setColor(0x26ffffff);c.drawRoundRect(x,y,x+125,y+30,7,7,p);drawText(c,Sample.titles[id],x+6,y+15,id>=23&&id<=30?9:10,dim,false);
     drawText(c,Sample.value(id,sample.v[id]),x+119,y+15,11,valueColor(id,sample.v[id],white),true);}
   float y=89+(n/2)*33;
    if(proc){rank(c,y,"进程  /  CPU",sample.process);y+=85;}
    if(thread)rank(c,y,"前台线程  /  CPU",sample.thread);
   c.restore();
   if(!mini&&smooth&&count>=2&&targetWall<histStamps[count-1])postInvalidateOnAnimation();
  }
  float ox,oy;int x,y;boolean move,longFired;Runnable hold;final GestureDetector tap;
  void cancelHold(){if(hold!=null){removeCallbacks(hold);hold=null;}}
  @Override protected void onDetachedFromWindow(){cancelHold();super.onDetachedFromWindow();}
  public boolean onTouchEvent(MotionEvent e){
   tap.onTouchEvent(e);
   if(e.getAction()==0){x=svc.lp.x;y=svc.lp.y;ox=e.getRawX();oy=e.getRawY();move=false;longFired=false;cancelHold();hold=()->{if(!move){longFired=true;performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);svc.record();}};postDelayed(hold,ViewConfiguration.getLongPressTimeout());}
  float dx=e.getRawX()-ox,dy=e.getRawY()-oy;
  if(e.getAction()==2){if(Math.abs(dx)+Math.abs(dy)>svc.dp(5)){if(!move){move=true;cancelHold();}}if(move){svc.lp.x=x+Math.round(dx);svc.lp.y=y+Math.round(dy);svc.fit();}}
  if(e.getAction()==1){
   cancelHold();
   if(move){
    Rect bounds=svc.wm.getMaximumWindowMetrics().getBounds();
    int maxX=Math.max(0,bounds.width()-svc.lp.width),edge=svc.dp(8);
    if(svc.lp.x<svc.dp(28))svc.lp.x=Math.min(edge,maxX);
    else if(maxX-svc.lp.x<svc.dp(28))svc.lp.x=Math.max(0,maxX-edge);
    svc.fit();
    prefs.edit().putInt("fx",svc.lp.x).putInt("fy",svc.lp.y).apply();
   }
  }
  if(e.getAction()==3)cancelHold();
  return true;
 }
}
