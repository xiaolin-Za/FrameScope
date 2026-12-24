package local.calmpad;
import android.app.*;
import android.content.*;
import android.os.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;
public class FloatMeter extends Service {
 static volatile boolean active;
 static volatile IBridge remote;
 WindowManager wm; WindowManager.LayoutParams lp;
 Hud root;FpsHud fpsRoot;WindowManager.LayoutParams fpsLp;static FloatMeter instance;Sample.Reader reader;java.io.File file;long start;java.io.BufferedWriter writer;int samples;
 Handler timer=new Handler(Looper.getMainLooper());
 ExecutorService pool=Executors.newSingleThreadExecutor();
 SharedPreferences prefs;
  long sum,idle;int round;boolean tiny,closed,hudShown;String heat="—",recApp="";
 int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 public IBinder onBind(Intent i){return null;}
 TextView label(String s,int size,int color){
  TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(size);t.setGravity(Gravity.CENTER_VERTICAL);t.setTypeface(Typeface.create("sans-serif-medium",0));return t;
 }
 public int onStartCommand(Intent i,int flags,int id){
  if(i==null||"stop".equals(i.getAction())){stopSelf();return START_NOT_STICKY;}
  if(root!=null){if("record".equals(i.getAction()))record();return START_NOT_STICKY;}
  try{
   NotificationManager nm=getSystemService(NotificationManager.class);
   nm.createNotificationChannel(new NotificationChannel("live","悬浮监测",NotificationManager.IMPORTANCE_LOW));
   PendingIntent end=PendingIntent.getService(this,1,new Intent(this,FloatMeter.class).setAction("stop"),PendingIntent.FLAG_IMMUTABLE);
   PendingIntent open=PendingIntent.getActivity(this,2,new Intent(this,Main.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_IMMUTABLE);
   startForeground(82,new Notification.Builder(this,"live").setSmallIcon(getApplicationInfo().icon).setContentTitle("帧迹 · 正在监测").setContentText("长按悬浮条或单击帧率椭圆录制，双击对应悬浮窗可单独关闭").setContentIntent(open).addAction(new Notification.Action.Builder(null,"停止监测",end).build()).setOngoing(true).build());
   wm=getSystemService(WindowManager.class);prefs=getSharedPreferences("rules",0);
   lp=new WindowManager.LayoutParams(-2,-2,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);
   lp.gravity=Gravity.TOP|Gravity.LEFT;lp.x=prefs.getInt("fx",dp(18));lp.y=prefs.getInt("fy",dp(82));lp.setTitle("帧迹 · 实时监测");
   reader=new Sample.Reader(this);root=new Hud(this);instance=this;active=true;syncWindows();
   Main.onHudStateChanged();
   if("record".equals(i.getAction()))record();
   timer.post(loop);
  }catch(Exception e){Toast.makeText(this,"请检查悬浮窗权限",Toast.LENGTH_LONG).show();stopSelf();}
  return START_NOT_STICKY;
 }
 void record(){
  if(file!=null){finishLog();return;}
  try{
   start=SystemClock.elapsedRealtime();samples=0;recApp="";
   file=new java.io.File(getFilesDir(),"run-"+System.currentTimeMillis()+".csv");
   writer=new java.io.BufferedWriter(new java.io.FileWriter(file));writer.write(Sample.columns);writer.newLine();writer.flush();
   root.invalidate();if(fpsRoot!=null)fpsRoot.invalidate();Toast.makeText(this,"开始记录帧率与性能；切换应用会自动保存",Toast.LENGTH_SHORT).show();
  }catch(Exception e){finishLog();Toast.makeText(this,"无法创建记录",Toast.LENGTH_SHORT).show();}
 }
  static String appKey(java.io.File f){return "recapp:"+f.getName();}
  void finishLog(){finishLog("已保存到「记录」");}
  void finishLog(String saved){
  if(writer!=null)try{writer.close();}catch(Exception ignored){}
   if(file!=null){if(samples==0)file.delete();Toast.makeText(this,samples>0?saved:"没有有效样本",Toast.LENGTH_SHORT).show();}
    writer=null;file=null;recApp="";if(root!=null)root.invalidate();if(fpsRoot!=null)fpsRoot.invalidate();
  }
  boolean recordable(String pkg){
   if(pkg==null||pkg.isEmpty()||pkg.equals(getPackageName())||pkg.equals("com.android.systemui"))return false;
   try{
    Intent home=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
    android.content.pm.ResolveInfo ri=getPackageManager().resolveActivity(home,0);
    if(ri!=null&&ri.activityInfo!=null&&pkg.equals(ri.activityInfo.packageName))return false;
   }catch(Exception ignored){}
   return true;
  }
  void fit(){
  if(root==null||!root.isAttachedToWindow())return;
  Rect r=wm.getMaximumWindowMetrics().getBounds();int maxX=Math.max(0,r.width()-lp.width);
  lp.x=Math.max(0,Math.min(lp.x,maxX));
  if(lp.x<dp(28))lp.x=Math.min(dp(8),maxX);
  else if(maxX-lp.x<dp(28))lp.x=Math.max(0,maxX-dp(8));
   lp.y=Math.max(0,Math.min(lp.y,r.height()-lp.height-dp(42)));wm.updateViewLayout(root,lp);
  }
   void syncHud(){
    if(wm==null||root==null)return;
    boolean want=prefs.getBoolean("hud_window",true);
    if(want){
     if(!hudShown){wm.addView(root,lp);hudShown=true;root.post(this::fit);}
    }else if(hudShown){
     if(root.isAttachedToWindow())wm.removeView(root);
     hudShown=false;
    }
   }
   void syncWindows(){syncHud();syncFps();stopIfNone();}
   void stopIfNone(){if(active&&!hudShown&&fpsRoot==null)stopSelf();}
   void closeHud(){prefs.edit().putBoolean("hud_window",false).apply();syncWindows();}
   void closeFps(){prefs.edit().putBoolean("fps_window",false).apply();syncWindows();}
  void syncFps(){
   if(wm==null)return;
   boolean want=prefs.getBoolean("fps_window",true);
   if(!want){
    if(fpsRoot!=null){if(fpsRoot.isAttachedToWindow())wm.removeView(fpsRoot);fpsRoot=null;fpsLp=null;}
    return;
   }
   if(fpsRoot==null){
    fpsLp=new WindowManager.LayoutParams(-2,-2,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);
    fpsLp.gravity=Gravity.TOP|Gravity.LEFT;fpsLp.x=prefs.getInt("fps_x",dp(18));fpsLp.y=prefs.getInt("fps_y",dp(168));fpsLp.setTitle("帧迹 · 帧率");
    fpsRoot=new FpsHud(this);fpsLp.width=fpsRoot.pxW();fpsLp.height=fpsRoot.pxH();wm.addView(fpsRoot,fpsLp);
   }else{
    int oldW=fpsLp.width;fpsRoot.configure();int nw=fpsRoot.pxW(),nh=fpsRoot.pxH();
    Rect bounds=wm.getMaximumWindowMetrics().getBounds();
    if(oldW>0&&fpsLp.x+oldW/2>bounds.width()/2)fpsLp.x=fpsLp.x+oldW-nw;
    fpsLp.width=nw;fpsLp.height=nh;wm.updateViewLayout(fpsRoot,fpsLp);
   }
   fitFps(false);
  }
  void fitFps(boolean snap){
   if(fpsRoot==null||!fpsRoot.isAttachedToWindow())return;
   Rect r=wm.getMaximumWindowMetrics().getBounds();int maxX=Math.max(0,r.width()-fpsLp.width);
   fpsLp.x=Math.max(0,Math.min(fpsLp.x,maxX));
   if(snap){
    if(fpsLp.x<dp(28))fpsLp.x=Math.min(dp(8),maxX);
    else if(maxX-fpsLp.x<dp(28))fpsLp.x=Math.max(0,maxX-dp(8));
   }
   fpsLp.y=Math.max(0,Math.min(fpsLp.y,r.height()-fpsLp.height-dp(42)));wm.updateViewLayout(fpsRoot,fpsLp);
  }
   void reconfigure(){if(root!=null){root.count=0;root.configure();}syncWindows();}
 public void onConfigurationChanged(android.content.res.Configuration c){super.onConfigurationChanged(c);if(root!=null)root.post(this::reconfigure);}
 Runnable loop=()->sample();
 void sample(){
  if(closed)return;
  if(!getSystemService(PowerManager.class).isInteractive()||getSystemService(KeyguardManager.class).isKeyguardLocked()){timer.postDelayed(loop,1500);return;}
  IBridge a=remote;
  if(a==null||!a.asBinder().isBinderAlive()){Toast.makeText(this,"Shizuku 已断开，监测已停止",Toast.LENGTH_SHORT).show();stopSelf();return;}
   boolean th=root.thread&&!root.mini,pr=root.proc&&!root.mini,frames=file!=null||prefs.getBoolean("fps_window",true)||(prefs.getLong("fields",Sample.DEFAULT)&4097L)!=0;
  long tick=SystemClock.elapsedRealtime();java.io.File current=file;
  pool.execute(()->{
   try{
    Sample s=reader.take(a,pr,th,frames);
    timer.post(()->{
     if(closed)return;
      root.push(s);if(fpsRoot!=null)fpsRoot.invalidate();
     if(file!=null&&current==file&&s.app!=null&&!s.app.isEmpty()){
      boolean accept=true;
      if(recApp.isEmpty()){
       if(recordable(s.app)){recApp=s.app;prefs.edit().putString(appKey(file),recApp).commit();}
       else accept=false;
      }else if(!recApp.equals(s.app)){
       finishLog("前台应用已切换，已保存到「记录」");accept=false;
      }
      if(accept)try{s.time=SystemClock.elapsedRealtime()-start;writer.write(s.csv());writer.newLine();writer.flush();samples++;}
       catch(Exception e){finishLog();Toast.makeText(this,"记录写入中断",Toast.LENGTH_SHORT).show();}
     }
    });
   }catch(Exception ignored){}
   timer.post(()->{if(!closed)timer.postDelayed(loop,Math.max(65,Sample.interval(prefs,1000)-(SystemClock.elapsedRealtime()-tick)));});
  });
 }
 public void onDestroy(){closed=true;active=false;instance=null;hudShown=false;finishLog();timer.removeCallbacksAndMessages(null);pool.shutdownNow();if(fpsRoot!=null&&fpsRoot.isAttachedToWindow())wm.removeView(fpsRoot);fpsRoot=null;fpsLp=null;if(root!=null&&root.isAttachedToWindow())wm.removeView(root);stopForeground(STOP_FOREGROUND_REMOVE);remote=null;Main.onHudStateChanged();super.onDestroy();}
}
