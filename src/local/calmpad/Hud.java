package local.calmpad;
import android.content.*;
import android.graphics.*;
import android.view.*;
import java.util.*;
public class Hud extends View{
 FloatMeter svc;SharedPreferences prefs;Paint p=new Paint(1);Sample sample=new Sample();float[] hist=new float[48];int[] fields=new int[Sample.titles.length];int n,count,hero;
 final boolean[] alarms=new boolean[3];final long[] alarmAt=new long[3];
 float scale,w,h,alpha;boolean mini,proc,thread;String process="",threads="";
 Hud(FloatMeter s){super(s);svc=s;prefs=s.prefs;setContentDescription("帧迹监测面板");configure();}
 void configure(){
  long mask=prefs.getLong("fields",Sample.DEFAULT);n=0;for(int j=0;j<fields.length;j++)if((mask&(1L<<j))!=0)fields[n++]=j;
  if(n==0)fields[n++]=0;
  int lead=prefs.getInt("primary",0);for(int k=0;k<n;k++)if(fields[k]==lead){System.arraycopy(fields,0,fields,1,k);fields[0]=lead;break;}hero=fields[0];mini=prefs.getBoolean("compact",false);proc=prefs.getBoolean("process",false);thread=prefs.getBoolean("thread",false);
  alpha=prefs.getInt("opacity",90)/100f;
  w=mini?Math.min(430,122+Math.min(n,3)*86):272;
  h=mini?42:88+((n-1+1)/2)*33+(proc?85:0)+(thread?85:0)+10;
  Rect bounds=svc.wm.getMaximumWindowMetrics().getBounds();
  scale=Math.min(getResources().getDisplayMetrics().density*prefs.getInt("scale",100)/100f,Math.min((bounds.width()-12)/w,(bounds.height()-svc.dp(60))/h));
  svc.lp.width=(int)Math.ceil(w*scale);svc.lp.height=(int)Math.ceil(h*scale);
  invalidate();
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
  p.setStyle(Paint.Style.FILL);p.setColor(color);p.setTextSize(size);p.setTextAlign(right?Paint.Align.RIGHT:Paint.Align.LEFT);p.setTypeface(Typeface.create("sans-serif-medium",0));c.drawText(str,x,y-(p.ascent()+p.descent())/2,p);
 }
 final int dim=0xffafc8c6,white=0xfff6fcf7,mint=0xff7df6c6,warm=0xffffa276;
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
  p.setColor(0x35ffffff);c.drawRect(13,y,w-13,y+1,p);drawText(c,label,14,y+14,11,mint,false);
  if(data.isEmpty())drawText(c,"等待有效样本",14,y+36,11,dim,false);
  int j=0;for(String row:data.split("\n")){String[] q=row.split("\t");if(q.length!=2)continue;
   c.save();c.clipRect(12,y+23,w-63,y+84);drawText(c,q[0],14,y+33+17*j,11,white,false);c.restore();drawText(c,q[1],w-14,y+33+17*j,11,dim,true);j++;}
 }
 protected void onDraw(Canvas c){
  c.save();c.scale(scale,scale);
  p.setStyle(Paint.Style.FILL);p.setColor(Color.argb((int)(255*alpha),12,35,37));c.drawRoundRect(0,0,w,h,mini?20:17,mini?20:17,p);
  p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);p.setColor(0x509eeed3);c.drawRoundRect(1,1,w-1,h-1,mini?20:17,mini?20:17,p);
  boolean rec=svc.file!=null;int accent=hot(8)||hot(6)||hot(7)?warm:mint;String alarm=alarmLabel();
  p.setStyle(Paint.Style.FILL);p.setColor(rec?0xffff725d:accent);c.drawCircle(w-86,21,rec?4:5,p);
  drawText(c,rec?"停止":"录制",w-76,21,12,rec?warm:white,false);drawText(c,"×",w-27,20,20,dim,false);
  if(mini){
   for(int j=0;j<Math.min(n,3);j++){int id=fields[j];drawText(c,Sample.titles[id],14+j*86,11,9,dim,false);drawText(c,Sample.value(id,sample.v[id]),14+j*86,28,13,hot(id)?warm:mint,false);}
  }else{
   long sec=(android.os.SystemClock.elapsedRealtime()-svc.start)/1000;
   String title=rec?String.format(Locale.US,"REC   %02d:%02d",sec/60,sec%60):"帧迹    /    "+(prefs.getInt("interval",0)==0?"默认":prefs.getInt("interval",0)+" ms");
   if(!alarm.isEmpty())title=alarm;
   drawText(c,title,14,20,12,accent,false);
   drawText(c,Sample.value(hero,sample.v[hero]),13,53,20,accent,false);drawText(c,Sample.titles[hero],14,75,10,dim,false);
   float max=1;for(int i=0;i<count;i++)if(Float.isFinite(hist[i]))max=Math.max(max,Math.abs(hist[i]));
   p.setStrokeWidth(1);p.setColor(0x33ffffff);for(int k=0;k<3;k++)c.drawLine(135,43+17*k,256,43+17*k,p);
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
 float ox,oy;int x,y;boolean move;
 public boolean onTouchEvent(MotionEvent e){
  if(e.getAction()==0){x=svc.lp.x;y=svc.lp.y;ox=e.getRawX();oy=e.getRawY();move=false;}
  float dx=e.getRawX()-ox,dy=e.getRawY()-oy;
  if(e.getAction()==2){if(Math.abs(dx)+Math.abs(dy)>svc.dp(5))move=true;if(move){svc.lp.x=x+Math.round(dx);svc.lp.y=y+Math.round(dy);svc.fit();}}
  if(e.getAction()==1){
   if(move)prefs.edit().putInt("fx",svc.lp.x).putInt("fy",svc.lp.y).apply();
   else if(e.getY()/scale<40&&e.getX()/scale>w-40)svc.stopSelf();
   else if(e.getY()/scale<40&&e.getX()/scale>w-100)svc.record();
   else{prefs.edit().putBoolean("compact",!mini).apply();configure();svc.fit();}
  }return true;
 }
}
