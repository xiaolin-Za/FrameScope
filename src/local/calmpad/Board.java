package local.calmpad;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
final class Board extends View{
 final Main a;
 final Handler schedule=new Handler(Looper.getMainLooper());
 final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);Canvas c;
 int base=0xff0a0b0c,track=0xff1d1e20,blue=0xff1c538d,text=0xffdadbdd,muted=0xffa3a5aa,dim=0xff84878c;
 int[][] f=new int[8][3];
 long[] prev=new long[9],rest=new long[9];
 float[][] loads=new float[9][10];
 float gpu=-1,ct=-1,gt=-1,btempC=-1;
 long total,free,swap,sfree,cached,rawFree,when,gpuAt;
 Map<Integer,Double> times=new HashMap<>();
 String[] names=new String[5];double[] pct=new double[5];
  String batt="—",power="—",btemp="—",uptime="";
 String renderer="GPU",driver="";
 boolean running;float sx,sy;
  Board(Main context){super(context);a=context;setClickable(true);setContentDescription("设备概览，点内存管理应用，点处理器查看进程");ChartMotion.register(this);
  new Thread(()->{
   android.opengl.EGLDisplay display=android.opengl.EGL14.eglGetDisplay(android.opengl.EGL14.EGL_DEFAULT_DISPLAY);
   try{
    android.opengl.EGL14.eglInitialize(display,new int[2],0,new int[2],0);
    android.opengl.EGLConfig[] config=new android.opengl.EGLConfig[1];
    android.opengl.EGL14.eglChooseConfig(display,new int[]{12339,1,12352,4,12344},0,config,0,1,new int[1],0);
    android.opengl.EGLContext ctx=android.opengl.EGL14.eglCreateContext(display,config[0],android.opengl.EGL14.EGL_NO_CONTEXT,new int[]{12440,2,12344},0);
    android.opengl.EGLSurface surf=android.opengl.EGL14.eglCreatePbufferSurface(display,config[0],new int[]{12375,1,12374,1,12344},0);
    if(android.opengl.EGL14.eglMakeCurrent(display,surf,surf,ctx)){
     String model=android.opengl.GLES20.glGetString(7937),v=android.opengl.GLES20.glGetString(7938);
     post(()->{renderer=model==null?"GPU":model;driver=v==null?"":v;sampleDirty=true;invalidate();});
    }
    android.opengl.EGL14.eglMakeCurrent(display,android.opengl.EGL14.EGL_NO_SURFACE,android.opengl.EGL14.EGL_NO_SURFACE,android.opengl.EGL14.EGL_NO_CONTEXT);
    android.opengl.EGL14.eglDestroySurface(display,surf);android.opengl.EGL14.eglDestroyContext(display,ctx);
   }catch(Exception ignored){}finally{android.opengl.EGL14.eglTerminate(display);}
  }).start();
 }
 void update(){
  if(!a.live||a.page!=0)return;
  // In portrait this Board provides data to PhoneOverview without being
  // attached to a window. View.postDelayed on an unattached View never runs;
  // schedule on the main looper so sampling continues in both layouts.
  schedule.removeCallbacks(job);schedule.postDelayed(job,Sample.interval(a.pref,1500));
   storage=fmt("可用存储  %.1f GB",new android.os.StatFs(a.getFilesDir().getPath()).getAvailableBytes()/1073741824.);
   BatteryGauge.Reading battery=BatteryGauge.read(a);
   batt=battery.percent>=0?String.format(Locale.US,"%.0f%%   %.2f V",battery.percent,battery.voltageV):"—";
   btempC=battery.temperatureC;
   btemp=btempC>=0?fmt("%.1f°C",btempC):"—";
   String discharge=Double.isFinite(battery.dischargeW)
      ?(battery.dischargeW<BatteryGauge.POWER_EPSILON_W?"<0.01 W":fmt("%.2f W",battery.dischargeW)):"—";
   String charge=Double.isFinite(battery.chargeW)
      ?(battery.chargeW<BatteryGauge.POWER_EPSILON_W?"<0.01 W":fmt("%.2f W",battery.chargeW)):"—";
   power="放电 "+discharge+"   ·   充电 "+charge;
  long sec=SystemClock.elapsedRealtime()/1000;uptime=String.format(Locale.US,"%02d:%02d:%02d",sec/3600,sec/60%60,sec%60);
  IBridge remote=a.api;if(remote==null||running){sampleDirty=true;invalidate();return;}running=true;
  a.worker.execute(()->{try{
   String sample=remote.call(13,"",0);
   String[] parts=sample.split("===\n",2);
   if(parts.length!=2)throw new IllegalStateException("No sample");
   String[] nextNames=new String[5];double[] nextPct=new double[5];
   rankProcesses(parts[1],nextNames,nextPct);
   a.runOnUiThread(()->{
    try{parse(parts[0]);names=nextNames;pct=nextPct;}finally{running=false;sampleDirty=true;invalidate();}
   });
  }catch(Exception ignored){a.runOnUiThread(()->running=false);}});
 }
 Runnable job=()->update();
 void parse(String s){
  ct=gt=-1;if(SystemClock.elapsedRealtime()-gpuAt>6000)gpu=-1;
  for(String row:s.split("\n")){
   String[] q=row.trim().split("\\s+");
   try{
    if(q[0].startsWith("cpu")){
     int n=q[0].length()==3?0:Integer.parseInt(q[0].substring(3))+1;
     long sum=0;for(int j=1;j<=8;j++)sum+=Long.parseLong(q[j]);
     long idle=Long.parseLong(q[4])+Long.parseLong(q[5]);
     if(prev[n]>0&&sum>prev[n]){float[] h=loads[n];System.arraycopy(h,1,h,0,9);h[9]=Math.max(0,1-(idle-rest[n])*1f/(sum-prev[n]));}
     if(n==0&&prev[n]>0&&sum>prev[n]){
      addHistory(loads[0][9]);
     }
     prev[n]=sum;rest[n]=idle;
    }else if(q[0].equals("freq")){for(int t=0;t<3;t++)f[Integer.parseInt(q[1])][t]=Math.round(Float.parseFloat(q[t+2])/1000);}
    else if(q[0].equals("thermal")){if(q[1].equals("0"))ct=Math.max(ct,Float.parseFloat(q[2]));else gt=Math.max(gt,Float.parseFloat(q[2]));}
    else if(q[0].equals("gpu")){float t=Float.parseFloat(q[2]);if(t>0){gpu=Math.min(1,Float.parseFloat(q[1])/t);gpuAt=SystemClock.elapsedRealtime();}}
    else{long v=Long.parseLong(q[1]);switch(q[0]){
     case "MemTotal:":total=v;break;case "MemAvailable:":free=v;break;case "MemFree:":rawFree=v;break;case "SwapTotal:":swap=v;break;case "SwapFree:":sfree=v;break;case "SwapCached:":cached=v;break;
    }}
   }catch(Exception ignored){}
  }
 }
 // Keep the ~900-row process snapshot off the UI thread. The single worker owns
 // 'times' and 'when'; only completed rankings are handed to the view.
 void rankProcesses(String rows,String[] names,double[] pct){
  long now=SystemClock.elapsedRealtime();Map<Integer,Double> curr=new HashMap<>();
  for(String r:rows.split("\n")){
   try{
    String[] q=r.trim().split("\\s+",3);if(q.length!=3)continue;
    int pid=Integer.parseInt(q[0]);double seconds=0;
    for(String v:q[1].split(":"))seconds=seconds*60+Double.parseDouble(v);
    curr.put(pid,seconds);Double old=times.get(pid);if(old==null||now<=when)continue;
    double rate=(seconds-old)*100000/(now-when);if(rate>801||rate<=0)continue;
    for(int k=0;k<5;k++)if(rate>pct[k]){for(int x=4;x>k;x--){names[x]=names[x-1];pct[x]=pct[x-1];}names[k]=q[2];pct[k]=rate;break;}
   }catch(Exception ignored){}
  }
  times=curr;when=now;
 }
 String fmt(String fmt,double v){return String.format(Locale.US,fmt,v);}
 void box(float x,float y,float r,float b,float rad,int color){p.setStyle(Paint.Style.FILL);p.setColor(color);c.drawRoundRect(x,y,r,b,rad,rad,p);}
 void t(String s,float x,float y,float sz,int color,boolean bold,Paint.Align align){
  p.setStyle(Paint.Style.FILL);p.setColor(color);p.setTypeface(bold?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);p.setTextSize(sz);p.setTextAlign(align);
  c.drawText(s,x,y-(p.ascent()+p.descent())/2,p);
 }
 void l(String s,float x,float y,float sz,int color){t(s,x,y,sz,color,false,Paint.Align.LEFT);}
 void mid(String s,float x,float y,float sz,int color,boolean bold){t(s,x,y,sz,color,bold,Paint.Align.CENTER);}

 String percent(float n){return n<0?"—":Math.round(n*100)+"%";}
 final int ink=AppTheme.tone(0xff1d3534,0xffe9f6f2),sub=AppTheme.tone(0xff58706c,0xffacbfb9),green=AppTheme.tone(0xff00776b,0xff8debcc),coral=AppTheme.tone(0xffb64b2d,0xffffc09b),sea=0xffa8f2ce,snow=AppTheme.tone(0xfffdfefb,0xff1b2827);
 void strong(String s,float x,float y,float sz,int color){t(s,x,y,sz,color,true,Paint.Align.LEFT);}
 void right(String s,float x,float y,float sz,int color){t(s,x,y,sz,color,false,Paint.Align.RIGHT);}
 void meter(float x,float y,float width,float ratio,int col){
  box(x,y,x+width,y+9,5,AppTheme.tone(0xffe5eae5,0xff243834));
  if(ratio>0)box(x,y,x+width*Math.min(1,ratio),y+9,5,col);
 }
 float[] history=new float[40];int filled;
 final long[] historyStamps=new long[40];long lastHistoryWall,lastHistoryGap;
 void addHistory(float value){
  long now=SystemClock.elapsedRealtime();
  if(lastHistoryWall>0L){long gap=now-lastHistoryWall;if(gap>0L)lastHistoryGap=gap>5000L?0L:gap;}
  lastHistoryWall=now;
  if(filled>=history.length){System.arraycopy(history,1,history,0,history.length-1);System.arraycopy(historyStamps,1,historyStamps,0,historyStamps.length-1);filled=history.length-1;}
  history[filled]=value;historyStamps[filled]=now;filled++;
 }
 final Path tracePath=new Path();
 final LinearGradient areaInk=new LinearGradient(0,54,0,158,0x809feece,0x109feece,Shader.TileMode.CLAMP);
 final LinearGradient forest=new LinearGradient(8,6,712,350,new int[]{0xff15564b,0xff0d403c,0xff092e31},null,Shader.TileMode.CLAMP);
 final LinearGradient clay=new LinearGradient(765,257,1187,443,AppTheme.tone(0xffffefe2,0xff442f26),AppTheme.tone(0xffffdfce,0xff442f26),Shader.TileMode.CLAMP);
 String storage="—";
 void trend(){
  for(int j=0;j<4;j++){float y=58+j*32;box(247,y,716,y+1,0,0x24ffffff);}
  if(filled==0){mid("正在采集负载…",482,104,14,0xffb1d7ce,false);return;}
  boolean smooth=ChartMotion.smooth(a);
  long targetWall=0L;ChartPlayback.Frame frame=null;
  if(smooth){targetWall=SystemClock.elapsedRealtime()-ChartMotion.delayFor(lastHistoryGap);frame=ChartPlayback.locate(historyStamps,filled,targetWall);}
  Path path=tracePath;path.rewind();float x=0,y=0,x0=0;
  int last=frame==null?filled-1:frame.index;
  for(int j=0;j<=last;j++){
   float xx=frame==null?716-(filled-j-1)*12:716-(frame.position-j)*12,yy=154-history[j]*96;
   if(j==0){path.moveTo(xx,yy);x0=xx;}else path.cubicTo(x+6,y,xx-6,yy,xx,yy);
   x=xx;y=yy;
  }
  if(frame!=null&&frame.fraction>0f&&frame.index+1<filled){
   float value=ChartPlayback.lerp(history[frame.index],history[frame.index+1],frame.fraction);
   if(Float.isFinite(value)){
    float headX=716,headY=154-value*96,control=Math.max(0f,(headX-x)*.5f);
    path.cubicTo(x+control,y,headX-control,headY,headX,headY);x=headX;y=headY;
   }
  }
  p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2.8f);p.setColor(sea);c.drawPath(path,p);
  path.lineTo(716,155);path.lineTo(x0,155);path.close();p.setStyle(Paint.Style.FILL);
  p.setShader(areaInk);c.drawPath(path,p);p.setShader(null);
  p.setColor(0x448fffc4);c.drawCircle(x,y,9,p);p.setColor(sea);c.drawCircle(x,y,4,p);
  if(smooth&&filled>=2&&targetWall<historyStamps[filled-1])postInvalidateOnAnimation();
 }
 void cpu(){
  p.setShader(forest);box(8,6,748,373,26,-1);p.setShader(null);
  strong("处理器负载",36,39,18,-1);l(Build.SOC_MODEL+"   /   6 + 2 核",36,66,14,0xffafd3c8);
  strong(filled>0?percent(loads[0][9]):"—",33,114,52,SignalColors.loadOnDark(filled>0?loads[0][9]*100f:-1));
  l(ct>=0?fmt("核心最高温度   %.1f°C",ct):"正在读取温度",36,158,14,sea);
  l("CPU  使用率",247,35,14,0xffc3e0d9);right("最近 40 次采样",716,35,13,0xffb0cdc6);
  box(36,181,718,182,0,0x2fffffff);
  for(int j=0;j<8;j++){
   float x=36+174*(j%4),y=210+81*(j/4);float v=filled>0?loads[j+1][9]:Float.NaN;
   int color=SignalColors.loadOnDark(v*100f);
   l("核心 "+j,x,y,13,0xffc8dfd9);right(filled>0?percent(v):"—",x+144,y,14,color);
   box(x,y+14,x+144,y+19,3,0x26ffffff);
   if(v>0)box(x,y+14,x+144*v,y+19,3,color);
   strong(f[j][0]>0?f[j][0]+" MHz":"—",x,y+39,17,-1);
  }
 }
 void proc(){
  box(8,389,748,696,25,snow);strong("CPU 占用排行",36,425,20,ink);right("全部进程  ›",718,425,15,green);
  if(names[0]==null)l("等待第二次采样…",36,485,15,sub);
  for(int j=0;j<5;j++)if(names[j]!=null){
   int y=474+j*45;String name=names[j];
   if(j>0)box(36,y-23,718,y-22,0,AppTheme.tone(0xffe8ede9,0xff243834));
   mid("0"+(j+1),49,y,14,j==0?coral:sub,true);
   p.setTypeface(Typeface.DEFAULT);p.setTextSize(15);
   while(p.measureText(name)>340&&name.length()>4)name=name.substring(0,name.length()-2)+"…";
   l(name,80,y,15,ink);
   meter(447,y-4,171,(float)(pct[j]/Math.max(10,pct[0])),j==0?0xffe57751:0xff66b4a0);
   right(fmt("%.1f%%",pct[j]),717,y,16,ink);
  }
 }
 void memoryPanel(){
  box(765,6,1187,241,25,snow);strong("可用内存",791,39,19,ink);right("管理应用  ›",1160,39,15,green);
  strong(total>0?fmt("%.2f GB",free/1048576.):"—",789,88,36,ink);
  right(fmt("共 %.2f GB",total/1048576.),1160,91,14,sub);
  float used=total>0?1-free*1f/total:0;float sw=swap>0?1-sfree*1f/swap:0;
  l("物理内存已用",791,131,14,sub);right(percent(used),1160,131,14,ink);
  meter(791,148,369,used,green);l("交换空间已用",791,185,14,sub);
  right(fmt("%.2f",(swap-sfree)/1048576.)+fmt(" / %.1f GB",swap/1048576.),1160,185,14,ink);meter(791,201,369,sw,0xff9998c9);
 }
 void graphics(){
   p.setShader(clay);box(765,257,1187,443,25,-1);p.setShader(null);strong("图形处理器",791,291,19,ink);
  l(renderer,791,321,14,AppTheme.tone(0xff795944,0xffffc09b));
  float load=gpu>=0&&Float.isFinite(gpu)?gpu:Float.NaN;int loadColor=AppTheme.load(load*100f);
  strong(percent(gpu),790,366,32,loadColor);strong(gt<0?"—":fmt("%.1f°C",gt),991,366,32,ink);
  long age=(SystemClock.elapsedRealtime()-gpuAt)/1000;
  l("GPU 负载"+(gpu>=0&&age>1?" · "+age+" 秒前":""),791,397,14,AppTheme.tone(0xff795944,0xffffc09b));l("最高温度",991,397,14,AppTheme.tone(0xff795944,0xffffc09b));
  box(791,416,1161,423,3,0x33a55430);
  if(Float.isFinite(load)&&load>0)box(791,416,791+370*Math.min(1,load),423,3,loadColor);
 }
 void device(){
  box(765,459,1187,696,25,snow);
  strong("电池与设备",791,494,19,ink);right(Math.round(a.getDisplay().getRefreshRate())+" Hz   ·   监测  ›",1160,494,15,green);
   l("电池",791,538,14,sub);
   p.setTypeface(Typeface.DEFAULT);p.setTextSize(15);float tempWidth=p.measureText(btemp);
   right(batt,1160-tempWidth-20,538,15,ink);
   right(btemp,1160,538,15,AppTheme.battery(btempC));
   box(791,558,1160,559,0,AppTheme.tone(0xffe5eee8,0xff243834));box(791,599,1160,600,0,AppTheme.tone(0xffe5eee8,0xff243834));box(791,640,1160,641,0,AppTheme.tone(0xffe5eee8,0xff243834));
   l("充放功率",791,579,14,sub);right(power,1160,579,15,ink);
  l(Build.MODEL+"   ·   Android "+Build.VERSION.RELEASE,791,620,14,sub);right(storage,1160,620,14,ink);
  l("开机时长",791,661,14,sub);right(uptime,1160,661,15,ink);
 }
 boolean tall;
 // Record the static gauge and labels once per sensor update, not 165 times/s.
 final RenderNode cards=new RenderNode("FrameScope overview cards");
 boolean sampleDirty=true,connected;
 int displayHz;
 @Override protected void onDetachedFromWindow(){
  schedule.removeCallbacks(job);cards.discardDisplayList();sampleDirty=true;super.onDetachedFromWindow();
 }
 protected void onDraw(Canvas canvas){
  boolean online=a.api!=null;
  int hz=Math.round(a.getDisplay().getRefreshRate());
  if(canvas.isHardwareAccelerated()){
   int w=getWidth(),h=getHeight();
   if(sampleDirty||online!=connected||displayHz!=hz||!cards.hasDisplayList()||cards.getWidth()!=w||cards.getHeight()!=h){
    cards.setPosition(0,0,w,h);
    Canvas recording=cards.beginRecording(w,h);
    try{drawCards(recording);}finally{cards.endRecording();}
    sampleDirty=false;connected=online;displayHz=hz;
   }
   canvas.drawRenderNode(cards);
  }else drawCards(canvas);
  c=canvas;
  if(online){canvas.save();canvas.scale(sx,sy);trend();canvas.restore();}
 }
 void drawCards(Canvas canvas){
  c=canvas;tall=getWidth()<getHeight();
  sx=getWidth()/(tall?756f:1195f);sy=getHeight()/(tall?1255f:705f);c.save();c.scale(sx,sy);
  cpu();proc();
  if(tall){
   c.save();c.translate(8,712);c.scale(.86f,1.26f);c.translate(-765,-6);memoryPanel();c.restore();
   c.save();c.translate(386,712);c.scale(.86f,1.32f);c.translate(-765,-257);graphics();c.restore();
   c.save();c.translate(8,1022);c.scale(1.75f,.93f);c.translate(-765,-459);device();c.restore();
  }else{memoryPanel();graphics();device();}
  if(a.api==null){box(8,6,748,373,26,0xff103e3b);mid(Main.rootStarting||Main.rootBackend.isActive()?"连接内置 Root 查看实时数据":"连接内置 Root 或 Shizuku 查看实时数据",378,160,26,sea,true);mid(a.status.getText().toString()+"  ›",378,214,18,-1,false);}
  c.restore();
 }
 float x0,y0;
 public boolean onTouchEvent(MotionEvent e){
  if(e.getAction()==0){x0=e.getX();y0=e.getY();}
  if(e.getAction()==1&&Math.hypot(e.getX()-x0,e.getY()-y0)<a.d(12))performClick();return true;
 }
 public boolean performClick(){
  super.performClick();float x=x0/sx,y=y0/sy;
  if(a.api==null){a.connect(true);return true;}
  if(tall?y<705:x<758){a.go(2);}
  else if(tall?y>1015:y>451)a.go(5);
  else if(tall?x<378:y<250)a.go(1);
   return true;
 }
}
