package local.calmpad;
import android.content.*;
import android.graphics.*;
import android.view.*;
import java.util.*;
public class Hud extends View{
  FloatMeter svc;SharedPreferences prefs;Paint p=new Paint(1);Sample sample=new Sample();float[] hist=new float[48];int[] fields=new int[Sample.titles.length];int n,count,hero;final RectF gaugeRect=new RectF();
 final boolean[] alarms=new boolean[3];final long[] alarmAt=new long[3];
  float scale,w,h,alpha;boolean mini,proc,thread;String process="",threads="";
  Hud(FloatMeter s){
   super(s);svc=s;prefs=s.prefs;setContentDescription("帧迹监测面板");
   tap=new GestureDetector(s,new GestureDetector.SimpleOnGestureListener(){
    @Override public boolean onDown(MotionEvent e){return true;}
    @Override public boolean onSingleTapConfirmed(MotionEvent e){
     if(svc.root==Hud.this&&!move&&!longFired){prefs.edit().putBoolean("compact",!mini).apply();configure();svc.fit();}
     return true;
    }
    @Override public boolean onDoubleTap(MotionEvent e){if(svc.root==Hud.this)svc.stopSelf();return true;}
   });
   configure();
  }
 void configure(){
  long mask=prefs.getLong("fields",Sample.DEFAULT);n=0;for(int j=0;j<fields.length;j++)if((mask&(1L<<j))!=0)fields[n++]=j;
  if(n==0)fields[n++]=0;
  int lead=prefs.getInt("primary",0);for(int k=0;k<n;k++)if(fields[k]==lead){System.arraycopy(fields,0,fields,1,k);fields[0]=lead;break;}hero=fields[0];mini=prefs.getBoolean("compact",false);proc=prefs.getBoolean("process",false);thread=prefs.getBoolean("thread",false);
  alpha=prefs.getInt("opacity",75)/100f;
  w=mini?278:272;
  h=mini?72:88+((n-1+1)/2)*33+(proc?85:0)+(thread?85:0)+10;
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
   p.setStyle(Paint.Style.STROKE);p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeWidth(Math.min(2.2f,Math.max(1f,size*0.09f)));p.setColor(0xff081019);c.drawText(s,x,baseline,p);
   p.setStyle(Paint.Style.FILL);p.setColor(color);c.drawText(s,x,baseline,p);
  }
  void gauge(Canvas c,float cx,String label,String value,String sub,float load,int tint,int valueColor,int subColor){
   float r=25.5f;gaugeRect.set(cx-r,36-r,cx+r,36+r);
   p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3.8f);p.setStrokeCap(Paint.Cap.ROUND);
   p.setColor(0xff596c80);c.drawArc(gaugeRect,0,360,false,p);
   float k=Float.isFinite(load)?Math.max(0f,Math.min(100f,load)):0f;
   if(k>0){p.setColor(tint);c.drawArc(gaugeRect,-90,k*3.6f,false,p);}
   p.setStrokeCap(Paint.Cap.BUTT);
   drawCenter(c,label,cx,23,8.2f,dim);
   drawCenter(c,value,cx,36.5f,15.5f,valueColor);
   if(sub!=null)drawCenter(c,sub,cx,48.5f,8.4f,subColor);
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
  sample=s;if(count==48){System.arraycopy(hist,1,hist,0,47);count--;}hist[count++]=s.v[hero];invalidate();
 }
 void drawText(Canvas c,String str,float x,float y,float size,int color,boolean right){
  p.setTextSize(size);p.setTextAlign(right?Paint.Align.RIGHT:Paint.Align.LEFT);p.setTypeface(Typeface.create("sans-serif-medium",0));float baseline=y-(p.ascent()+p.descent())/2;
  p.setStyle(Paint.Style.STROKE);p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeWidth(Math.min(2.2f,Math.max(1f,size*0.09f)));p.setColor(0xff081019);c.drawText(str,x,baseline,p);
  p.setStyle(Paint.Style.FILL);p.setColor(color);c.drawText(str,x,baseline,p);
 }
  final int dim=0xffb6c3d1,white=0xfff7fafc,mint=0xff7df2b1,warm=0xffff9d72;
 boolean hot(int id){return id>=6&&id<=8&&alarms[id-6];}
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
  p.setColor(0xff4d6074);c.drawRect(13,y,w-13,y+1,p);drawText(c,label,14,y+14,11,mint,false);
  if(data.isEmpty())drawText(c,"等待有效样本",14,y+36,11,dim,false);
  int j=0;for(String row:data.split("\n")){String[] q=row.split("\t");if(q.length!=2)continue;
   c.save();c.clipRect(12,y+23,w-63,y+84);drawText(c,q[0],14,y+33+17*j,11,white,false);c.restore();drawText(c,q[1],w-14,y+33+17*j,11,dim,true);j++;}
 }
 protected void onDraw(Canvas c){
  c.save();c.scale(scale,scale);
  boolean rec=svc.file!=null;int accent=hot(8)||hot(6)||hot(7)?warm:mint;String alarm=alarmLabel();
  int a=(int)(255*alpha);
  p.setStyle(Paint.Style.FILL);
   p.setShader(new LinearGradient(0,0,w,h,
    new int[]{Color.argb(a,61,72,86),Color.argb(a,24,31,41)},null,Shader.TileMode.CLAMP));
   c.drawRoundRect(0,0,w,h,mini?24:17,mini?24:17,p);
  p.setShader(null);
  p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);
  p.setColor(accent==warm?0xffffb18a:0xff667b8f);
   c.drawRoundRect(1,1,w-1,h-1,mini?24:17,mini?24:17,p);
   if(mini){
    float freq=cpuFreq(sample.v);
    boolean freqOk=Float.isFinite(freq)&&freq>0;
    gauge(c,37,"CPU",freqOk?String.format(Locale.US,"%.2f",freq/1000):"—",freqOk?"GHz":null,
     sample.v[1],tempTint(sample.v[6],45f,85f),hot(6)?warm:white,hot(6)?warm:dim);
    gauge(c,97,"GPU",Sample.value(2,sample.v[2]),Sample.value(7,sample.v[7]),
     sample.v[2],tempTint(sample.v[7],45f,85f),hot(7)?warm:white,hot(7)?warm:dim);
    gauge(c,157,"BAT",Sample.value(10,sample.v[10]),Sample.value(8,sample.v[8]),
     sample.v[10],tempTint(sample.v[8],30f,50f),hot(8)?warm:white,hot(8)?warm:dim);
    drawText(c,"功耗",190,27,12,dim,false);
    float watts=Float.isFinite(sample.v[9])?Math.abs(sample.v[9]):Float.NaN;
    drawText(c,Float.isFinite(watts)?(watts<0.005f?"<0.01 W":String.format(Locale.US,"%.2f W",watts)):"—",
     190,49,20,accent,false);
    if(rec){p.setStyle(Paint.Style.FILL);p.setColor(0xffff725d);c.drawCircle(w-20,18,4.2f,p);}
   c.restore();return;
  }else{
   if(rec){p.setStyle(Paint.Style.FILL);p.setColor(0xffff725d);c.drawCircle(w-63,21,3.5f,p);}
   drawText(c,rec?"长按停止":"长按录制",w-14,21,10,rec?0xffffb49a:dim,true);
   long sec=(android.os.SystemClock.elapsedRealtime()-svc.start)/1000;
   String title=rec?String.format(Locale.US,"REC   %02d:%02d",sec/60,sec%60):"帧迹    /    "+(prefs.getInt("interval",0)==0?"默认":prefs.getInt("interval",0)+" ms");
   if(!alarm.isEmpty())title=alarm;
    drawText(c,title,14,20,12,rec?0xffffb49a:accent,false);
   drawText(c,Sample.value(hero,sample.v[hero]),13,53,20,accent,false);drawText(c,Sample.titles[hero],14,75,10,dim,false);
   float max=1;for(int i=0;i<count;i++)if(Float.isFinite(hist[i]))max=Math.max(max,Math.abs(hist[i]));
   p.setStrokeWidth(1);p.setColor(0xff4d6074);for(int k=0;k<3;k++)c.drawLine(135,43+17*k,256,43+17*k,p);
   p.setStrokeWidth(1.7f);p.setColor(accent);
   for(int j=1;j<count;j++)if(Float.isFinite(hist[j])&&Float.isFinite(hist[j-1])){float x=255-(count-j-1)*2.5f;c.drawLine(x-2.5f,76-Math.abs(hist[j-1])/max*32,x,76-Math.abs(hist[j])/max*32,p);}
   for(int j=1;j<n;j++){int id=fields[j];float x=9+128*((j-1)%2),y=88+33*((j-1)/2);
    p.setColor(0x13ffffff);c.drawRoundRect(x,y,x+125,y+30,7,7,p);drawText(c,Sample.titles[id],x+6,y+15,id>=23&&id<=30?9:10,dim,false);
    drawText(c,Sample.value(id,sample.v[id]),x+119,y+15,11,hot(id)?warm:white,true);}
   float y=89+(n/2)*33;
   if(proc){rank(c,y,"进程  /  CPU",sample.process);y+=85;}
   if(thread)rank(c,y,"前台线程  /  CPU",sample.thread);
  }
  c.restore();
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
