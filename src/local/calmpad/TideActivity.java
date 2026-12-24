package local.calmpad;
import android.app.*;
import android.os.*;
import android.content.*;
import android.content.pm.ActivityInfo;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.opengl.GLSurfaceView;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.io.*;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;
import static android.opengl.GLES30.*;

public final class TideActivity extends RefreshActivity implements GLSurfaceView.Renderer{
 static final int N=120,COUNT=N*3,PRE=18;
 static final String PREF="tideRTv4",SCENE_VERSION="v5";
 static final String[] names={"迎潮海峡","高塔巡航","穿越环站"};
 GLSurfaceView surface;TextView title,meta,button,sub,back;ProgressBar progress;
 SharedPreferences db;volatile boolean pending,testing,paused,broken;int width,height,prog,blit,fbo,tex,pos,res,frame;
 long began;volatile float preview=.32f;double[] shots=new double[3];
 int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 TextView text(String s,int size,int color,boolean bold){TextView v=new TextView(this);v.setGravity(Gravity.CENTER_VERTICAL);v.setText(s);v.setTextSize(size);v.setTextColor(color);if(bold)v.setTypeface(Typeface.DEFAULT_BOLD);return v;}
 GradientDrawable pill(int color){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(22));return g;}
 protected void onCreate(Bundle state){
  super.onCreate(state);db=getSharedPreferences(PREF,0);
  hardware=db.getInt("choice0",0)==1;spec=db.getInt("choice1",1);quality=db.getInt("choice2",2);secondsIndex=db.getInt("choice3",0);
  if(!db.getBoolean("scene_v5",false)){
   String old=db.getString("history","");SharedPreferences.Editor ed=db.edit().putBoolean("scene_v5",true).putInt("last",0).putInt("best",0).putString("lastSpec","");
   if(!old.isEmpty())ed.putString("history","【v4 旧场景 · 仅留档】\n\n"+old);ed.apply();
  }
  auto=state==null&&getIntent().getBooleanExtra("run",false);
  getWindow().getDecorView().setSystemUiVisibility(5894);
  LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setBackgroundColor(0xff08191e);
  LinearLayout line=new LinearLayout(this);line.setGravity(Gravity.CENTER_VERTICAL);line.setPadding(dp(20),0,dp(20),0);
  back=text("‹  返回",16,0xffcce7e4,true);line.addView(back,dp(84),-1);back.setOnClickListener(v->finish());
  title=text("潮汐环站    /    TIDAL ARRAY",18,-1,true);line.addView(title,new LinearLayout.LayoutParams(0,-1,1));
  line.addView(meta=text("正在编译着色器…",14,0xff89e5c8,false),-2,-1);root.addView(line,-1,dp(48));
  surface=new GLSurfaceView(this);surface.setEGLContextClientVersion(3);surface.setEGLConfigChooser(8,8,8,8,0,0);surface.setPreserveEGLContextOnPause(true);surface.setRenderer(this);surface.setRenderMode(GLSurfaceView.RENDERMODE_WHEN_DIRTY);
  root.addView(surface,new LinearLayout.LayoutParams(-1,0,1));
  progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(COUNT);progress.setProgressTintList(android.content.res.ColorStateList.valueOf(0xff79ead1));root.addView(progress,-1,dp(5));
  LinearLayout bottom=new LinearLayout(this);bottom.setGravity(Gravity.CENTER_VERTICAL);bottom.setPadding(dp(22),0,dp(22),0);
  sub=text("",14,0xffc5d8d9,false);bottom.addView(sub,new LinearLayout.LayoutParams(0,-1,1));
  compareBtn=text("对比反射",14,0xff8cdac5,true);compareBtn.setGravity(Gravity.CENTER);
  compareBtn.setOnClickListener(v->{if(!testing){compare=!compare;meta.setText(compare?(quality==0?"对比 · 开启水面反射":"对比 · 关闭水面反射"):label());compareBtn.setText(compare?"还原预设":"对比反射");surface.requestRender();}});
  bottom.addView(compareBtn,dp(97),dp(42));
  TextView notes=text("成绩与规则",14,0xff8cdac5,true);notes.setGravity(Gravity.CENTER);notes.setOnClickListener(v->{if(!testing)rules();});bottom.addView(notes,dp(112),dp(42));
  button=text("开始跑分",16,0xff143732,true);button.setGravity(Gravity.CENTER);button.setBackground(pill(0xff92f1cb));button.setEnabled(false);
  button.setOnClickListener(v->{if(testing)cancel("已停止，本轮不计分");else startTest();});bottom.addView(button,dp(137),dp(42));root.addView(bottom,-1,dp(62));
  setContentView(root);Motion.install(this);idle();
  surface.setOnClickListener(v->{if(!testing&&!broken){preview=(preview+1)%3;surface.requestRender();}});
 }

 static final int[] widths={1280,1920,2560,3840},seconds={0,30,60,180,300};
 static final String[] presets={"720p","1080p","1440p","4K UHD"},qualityNames={"关闭二次光线","单次反射","反射与阴影","三重反射与软阴影"};
 final TideVK vk=new TideVK();boolean auto;volatile boolean compare;TextView compareBtn;
 static final int[] defaults={0,1,2,0};
 volatile int spec=0,quality=0,secondsIndex=0;volatile boolean hardware;
 int textureWidth=0,qualityID,timeID;
 long liveStart,lastUi,timeoutAt;int[] num=new int[3];volatile int token;
 java.util.ArrayList<Double> samples=new java.util.ArrayList<>();
 String label(){return (hardware?"Vulkan  /  ":"OpenGL ES  /  ")+presets[spec]+"  ·  "+qualityNames[quality];}
 static String scoreKey(int s,int q,boolean hw){return SCENE_VERSION+"-"+s+"-"+q+"-"+hw;}
 boolean stress(){return secondsIndex>0;}
 void allocate(int w,int h){
  if(textureWidth==w)return;
  if(textureWidth>0){glDeleteFramebuffers(1,new int[]{fbo},0);glDeleteTextures(1,new int[]{tex},0);}
  textureWidth=w;
  int[] arr=new int[1];glGenTextures(1,arr,0);tex=arr[0];glBindTexture(GL_TEXTURE_2D,tex);
  glTexStorage2D(GL_TEXTURE_2D,1,GL_RGBA8,w,h);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
  glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
  glGenFramebuffers(1,arr,0);fbo=arr[0];glBindFramebuffer(GL_FRAMEBUFFER,fbo);glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,tex,0);
  if(glCheckFramebufferStatus(GL_FRAMEBUFFER)!=GL_FRAMEBUFFER_COMPLETE)throw new IllegalStateException("无法分配 "+w+" × "+h+" 帧缓冲");
 }
 void idle(){
  compareBtn.setEnabled(true);
  String key=scoreKey(spec,quality,hardware);
  String info=stress()?"持续 "+seconds[secondsIndex]+" 秒  ·  不计分":db.getInt(key,0)>0?"同规格最佳   "+db.getInt(key,0)+" 分":"360 帧   ·   点画面切换预览";
  sub.setText(info);button.setText(stress()?"开始压力测试":"开始跑分");title.setText("潮汐环站    /    TIDAL ARRAY");meta.setText(label());
 }
 void rules(){
  StringBuilder b=new StringBuilder("每轮先预热 18 帧。短测三个镜头各 120 帧。持续压测循环播放三段镜头，达到时长后结束。固定离屏尺寸，显示时缩放。Vulkan v5 使用 KHR Ray Query 与三角形加速结构：质量档为反射与阴影时每像素 2 个采样，三重反射与软阴影时每像素 4 个旋转网格采样，每个采样都独立完成主射线、反射与软阴影，再合成抗锯齿结果。OpenGL ES 以距离场求交并叠加 3 条反射光线与软阴影，本版保持不变。关闭二次光线时保留主射线与天空镜面颜色。\n\n短测渲染分 = 100 × 离屏平均 FPS，按分辨率、质量、光锥分别保存最佳。计时包含 CPU 提交至 GPU 完成，不含预热、合成和垂直同步。P95 表示 95% 的帧不超过此耗时。v4 与 v5 的画质和压力不同，旧成绩只留档，不与 v5 比较或混入最佳。\n\n最近 10 轮\n");
  b.append(db.getString("history","暂无记录"));
  new AlertDialog.Builder(this).setTitle("潮汐环站   /   v5").setMessage(b.toString()).setPositiveButton("关闭",null).show();
 }
  void startTest(){
  if(broken||paused||pending||testing)return;
  compare=false;compareBtn.setText("对比反射");compareBtn.setEnabled(false);++token;testing=true;pending=true;button.setText("停止");sub.setText("正在预热，不计入成绩");progress.setProgress(0);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);surface.requestRender();
 }
 void cancel(String why){++token;testing=false;pending=false;getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);idle();sub.setText(why);progress.setProgress(0);}
 protected void onPause(){paused=true;if(testing)cancel("切至后台，本轮未保存");surface.queueEvent(vk::release);surface.onPause();super.onPause();}
 protected void onResume(){super.onResume();paused=false;surface.onResume();surface.requestRender();}
 void fail(Exception e){
  if(broken)return;broken=true;android.util.Log.e("Tide",e.toString());runOnUiThread(()->{cancel("渲染器不可用");button.setEnabled(false);if(!isFinishing())new AlertDialog.Builder(this).setTitle("渲染失败").setMessage(e.toString()).setPositiveButton("关闭",null).show();});
 }
 int shader(int type,String src){
  int s=glCreateShader(type);glShaderSource(s,src);glCompileShader(s);int[] ok=new int[1];glGetShaderiv(s,GL_COMPILE_STATUS,ok,0);if(ok[0]!=GL_TRUE)throw new IllegalStateException(glGetShaderInfoLog(s));return s;
 }
 int program(String frag){
  int vs=shader(GL_VERTEX_SHADER,"#version 300 es\nout vec2 uv;\nvoid main(){uv=vec2((gl_VertexID<<1)&2,gl_VertexID&2);gl_Position=vec4(uv*2.-1.,0.,1.);}");
  int fs=shader(GL_FRAGMENT_SHADER,frag);int p=glCreateProgram();glAttachShader(p,vs);glAttachShader(p,fs);glLinkProgram(p);glDeleteShader(vs);glDeleteShader(fs);
  int[] ok=new int[1];glGetProgramiv(p,GL_LINK_STATUS,ok,0);if(ok[0]!=GL_TRUE)throw new IllegalStateException(glGetProgramInfoLog(p));return p;
 }
 public void onSurfaceCreated(GL10 gl,EGLConfig config){
  try(BufferedReader b=new BufferedReader(new InputStreamReader(getAssets().open("tide.frag")))){
   StringBuilder source=new StringBuilder();String line;while((line=b.readLine())!=null)source.append(line).append('\n');
   prog=program(source.toString());pos=glGetUniformLocation(prog,"phase");res=glGetUniformLocation(prog,"size");
   blit=program("#version 300 es\nprecision highp float;\nin vec2 uv;uniform sampler2D img;out vec4 col;void main(){col=texture(img,uv);}");
   textureWidth=0;qualityID=glGetUniformLocation(prog,"quality");timeID=glGetUniformLocation(prog,"motion");
   glClearColor(.031f,.098f,.118f,1);glDisable(GL_DITHER);runOnUiThread(()->{button.setEnabled(true);if(auto&&!paused){auto=false;startTest();}});
  }catch(Exception e){fail(e);}
 }
 public void onSurfaceChanged(GL10 gl,int w,int h){width=w;height=h;}
 public void onDrawFrame(GL10 gl){
  if(paused||broken||width<=0||height<=0)return;
  try{
   if(hardware&&!vk.prepare(getAssets())){
    hardware=false;paused=true;runOnUiThread(()->{cancel("Vulkan Ray Query 不可用，请切换后端");if(!isFinishing())new AlertDialog.Builder(this).setTitle("Vulkan 光追未能初始化").setMessage("本轮未计分，是否改用 OpenGL ES 3.0？").setPositiveButton("切换到 OpenGL",(d,i)->{db.edit().putInt("choice0",0).apply();paused=false;idle();surface.requestRender();}).setNegativeButton("返回",(d,i)->finish()).setCancelable(false).show();});return;
   }
    if(pending){samples.clear();Arrays.fill(num,0);liveStart=0;lastUi=0;timeoutAt=0;Arrays.fill(shots,0);began=SystemClock.elapsedRealtime();frame=-PRE;pending=false;}
   int generation=token;boolean run=testing;
   int W=widths[spec],H=W*9/16;allocate(W,H);
   int idx=frame;if(run&&!stress()&&idx>=COUNT)return;
   if(idx==0&&run)liveStart=SystemClock.elapsedRealtime();
   float wall=liveStart==0?0:(SystemClock.elapsedRealtime()-liveStart)/1000f;
   float phase=run?(idx<0?.3f:stress()?(wall/8f)%3f:(idx+.5f)/N):preview;
   int mode=run||!compare?quality:(quality==0?1:0);
   int shot=Math.min(2,(int)phase);
   glFinish();long from=System.nanoTime();
   if(hardware){
    if(!TideVK.draw(vk.handle,W,H,phase,run&&stress()?wall:phase*7,mode))throw new IllegalStateException("Vulkan 命令提交失败");
   }else{
   glBindFramebuffer(GL_FRAMEBUFFER,fbo);glViewport(0,0,W,H);glUseProgram(prog);
   glUniform1i(qualityID,mode);glUniform1f(timeID,run&&stress()?wall:phase*7);glUniform1f(pos,phase);glUniform2f(res,W,H);glDrawArrays(GL_TRIANGLES,0,3);glFinish();
   }
   double ms=(System.nanoTime()-from)/1000000.;
   if(hardware){glBindFramebuffer(GL_FRAMEBUFFER,0);glBindTexture(GL_TEXTURE_2D,tex);glTexSubImage2D(GL_TEXTURE_2D,0,0,0,W,H,GL_RGBA,GL_UNSIGNED_BYTE,vk.image);}
   if(glGetError()!=GL_NO_ERROR)throw new IllegalStateException("GPU 帧绘制失败");
   glBindFramebuffer(GL_FRAMEBUFFER,0);glClear(GL_COLOR_BUFFER_BIT);
   int w=Math.min(width,height*16/9),h=w*9/16;glViewport((width-w)/2,(height-h)/2,w,h);
   glUseProgram(blit);glBindTexture(GL_TEXTURE_2D,tex);glDrawArrays(GL_TRIANGLES,0,3);
   if(!run||!testing||generation!=token)return;
   if(idx>=0){samples.add(ms);shots[shot]+=ms;num[shot]++;}
   long now=SystemClock.elapsedRealtime(),age=liveStart==0?0:now-liveStart;
    if(now-timeoutAt>450){
     timeoutAt=now;boolean over=now-began>(stress()?seconds[secondsIndex]*1000L+30000:120000);
     if(over){runOnUiThread(()->{if(generation==token)cancel("渲染超时，本轮未保存");});return;}
   }
   if(idx>=0&&now-lastUi>=145){
    lastUi=now;int progressValue=stress()?(int)Math.min(COUNT,COUNT*age/(seconds[secondsIndex]*1000L)):idx+1;
    String time=stress()?String.format(Locale.US,"%.1f / %d 秒",age/1000.,seconds[secondsIndex]):(idx+1)+" / "+COUNT+" 帧";
    runOnUiThread(()->{if(generation!=token||!testing)return;title.setText("0"+(shot+1)+"   /   "+names[shot]);progress.setProgress(progressValue);meta.setText(String.format(Locale.US,"%.2f ms    ·    %s",ms,time));sub.setText(label());});
   }
   frame++;
   if(stress()?age<seconds[secondsIndex]*1000L:frame<COUNT)surface.requestRender();
   else runOnUiThread(()->{if(generation==token&&testing&&!paused)complete(age);});
  }catch(Exception e){fail(e);}
 }
 void complete(long age){
  testing=false;getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  double total=shots[0]+shots[1]+shots[2];int n=samples.size();
  if(total<=0||n==0){cancel("计时失败");return;}
  double fps=n*1000./total;int score=(int)Math.round(100*fps);String key=scoreKey(spec,quality,hardware);int best=Math.max(score,db.getInt(key,0));
  double low=0,high=0;int chunk=Math.max(1,n/5);
  for(int j=0;j<chunk;j++){low+=samples.get(j);high+=samples.get(n-1-j);}
  Collections.sort(samples);
  String stats=String.format(Locale.US,"%.1f FPS   ·   平均 %.2f ms   ·   P95 %.2f ms",fps,total/n,samples.get((int)Math.ceil(.95*n)-1));
  StringBuilder history=new StringBuilder(android.text.format.DateFormat.format("MM-dd HH:mm",System.currentTimeMillis())+"   "+SCENE_VERSION+"   "+label()+"\n"+(stress()?seconds[secondsIndex]+" 秒压测":score+" 分")+"    "+stats);
  int count=1;for(String l:db.getString("history","").split("\n\n"))if(!l.isEmpty()&&count++<10)history.append("\n\n").append(l);
  SharedPreferences.Editor ed=db.edit().putString("history",history.toString());
  if(!stress())ed.putInt("last",score).putString("lastSpec",label()).putInt("best",best).putInt(key,best);ed.apply();
  idle();progress.setProgress(COUNT);meta.setText(stats);
  StringBuilder detail=new StringBuilder(label()+(hardware?"    ·    "+TideVK.triangleCount+" 三角形":"")+"\n离屏渲染    "+stats+"\n\n");
  for(int i=0;i<3;i++)if(num[i]>0)detail.append(String.format(Locale.US,"%s     %.1f FPS    /    %.2f ms\n",names[i],1000*num[i]/shots[i],shots[i]/num[i]));
  detail.append(String.format(Locale.US,"\n共 %d 帧   ·   %.1f 秒   ·   含显示等待 %.1f FPS",n,age/1000.,n*1000./Math.max(1,age)));
  if(stress())detail.append(String.format(Locale.US,"\n首段 / 尾段平均耗时  %.2f / %.2f ms\n各取 20%% 帧，镜头差异也会影响耗时。",low/chunk,high/chunk));
  else detail.append("\n同规格最佳   "+best+" 分");
  new AlertDialog.Builder(this).setTitle(stress()?"持续测试完成":"潮汐环站     "+score+" 分").setMessage(detail.toString()).setPositiveButton("完成",null).setNeutralButton("查看历史",(d,j)->rules()).show();
  preview=.32f;surface.requestRender();
 }
}
