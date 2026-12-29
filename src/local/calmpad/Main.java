package local.calmpad;
import android.animation.*;
import android.app.*;
import android.os.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import android.text.*;
import android.provider.Settings;
import android.net.Uri;
import java.io.File;
import android.view.inputmethod.*;
import java.util.*;
import java.util.concurrent.*;
import rikka.shizuku.Shizuku;

public class Main extends RefreshActivity {
 static volatile Main ui;

 boolean previousActive;
 boolean updateChecking;
 UpdateDownloader activeUpdateDownload;
 AlertDialog updateDownloadDialog;
 UpdateChecker.Info pendingUpdateInfo;
 UpdateChecker.Info readyUpdateInfo;
 File readyUpdateFile;
 boolean awaitingInstallPermission;
 static final long UPDATE_CHECK_INTERVAL_MS=24L*60*60*1000;
  final Runnable follow=new Runnable(){public void run(){if(!live||isDestroyed())return;lab.updateLabels();if(previousActive!=FloatMeter.active){previousActive=FloatMeter.active;syncFloat();}status.postDelayed(this,750);}};
 Lab lab;boolean requestRecording;
 static int DARK,INK,SOFT,MINT,BG,WHITE;
 static int HOT_CPU_BG,HOT_CPU_INK,HOT_MEM_BG,HOT_MEM_INK,HOT_NET_BG,HOT_NET_INK;
 static class Item {
   String name,p; int uid,rss; boolean guard,blocked,locked,kept;
   String key(){return "old/"+uid+"/"+p;}
   String aliveKey(){return "alive/"+uid+"/"+p;}
 }
 ArrayList<Item> all=new ArrayList<>(), shown=new ArrayList<>();
 Set<String> chosen=new HashSet<>();
  SharedPreferences pref;
  AdaptiveMetrics metrics;
  ExecutorService worker=Executors.newSingleThreadExecutor();
  static final ExecutorService compileWorker=Executors.newSingleThreadExecutor();
  // Compilation is owned by the process, not by one Activity instance: a
  // rotation or leaving Main must neither start a second ART job nor unbind
  // the Shizuku service while the current package is still compiling.
  static volatile boolean compileActive,compileStopRequested;
  static volatile String compileCurrent="";
  static volatile int compilePosition,compileTotal;
  static volatile long compileStartedAt,compileItemStartedAt;
  static final android.os.Handler compileUi=new android.os.Handler(android.os.Looper.getMainLooper());
  static final Runnable compileTicker=new Runnable(){
   public void run(){
    if(!compileActive)return;
    Main current=ui;
    if(current!=null&&!current.isDestroyed())current.updateCompileUi();
    compileUi.postDelayed(this,1000);
   }
  };
  // Owned by this process, not by one Activity instance: rotation recreates
  // Main/GpuLabActivity but must not tear down the Shizuku user service.
  static volatile IBridge api;
  static final RootBackend rootBackend=new RootBackend();
  static volatile boolean rootStarting;
  static boolean binding;
  boolean busy,retried;
 int tab;
 TextView status,mem,count,detail,selected;
  TextView[] tabs=new TextView[5];
 EditText search;
 ListView list;
 BaseAdapter adapter;
 LinearLayout body,side,main;
  String[] actions={"","释放内存","强行停止","清理存储缓存","限制后台","恢复限制","后台保活","取消保活"};
 int d(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
 GradientDrawable shape(int c,int r){GradientDrawable g=new GradientDrawable();g.setColor(c);g.setCornerRadius(d(r));return g;}
 LinearLayout box(boolean vertical){LinearLayout l=new LinearLayout(this);l.setOrientation(vertical?1:0);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
 void add(LinearLayout l,View v,int w,int h,float wt,int pad){
  LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(w>0?d(w):w,h>0?d(h):h,wt);int a=d(pad);p.setMargins(a,a,a,a);l.addView(v,p);
 }
 TextView txt(String s,int size,int color,boolean bold){
  TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setGravity(Gravity.CENTER_VERTICAL);
  if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);return t;
 }
 TextView button(String s,int bg,int fg,View.OnClickListener click){
  TextView t=txt(s,14,fg,true);t.setGravity(Gravity.CENTER);t.setBackground(shape(bg,14));t.setOnClickListener(click);return t;
 }
 void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
 void report(String title,String msg){if(!isDestroyed()&&!isFinishing())new AlertDialog.Builder(this).setTitle(title).setMessage(msg).setPositiveButton("知道了",null).show();}
 Shizuku.OnBinderReceivedListener arrived=()->runOnUiThread(()->connect(false));
 Shizuku.OnRequestPermissionResultListener permit=(code,grant)->runOnUiThread(()->connect(false));
   Shizuku.OnBinderDeadListener died=()->runOnUiThread(()->{if(api==rootBackend)return;api=null;binding=false;GpuLabActivity.bridge=null;Main current=ui;if(current!=null&&!current.isDestroyed())current.status.setText("连接已断开 · 重连");});
  ServiceConnection conn=new ServiceConnection(){
    public void onServiceConnected(ComponentName n,IBinder b){if(rootBackend.isActive())return;api=IBridge.Stub.asInterface(b);GpuLabActivity.bridge=api;binding=false;Main current=ui;if(current!=null&&!current.isDestroyed()){current.status.setText("●  ADB 已连接");if(current.page==0)current.board.update();current.refresh();}}
    public void onServiceDisconnected(ComponentName n){if(api==rootBackend)return;api=null;binding=false;GpuLabActivity.bridge=null;Main current=ui;if(current!=null&&!current.isDestroyed())current.status.setText("点击重新连接");}
  };
  Shizuku.UserServiceArgs args;
  void connect(boolean ask){
   if(api==rootBackend){status.setText("●  内置 Root");GpuLabActivity.bridge=api;refresh();return;}
   if(api!=null){connectShizuku(ask);return;}
   if(rootBackend.isActive()){
    api=rootBackend;binding=false;GpuLabActivity.bridge=api;status.setText("●  内置 Root");refresh();return;
   }
   if(rootStarting){status.setText("等待内置 Root 授权…");return;}
   rootStarting=true;status.setText("请求内置 Root…");
   worker.execute(()->{
    boolean ok=rootBackend.activate();
    runOnUiThread(()->{
     rootStarting=false;Main current=ui;
     if(ok){
      api=rootBackend;binding=false;GpuLabActivity.bridge=api;
      if(current!=null&&!current.isDestroyed()){
       current.status.setText("●  内置 Root");if(current.page==0)current.board.update();
       current.refreshWhenIdle(20);
       if(ask)current.toast("已启用内置 Root");
      }
     }else if(current!=null&&!current.isDestroyed())current.connectShizuku(ask);
    });
   });
  }
  void connectShizuku(boolean ask){
   try{
   if(api!=null){status.setText("●  ADB 已连接");GpuLabActivity.bridge=api;refresh();return;}
   if(!Shizuku.pingBinder()){status.setText("启动 Shizuku");if(ask){Intent i=getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api");if(i!=null)startActivity(i);else toast("请先安装 Shizuku");}return;}
   if(Shizuku.checkSelfPermission()!=0){status.setText("授权 Shizuku");if(ask)Shizuku.requestPermission(8);return;}
   if(Shizuku.getUid()!=2000){status.setText("请使用 ADB 模式");return;}
   if(binding)return;
   binding=true;status.setText("正在连接…");Shizuku.bindUserService(args,conn);
   status.postDelayed(()->{if(api==null&&binding){binding=false;Main current=ui;if(current!=null&&!current.isDestroyed())current.status.setText("连接超时 · 重试");}},9500);
  }catch(Exception e){binding=false;status.setText("重试连接");if(ask)report("连接失败",e.toString());}
 }
 protected void onDestroy(){
  cancelUpdateDownload(false);
  if(ui==this)ui=null;
  Shizuku.removeBinderReceivedListener(arrived);Shizuku.removeRequestPermissionResultListener(permit);Shizuku.removeBinderDeadListener(died);
    if(!isChangingConfigurations()&&!busy&&!compileActive&&api!=null&&!FloatMeter.active){
    if(api!=rootBackend)try{Shizuku.unbindUserService(args,conn,true);}catch(Exception ignored){}
    if(GpuLabActivity.bridge==api)GpuLabActivity.bridge=null;
    api=null;binding=false;
   }
  worker.shutdown();status.removeCallbacks(follow);super.onDestroy();
 }
  public void onCreate(Bundle b){
   super.onCreate(b);metrics=AdaptiveMetrics.of(this);ui=this;pref=getSharedPreferences("rules",0);int initialPage=pref.getInt("last_page",0);
  if(!pref.getBoolean("hud_three_ring_v2",false)){
   pref.edit().putBoolean("compact",true).putBoolean("fps_window",true).putInt("scale",80).remove("fps_scale").putBoolean("hud_three_ring_v2",true).apply();
  }
  if(!pref.contains("hud_window"))pref.edit().putBoolean("hud_window",true).apply();
  if(!pref.getBoolean("hud_scene_transparent_v1",false)){
   pref.edit().putInt("opacity",75).putBoolean("hud_window",true).putBoolean("fps_window",true).putBoolean("hud_scene_transparent_v1",true).apply();
  }
  args=new Shizuku.UserServiceArgs(new ComponentName(this,Bridge.class)).daemon(false).processNameSuffix("control").version(74);
  getWindow().getDecorView().setSystemUiVisibility(AppTheme.dark?0:8208);
  LinearLayout root=box(true);root.setBackgroundColor(BG);
   root.setOnApplyWindowInsetsListener((v,i)->{Insets a=AdaptiveMetrics.insetsOf(i,true);v.setPadding(a.left+d(12),a.top,a.right+d(12),a.bottom+d(5));return i;});
  LinearLayout top=box(false);status=button("连接内置 Root / Shizuku",DARK,-1,v->connect(true));
  speed=Math.max(0,Math.min(2,pref.getInt("nav_speed",1)));
  navStyle=Math.max(0,Math.min(3,pref.getInt(NavTrack.KEY,1)));
  navLabels=pref.getBoolean("nav_labels",true);
  String[] labels={"功能","概览","应用","进程","方案","监测","设置","记录"};
  int[] targets={6,0,1,2,3,5,-1,-2};
   int widthDp=metrics.widthDp;
  boolean small=widthDp<1000;
  if(!small){
   ImageView logo=new ImageView(this);logo.setImageResource(getApplicationInfo().icon);logo.setBackground(shape(DARK,12));logo.setClipToOutline(true);
    add(top,logo,41,41,0,8);add(top,txt("帧迹",25,INK,true),metrics.widthDp>1120?98:71,50,0,4);
  }
  for(int n=0;n<labels.length;n++){
   int k=targets[n];
   if(k==-1&&!small){
    add(top,new View(this),0,1,1,0);
    if(widthDp>=1100){
     TextView ignite=button("算力测试",0xffffaa63,0xff143b33,v->{GpuLabActivity.bridge=api;startActivity(new Intent(Main.this,GpuLabActivity.class));});
     ignite.setContentDescription("打开算力测试");
     GradientDrawable warm=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xffffc892,0xffffa15c});
     warm.setCornerRadius(d(21));warm.setStroke(d(1),0x30ae5b1a);ignite.setBackground(warm);
     ignite.setTextSize(15);ignite.setElevation(d(1));
     add(top,ignite,108,42,0,8);
    }
   }
   iconsBar[n]=new TabIcon(this,n,labels[n],k);iconsBar[n].setOnClickListener(v->{if(k>=0)switchMainTab(k);else if(k==-2){openLab(1);}else settings();});
   int tabWidth=small?0:widthDp<1100?74:k>=0?90:66;
   add(top,iconsBar[n],tabWidth,small?60:74,small?1:0,0);
  }
  tabHost=new FrameLayout(this);
  monitorPill=new View(this);monitorPill.setBackground(shape(FloatMeter.active?0xff103e3b:AppTheme.tone(0xffcfede1,0xff204e43),21));
  pagePill=new View(this);pagePill.setBackground(shape(0xff103e3b,21));
  track=new NavTrack(this,navStyle,false);
  track.setVisibility(navStyle==0?View.INVISIBLE:View.VISIBLE);
  pagePill.setVisibility(navStyle==0?View.VISIBLE:View.INVISIBLE);
  monitorPill.setVisibility(navStyle==0?View.VISIBLE:View.INVISIBLE);
  tabHost.addView(track,new FrameLayout.LayoutParams(-1,d(small?60:74)));
  tabHost.addView(monitorPill,new FrameLayout.LayoutParams(0,0));
  tabHost.addView(pagePill,new FrameLayout.LayoutParams(0,0));
  tabHost.addView(top,new FrameLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,LinearLayout.LayoutParams.WRAP_CONTENT));
  top.addOnLayoutChangeListener((view,nl,nt,nr,nb,ol,ot,orr,ob)->view.post(()->{if((pager==null||!pager.moving())&&(pillAnim==null||!pillAnim.isRunning()))snapPills();}));
  add(root,tabHost,-1,-2,0,1);
  body=box(false);side=box(true);main=box(true);
  mem=txt("",16,INK,true);detail=txt("",13,SOFT,false);actionsPanel();
  LinearLayout header=box(false);
  LinearLayout heading=box(true);
  add(heading,txt("应用管理",24,INK,true),-1,36,0,0);
  count=txt("正在读取…",12,SOFT,false);add(heading,count,-1,-2,0,0);
  add(header,heading,0,-2,1,3);
  appAllButton=button("全选",MINT,INK,v->{for(Item i:shown)if(!i.guard)chosen.add(i.p);update();});
  add(header,appAllButton,58,40,0,3);
  appClearButton=button("清空",WHITE,SOFT,v->{chosen.clear();update();});
  add(header,appClearButton,58,40,0,3);
  add(header,button("刷新",WHITE,INK,v->refresh()),58,40,0,3);
  add(main,header,-1,-2,0,1);
  add(main,txt("轻点应用多选，点行内「保活」指定后台保活；标记「保护」后不参与清理、强停等破坏性批量操作。",13,SOFT,false),-1,-2,0,7);
  appSortByName=pref.getBoolean("app_sort_name",false);
  search=new EditText(this);search.setHint("搜索应用名称或包名");search.setSingleLine();search.setTextSize(15);search.setTextColor(INK);search.setHintTextColor(SOFT);search.setBackground(shape(WHITE,12));search.setPadding(d(14),0,d(14),0);
  LinearLayout searchRow=box(false);
  add(searchRow,search,0,44,1,3);
  appSortButton=button(appSortByName?"排序：名称":"排序：占用",WHITE,INK,v->{appSortByName=!appSortByName;pref.edit().putBoolean("app_sort_name",appSortByName).apply();appSortButton.setText(appSortByName?"排序：名称":"排序：占用");filter();});
  add(searchRow,appSortButton,98,44,0,3);
  add(main,searchRow,-1,-2,0,1);
  SectionRail bar=appRail=new SectionRail(this,tab);
   String[] names={"全部","运行中","已限制","保护名单","保活名单"};
   for(int j=0;j<5;j++){int k=j;tabs[j]=button(names[j],BG,INK,v->selectAppFilter(k,true,0));if(widthDp<520){tabs[j].setTextSize(11);tabs[j].setSingleLine(true);tabs[j].setPadding(d(1),0,d(1),0);}add(bar,tabs[j],0,39,1,2);}
  appRail.select(tab,false);add(main,bar,-1,-2,0,0);
  add(main,stack(true),-1,0,1,4);pages=new FrameLayout(this);tasksPage();scenes=new ScrollView(this);scenes.addView(sceneRoot=box(true));
  board=new Board(this);if(widthDp<1000){PhoneOverview phone=new PhoneOverview(this,board);phone.setContentDescription("设备概览，点处理器查看进程，点内存管理应用，点电池查看监测");pages.addView(phone);}else pages.addView(board);pages.addView(body);pages.addView(taskPage);pages.addView(scenes);pages.addView(monitorPage());hub=new FeatureHub(this);pages.addView(hub);keepAlivePage();add(root,pages,-1,0,1,0);pager=new FlowPager(this);go(initialPage);if(b!=null)workspaces[1].restoreExport(b);
  layout();setContentView(root);Motion.install(this);
  search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int b,int c){}public void onTextChanged(CharSequence s,int a,int b,int c){chosen.clear();filter();}public void afterTextChanged(Editable e){}});
  Shizuku.addBinderReceivedListenerSticky(arrived);Shizuku.addRequestPermissionResultListener(permit);Shizuku.addBinderDeadListener(died);
  connect(false);refresh();
 }
 void layout(){
   boolean wide=metrics.widthDp>=730;
  body.removeAllViews();body.setOrientation(wide?0:1);
  ScrollView scroll=new ScrollView(this);if(side.getParent()!=null)((ViewGroup)side.getParent()).removeView(side);scroll.addView(side);
  add(body,main,wide?0:-1,wide?-1:0,1,4);
   add(body,scroll,wide?347:-1,wide?-1:Math.min(265,metrics.heightDp/3),0,3);
 }
 @Override protected void onSaveInstanceState(Bundle out){out.putInt("frame_page",page);workspaces[1].keepExport(out);super.onSaveInstanceState(out);}
 void help(){report("使用说明","连接方式：优先使用内置 Root（首次需在 SukiSU 等 Root 管理器为帧迹授予超级用户；临时 Root 在完整重启后失效，重新激活后打开帧迹即可），没有可用 Root 时回退 Shizuku ADB 模式并授权。\n\n应用页支持按状态筛选、按占用或名称排序；全选只覆盖当前筛选内未保护的第三方应用。「保护」可把应用排除出清理、强停等破坏性批量操作，关键组件自动受保护。轻点应用多选，长按打开系统详情。点行内「保活」可为指定应用申请后台保活，新的「保活名单」筛选可直接查看；保活是逐应用的主动操作，不受「保护」标记阻止。\n\n「一键清理」会自动列出运行中且未保护的应用，确认后只请求释放内存（am kill），不强行停止，也不会动系统进程。\n\n限制后台通过系统 AppOps 持续生效，可能延迟通知。恢复限制只撤销本工具保存过的策略。卸载或清除帧迹数据前请先恢复。\n\n「后台保活」会为指定应用允许后台运行并加入系统电池优化（Doze）白名单。如果应用原本由帧迹「限制后台」，保活会替代这项限制；取消保活会移除帧迹添加的白名单、恢复后台策略，并保留可恢复的原限制记录。保活前系统已有的白名单不会被移除。荣耀的「应用启动管理」和厂商省电策略独立于这两项；可从保活确认框进入系统启动管理，进一步允许自启动和后台活动。没有 Root，无法保证应用永不被系统回收。\n\n「强制编译」在功能中心的应用与系统分组打开，也可从功能中心搜索。清单列出除输入法、桌面、共享 UID 等关键组件外的第三方应用，支持多选、「全选 / 清空」；受保护但非关键的应用也可以编译。确认后逐个执行 ART speed 编译，并跳到应用页显示进度。编译会影响后续启动速度，不清数据、不强停，但可能耗时、占用存储并发热，请保持供电。\n\n释放内存请求系统回收可安全结束的进程，系统可能保留重要进程。强停可能中断任务。清缓存只清理存储缓存，无法恢复。\n\n算力测试的一轮体检完成后会按五项实测生成「帧迹算力分」，并同时显示、保存「本次」和「最高」分数；原始成绩和算力分写入测试档案，重启应用仍可查看最近 20 条中的最近 4 条。算力分只用于一轮体检，烤机采用自定义内核和时长，不混入综合分。一轮体检目前仍执行五项；3D 渲染「潮汐环站」独立计分。稳定烤机可选 30 / 60 / 180 秒、自定义 5–3600 秒或永续模式；永续会持续运行到手动停止。\n\n进程页可按全部、应用、系统、受保护筛选，点击列头按进程、CPU、内存或 PID 排序。点击进程查看父子关系和同应用进程组；系统进程只读，强停整组前会再次确认。RSS 是驻留内存之和，共享页可能重复计算。");}

 void memory(){
  ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo();getSystemService(ActivityManager.class).getMemoryInfo(info);
  mem.setText(String.format(Locale.US,"%.2f GB",info.availMem/1073741824.));
  detail.setText(String.format(Locale.US,"共 %.2f GB   ·   %s",info.totalMem/1073741824.,info.lowMemory?"内存偏低":"内存正常"));
 }
  void refresh(){
   if(busy)return;busy=true;memory();count.setText("正在读取应用列表…");update();
  IBridge remote=api;
  Set<String> critical=new HashSet<>(),vpn=new HashSet<>();
  for(InputMethodInfo m:getSystemService(InputMethodManager.class).getInputMethodList())critical.add(m.getPackageName());
  String access=Settings.Secure.getString(getContentResolver(),"enabled_accessibility_services");
  if(access!=null)for(String s:access.split(":"))critical.add(s.split("/")[0]);
  try{
   WallpaperInfo wall=getSystemService(WallpaperManager.class).getWallpaperInfo();if(wall!=null)critical.add(wall.getPackageName());
   List<ComponentName> admins=getSystemService(android.app.admin.DevicePolicyManager.class).getActiveAdmins();
   if(admins!=null)for(ComponentName admin:admins)critical.add(admin.getPackageName());
   for(ResolveInfo si:getPackageManager().queryIntentServices(new Intent("android.net.VpnService"),0))vpn.add(si.serviceInfo.packageName);
  }catch(Exception ignored){}
  ResolveInfo home=getPackageManager().resolveActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),0);if(home!=null)critical.add(home.activityInfo.packageName);
  worker.execute(()->{
   ArrayList<Item> data=new ArrayList<>();String error="";
   try{
    HashMap<Integer,Integer> rss=new HashMap<>();Set<String> limits=new HashSet<>();
    if(remote!=null){
     String[] parts=remote.call(0,"",0).split("\n#\n",-1);
     if(parts.length!=2)throw new Exception("无法读取进程列表");
     for(String s:parts[0].split("\n")){
      String[] q=s.trim().split("\\s+");if(q.length!=2||!q[0].matches("\\d+")||!q[1].matches("\\d+"))continue;
      int u=Integer.parseInt(q[0]);rss.put(u,rss.getOrDefault(u,0)+Integer.parseInt(q[1]));
     }
     Collections.addAll(limits,parts[1].split("\n"));
    }
    PackageManager pm=getPackageManager();
    for(ApplicationInfo a:pm.getInstalledApplications(0)){
     String p=a.packageName;
     if((a.flags&(ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))!=0||a.uid<10000||a.uid>19999||p.equals(getPackageName())||p.equals("moe.shizuku.privileged.api")||!a.enabled)continue;
     Item i=new Item();i.p=p;i.uid=a.uid;i.name=a.loadLabel(pm).toString();i.rss=rss.getOrDefault(a.uid,0);
     String[] group=pm.getPackagesForUid(a.uid);
     i.locked=critical.contains(p)||group==null||group.length!=1||a.category==ApplicationInfo.CATEGORY_UNDEFINED&&p.contains(".inputmethod");
      i.guard=i.locked||pref.getBoolean(p,vpn.contains(p)||p.matches("com.huawei.hwid|com.google.android.gms|cn.cj.pe|.*mail.*|com.tencent.mm|com.tencent.mobileqq|com.tencent.tim|com.alibaba.android.rimet|com.tencent.wework|com.ss.android.lark|org.telegram.*|com.whatsapp.*|io.wallpaperengine.weclient|.*vpn.*|.*authenticator.*")||a.category==ApplicationInfo.CATEGORY_SOCIAL);
      i.blocked=limits.contains(p);i.kept=pref.contains(i.aliveKey());data.add(i);
    }
    Collections.sort(data,(a,b)->a.rss==b.rss?a.name.compareTo(b.name):Integer.compare(b.rss,a.rss));
   }catch(Exception e){error=e.toString();}
   String err=error;
   runOnUiThread(()->{busy=false;if(isDestroyed())return;
    if(err.isEmpty()){all=data;chosen.clear();filter();if(page==2)loadProc();if(page==3)sceneList();if(page==7)renderKeepPage();
     if(all.isEmpty()&&remote!=null&&!retried){retried=true;status.postDelayed(()->{if(!isDestroyed()&&all.isEmpty())refresh();},2800);}
    }else{count.setText("读取失败");update();report("读取失败",err);}
    if(remote==null&&api!=null)refresh();
   });
  });
 }
  void refreshWhenIdle(int tries){
   if(isDestroyed()||api!=rootBackend)return;
   if(!busy){refresh();return;}
   if(tries>0)compileUi.postDelayed(()->refreshWhenIdle(tries-1),180);
  }
  void update(){update(true);}
 void update(boolean notify){
  sceneGeneration=-1;
   int n=chosen.size();boolean locked=busy||compileActive;selected.setText(busy?"正在处理…":n==0?"先选择应用":"已选择 "+n+" 个应用");
  ArrayList<String> pick=new ArrayList<>();for(Item i:all)if(chosen.contains(i.p)&&pick.size()<3)pick.add(i.name);
  long usedKb=0;for(Item i:all)if(chosen.contains(i.p))usedKb+=i.rss;
  String size=usedKb>=1048576?fmt("%.2f GB",usedKb/1048576.):fmt("%.0f MB",usedKb/1024.);
   guide.setText(api==null?(rootStarting||rootBackend.isActive()?"正在启用内置 Root…":"点右上角设置连接内置 Root 或 Shizuku"):all.isEmpty()?(busy?"正在读取应用列表…":"请点刷新读取应用列表"):n==0?(tab==4?"在「全部」中找应用，点行内「保活」即可加入；点「已保活」可取消。":tab==3?"保护名单中的应用不参与清理、强停等破坏性批量操作。":tab==2?"已限制名单可先恢复，再选择保活或其他操作。":tab==1?"轻点列表中的运行中应用，再选下方操作。":"想腾出运行内存？从「运行中」挑几个暂时不用的应用。"):(usedKb>0?"合计约 "+size+" · ":"")+TextUtils.join("、",pick)+(n>3?" 等":"")+"。点下方操作会先确认名单。");
  boolean anySaved=false;for(Item i:all)if(pref.contains(i.key())){anySaved=true;break;}
  for(int x=0;x<appActionViews.size();x++){
    int op=appActionOps.get(x);boolean usable=(op==5?(n>0||anySaved):n>0)&&!locked;
   appActionViews.get(x).setEnabled(usable);appActionViews.get(x).setAlpha(usable?1f:.36f);
  }
  int cleanable=0;for(Item i:all)if(i.rss>0&&!i.guard)cleanable++;
   if(appCleanButton!=null){boolean usable=cleanable>0&&!locked;appCleanButton.setText(cleanable>0?"一键清理 "+cleanable+" 个运行中应用":"暂无运行中应用");appCleanButton.setEnabled(usable);appCleanButton.setAlpha(usable?1f:.42f);}
  boolean canSelect=false;for(Item i:shown)if(!i.guard){canSelect=true;break;}
   if(appAllButton!=null){appAllButton.setEnabled(canSelect&&!locked);appAllButton.setAlpha(canSelect&&!locked?1f:.36f);}
   if(appClearButton!=null){appClearButton.setEnabled(n>0&&!locked);appClearButton.setAlpha(n>0&&!locked?1f:.36f);}
   if(appSaveButton!=null){boolean usable=n>0&&!locked;appSaveButton.setEnabled(usable);appSaveButton.setAlpha(usable?1f:.36f);}
   if(notify)adapter.notifyDataSetChanged();
   if(compileStopButton!=null)compileStopButton.setVisibility(compileActive?View.VISIBLE:View.GONE);
   if(compileActive)updateCompileUi();
  }
  static String compileClock(long ms){
   long s=Math.max(0,ms/1000),h=s/3600,m=(s%3600)/60;
   return h>0?String.format(Locale.US,"%d:%02d:%02d",h,m,s%60):String.format(Locale.US,"%02d:%02d",m,s%60);
  }
  /** Called once a second on the UI thread; never joins the compile call. */
  void updateCompileUi(){
   if(!compileActive||isDestroyed())return;
   long now=android.os.SystemClock.elapsedRealtime();
   selected.setText("强制编译 "+compilePosition+" / "+compileTotal+" · "+compileClock(now-compileStartedAt));
   guide.setText((compileStopRequested?"已请求停止后续，等待当前应用完成。":"正在编译："+compileCurrent+" · 当前 "+compileClock(now-compileItemStartedAt)+"。")
           +"\n已用 "+compileClock(now-compileStartedAt)+"；可切换其它页面，遥测仍可刷新。");
   if(compileStopButton!=null){
    compileStopButton.setVisibility(View.VISIBLE);
    compileStopButton.setEnabled(!compileStopRequested);
    compileStopButton.setAlpha(compileStopRequested?.55f:1f);
    compileStopButton.setText(compileStopRequested?"已请求停止，等待当前完成…":"停止后续（当前应用会完成）");
   }
  }
  void requestCompileStop(){
   if(!compileActive||compileStopRequested)return;
   compileStopRequested=true;
   updateCompileUi();
   toast("当前应用会继续完成，之后不再开始下一个");
  }
  void cleanupRunning(){
   if(busy||compileActive)return;
  if(api==null){connect(true);return;}
  ArrayList<Item> batch=new ArrayList<>();long totalKb=0;
  for(Item i:all)if(i.rss>0&&!i.guard){batch.add(i);totalKb+=i.rss;}
  if(batch.isEmpty()){toast("没有运行中且未保护的应用");return;}
  Collections.sort(batch,(a,b)->Integer.compare(b.rss,a.rss));
  StringBuilder names=new StringBuilder();
  for(Item i:batch)names.append("\n· ").append(i.name).append("   ").append(Math.max(1,i.rss/1024)).append(" MB");
  new AlertDialog.Builder(this).setTitle("一键清理 · "+batch.size()+" 个应用").setMessage("将只对以下「运行中」且未保护的应用请求释放内存：\n"+names+"\n\n合计约 "+(totalKb>=1048576?fmt("%.2f GB",totalKb/1048576.):fmt("%.1f MB",totalKb/1024.))+"。\n只调用 am kill，不强行停止；系统可能保留重要进程，应用也可能再次启动。不会动系统进程、未运行或受保护的应用。").setNegativeButton("取消",null).setPositiveButton("确认释放",(d,w)->runBatch(1,batch)).show();
 }
 void filter(){
  appGeneration++;fillApps(shown,tab);appLabels();update();queueWarm();
 }
 void fillApps(ArrayList<Item> shown,int tab){
  shown.clear();String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
  for(Item i:all)if((tab==0||tab==1&&i.rss>0||tab==2&&(i.blocked||pref.contains(i.key()))||tab==3&&i.guard||tab==4&&i.kept)&&(i.name+i.p).toLowerCase(Locale.ROOT).contains(q))shown.add(i);
  if(appSortByName)Collections.sort(shown,(x,y)->x.name.compareToIgnoreCase(y.name));
  else Collections.sort(shown,(x,y)->x.rss==y.rss?x.name.compareToIgnoreCase(y.name):Integer.compare(y.rss,x.rss));
 }
 void appLabels(){
  int running=0,limited=0,guarded=0,kept=0;for(Item i:all){if(i.rss>0)running++;if(i.blocked||pref.contains(i.key()))limited++;if(i.guard)guarded++;if(i.kept)kept++;}
  tabs[0].setText("全部 "+all.size());tabs[1].setText("运行中 "+running);tabs[2].setText("已限制 "+limited);tabs[3].setText("保护名单 "+guarded);tabs[4].setText("保活名单 "+kept);
  appRail.select(tab,false);
  count.setText(all.isEmpty()&&!busy?"尚未读取到应用  ·  点刷新重试":"共 "+all.size()+" 个第三方应用   ·   当前 "+shown.size()+" 个");
 }
 final android.util.LruCache<String,Drawable> icons=new android.util.LruCache<>(150);
 Drawable icon(String p){
  Drawable cached=icons.get(p);if(cached!=null)return cached;
  try{
   Drawable full=getPackageManager().getApplicationIcon(p);
   int size=Math.min(d(36),112);
   Bitmap b=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);
   full.setBounds(0,0,size,size);full.draw(new Canvas(b));
   Drawable small=new BitmapDrawable(getResources(),b);icons.put(p,small);return small;
  }catch(Exception e){return null;}
 }
 protected void onResume(){super.onResume();live=true;queueWarm();autoCheckUpdates();status.removeCallbacks(follow);status.post(follow);syncFloat();ChargeLogService.ensure(this);if(lab!=null)lab.resumeBatteryLive();if(waitingOverlay){waitingOverlay=false;if(Settings.canDrawOverlays(this))startFloat();}if(page==0)board.update();if(page==2)loadProc();memory();if(all.isEmpty())status.postDelayed(()->{if(!isDestroyed()&&all.isEmpty()&&!busy)refresh();},1200);if(awaitingInstallPermission)returnFromUpdatePermission();}
 class Rows extends BaseAdapter {
  int stamp=-1;ArrayList<Item> shown=new ArrayList<>();
  public int getCount(){return shown.size();}
  public Item getItem(int n){return shown.get(n);}
  public long getItemId(int n){return n;}
  public View getView(int n,View convert,ViewGroup par){
   Item i=getItem(n);boolean on=this==adapter&&chosen.contains(i.p);
   LinearLayout row=box(false);row.setPadding(d(8),d(3),d(9),d(3));row.setBackground(shape(on?AppTheme.tone(0xffcceee0,0xff204e43):i.kept?AppTheme.tone(0xffedf6fa,0xff1b2827):i.guard?AppTheme.tone(0xfff5f9f6,0xff1b2827):WHITE,15));
   TextView mark=txt(i.locked||i.guard?"–":on?"✓":"",13,on?-1:SOFT,true);mark.setGravity(Gravity.CENTER);
   mark.setBackground(shape(on?DARK:i.guard?AppTheme.tone(0xffeef2ef,0xff243834):AppTheme.tone(0xffe4ebe7,0xff243834),8));mark.setClickable(false);mark.setFocusable(false);add(row,mark,28,28,0,4);
   ImageView ic=new ImageView(Main.this);ic.setImageDrawable(icon(i.p));add(row,ic,36,36,0,5);
   LinearLayout col=box(true);TextView name=txt(i.name,15,INK,true);name.setSingleLine();name.setEllipsize(TextUtils.TruncateAt.END);
   add(col,name,-1,24,0,0);
   TextView sub=txt((pref.contains(i.key())?"本机已限制 · ":i.blocked?"系统已限制 · ":"")+(i.kept?"已保活 · ":"")+i.p,11,SOFT,false);sub.setSingleLine();sub.setEllipsize(TextUtils.TruncateAt.END);add(col,sub,-1,20,0,0);
   add(row,col,0,-2,1,5);
   TextView keep=button(i.kept?"已保活":"保活",i.kept?0xff306d80:AppTheme.tone(0xffe4eff4,0xff263d50),i.kept?-1:AppTheme.tone(0xff285c70,0xffb0cbff),v->confirmKeep(i));
   if(i.locked){keep.setEnabled(false);keep.setAlpha(.36f);}
   add(row,keep,58,35,0,2);
   add(row,txt(api==null?"—":i.rss>0?Math.max(1,i.rss/1024)+" MB":"未运行",13,SOFT,false),72,34,0,2);
   add(row,button(i.locked?"受保护":i.guard?"已保护":"保护",i.guard?AppTheme.tone(0xffe1f2eb,0xff204e43):BG,INK,v->{
     if(busy||compileActive)return;
    if(i.locked){toast("关键组件或共享 UID，已保护");return;}
    i.guard=!i.guard;pref.edit().putBoolean(i.p,i.guard).apply();chosen.remove(i.p);filter();
   }),65,35,0,2);
    row.setOnClickListener(v->{if(busy||compileActive)return;if(i.guard){toast("该应用已保护");return;}if(!chosen.add(i.p))chosen.remove(i.p);update();});
   row.setOnLongClickListener(v->{startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+i.p)));return true;});
   return row;
  }
 }
 void keepAlivePage(){
  keepPage=box(true);keepPage.setPadding(d(20),d(6),d(20),d(8));
  LinearLayout head=box(false);
  LinearLayout title=box(true);
  add(title,txt("后台保活",24,INK,true),-1,36,0,0);
  keepCount=txt("正在读取应用列表…",12,SOFT,false);add(title,keepCount,-1,-2,0,0);
  add(head,title,0,-2,1,3);
  add(head,button("系统启动管理",WHITE,INK,v->openStartupManager()),121,40,0,3);
  add(head,button("刷新",WHITE,INK,v->refresh()),58,40,0,3);
  add(keepPage,head,-1,-2,0,1);
  LinearLayout info=box(true);info.setBackground(shape(AppTheme.tone(0xffe8f3f7,0xff263d50),16));info.setPadding(d(15),d(9),d(15),d(10));
  add(info,txt("保活会做什么",13,INK,true),-1,-2,0,0);
  TextView blurb=txt("为指定应用允许后台运行，并加入系统电池优化（Doze）白名单，待机分组会变为豁免。取消保活会移除帧迹添加的白名单、恢复后台策略和原有恢复记录；系统原本的白名单会保留。\n荣耀「应用启动管理」和厂商省电策略是另一层限制，没有 Root 无法保证应用永不被回收，可在系统启动管理中进一步允许自启动和后台活动。",12,SOFT,false);
  blurb.setLineSpacing(d(2),1.12f);add(info,blurb,-1,-2,0,3);
  add(keepPage,info,-1,-2,0,4);
  keepSearch=new EditText(this);keepSearch.setHint("搜索要保活的应用名称或包名");keepSearch.setSingleLine();keepSearch.setTextSize(15);keepSearch.setTextColor(INK);keepSearch.setHintTextColor(SOFT);keepSearch.setBackground(shape(WHITE,12));keepSearch.setPadding(d(14),0,d(14),0);
  add(keepPage,keepSearch,-1,44,0,3);
  keepList=new ListView(this);keepList.setDivider(null);keepList.setDividerHeight(d(5));keepList.setAdapter(keepAdapter=new KeepRows());
  add(keepPage,keepList,-1,0,1,4);
  keepSearch.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int b,int c){}public void onTextChanged(CharSequence s,int a,int b,int c){renderKeepPage();}public void afterTextChanged(Editable e){}});
  pages.addView(keepPage);
 }
 void renderKeepPage(){
  if(keepShown==null||keepCount==null)return;
  keepShown.clear();String q=keepSearch.getText().toString().trim().toLowerCase(Locale.ROOT);
  for(Item i:all)if((i.name+i.p).toLowerCase(Locale.ROOT).contains(q))keepShown.add(i);
  Collections.sort(keepShown,(a,b)->a.kept!=b.kept?a.kept?-1:1:a.name.compareToIgnoreCase(b.name));
  int kept=0;for(Item i:all)if(i.kept)kept++;
  if(all.isEmpty())keepCount.setText(busy?"正在读取应用列表…":"尚未读取到应用，点刷新重试");
  else keepCount.setText("已保活 "+kept+" 个   ·   共 "+all.size()+" 个第三方应用"+(q.isEmpty()?"":"   ·   当前 "+keepShown.size()+" 个"));
  keepAdapter.notifyDataSetChanged();
 }
 class KeepRows extends BaseAdapter {
  public int getCount(){return keepShown.size();}
  public Item getItem(int n){return keepShown.get(n);}
  public long getItemId(int n){return n;}
  public View getView(int n,View convert,ViewGroup par){
   Item i=getItem(n);
   LinearLayout row=box(false);row.setPadding(d(11),d(5),d(11),d(5));row.setBackground(shape(i.kept?AppTheme.tone(0xffedf6fa,0xff1b2827):WHITE,15));
   ImageView ic=new ImageView(Main.this);ic.setImageDrawable(icon(i.p));add(row,ic,38,38,0,5);
   LinearLayout col=box(true);TextView name=txt(i.name,15,INK,true);name.setSingleLine();name.setEllipsize(TextUtils.TruncateAt.END);add(col,name,-1,24,0,0);
   String state=i.kept?"已保活 · ":pref.contains(i.key())?"本机已限制 · ":i.blocked?"系统已限制 · ":i.rss>0?"运行中 · ":"未运行 · ";
   TextView sub=txt(state+i.p,11,SOFT,false);sub.setSingleLine();sub.setEllipsize(TextUtils.TruncateAt.END);add(col,sub,-1,20,0,0);
   add(row,col,0,-2,1,5);
   if(i.locked)add(row,txt("受保护",12,SOFT,false),78,36,0,2);
   else add(row,button(i.kept?"已保活":"保活",i.kept?0xff306d80:AppTheme.tone(0xffe4eff4,0xff263d50),i.kept?-1:AppTheme.tone(0xff285c70,0xffb0cbff),v->confirmKeep(i)),78,38,0,2);
   row.setOnClickListener(v->confirmKeep(i));
   row.setOnLongClickListener(v->{startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+i.p)));return true;});
   return row;
  }
 }
 void openStartupManager(){
  Intent i=new Intent("hihonor.intent.action.HSM_STARTUPAPP_MANAGER");
  i.setPackage("com.hihonor.systemmanager");
  try{
   if(getPackageManager().resolveActivity(i,0)==null){toast("未找到荣耀启动管理，请在系统设置中搜索");return;}
   startActivity(i);
  }catch(Exception e){toast("无法打开系统启动管理，请在系统设置中搜索");}
 }
  void confirmKeep(Item i){
   if(busy||compileActive)return;
  if(i.locked){toast("关键组件或共享 UID，不调整保活");return;}
  if(api==null){connect(true);return;}
  boolean kept=pref.contains(i.aliveKey());
  StringBuilder b=new StringBuilder();
  if(kept){
   String[] p=pref.getString(i.aliveKey(),"").split("\\|",-1);
   boolean wasUser=p.length>1&&"1".equals(p[1]);
   b.append("帧迹已为它设置后台保活：\n· 允许后台运行\n· 加入系统电池优化（Doze）白名单\n\n");
   if(wasUser)b.append("它原本就在系统电池优化白名单中，取消保活不会移除原有白名单。\n\n");
   b.append("取消保活会移除帧迹添加的白名单，并把后台策略恢复到保活前；如果保活前是帧迹的「限制后台」，也会恢复记录。\n\n");
  }else{
   b.append("帧迹会为它设置：\n· 允许后台运行（若目前被限制）\n· 加入系统电池优化（Doze）白名单\n\n");
   if(pref.contains(i.key()))b.append("它目前在帧迹的「限制后台」名单里；保活会替代这项限制，取消保活会恢复原有限制及恢复记录。\n\n");
   else if(i.blocked)b.append("它目前被其他方式限制后台；保活会改为允许，取消保活时恢复原策略。\n\n");
   b.append("这能降低被休眠或回收的概率，但不能保证永久常驻。荣耀的「应用启动管理」和厂商省电策略仍可能停止它，可进一步在系统启动管理中允许自启动和后台活动。\n");
  }
  AlertDialog.Builder d=new AlertDialog.Builder(this).setTitle((kept?"已保活":"后台保活")+" · "+i.name).setMessage(b.toString()).setNegativeButton(kept?"保留":"取消",null).setPositiveButton(kept?"取消保活":"确认保活",(x,y)->runBatch(kept?7:6,new ArrayList<>(Collections.singletonList(i))));
  if(kept)d.setNeutralButton("系统启动管理",(x,y)->openStartupManager());
  d.show();
 }
  void confirm(int op){
   if(busy||compileActive)return;
  if(api==null){connect(true);return;}
  ArrayList<Item> batch=new ArrayList<>();StringBuilder names=new StringBuilder();
  for(Item i:all)if(op==5?(pref.contains(i.key())&&(chosen.isEmpty()||chosen.contains(i.p))):chosen.contains(i.p)&&!i.guard){
   batch.add(i);names.append("\n").append(i.name);
  }
  if(batch.isEmpty()){toast(op==5?"无可恢复记录，取消选择后可恢复全部":"请先选择应用");return;}
  String[] hints={"","系统只回收允许结束的后台进程，应用可能再次启动。","会中断任务，可能丢失未保存内容、停止通知，重新打开后可恢复运行。","仅删除应用的存储缓存，无法撤销，部分资源需重新下载。不会清除应用数据。","持续限制后台活动，可能导致通知延迟、同步暂停。请检查名单，卸载帧迹前先恢复。","恢复帧迹记录的原后台策略。未勾选时恢复所有记录。"};
  new AlertDialog.Builder(this).setTitle(actions[op]+" · "+batch.size()+" 项").setMessage(hints[op]+"\n"+names).setNegativeButton("取消",null).setPositiveButton("确认执行",(x,y)->runBatch(op,batch)).show();
 }
  void runBatch(int op,ArrayList<Item> batch){
    if(busy||compileActive)return;
    if(op==20){startCompile(batch);return;}
    busy=true;update();IBridge remote=api;String title=actions[op];
  worker.execute(()->{
   StringBuilder notes=new StringBuilder();int ok=0;
   for(Item i:batch){
    if(isDestroyed())break;
    String result;
    try{
     int code=op;
      if(op==6){
       if(pref.contains(i.aliveKey())){result="已在保活名单";}
       else{
        String oldLimit=pref.getString(i.key(),"");
        String keep=remote.call(22,i.p,i.uid);
        if(keep.startsWith("OK|")){
         String[] p=keep.split("\\|",-1);
         String before=p.length>1?p[1]:"";
         String already=p.length>2?p[2]:"0";
         if(!pref.edit().putString(i.aliveKey(),before+"|"+already+"|"+oldLimit).commit())throw new Exception("无法保存保活记录");
         if(!oldLimit.isEmpty())pref.edit().remove(i.key()).commit();
         result="OK";
        }else result=keep;
       }
      }else if(op==7){
       String[] p=pref.getString(i.aliveKey(),"").split("\\|",-1);
       if(p.length<2||p[0].isEmpty()){result="不在保活名单";}
       else{
        String before=p[0];boolean wasUser="1".equals(p[1]);String oldLimit=p.length>2?p[2]:"";
        String removed=wasUser?"OK":remote.call(23,i.p,i.uid);
        if(!removed.equals("OK"))result=removed;
        else{
         String restored="OK";
         if(before.matches("ignore|deny|allow|default")){
          int restore=before.equals("ignore")?24:before.equals("default")?25:before.equals("allow")?26:27;
          restored=remote.call(restore,i.p,i.uid);
         }else restored="无法识别原后台策略";
         if(!restored.equals("OK"))result="保活状态已变化，但后台策略未恢复："+restored;
         else{
          pref.edit().remove(i.aliveKey()).commit();
          if("ignore".equals(before)&&!oldLimit.isEmpty())pref.edit().putString(i.key(),oldLimit).commit();
          result="OK";
         }
        }
       }
      }else if(op==4){
       String old=remote.call(5,i.p,i.uid);
       if(!old.matches("default|allow")){notes.append(i.name+" · 跳过已有或未知策略\n");continue;}
       if(!pref.edit().putString(i.key(),old).commit())throw new Exception();
       result=remote.call(code,i.p,i.uid);
       if(result.equals("OK")){ok++;}
       else if(result.startsWith("跳过"))pref.edit().remove(i.key()).commit();
      }else{
       if(op==5)code="allow".equals(pref.getString(i.key(),""))?7:6;
       result=remote.call(code,i.p,i.uid);
       if(result.equals("OK")){ok++;if(op==5)pref.edit().remove(i.key()).commit();}
      }
      if((op==6||op==7)&&"OK".equals(result))ok++;
     }catch(Exception e){result="连接异常，请核查";}
     notes.append(i.name+" · "+(result.startsWith("OK")?(op==6?"已保活":op==7?"已取消":"已执行"):result)+"\n");
     int current=batch.indexOf(i)+1;runOnUiThread(()->selected.setText(title+"   "+current+" / "+batch.size()));
   }
   String summary=title+"   "+ok+" / "+batch.size()+" "+(op==6?"已完成":op==7?"已取消":"已执行");
   String log=android.text.format.DateFormat.format("MM-dd HH:mm",System.currentTimeMillis())+"  "+summary+"\n"+notes+"\n"+pref.getString("log","");
   pref.edit().putString("log",log.substring(0,Math.min(14000,log.length()))).apply();
   runOnUiThread(()->{busy=false;if(!isDestroyed()){report(summary,notes.toString());refresh();}});
   });
  }
  /** Force-compile owns a separate executor so Main's list/proc refresh stays live. */
  void startCompile(ArrayList<Item> batch){
   if(busy||compileActive||batch.isEmpty())return;
   IBridge remote=api;
   if(remote==null){toast("请先启用内置 Root 或连接 Shizuku");return;}
   final ArrayList<Item> picked=new ArrayList<>(batch);
   compileActive=true;compileStopRequested=false;
   compilePosition=1;compileTotal=picked.size();compileCurrent=picked.get(0).name;
   compileStartedAt=compileItemStartedAt=android.os.SystemClock.elapsedRealtime();
   update();
   compileUi.removeCallbacks(compileTicker);compileUi.post(compileTicker);
   compileWorker.execute(()->runCompileBatch(remote,picked));
  }
  private void runCompileBatch(IBridge remote,ArrayList<Item> batch){
   StringBuilder notes=new StringBuilder();int ok=0,completed=0;
   for(int index=0;index<batch.size();index++){
    if(compileStopRequested)break;
    Item i=batch.get(index);
    compilePosition=index+1;compileCurrent=i.name;
    compileItemStartedAt=android.os.SystemClock.elapsedRealtime();
    String result;
    try{
     result=remote.call(20,i.p,i.uid);
     if(result==null)result="系统未确认编译结果";
    }catch(Exception e){result="连接异常，请核查";}
    completed++;
    if("OK".equals(result))ok++;
    notes.append(i.name).append(" · ").append("OK".equals(result)?"已编译":result).append("\n");
   }
   int skipped=batch.size()-completed;
   boolean stopped=compileStopRequested&&skipped>0;
   if(stopped)notes.append("\n已停止后续：其余 ").append(skipped).append(" 个应用未执行；停止时正在编译的应用已等待系统返回。\n");
   String summary="强制编译   "+ok+" / "+batch.size()+" 已编译"+(stopped?"（已停止后续）":"");
   SharedPreferences rulePref=getApplicationContext().getSharedPreferences("rules",0);
   String log=android.text.format.DateFormat.format("MM-dd HH:mm",System.currentTimeMillis())+"  "+summary+"\n"+notes+"\n"+rulePref.getString("log","");
   rulePref.edit().putString("log",log.substring(0,Math.min(14000,log.length()))).apply();
   compileActive=false;compileStopRequested=false;compileCurrent="";
   compileUi.removeCallbacks(compileTicker);
   final String resultSummary=summary,resultNotes=notes.toString();
   compileUi.post(()->{
    Main current=ui;
    if(current==null||current.isDestroyed())return;
    current.update();
    if(!current.isFinishing()){current.report(resultSummary,resultNotes);current.refresh();}
   });
  }

  FrameLayout pages;
  LinearLayout keepPage;
  ListView keepList;
  BaseAdapter keepAdapter;
  ArrayList<Item> keepShown=new ArrayList<>();
  EditText keepSearch;
  TextView keepCount;
 ScrollView scenes;
 LinearLayout taskPage,sceneRoot;
  int page;boolean live;
 FrameLayout tabHost;View pagePill,monitorPill;ValueAnimator pillAnim;int pillIndex=-1,pillL,pillT,pillW,pillH;
 int tabIndexForPage(int p){
  int target=p==0?0:p==1?1:p==2?2:p==3?3:p==5?5:(p==6||p==7)?6:-1;
  for(int i=0;i<iconsBar.length;i++)if(iconsBar[i]!=null&&iconsBar[i].target==target)return i;
  return -1;
 }
 void updateTabs(boolean animate){
  for(TabIcon i:iconsBar)if(i!=null)i.setSelected(i.target>=0&&tabIndexForPage(page)==tabIndexForPage(i.target));
  if(navStyle!=0){track.show(tabIndexForPage(page),animate);return;}
  for(TabIcon i:iconsBar)if(i!=null)i.animateActive(i.isActive(),animate);
  int idx=tabIndexForPage(page);if(idx>=0)movePagePill(idx,animate);
 }
 void updateMonitorPill(boolean animate){
  if(track!=null)track.invalidate();
  if(monitorPill==null)return;
  int color=FloatMeter.active?0xff103e3b:AppTheme.tone(0xffcfede1,0xff204e43);
  if(animate)Motion.tint(monitorPill,color,color);
  else if(monitorPill.getBackground() instanceof GradientDrawable)((GradientDrawable)monitorPill.getBackground()).setColor(color);
 }
 void pillLayout(View pill,int l,int t,int w,int h){
  FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)pill.getLayoutParams();
  lp.width=w;lp.height=h;lp.leftMargin=l;lp.topMargin=t;pill.setLayoutParams(lp);
 }
 void setPagePill(int l,int t,int w,int h){
  pillLayout(pagePill,l,t,w,h);pagePill.setTranslationX(0f);pagePill.setTranslationY(0f);pagePill.setScaleX(1f);pagePill.setScaleY(1f);pagePill.setAlpha(1f);
  pillL=l;pillT=t;pillW=w;pillH=h;
 }
 void snapPills(){
  if(navStyle!=0){track.invalidate();return;}
  if(pillIndex>=0&&iconsBar[pillIndex]!=null){
   View tab=iconsBar[pillIndex];
   if(tab.getWidth()>0)setPagePill(tab.getLeft()+d(2),tab.getTop()+tab.getHeight()/2-d(19),tab.getWidth()-d(4),d(38));
  }
  if(monitorPill!=null)for(TabIcon i:iconsBar)if(i!=null&&i.target==5&&i.getWidth()>0){
   pillLayout(monitorPill,i.getLeft()+d(2),i.getTop()+i.getHeight()/2-d(19),i.getWidth()-d(4),d(38));break;
  }
 }
 void movePagePill(int idx,boolean animate){
  TabIcon tab=iconsBar[idx];if(tab==null||tab.getWidth()<=0){pillIndex=idx;return;}
  int l=tab.getLeft()+d(2),t=tab.getTop()+tab.getHeight()/2-d(19),w=tab.getWidth()-d(4),h=d(38);
  boolean had=pillIndex>=0&&pillW>0;int previous=pillIndex;
  if(pillAnim!=null){ValueAnimator old=pillAnim;pillAnim=null;old.cancel();}
  if(!animate||!had||previous==idx){setPagePill(l,t,w,h);pillIndex=idx;return;}
  final int startL=pillL,startW=pillW,targetL=l,targetW=w;
  pillIndex=idx;pillLayout(pagePill,l,t,w,h);pagePill.setPivotX(0f);pagePill.setPivotY(0f);
  pagePill.setTranslationX(startL-l);pagePill.setTranslationY(0f);pagePill.setScaleX((float)startW/w);pagePill.setScaleY(1f);pagePill.setAlpha(1f);
  ValueAnimator next=ValueAnimator.ofFloat(0f,1f);
  next.setDuration(330);next.setInterpolator(new android.view.animation.OvershootInterpolator(1.15f));
  next.addUpdateListener(a->{
   float f=(Float)a.getAnimatedValue();
   float dx=(startL-targetL)*(1f-f);
   float sx=1f+(((float)startW/targetW)-1f)*(1f-f);
   pagePill.setTranslationX(dx);pagePill.setScaleX(sx);
   pillL=Math.round(targetL+dx);pillW=Math.round(targetW*sx);
  });
  next.addListener(new AnimatorListenerAdapter(){
   @Override public void onAnimationEnd(Animator animation){if(pillAnim==next){pillAnim=null;snapPills();}}
  });
  pillAnim=next;next.start();
 }
 TextView taskCount;
 LinearLayout panel(int bg){
  LinearLayout x=box(true);x.setBackground(shape(bg,19));x.setPadding(d(16),d(13),d(16),d(13));return x;
 }

  TextView floatButton,guide;
  boolean appSortByName;
  TextView appSortButton,appAllButton,appClearButton,appSaveButton,appCleanButton,compileStopButton;
  final ArrayList<View> appActionViews=new ArrayList<>();
  final ArrayList<Integer> appActionOps=new ArrayList<>();
 boolean waitingOverlay;
 void startFloat(){
  if(FloatMeter.active){stopService(new Intent(this,FloatMeter.class));status.postDelayed(this::syncFloat,350);return;}
  if(api==null){toast("请先启用内置 Root 或连接 Shizuku");connect(true);return;}
  if(!Settings.canDrawOverlays(this)){
   new AlertDialog.Builder(this).setTitle("在其他应用上显示帧迹").setMessage("请在系统设置里找到「帧迹」，允许显示悬浮窗。返回后会开启监测。\n\n只读取性能指标和前台窗口标识，不录屏。点 × 可随时停止。").setPositiveButton("打开设置",(x,y)->{
    waitingOverlay=true;try{startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));}catch(Exception e){waitingOverlay=false;toast("请在设置里搜索悬浮窗");}
   }).setNegativeButton("取消",null).show();return;
  }
   boolean rec=requestRecording;
   if(!pref.getBoolean("hud_window",true)&&!pref.getBoolean("fps_window",true))pref.edit().putBoolean("hud_window",true).putBoolean("fps_window",true).apply();
   FloatMeter.remote=api;startForegroundService(new Intent(this,FloatMeter.class).setAction(rec?"record":"show"));requestRecording=false;
   Toast.makeText(this,rec?"正在录制；长按悬浮条或单击帧率浮标可停止":"轻点展开 / 收起，长按悬浮条录制；帧率浮标可拖动、单击录制",Toast.LENGTH_SHORT).show();
   status.postDelayed(this::syncFloat,400);
 }
 void syncFloat(){
  boolean active=FloatMeter.active;
  previousActive=active;
  if(floatButton!=null)floatButton.setText(active?"关闭悬浮窗":"开启悬浮窗");
  if(lab!=null)lab.updateLabels();
  for(TabIcon i:iconsBar)if(i!=null)i.animateActive(i.isActive(),true);
  updateMonitorPill(true);
 }
 /** Called by FloatMeter on the UI thread after its real active state changes. */
 static void onHudStateChanged(){
  Main a=ui;
  if(a!=null)a.runOnUiThread(a::syncFloat);
 }
 void spotlight(LinearLayout parent){
  LinearLayout strip=box(false);strip.setPadding(d(20),d(15),d(17),d(15));
  GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{AppTheme.tone(0xffcfeee3,0xff204e43),AppTheme.tone(0xffebf3dd,0xff204e43),AppTheme.tone(0xffffe9dc,0xff442f26)});bg.setCornerRadius(d(26));strip.setBackground(bg);
  LinearLayout left=box(true);
  add(left,txt("悬浮监测",22,INK,true),-1,34,0,0);
  add(left,txt("切到游戏也能看帧率。拖动换位置，轻点只看 FPS，点 × 关闭。",14,AppTheme.tone(0xff445c58,0xffacbfb9),false),-1,-2,0,0);
  add(strip,left,0,-2,1,3);
  add(strip,floatButton=button("开启悬浮窗",DARK,-1,v->startFloat()),128,48,0,4);
  add(parent,strip,-1,-2,0,6);
 }
 void actionsPanel(){
  LinearLayout summary=panel(DARK);
  add(summary,txt("批量操作",12,0xffb7dfd2,true),-1,-2,0,0);
  add(summary,selected=txt("先选择应用",20,-1,true),-1,32,0,0);
  add(summary,guide=txt("勾选应用后，再选择要做的操作。",13,0xffc2e6da,false),-1,-2,0,2);
  appCleanButton=button("一键清理运行中应用",0xffffaa63,0xff143b33,v->cleanupRunning());
  add(summary,appCleanButton,-1,42,0,5);
  compileStopButton=button("停止后续（当前应用会完成）",AppTheme.tone(0xffffd4a8,0xff442f26),0xff552c16,v->requestCompileStop());
  add(summary,compileStopButton,-1,42,0,5);
  compileStopButton.setVisibility(View.GONE);
  add(side,summary,-1,-2,0,5);
  String[] notes={"","回收闲置进程，应用可以再次启动","停止整个应用，可能中断任务","腾出存储空间，不会增加运行内存","持续减少后台活动，通知可能延迟","撤销帧迹保存的后台限制"};
  String[] glyphs={"释","限","清","停","复"};
  int[] badgeBg={AppTheme.tone(0xffdceee6,0xff204e43),AppTheme.tone(0xffdfeaf5,0xff263d50),AppTheme.tone(0xffffefcf,0xff442f26),AppTheme.tone(0xffffe0d7,0xff442f26),AppTheme.tone(0xffe9e3f4,0xff38344d)};
  int[] badgeInk={AppTheme.tone(0xff1f735e,0xff8debcc),AppTheme.tone(0xff346593,0xffb0cbff),AppTheme.tone(0xff986917,0xffffc09b),AppTheme.tone(0xffa5412a,0xffffc09b),AppTheme.tone(0xff62518b,0xffb0cbff)};
  int[] ops={1,4,3,2,5};
  appActionViews.clear();appActionOps.clear();
  for(int idx=0;idx<glyphs.length;idx++){
   int op=ops[idx];
   LinearLayout r=box(false);r.setBackground(shape(WHITE,18));r.setPadding(d(12),d(9),d(12),d(9));
   TextView badge=txt(glyphs[idx],16,badgeInk[idx],true);badge.setGravity(Gravity.CENTER);badge.setBackground(shape(badgeBg[idx],12));
   add(r,badge,38,38,0,0);
   LinearLayout text=box(true);add(text,txt(actions[op],16,op==2?AppTheme.tone(0xffa73e26,0xffffc09b):INK,true),-1,26,0,0);
   add(text,txt(notes[op],13,SOFT,false),-1,-2,0,0);add(r,text,0,-2,1,8);
   add(r,txt("›",24,AppTheme.tone(DARK,0xffb4f0db),false),18,36,0,0);r.setOnClickListener(v->confirm(op));
   appActionViews.add(r);appActionOps.add(op);add(side,r,-1,-2,0,4);
  }
  appSaveButton=button("保存选择为常用方案",DARK,-1,v->go(3));add(side,appSaveButton,-1,44,0,5);
  add(side,button("操作说明与恢复方法",BG,SOFT,v->help()),-1,42,0,3);
 }

 String fmt(String f,double x){return String.format(Locale.US,f,x);}
 protected void onPause(){live=false;pager.stop();pages.removeCallbacks(warm);procHandler.removeCallbacks(procTick);if(lab!=null)lab.pauseBatteryLive();super.onPause();}

 static class Proc{int pid,parent,uid,kb;String name,state;double cpuTime=-1,cpu=-1,net=-1;}
 ArrayList<Proc> procs=new ArrayList<>(),visible=new ArrayList<>();
 Map<Integer,Item> owners=new HashMap<>();
 Map<Integer,Proc> byPid=new HashMap<>();
 EditText find;
 int procTab=1,procSortKey=0;
 boolean procSortAsc,procWide,procLoading;
 ProcessRows tasks;
 final TextView[] procTabs=new TextView[4];
 ListView procList;
 TextView procHeadName,procHeadCpu,procHeadMem,procHeadNet;
 final ProcessHistory processHistory=new ProcessHistory();
 ProcessSpark activeSpark;
 long procCpuAt;
 final Map<Integer,Double> procCpuLast=new HashMap<>();
 long procNetAt;
 final Map<Integer,Long> procNetLast=new HashMap<>();
 final Handler procHandler=new Handler(Looper.getMainLooper());
 final Runnable procTick=new Runnable(){public void run(){if(page==2&&!procLoading)loadProc();}};
 void tasksPage(){
  taskPage=box(true);
  LinearLayout header=box(false);
  LinearLayout heading=box(true);
  add(heading,txt("进程管理",24,INK,true),-1,36,0,0);
  add(heading,taskCount=txt("正在读取进程快照…",12,SOFT,false),-1,-2,0,0);
  add(header,heading,0,-2,1,3);
  add(header,button("刷新",WHITE,INK,v->loadProc()),58,40,0,3);
  add(taskPage,header,-1,-2,0,1);
  add(taskPage,txt("实时采样 · 每 2 秒自动刷新 · 点击列头排序 · 点击进程查看详情",12,SOFT,false),-1,-2,0,7);
  find=new EditText(this);find.setHint("按进程名、应用名、PID 或 UID 搜索");find.setTextSize(15);find.setSingleLine();find.setBackground(shape(WHITE,13));find.setPadding(d(14),0,0,0);
  add(taskPage,find,-1,44,0,1);
  find.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int b,int c){}public void onTextChanged(CharSequence s,int a,int b,int c){filterProc();}public void afterTextChanged(Editable e){}});
  SectionRail bar=procRail=new SectionRail(this,procTab);
  String[] names={"全部","应用","系统","保护"};
  for(int j=0;j<4;j++){int k=j;procTabs[j]=button(names[j],BG,INK,v->selectProcFilter(k,true,0));add(bar,procTabs[j],0,39,1,2);}
  procRail.select(procTab,false);add(taskPage,bar,-1,-2,0,0);
  LinearLayout legend=box(false);
  TextView lc=txt("CPU 高占用",11,HOT_CPU_INK,true);lc.setGravity(Gravity.CENTER);lc.setBackground(shape(HOT_CPU_BG,8));lc.setPadding(d(6),d(2),d(6),d(2));add(legend,lc,-2,-2,0,2);
  TextView lm=txt("内存 高占用",11,HOT_MEM_INK,true);lm.setGravity(Gravity.CENTER);lm.setBackground(shape(HOT_MEM_BG,8));lm.setPadding(d(6),d(2),d(6),d(2));add(legend,lm,-2,-2,0,2);
  TextView ln=txt("网络 高占用",11,HOT_NET_INK,true);ln.setGravity(Gravity.CENTER);ln.setBackground(shape(HOT_NET_BG,8));ln.setPadding(d(6),d(2),d(6),d(2));add(legend,ln,-2,-2,0,2);
  TextView note=txt("当前列表各类前 3 · 网络按 UID",10,SOFT,false);note.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);add(legend,note,0,-2,1,2);
  add(taskPage,legend,-1,-2,0,6);
   procWide=metrics.widthDp>=760;
  procSortKey=pref.getInt("proc_sort_key",0);procSortAsc=pref.getBoolean("proc_sort_asc",false);
  if(procSortKey<0||procSortKey>4||procSortKey==3){procSortKey=0;procSortAsc=false;}
  LinearLayout columns=box(false);columns.setBackground(shape(AppTheme.tone(0xffe2ebe6,0xff243834),10));columns.setPadding(d(8),d(2),d(6),d(2));
  add(columns,new View(this),30,1,0,2);
  procHeadName=txt("进程",11,AppTheme.tone(DARK,0xffb4f0db),true);procHeadName.setGravity(Gravity.CENTER_VERTICAL);procHeadName.setOnClickListener(v->sortProc(2));add(columns,procHeadName,0,32,1,3);
  procHeadCpu=txt("CPU",11,HOT_CPU_INK,true);procHeadCpu.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);procHeadCpu.setOnClickListener(v->sortProc(1));add(columns,procHeadCpu,58,32,0,0);
  procHeadMem=txt("内存",11,HOT_MEM_INK,true);procHeadMem.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);procHeadMem.setOnClickListener(v->sortProc(0));add(columns,procHeadMem,86,32,0,0);
  procHeadNet=txt("网络",11,HOT_NET_INK,true);procHeadNet.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);procHeadNet.setOnClickListener(v->sortProc(4));add(columns,procHeadNet,76,32,0,0);
  if(procWide){
   TextView uh=txt("UID",11,SOFT,true);uh.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);add(columns,uh,58,32,0,0);
   TextView sh=txt("状态",11,SOFT,true);sh.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);add(columns,sh,52,32,0,0);
  }
  add(taskPage,columns,-1,-2,0,2);
  updateProcHeadings();
  add(taskPage,stack(false),-1,0,1,1);
 }
 class ProcessRows extends BaseAdapter {
   int stamp=-1;ArrayList<Proc> visible=new ArrayList<>();int[] masks=new int[0];
   public int getCount(){return visible.size();}
   public Object getItem(int n){return visible.get(n);}
   public long getItemId(int n){return visible.get(n).pid;}
   public View getView(int n,View old,ViewGroup par){
    Proc p=visible.get(n);Item i=owners.get(p.uid);
     LinearLayout row=box(false);row.setBackgroundColor(i!=null&&i.guard?AppTheme.tone(0xfff4faf6,0xff1b2827):WHITE);row.setPadding(d(8),d(3),d(6),d(3));
     if(i!=null){ImageView iconView=new ImageView(Main.this);iconView.setImageDrawable(icon(i.p));add(row,iconView,30,30,0,2);}
     else{TextView badge=txt("系",12,SOFT,true);badge.setGravity(Gravity.CENTER);badge.setBackground(shape(AppTheme.tone(0xffe4ece8,0xff243834),8));add(row,badge,30,30,0,2);}
     TextView title=txt("",15,INK,true);title.setText(procTableName(p,i));title.setSingleLine();title.setEllipsize(TextUtils.TruncateAt.END);add(row,title,0,36,1,3);
    int mask=n<masks.length?masks[n]:0;
    boolean hotCpu=(mask&ProcHighlight.CPU)!=0;
    TextView cpu=txt(p.cpu<0?"—":fmt("%.1f%%",p.cpu),12,hotCpu?HOT_CPU_INK:p.cpu<0?SOFT:INK,hotCpu);cpu.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
    if(hotCpu){cpu.setBackground(shape(HOT_CPU_BG,9));cpu.setPadding(d(5),0,d(5),0);}add(row,cpu,58,36,0,0);
    String memory=p.kb>=1048576?fmt("%.2f GB",p.kb/1048576.):fmt("%.1f MB",p.kb/1024.);
    boolean hotMem=(mask&ProcHighlight.MEMORY)!=0;
    TextView mem=txt(memory,12,hotMem?HOT_MEM_INK:INK,hotMem);mem.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
    if(hotMem){mem.setBackground(shape(HOT_MEM_BG,9));mem.setPadding(d(5),0,d(5),0);}add(row,mem,86,36,0,0);
    boolean hotNet=(mask&ProcHighlight.NETWORK)!=0;
    TextView net=txt(ProcHighlight.formatRate(p.net),11,hotNet?HOT_NET_INK:p.net<0?SOFT:INK,hotNet);net.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
    if(hotNet){net.setBackground(shape(HOT_NET_BG,9));net.setPadding(d(4),0,d(4),0);}add(row,net,76,36,0,0);
     if(procWide){
      TextView uid=txt(String.valueOf(p.uid),12,SOFT,false);uid.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);add(row,uid,58,36,0,0);
      TextView state=txt(procStateName(p.state),12,SOFT,false);state.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);add(row,state,52,36,0,0);
     }
     row.setOnClickListener(v->tree(p));return row;
    }

 }
 String procName(Proc p){
  Item i=owners.get(p.uid);return i==null?p.name:i.name;
 }
 CharSequence procTableName(Proc p,Item i){
  String title=procName(p);String extra=p.name;
  if(i!=null&&i.guard)extra+="  ·  已保护";
  if(extra.equals(title))return title;
  android.text.SpannableStringBuilder sb=new android.text.SpannableStringBuilder(title);
  int start=sb.length();sb.append("  ").append(extra);
  sb.setSpan(new android.text.style.RelativeSizeSpan(0.78f),start,sb.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
  sb.setSpan(new android.text.style.ForegroundColorSpan(SOFT),start,sb.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
  return sb;
 }
 void updateProcHeadings(){
  if(procHeadName==null)return;
 procHeadName.setText("进程"+(procSortKey==2?(procSortAsc?" ↑":" ↓"):""));
 procHeadCpu.setText("CPU"+(procSortKey==1?(procSortAsc?" ↑":" ↓"):""));
 procHeadMem.setText("内存"+(procSortKey==0?(procSortAsc?" ↑":" ↓"):""));
 procHeadNet.setText("网络"+(procSortKey==4?(procSortAsc?" ↑":" ↓"):""));
 }
 void sortProc(int key){
  if(procSortKey==key)procSortAsc=!procSortAsc;
 else{procSortKey=key;procSortAsc=key==2;}
  pref.edit().putInt("proc_sort_key",procSortKey).putBoolean("proc_sort_asc",procSortAsc).apply();
  updateProcHeadings();filterProc();
 }
 double parseCpuSeconds(String s){
  try{
   double days=0;int dash=s.indexOf('-');if(dash>0){days=Double.parseDouble(s.substring(0,dash));s=s.substring(dash+1);}
   double seconds=0;for(String part:s.split(":"))seconds=seconds*60+Double.parseDouble(part);
   return seconds+days*86400;
  }catch(Exception e){return -1;}
 }
 String procStateName(String state){
  if(state==null||state.isEmpty())return "未知";
  switch(state.charAt(0)){
   case 'R':return "运行";
   case 'S':return "睡眠";
   case 'D':return "等待 I/O";
   case 'Z':return "僵尸";
   case 'T':case 't':return "停止";
   case 'I':return "空闲";
   default:return state;
  }
 }
 void loadProc(){
  if(procLoading)return;
   if(api==null){taskCount.setText("请先启用内置 Root 或连接 Shizuku，再点刷新");return;}
  procLoading=true;if(procs.isEmpty())taskCount.setText("正在读取进程快照…");
  final IBridge remote=api;
  worker.execute(()->{
   ArrayList<Proc> out=new ArrayList<>();String error="";
   try{for(String row:remote.call(9,"",0).split("\n")){
    String[] c=row.trim().split("\\s+",7);if(c.length!=7||!c[0].matches("\\d+"))continue;
   Proc p=new Proc();p.uid=Integer.parseInt(c[0]);p.pid=Integer.parseInt(c[1]);p.parent=Integer.parseInt(c[2]);p.kb=Integer.parseInt(c[3]);p.state=c[4];p.cpuTime=parseCpuSeconds(c[5]);p.name=c[6];out.add(p);
   }}catch(Exception e){error=e.toString();}
   Map<Integer,Long> netNow=new HashMap<>();boolean netOk=false;
   try{
    String reply=remote.call(28,"",0);netOk=true;
    for(String row:reply.split("\n")){
     String[] c=row.trim().split("\\s+");if(c.length!=2)continue;
     try{long uid=Long.parseLong(c[0]);if(uid<0||uid>Integer.MAX_VALUE)continue;netNow.put((int)uid,Long.parseLong(c[1]));}catch(NumberFormatException ignored){}
    }
   }catch(Exception ignored){}
   long at=android.os.SystemClock.elapsedRealtime();double dt=(at-procCpuAt)/1000.0;
   if(procCpuAt>0&&dt>0.2&&dt<20){
    for(Proc p:out){Double old=procCpuLast.get(p.pid);if(old!=null&&p.cpuTime>=0&&old>=0){double pct=(p.cpuTime-old)/dt*100;if(pct>=0&&pct<3200)p.cpu=pct;}}
   }
   procCpuAt=at;procCpuLast.clear();for(Proc p:out)if(p.cpuTime>=0)procCpuLast.put(p.pid,p.cpuTime);
   if(procNetAt>0&&dt>0.2&&dt<20&&netOk){
    for(Proc p:out){
     Long old=procNetLast.get(p.uid),fresh=netNow.get(p.uid);
     if(old!=null&&fresh!=null&&fresh>=old){double rate=(fresh-old)/dt;if(rate>=0&&Double.isFinite(rate))p.net=rate;}
     else if(old==null&&fresh==null)p.net=0;
    }
   }
   if(netOk){procNetAt=at;procNetLast.clear();procNetLast.putAll(netNow);}
   Collections.sort(out,(a,b)->Integer.compare(b.kb,a.kb));
   String err=error;
   runOnUiThread(()->{Runnable apply=()->{procLoading=false;if(isDestroyed())return;if(out.isEmpty()&&!err.isEmpty()){taskCount.setText("读取失败，点刷新重试");report("读取失败",err);return;}procs=out;for(Proc x:out)processHistory.push(at,x.pid,x.name,x.uid,x.cpuTime,x.cpu,x.kb,x.net);processHistory.end(at);if(activeSpark!=null)activeSpark.invalidate();byPid.clear();for(Proc p:out)byPid.put(p.pid,p);filterProc();procHandler.removeCallbacks(procTick);if(live&&page==2)procHandler.postDelayed(procTick,2000);};if(pager.moving())pendingProc=apply;else apply.run();});
  });
 }
 void filterProc(){
  owners.clear();for(Item i:all)owners.put(i.uid,i);
  procGeneration++;tasks.masks=fillProc(visible,procTab);procLabels();tasks.notifyDataSetChanged();queueWarm();
 }
 int[] fillProc(ArrayList<Proc> visible,int procTab){
  String query=find.getText().toString().trim().toLowerCase(Locale.ROOT);visible.clear();
  for(Proc p:procs){Item i=owners.get(p.uid);
   boolean inScope=procTab==0||procTab==1&&i!=null||procTab==2&&i==null||procTab==3&&i!=null&&i.guard;
   if(!inScope)continue;
   if(query.isEmpty()||(p.name+" "+p.pid+" "+p.uid+" "+(i==null?"":i.name+" "+i.p)).toLowerCase(Locale.ROOT).contains(query))visible.add(p);
  }
  final int sortKey=procSortKey;final int direction=procSortAsc?1:-1;
  Collections.sort(visible,(a,b)->{
   int c;
   switch(sortKey){
    case 1:c=Double.compare(a.cpu,b.cpu);break;
    case 2:c=procName(a).compareToIgnoreCase(procName(b));break;
    case 4:c=Double.compare(a.net,b.net);break;
    default:c=Long.compare(a.kb,b.kb);
   }
   if(c==0)c=a.name.compareToIgnoreCase(b.name);
   if(c==0)c=Integer.compare(a.pid,b.pid);
   return direction*c;
  });
  double[] cpu=new double[visible.size()],mem=new double[visible.size()],net=new double[visible.size()];int[] uid=new int[visible.size()];
  for(int i=0;i<visible.size();i++){Proc p=visible.get(i);cpu[i]=p.cpu;mem[i]=p.kb;net[i]=p.net;uid[i]=p.uid;}
  return ProcHighlight.masks(cpu,mem,net,uid);
 }
 void procLabels(){
  int appCount=0,systemCount=0,guardCount=0;
  for(Proc p:procs){Item i=owners.get(p.uid);if(i==null)systemCount++;else{appCount++;if(i.guard)guardCount++;}}
  procTabs[0].setText("全部 "+procs.size());procTabs[1].setText("应用 "+appCount);procTabs[2].setText("系统 "+systemCount);procTabs[3].setText("保护 "+guardCount);
  procRail.select(procTab,false);
   if(api==null)taskCount.setText("请先启用内置 Root 或连接 Shizuku，再点刷新");
  else if(procs.isEmpty())taskCount.setText("尚未读取到进程，点刷新重试");
  else taskCount.setText("共 "+procs.size()+" 个进程   ·   当前 "+visible.size()+" 个");
 }
 void branch(Proc p,String pad,StringBuilder b,int depth){
  b.append(pad+"└ "+p.name+"  ["+p.pid+"]\n");if(depth>10)return;
  for(Proc child:procs)if(child.parent==p.pid&&child!=p)branch(child,pad+"    ",b,depth+1);
 }
 void tree(Proc p){
  Item i=owners.get(p.uid);StringBuilder b=new StringBuilder();
  if(!p.name.equals(procName(p)))b.append("所属应用  "+procName(p)+"\n");
  b.append("进程名  "+p.name+"\nPID "+p.pid+"   ·   UID "+p.uid+"   ·   状态 "+procStateName(p.state)+" ("+p.state+")\nCPU "+(p.cpu<0?"首次采样":fmt("%.1f%%",p.cpu))+"   ·   内存 "+fmt("%.1f MB",p.kb/1024.)+"\n网络 "+ProcHighlight.formatRate(p.net)+"（按 UID 汇总）\n\n");
  Proc parent=byPid.get(p.parent);b.append("父子关系\n父进程  "+(parent==null?"—":parent.name+"  ["+parent.pid+"]")+"\n");branch(p,"  ",b,0);
  AlertDialog.Builder d=new AlertDialog.Builder(this).setTitle(procName(p)).setNegativeButton("关闭",null);
  if(i!=null){
   ArrayList<Proc> group=new ArrayList<>();long total=0;for(Proc q:procs)if(q.uid==p.uid){group.add(q);total+=q.kb;}
   Collections.sort(group,(x,y)->Integer.compare(y.kb,x.kb));
   b.append("\n同应用进程组  ·  "+group.size()+" 个  ·  合计 "+fmt("%.1f MB",total/1024.)+"\n");
   for(Proc q:group)b.append((q.pid==p.pid?"  ▸ ":"    ")+q.name+"  ["+q.pid+"]"+fmt("   %.1f MB\n",q.kb/1024.));
   b.append("\n包名  "+i.p+"\n");
   d.setNeutralButton("应用详情",(dlg,w)->startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+i.p))));
   if(!i.guard){
    b.append("\n强停整组会结束该应用及其服务，可能丢失未保存内容、中断通知；不会结束系统父进程或其他应用。");
    d.setPositiveButton("强停整组",(dlg,w)->{
      if(busy||compileActive||i.guard)return;
     new AlertDialog.Builder(this).setTitle("强停 "+i.name+"？").setMessage("操作对象为整个应用 "+i.p+"，包括快照后新建的应用进程。通知可能暂时停止。").setNegativeButton("取消",null).setPositiveButton("确认强停",(z,j)->runBatch(2,new ArrayList<>(Collections.singletonList(i)))).show();
    });
   }else b.append("\n应用已保护，不会参与批量操作；可在应用页中调整保护状态。");
  }else b.append("\n系统、隔离或未识别进程仅供查看。");
  LinearLayout content=box(true);
  int gap=d(16);content.setPadding(gap,0,gap,0);
  ProcessHistory.Series history=processHistory.series.get(p.pid);
  if(history!=null){
   add(content,txt("最近 30 次采样   ·   仅保留本次查看期间的数据",12,SOFT,false),-1,-2,0,5);
   activeSpark=new ProcessSpark(this,history);add(content,activeSpark,-1,240,0,3);
  }
  TextView info=txt(b.toString(),14,INK,false);info.setTextIsSelectable(true);add(content,info,-1,-2,0,6);
  ScrollView scroller=new ScrollView(this);scroller.addView(content);
  AlertDialog dialog=d.setView(scroller).create();dialog.setOnDismissListener(v->activeSpark=null);dialog.show();
 }
 int sceneGeneration=-1;
 void sceneList(){
  sceneGeneration=appGeneration;
  sceneRoot.removeAllViews();
  add(sceneRoot,txt("常用方案",23,INK,true),-1,44,0,6);
  add(sceneRoot,txt("在应用页中勾选应用，再回到这里保存。载入只会勾选名单，执行前可再次检查。",14,SOFT,false),-1,-2,0,6);
  String[] titles={"游戏前清理","日常精简","待机省电"};
  String[] hints={"建议释放内存，保留游戏和语音应用","选择不常用的应用，按需回收","限制不需要通知的应用，使用后可恢复"};
  for(int n=0;n<3;n++){
   String key="scene/"+n;Set<String> saved=pref.getStringSet(key,Collections.emptySet());
   LinearLayout card=panel(WHITE);add(card,txt(titles[n]+"    /    "+saved.size()+" 项",18,INK,true),-1,34,0,1);
   add(card,txt(hints[n],14,SOFT,false),-1,-2,0,2);
   ArrayList<String> labels=new ArrayList<>();for(Item i:all)if(saved.contains(i.p))labels.add(i.name);
   TextView names=txt(labels.isEmpty()?"尚未保存":TextUtils.join("、",labels),13,SOFT,false);names.setMaxLines(2);names.setEllipsize(TextUtils.TruncateAt.END);add(card,names,-1,-2,0,5);
   LinearLayout controls=box(false);
   add(controls,button("保存当前 "+chosen.size()+" 项",BG,INK,v->{
    if(chosen.isEmpty()){toast("请先在应用页中勾选");return;}
    new AlertDialog.Builder(this).setTitle("保存当前选择？").setMessage("将覆盖这份名单，不修改系统设置。").setNegativeButton("取消",null).setPositiveButton("保存",(x,y)->{pref.edit().putStringSet(key,new HashSet<>(chosen)).apply();sceneList();}).show();
   }),0,42,1,3);
   add(controls,button("载入并检查",DARK,-1,v->{
    if(saved.isEmpty()){toast("该名单为空");return;}
    search.setText("");list.setVisibility(View.INVISIBLE);list=appPages[0];adapter=(Rows)list.getAdapter();shown=((Rows)adapter).shown;list.setVisibility(View.VISIBLE);tab=0;chosen.clear();for(Item i:all)if(!i.guard&&saved.contains(i.p))chosen.add(i.p);filter();go(1);toast("已选 "+chosen.size()+" 项，自动跳过受保护应用");
   }),0,42,1,3);add(card,controls,-1,-2,0,1);add(sceneRoot,card,-1,-2,0,6);
  }
 }

 Board board;FeatureHub hub;TabIcon[] iconsBar=new TabIcon[8];
 void launchScene(){
  try{
   Intent i=getPackageManager().getLaunchIntentForPackage("com.omarea.vtools");if(i==null)throw new IllegalStateException();
   startActivity(i);
  }catch(Exception e){toast("未找到可启动的 Scene");}
 }
 void autoCheckUpdates(){
  if(updateChecking||!pref.getBoolean("auto_update_check",true))return;
  long now=System.currentTimeMillis(),last=pref.getLong("update_last_check_at",0);
  if(last>0&&now>=last&&now-last<UPDATE_CHECK_INTERVAL_MS)return;
  checkUpdates(false);
 }
 void toggleAutoUpdate(){
  boolean on=!pref.getBoolean("auto_update_check",true);
  pref.edit().putBoolean("auto_update_check",on).apply();
  toast(on?"已开启每 24 小时自动检查更新":"已关闭自动检查更新");
 }
 void checkUpdates(boolean manual){
  if(updateChecking){if(manual)toast("正在检查更新…");return;}
  updateChecking=true;if(manual)toast("正在检查更新…");
  final long attempt=System.currentTimeMillis();
  new Thread(()->{
   UpdateChecker.Info found=null;String error=null;
   try{found=UpdateChecker.fetch(Main.this);}catch(Throwable t){error=t.getMessage();if(error==null||error.isEmpty())error=t.toString();}
   final UpdateChecker.Info info=found;final String failure=error;
   runOnUiThread(()->{
    updateChecking=false;if(isDestroyed())return;
    pref.edit().putLong("update_last_check_at",attempt).apply();
    if(failure!=null){if(manual)report("检查更新失败",failure+"\n\n请检查网络连接后重试。");return;}
    if(!info.newer()){if(manual)toast("已是最新版本  "+info.version);return;}
    if(!manual&&info.tag.equals(pref.getString("update_skipped_tag","")))return;
    String size=info.apkSize>0?String.format(Locale.US,"%.1f MB",info.apkSize/1048576.0):"";
    StringBuilder body=new StringBuilder("当前版本  "+info.currentVersion+"\n最新版本  "+info.version);
    if(!size.isEmpty())body.append("  ·  ").append(size);
    String notes=info.notes.replace("\r","").trim();
    if(notes.length()>1500)notes=notes.substring(0,1500)+"…";
    if(!notes.isEmpty())body.append("\n\n").append(notes);
    AlertDialog.Builder d=new AlertDialog.Builder(this)
     .setTitle("发现新版本  "+info.version).setMessage(body.toString())
     .setPositiveButton(info.canInstallInApp()?"下载并安装":"查看发布页",(x,y)->{
      if(info.canInstallInApp())requestUpdateInstall(info);else openUpdateLink(info.releaseUrl);
     })
     .setNeutralButton("查看发布页",(x,y)->openUpdateLink(info.releaseUrl));
    if(manual)d.setNegativeButton("关闭",null);
    else d.setNegativeButton("稍后",(x,y)->pref.edit().putString("update_skipped_tag",info.tag).apply());
    d.show();
   });
  },"framescope-update-check").start();
 }
 void openUpdateLink(String url){
  try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}
  catch(Exception e){toast("无法打开浏览器："+e.getMessage());}
 }
 void requestUpdateInstall(UpdateChecker.Info info){
  if(activeUpdateDownload!=null){toast("更新正在下载，请稍候");return;}
  if(awaitingInstallPermission){toast("请先完成系统安装授权");return;}
  if(info==null||!info.canInstallInApp()){report("无法安全更新","此版本发布信息未提供有效的官方安装包大小和 SHA-256 摘要，帧迹不会下载无法校验的文件。");return;}
  if(!getPackageManager().canRequestPackageInstalls()){
   pendingUpdateInfo=info;
   new AlertDialog.Builder(this).setTitle("允许帧迹安装更新")
    .setMessage("下载完成后会打开 Android 系统安装确认界面。\n\n首次使用需要在系统页面为「帧迹」开启「允许安装未知应用」。该权限只用于安装你确认的官方更新，帧迹不会修改其他系统设置，也不会静默安装。")
    .setPositiveButton("前往授权",(d,w)->openUpdatePermissionSettings())
    .setNegativeButton("取消",(d,w)->pendingUpdateInfo=null).show();
   return;
  }
  startUpdateDownload(info);
 }
 void openUpdatePermissionSettings(){
  if(pendingUpdateInfo==null)return;
  awaitingInstallPermission=true;
  try{startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())));}
  catch(Exception e){awaitingInstallPermission=false;report("无法打开安装授权","请手动在系统设置中允许帧迹安装未知应用。\n"+e.getMessage());}
 }
 void returnFromUpdatePermission(){
  if(!awaitingInstallPermission)return;
  awaitingInstallPermission=false;
  UpdateChecker.Info info=pendingUpdateInfo;if(info==null)return;
  if(getPackageManager().canRequestPackageInstalls()){
   if(readyUpdateFile!=null&&readyUpdateFile.isFile()&&info==readyUpdateInfo){
    File apk=readyUpdateFile;readyUpdateFile=null;readyUpdateInfo=null;pendingUpdateInfo=null;openVerifiedUpdate(apk,info);
   }else{pendingUpdateInfo=null;startUpdateDownload(info);}
  }else{
   new AlertDialog.Builder(this).setTitle("尚未允许安装")
    .setMessage("系统返回后，帧迹仍不能请求安装未知应用。更新尚未下载或安装，当前版本没有改变。你可以在系统页面为帧迹开启「允许安装未知应用」后重试。")
    .setPositiveButton("再次授权",(d,w)->openUpdatePermissionSettings())
    .setNegativeButton("取消",(d,w)->pendingUpdateInfo=null).show();
  }
 }
 String updateSize(long bytes){
  if(bytes<1024)return bytes+" B";
  if(bytes<1048576)return String.format(Locale.US,"%.0f KB",bytes/1024.0);
  return String.format(Locale.US,"%.2f MB",bytes/1048576.0);
 }
 void startUpdateDownload(UpdateChecker.Info info){
  if(activeUpdateDownload!=null||isDestroyed()||isFinishing())return;
  if(info==null||!info.canInstallInApp()){report("无法安全更新","此版本发布信息未提供有效的官方安装包大小和 SHA-256 摘要。");return;}
  if(!getPackageManager().canRequestPackageInstalls()){pendingUpdateInfo=info;openUpdatePermissionSettings();return;}
  readyUpdateFile=null;readyUpdateInfo=null;
  final UpdateDownloader[] holder=new UpdateDownloader[1];
  LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(d(22),d(14),d(22),d(6));
  TextView progressText=txt("正在连接 GitHub…",15,INK,true);panel.addView(progressText);
  ProgressBar progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(100);progress.setProgress(0);progress.setIndeterminate(true);
  panel.addView(progress,new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,d(14)));
  TextView progressDetail=txt("仅连接 GitHub 官方 Release · 完成后校验 SHA-256，再打开系统安装确认",12,SOFT,false);panel.addView(progressDetail);
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle("正在下载帧迹 "+info.version).setView(panel).setNegativeButton("取消下载",(x,y)->cancelUpdateDownload()).setCancelable(false).create();
  UpdateDownloader.Listener listener=new UpdateDownloader.Listener(){
   public void onProgress(long downloaded,long total){
    runOnUiThread(()->{
     UpdateDownloader self=holder[0];if(self==null||activeUpdateDownload!=self||isDestroyed()||isFinishing())return;
     int percent=(int)Math.max(0,Math.min(100,downloaded*100L/Math.max(1,total)));
     progress.setIndeterminate(false);progress.setProgress(percent);
     progressText.setText("正在下载更新  "+percent+"%");
     progressDetail.setText(updateSize(downloaded)+" / "+updateSize(total)+"  ·  完成后校验 SHA-256，再打开系统安装确认");
    });
   }
   public void onVerified(File apk){
    runOnUiThread(()->{
     UpdateDownloader self=holder[0];if(self==null||activeUpdateDownload!=self)return;
     activeUpdateDownload=null;dismissUpdateDownloadDialog();
     if(isDestroyed()||isFinishing())return;
     readyUpdateFile=apk;readyUpdateInfo=info;openVerifiedUpdate(apk,info);
    });
   }
   public void onFailed(String message){
    runOnUiThread(()->{
     UpdateDownloader self=holder[0];if(self==null||activeUpdateDownload!=self)return;
     activeUpdateDownload=null;dismissUpdateDownloadDialog();
     if(isDestroyed()||isFinishing())return;
     showUpdateDownloadError(info,message);
    });
   }
   public void onCancelled(){}
  };
  UpdateDownloader download=new UpdateDownloader(this,info,listener);holder[0]=download;
  activeUpdateDownload=download;updateDownloadDialog=dialog;dialog.show();download.start();
 }
 void dismissUpdateDownloadDialog(){
  AlertDialog dialog=updateDownloadDialog;updateDownloadDialog=null;
  if(dialog!=null&&dialog.isShowing())try{dialog.dismiss();}catch(Exception ignored){}
 }
 void cancelUpdateDownload(){cancelUpdateDownload(true);}
 void cancelUpdateDownload(boolean notify){
  UpdateDownloader d=activeUpdateDownload;activeUpdateDownload=null;
  dismissUpdateDownloadDialog();
  if(d!=null)d.cancel();
  if(notify&&!isDestroyed()&&!isFinishing())toast("已取消更新下载");
 }
 void showUpdateDownloadError(UpdateChecker.Info info,String message){
  String detail=message==null||message.trim().isEmpty()?"未知错误":message;
  new AlertDialog.Builder(this).setTitle("更新下载失败")
   .setMessage(detail+"\n\n当前版本没有改变；未通过完整性校验的文件不会交给安装器。")
   .setPositiveButton("重试",(d,w)->startUpdateDownload(info))
   .setNegativeButton("关闭",null)
   .setNeutralButton("查看发布页",(d,w)->openUpdateLink(info.releaseUrl)).show();
 }
 void openVerifiedUpdate(File apk,UpdateChecker.Info info){
  if(apk==null||!apk.isFile()){report("无法安装更新","已校验的安装包不存在，请重新下载。");return;}
  if(!getPackageManager().canRequestPackageInstalls()){
   pendingUpdateInfo=info;
   new AlertDialog.Builder(this).setTitle("安装包已校验")
    .setMessage("帧迹 "+info.version+" 已下载并通过 SHA-256 校验。需要允许帧迹安装未知应用，才能打开系统安装确认界面。")
    .setPositiveButton("前往授权",(d,w)->openUpdatePermissionSettings())
    .setNegativeButton("取消",(d,w)->pendingUpdateInfo=null).show();
   return;
  }
  try{
   Uri uri=UpdateFileProvider.uriForFile(this);
   Intent install=new Intent(Intent.ACTION_VIEW);
   install.setDataAndType(uri,UpdateFileProvider.MIME_APK);
   install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_ACTIVITY_NEW_TASK);
   install.setClipData(ClipData.newRawUri("FrameScope verified update",uri));
   startActivity(install);
  }catch(Exception e){report("无法打开系统安装器","安装包已通过校验，但没有打开系统安装确认界面：\n"+e.getMessage());}
 }

 NavTrack track;
 boolean navLabels;
 int navStyle;
 void selectStyle(int style){
  pager.stop();
  if(pillAnim!=null){ValueAnimator old=pillAnim;pillAnim=null;old.cancel();}
  navStyle=style;appRail.style(style);procRail.style(style);labRail.style(style);
  pref.edit().putInt(NavTrack.KEY,style).apply();
  track.mode=style;
  track.setVisibility(style==0?View.INVISIBLE:View.VISIBLE);
  pagePill.setVisibility(style==0?View.VISIBLE:View.INVISIBLE);
  monitorPill.setVisibility(style==0?View.VISIBLE:View.INVISIBLE);
  for(TabIcon tab:iconsBar)if(tab!=null)tab.invalidate();
  updateTabs(false);snapPills();
 }
 int speed=1;
 int navTime(int ms){return Math.max(82,Math.round(ms*(speed==0?.76f:speed==2?1.29f:1f)));}
 void chooseNavigation(){new NavigationEditor(this).show();}
 void chooseAppearance(){
  new AlertDialog.Builder(this).setTitle("应用外观").setSingleChoiceItems(AppTheme.names,AppTheme.mode(this),(dlg,k)->{
   dlg.dismiss();pref.edit().putInt(AppTheme.KEY,k).apply();if(AppTheme.night(this)!=AppTheme.dark)recreate();
  }).setNegativeButton("取消",null).show();
 }
 void settings(){
  String current=UpdateChecker.installedVersion(this);
  String[] menu={"导航动效    "+NavTrack.NAMES[navStyle],status.getText().toString(),FloatMeter.active?"关闭悬浮窗":"开启悬浮窗","采样速度    "+lab.speed(),
   "趋势图刷新    "+(ChartMotion.mode(this)==ChartMotion.SMOOTH?"平滑动画 · 缓冲≥0.5秒":"即时刷新"),
   "最高刷新率请求    "+(DisplayRefresh.isEnabled(this)?"已开启 · 仅帧迹前台生效":"已关闭 · 系统控制"),
   "自动检查更新    "+(pref.getBoolean("auto_update_check",true)?"已开启 · 每 24 小时":"已关闭"),
   "检查更新    当前 "+current,"打开 Scene","操作记录","使用说明","外观    "+AppTheme.names[AppTheme.mode(this)]};
  new AlertDialog.Builder(this).setTitle("帧迹  "+current).setItems(menu,(dialog,n)->{
   switch(n-1){case -1:chooseNavigation();break;case 0:connect(true);break;case 1:startFloat();break;case 2:lab.chooseSpeed(false);break;case 3:chooseChartMotion();break;case 4:toggleMaxRefresh();break;case 5:toggleAutoUpdate();break;case 6:checkUpdates(true);break;case 7:launchScene();break;case 8:report("操作记录",pref.getString("log","暂无记录"));break;case 9:help();break;case 10:chooseAppearance();break;}
  }).show();
}
void toggleMaxRefresh(){
  boolean on=!DisplayRefresh.isEnabled(this);
  if(!DisplayRefresh.setEnabled(this,on)){toast("无法保存最高刷新率设置");return;}
  if(on){
   int hz=applyMaxRefreshRequest();
   if(hz>0)toast("已向系统请求 "+hz+" Hz 窗口偏好 · 仅帧迹前台，实际由系统决定");
   else toast("已开启请求，但当前显示面板没有同分辨率的可用模式");
  }else{
   restoreRefreshRequest();
   toast("已关闭最高刷新率请求，交还系统控制");
  }
}
void chooseChartMotion(){
  String[] labels={"即时刷新","平滑动画 · 最小缓冲 0.5 秒"};
  new AlertDialog.Builder(this).setTitle("趋势图刷新方式（仅影响显示）").setSingleChoiceItems(labels,ChartMotion.mode(this),(dialog,n)->{
   ChartMotion.setMode(this,n);dialog.dismiss();
   toast(n==ChartMotion.SMOOTH?"趋势图：平滑动画，采样、记录与导出不受影响":"趋势图：即时刷新");
  }).setNegativeButton("取消",null).show();
}


 SectionRail appRail,procRail,labRail;
 Lab[] workspaces=new Lab[4];int labIndex;
 LinearLayout monitorPage(){
  LinearLayout shell=box(true);
  labRail=new SectionRail(this,0);
  String[] labels={"工作台","性能记录","电池统计","温度告警"};
  for(int i=0;i<4;i++){
   int id=i;TextView item=button(labels[i],BG,INK,v->openLab(id));
   if(metrics.widthDp<520)item.setTextSize(12);
   add(labRail,item,0,39,1,2);
  }
  labRail.select(0,false);add(shell,labRail,-1,-2,0,2);
  FrameLayout deck=new FrameLayout(this);
  for(int j=0;j<4;j++){
   Lab unit=workspaces[j]=new Lab(this);
   unit.scroll.setVisibility(j==0?View.VISIBLE:View.INVISIBLE);
   deck.addView(unit.scroll,-1,-1);
  }
  add(shell,deck,-1,0,1,0);lab=workspaces[0];return shell;
 }
 void openLab(int index){
  if(page!=5)go(5);
  if(index!=labIndex)pager.tap(5,index);
  else if(index==0)lab.home();else if(index==1)lab.records();else if(index==2)lab.battery();else lab.warnings();
 }
 View stageLab(int index){
  Lab incoming=workspaces[index];
  if(index==0){if(!incoming.atHome)incoming.home();else incoming.updateLabels();}
  if(index==1)incoming.records();
  if(index==2)incoming.battery();
  if(index==3)incoming.warnings();
  incoming.scroll.scrollTo(0,0);
  return incoming.scroll;
 }
 void landLab(int index){
  if(lab!=null)lab.pauseBatteryLive();
  lab=workspaces[index];labIndex=index;
  for(int j=0;j<4;j++)workspaces[j].scroll.setVisibility(j==index?View.VISIBLE:View.INVISIBLE);
  labRail.select(index,false);
  if(index==2)lab.resumeBatteryLive();
 }
 SectionRail rail(int scope){return scope==1?appRail:scope==2?procRail:labRail;}
 int section(int scope){return scope==1?tab:scope==2?procTab:labIndex;}

 FlowPager pager;
 final ListView[] appPages=new ListView[5],processPages=new ListView[4];
 int appGeneration,procGeneration;
 int markerFrom,markerTo;
 float markerStart,markerDelta,baseWidth,endWidth;
 boolean preparedLab;
 Runnable pendingProc;
 boolean deliver(MotionEvent event){return super.dispatchTouchEvent(event);}
 @Override public boolean dispatchTouchEvent(MotionEvent e){return pager==null?deliver(e):pager.dispatch(e);}
 void startMarker(int target){
  markerFrom=tabIndexForPage(page);markerTo=tabIndexForPage(target);
  if(markerFrom<0||markerTo<0)return;
  if(navStyle!=0){track.start(markerFrom,markerTo);return;}
  if(pillAnim!=null){ValueAnimator old=pillAnim;pillAnim=null;old.cancel();}
  TabIcon from=iconsBar[markerFrom],to=iconsBar[markerTo];
  from.animateActive(true,false);to.animateActive(to.target==5&&FloatMeter.active,false);
  markerStart=from.getLeft()+d(2);markerDelta=to.getLeft()-from.getLeft();
  baseWidth=from.getWidth()-d(4);endWidth=to.getWidth()-d(4);
  pagePill.setPivotX(0);
 }
 void markerAt(float progress){
  if(navStyle!=0){track.move(progress);return;}
  if(markerFrom<0||markerTo<0||pagePill.getWidth()==0)return;
  TabIcon from=iconsBar[markerFrom],next=iconsBar[markerTo];
  pagePill.setTranslationX(markerStart+markerDelta*progress-pagePill.getLeft());
  pagePill.setScaleX((baseWidth+(endWidth-baseWidth)*progress)/pagePill.getWidth());
  from.activeAmount=from.target==5&&FloatMeter.active?1f:1-progress;from.invalidate();
  next.activeAmount=next.target==5&&FloatMeter.active?1f:progress;next.invalidate();
 }
 void preparePage(int n){
  if(n==3&&sceneGeneration!=appGeneration)sceneList();
  if(n==5&&(!preparedLab||!lab.atHome)){landLab(0);lab.home();preparedLab=true;}
  if(n==2&&procs.isEmpty()&&!procLoading)loadProc();
  if(n==6&&hub!=null)hub.scrollTo(0,0);
 }
 void go(int n){
  if(pager!=null)pager.stop();
  arrive(n,false);
 }
 void arrive(int n,boolean moved){
  int old=page;page=n;if(old!=n)pref.edit().putInt("last_page",n).apply();
  for(int j=0;j<pages.getChildCount();j++)pages.getChildAt(j).setVisibility((j<4?j:j+1)==n?View.VISIBLE:View.INVISIBLE);
  updateTabs(!moved&&old!=n);
  if(old==5&&n!=5){lab.pauseBatteryLive();preparedLab=false;}
  if(n==5&&!moved){landLab(0);lab.home();preparedLab=true;}
  else if(n==0)board.update();else if(n==1)memory();else if(n==2)loadProc();else if(n==3&&!moved)sceneList();
  else if(n==6&&hub!=null)hub.scrollTo(0,0);else if(n==7)renderKeepPage();
  queueWarm();
 }
 void switchMainTab(int n){pager.tap(0,n);}
 void selectAppFilter(int n,boolean animated,int direction){pager.tap(1,n);}
 void selectProcFilter(int n,boolean animated,int direction){pager.tap(2,n);}
 void afterMotion(){
  if(labIndex!=2)workspaces[2].pauseBatteryLive();
  if(pendingProc!=null){Runnable apply=pendingProc;pendingProc=null;apply.run();}
  queueWarm();
 }
 final Runnable warm=()->{
  if(!live||isDestroyed()||pager==null||pager.moving())return;
  if(page==1||page==2){
   int current=page==1?tab:procTab;
   for(int s=-1;s<=1;s+=2){
    int i=PageSwipe.innerDestination(page,current,s);
    if(i<0)continue;
    if(page==1?((Rows)appPages[i].getAdapter()).stamp!=appGeneration:((ProcessRows)processPages[i].getAdapter()).stamp!=procGeneration){
     prepareList(page,i);queueWarm();return;
    }
   }
  }
  if((page==2||page==5)&&sceneGeneration!=appGeneration)sceneList();
  if(page==3&&!preparedLab){landLab(0);lab.home();preparedLab=true;}
  if(page==1&&procs.isEmpty()&&api!=null&&!procLoading)loadProc();
 };
 void queueWarm(){if(pages!=null){pages.removeCallbacks(warm);pages.postDelayed(warm,75);}}
 FrameLayout stack(boolean apps){
  ListView[] views=apps?appPages:processPages;
  FrameLayout host=new FrameLayout(this);
  for(int i=0;i<views.length;i++){
   ListView v=views[i]=new ListView(this);
   v.setDivider(apps?null:new ColorDrawable(AppTheme.tone(0xffe1e8e4,0xff243834)));v.setDividerHeight(d(apps?6:1));
   if(apps){
    Rows rows=new Rows();v.setAdapter(rows);
    if(i==tab){list=v;adapter=rows;rows.shown=shown;}
   }else{
    ProcessRows rows=new ProcessRows();v.setAdapter(rows);
    if(i==procTab){procList=v;tasks=rows;rows.visible=visible;}
   }
   v.setVisibility(i==(apps?tab:procTab)?View.VISIBLE:View.INVISIBLE);
   host.addView(v,-1,-1);
  }
  return host;
 }
 ListView prepareList(int scope,int next){
  ListView v=(scope==1?appPages:processPages)[next];
  if(scope==1){
   Rows rows=(Rows)v.getAdapter();
   if(rows.stamp!=appGeneration){
    fillApps(rows.shown,next);rows.stamp=appGeneration;rows.notifyDataSetChanged();
   }
  }else{
   ProcessRows rows=(ProcessRows)v.getAdapter();
   if(rows.stamp!=procGeneration){
    rows.masks=fillProc(rows.visible,next);rows.stamp=procGeneration;rows.notifyDataSetChanged();
   }
  }
  if(v.getFirstVisiblePosition()!=0||v.getChildCount()>0&&v.getChildAt(0).getTop()!=v.getPaddingTop())v.setSelection(0);
  return v;
 }
 void swapList(int scope,int next){
  if(scope==1){
   if(!chosen.isEmpty())appGeneration++;
   chosen.clear();tab=next;list=appPages[next];adapter=(Rows)list.getAdapter();shown=((Rows)adapter).shown;
   appLabels();update(false);
  }else{
   procTab=next;procList=processPages[next];tasks=(ProcessRows)procList.getAdapter();visible=((ProcessRows)tasks).visible;
   procLabels();
  }
 }
 @Override protected void onActivityResult(int request,int result,Intent data){
  super.onActivityResult(request,result,data);
  if(request<91||request>93)return; if(result!=RESULT_OK||data==null||data.getData()==null){workspaces[1].resetExport();return;}
  Lab records=workspaces[1];
  if(request==91){
   if(records.export==null){toast("页面已重建，请重新选择记录");return;}
   records.export(data.getData());
  }else if(request==92||request==93)records.output(data.getData(),request==92);
  records.resetExport();
 }
 @Override public void onBackPressed(){if(pager.moving()){pager.stop();return;}if(page==5&&lab.root.getChildCount()>0&&!lab.atHome)lab.home();else if(page==7)go(6);else if(page!=0)go(0);else super.onBackPressed();}

 static void refreshPalette(){
  DARK=0xff09685e;
  INK=AppTheme.tone(0xff193b38,0xffe9f6f2);
  SOFT=AppTheme.tone(0xff566d67,0xffacbfb9);
  MINT=AppTheme.tone(0xffcce9dd,0xff204e43);
  BG=AppTheme.tone(0xfff0f4f0,0xff101918);
  WHITE=AppTheme.tone(0xfffefffd,0xff1b2827);
  HOT_CPU_BG=AppTheme.tone(0xffffe3bf,0xff442f26);
  HOT_CPU_INK=AppTheme.tone(0xff88440f,0xffffc09b);
  HOT_MEM_BG=AppTheme.tone(0xffe1e5ff,0xff38344d);
  HOT_MEM_INK=AppTheme.tone(0xff3e4b96,0xffb0cbff);
  HOT_NET_BG=AppTheme.tone(0xffcceff0,0xff263d50);
  HOT_NET_INK=AppTheme.tone(0xff0a6570,0xffb0cbff);
 }
}
