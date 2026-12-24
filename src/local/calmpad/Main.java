package local.calmpad;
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
import android.view.inputmethod.*;
import java.util.*;
import java.util.concurrent.*;
import rikka.shizuku.Shizuku;

public class Main extends Activity {
 boolean previousActive;
 final Runnable follow=new Runnable(){public void run(){if(!live||isDestroyed())return;lab.updateLabels();if(previousActive!=FloatMeter.active){previousActive=FloatMeter.active;syncFloat();}status.postDelayed(this,750);}};
 Lab lab;boolean requestRecording;
 static final int DARK=0xff09685e,INK=0xff193b38,SOFT=0xff526760,MINT=0xffcce9dd,BG=0xfff0f2ed,WHITE=0xfffdfefb;
 static class Item {
  String name,p; int uid,rss; boolean guard,blocked,locked; 
  String key(){return "old/"+uid+"/"+p;}
 }
 ArrayList<Item> all=new ArrayList<>(), shown=new ArrayList<>();
 Set<String> chosen=new HashSet<>();
 SharedPreferences pref;
 ExecutorService worker=Executors.newSingleThreadExecutor();
 volatile IBridge api;
 boolean busy,binding,retried;
 int tab;
 TextView status,mem,count,detail,selected;
 TextView[] tabs=new TextView[4];
 EditText search;
 ListView list;
 BaseAdapter adapter;
 LinearLayout body,side,main;
 String[] actions={"","释放内存","强行停止","清理存储缓存","限制后台","恢复限制"};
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
 Shizuku.OnBinderDeadListener died=()->runOnUiThread(()->{api=null;binding=false;status.setText("连接已断开 · 重连");});
 ServiceConnection conn=new ServiceConnection(){
  public void onServiceConnected(ComponentName n,IBinder b){api=IBridge.Stub.asInterface(b);binding=false;status.setText("●  ADB 已连接");if(page==0)board.update();refresh();}
  public void onServiceDisconnected(ComponentName n){api=null;binding=false;status.setText("点击重新连接");}
 };
 Shizuku.UserServiceArgs args;
 void connect(boolean ask){
  try{
   if(api!=null){refresh();return;}
   if(!Shizuku.pingBinder()){status.setText("启动 Shizuku");if(ask){Intent i=getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api");if(i!=null)startActivity(i);else toast("请先安装 Shizuku");}return;}
   if(Shizuku.checkSelfPermission()!=0){status.setText("授权 Shizuku");if(ask)Shizuku.requestPermission(8);return;}
   if(Shizuku.getUid()!=2000){status.setText("请使用 ADB 模式");return;}
   if(binding)return;
   binding=true;status.setText("正在连接…");Shizuku.bindUserService(args,conn);
   status.postDelayed(()->{if(api==null&&binding){binding=false;status.setText("连接超时 · 重试");}},9500);
  }catch(Exception e){binding=false;status.setText("重试连接");if(ask)report("连接失败",e.toString());}
 }
 protected void onDestroy(){
  Shizuku.removeBinderReceivedListener(arrived);Shizuku.removeRequestPermissionResultListener(permit);Shizuku.removeBinderDeadListener(died);
  if(!busy&&api!=null&&!FloatMeter.active)try{Shizuku.unbindUserService(args,conn,true);}catch(Exception ignored){}
  worker.shutdown();status.removeCallbacks(follow);super.onDestroy();
 }
 public void onCreate(Bundle b){
  super.onCreate(b);pref=getSharedPreferences("rules",0);
  args=new Shizuku.UserServiceArgs(new ComponentName(this,Bridge.class)).daemon(false).processNameSuffix("control").version(19);
  getWindow().getDecorView().setSystemUiVisibility(8208);
  LinearLayout root=box(true);root.setBackgroundColor(BG);
  root.setOnApplyWindowInsetsListener((v,i)->{Insets a=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());v.setPadding(a.left+d(12),a.top,a.right+d(12),a.bottom+d(5));return i;});
  LinearLayout top=box(false);status=button("连接 Shizuku",DARK,-1,v->connect(true));
  String[] labels={"功能","概览","应用","进程","方案","详细监测","监测","设置","记录"};
  int[] targets={6,0,1,2,3,4,5,-1,-2};
  int widthDp=getResources().getConfiguration().screenWidthDp;
  boolean small=widthDp<650;
  if(!small){
   ImageView logo=new ImageView(this);logo.setImageResource(getApplicationInfo().icon);logo.setBackground(shape(DARK,12));logo.setClipToOutline(true);
   add(top,logo,38,38,0,7);add(top,txt("帧迹",24,INK,true),getResources().getConfiguration().screenWidthDp>880?115:60,50,0,3);
  }
  for(int n=0;n<labels.length;n++){
   int k=targets[n];
   if(k==4&&!small){
    add(top,new View(this),0,1,1,0);
    if(widthDp>=1100){
     TextView ignite=button("算力测试",0xffffaa63,0xff143b33,v->{GpuLabActivity.bridge=api;startActivity(new Intent(Main.this,GpuLabActivity.class));});
     ignite.setContentDescription("打开算力测试");
     ignite.setElevation(d(2));
     add(top,ignite,104,44,0,5);
    }
   }
   iconsBar[n]=new TabIcon(this,n,labels[n],k);iconsBar[n].setOnClickListener(v->{if(k>=0)go(k);else if(k==-2){go(5);lab.records();}else settings();});
   int tabWidth=small?0:widthDp<880?(k==5?84:50):widthDp<1100?(k==5?92:64):(k==5?98:k>=0&&(k<=3||k==6)?91:68);
   add(top,iconsBar[n],tabWidth,small?57:68,small?1:0,0);
  }
  add(root,top,-1,-2,0,1);
  body=box(false);side=box(true);main=box(true);
  mem=txt("",16,INK,true);detail=txt("",13,SOFT,false);actionsPanel();
  LinearLayout tools=box(false);
  add(tools,count=txt("应用页",17,INK,true),0,40,1,4);
  add(tools,button("全选",WHITE,INK,v->{for(Item i:shown)if(!i.guard)chosen.add(i.p);update();}),58,38,0,3);
  add(tools,button("取消",WHITE,SOFT,v->{chosen.clear();update();}),58,38,0,3);
  add(tools,button("刷新",MINT,INK,v->refresh()),58,38,0,3);
  add(main,tools,-1,-2,0,0);add(main,txt("轻点应用即可选择，长按查看详情。已保护的应用会跳过批量操作。",13,SOFT,false),-1,-2,0,7);
  search=new EditText(this);search.setHint("搜索应用名称或包名");search.setSingleLine();search.setTextSize(15);search.setTextColor(INK);search.setHintTextColor(SOFT);search.setBackground(shape(WHITE,12));search.setPadding(d(14),0,d(14),0);
  add(main,search,-1,44,0,4);
  LinearLayout bar=box(false);
  String[] names={"全部","运行中","已限制","保护名单"};
  for(int j=0;j<4;j++){int k=j;add(bar,tabs[j]=button(names[j],BG,INK,v->{tab=k;chosen.clear();filter();}),0,39,1,2);}
  add(main,bar,-1,-2,0,0);
  list=new ListView(this);list.setDivider(null);list.setDividerHeight(d(6));list.setAdapter(adapter=new Rows());
  add(main,list,-1,0,1,4);pages=new FrameLayout(this);dashboard();tasksPage();scenes=new ScrollView(this);scenes.addView(sceneRoot=box(true));
  board=new Board(this);pages.addView(board);pages.addView(body);pages.addView(taskPage);pages.addView(scenes);pages.addView(overview);lab=new Lab(this);pages.addView(lab.scroll);hub=new FeatureHub(this);pages.addView(hub);add(root,pages,-1,0,1,0);go(0);
  layout();setContentView(root);
  search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int b,int c){}public void onTextChanged(CharSequence s,int a,int b,int c){chosen.clear();filter();}public void afterTextChanged(Editable e){}});
  Shizuku.addBinderReceivedListenerSticky(arrived);Shizuku.addRequestPermissionResultListener(permit);Shizuku.addBinderDeadListener(died);
  connect(false);refresh();
 }
 void layout(){
  boolean wide=getResources().getConfiguration().screenWidthDp>=730;
  body.removeAllViews();body.setOrientation(wide?0:1);
  ScrollView scroll=new ScrollView(this);if(side.getParent()!=null)((ViewGroup)side.getParent()).removeView(side);scroll.addView(side);
  add(body,main,wide?0:-1,wide?-1:0,1,4);
  add(body,scroll,wide?347:-1,wide?-1:Math.min(265,getResources().getConfiguration().screenHeightDp/3),0,3);
 }
 public void onConfigurationChanged(android.content.res.Configuration c){super.onConfigurationChanged(c);layout();}
 void help(){report("使用说明","先启动 Shizuku 的 ADB 模式并授权，重启后通常需要重新启动服务。\n\n全选覆盖当前筛选内未保护的第三方应用。点击右侧保护按钮可调整名单，受保护的关键组件除外，长按应用打开系统详情。RSS 是各进程驻留内存之和，可能重复计算共享页。\n\n限制后台通过系统 AppOps 持续生效，可能延迟通知。恢复限制只撤销本工具保存过的策略。卸载或清除帧迹数据前请先恢复。\n\n释放内存请求系统回收可安全结束的进程。强停可能中断任务。清缓存只清理存储缓存，无法恢复。重要进程自动跳过。");}

 void memory(){
  ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo();getSystemService(ActivityManager.class).getMemoryInfo(info);
  mem.setText(String.format(Locale.US,"%.2f GiB",info.availMem/1073741824.));
  detail.setText(String.format(Locale.US,"共 %.2f GiB   ·   %s",info.totalMem/1073741824.,info.lowMemory?"内存偏低":"内存正常"));
 }
 void refresh(){
  if(busy)return;busy=true;memory();count.setText("读取中…");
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
     i.blocked=limits.contains(p);data.add(i);
    }
    Collections.sort(data,(a,b)->a.rss==b.rss?a.name.compareTo(b.name):Integer.compare(b.rss,a.rss));
   }catch(Exception e){error=e.toString();}
   String err=error;
   runOnUiThread(()->{busy=false;if(isDestroyed())return;
    if(err.isEmpty()){all=data;chosen.clear();filter();if(page==2)loadProc();if(page==3)sceneList();
     if(all.isEmpty()&&remote!=null&&!retried){retried=true;status.postDelayed(()->{if(!isDestroyed()&&all.isEmpty())refresh();},2800);}
    }else{count.setText("读取失败");report("读取失败",err);}
    if(remote==null&&api!=null)refresh();
   });
  });
 }
 void update(){
  int n=chosen.size();selected.setText(busy?"正在处理…":n==0?"先选择应用":"已选择 "+n+" 个应用");
  ArrayList<String> pick=new ArrayList<>();for(Item i:all)if(chosen.contains(i.p)&&pick.size()<3)pick.add(i.name);
  guide.setText(api==null?"点右上角设置连接 Shizuku":all.isEmpty()?"请允许读取应用列表，再点刷新":n==0?"想腾出运行内存？从「运行中」选几个暂时不用的应用，再点「释放内存」。":TextUtils.join("、",pick)+(n>3?" 等":"")+"。点下方操作查看确认名单。");
  adapter.notifyDataSetChanged();
 }
 void filter(){
  shown.clear();String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
  for(Item i:all)if((tab==0||tab==1&&i.rss>0||tab==2&&(i.blocked||pref.contains(i.key()))||tab==3&&i.guard)&&(i.name+i.p).toLowerCase(Locale.ROOT).contains(q))shown.add(i);
  for(int j=0;j<4;j++)tabs[j].setBackground(shape(j==tab?MINT:BG,12));
  count.setText("应用  ·  "+shown.size());if(all.isEmpty()&&!busy)selected.setText("请允许读取应用列表，再点刷新");update();
 }
 final android.util.LruCache<String,Drawable> icons=new android.util.LruCache<>(60);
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
 protected void onResume(){super.onResume();live=true;status.removeCallbacks(follow);status.post(follow);syncFloat();if(waitingOverlay){waitingOverlay=false;if(Settings.canDrawOverlays(this))startFloat();}if(page==0)board.update();else tick();memory();if(all.isEmpty())status.postDelayed(()->{if(!isDestroyed()&&all.isEmpty()&&!busy)refresh();},1200);}
 class Rows extends BaseAdapter {
  public int getCount(){return shown.size();}
  public Item getItem(int n){return shown.get(n);}
  public long getItemId(int n){return n;}
  public View getView(int n,View convert,ViewGroup par){
   Item i=getItem(n);boolean on=chosen.contains(i.p);
   LinearLayout row=box(false);row.setPadding(d(8),d(3),d(9),d(3));row.setBackground(shape(on?0xffcceee0:WHITE,15));
   add(row,button(i.guard?"–":on?"✓":"○",on?DARK:BG,on?-1:SOFT,null),30,30,0,3);row.getChildAt(0).setClickable(false);
   ImageView ic=new ImageView(Main.this);ic.setImageDrawable(icon(i.p));add(row,ic,36,36,0,5);
   LinearLayout col=box(true);TextView name=txt(i.name,15,INK,true);name.setSingleLine();name.setEllipsize(TextUtils.TruncateAt.END);
   add(col,name,-1,24,0,0);
   TextView sub=txt((pref.contains(i.key())?"本机策略 · ":i.blocked?"系统已限制 · ":"")+i.p,11,SOFT,false);sub.setSingleLine();sub.setEllipsize(TextUtils.TruncateAt.END);add(col,sub,-1,20,0,0);
   add(row,col,0,-2,1,5);
   add(row,txt(api==null?"—":i.rss>0?Math.max(1,i.rss/1024)+" MiB":"未运行",13,SOFT,false),72,34,0,2);
   add(row,button(i.locked?"受保护":i.guard?"已保护":"保护",i.guard?0xffe1f2eb:BG,INK,v->{
    if(busy)return;
    if(i.locked){toast("关键组件或共享 UID，已保护");return;}
    i.guard=!i.guard;pref.edit().putBoolean(i.p,i.guard).apply();chosen.remove(i.p);filter();
   }),65,35,0,2);
   row.setOnClickListener(v->{if(busy)return;if(i.guard){toast("该应用已保护");return;}if(!chosen.add(i.p))chosen.remove(i.p);update();});
   row.setOnLongClickListener(v->{startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+i.p)));return true;});
   return row;
  }
 }
 void confirm(int op){
  if(busy)return;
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
  if(busy)return;busy=true;IBridge remote=api;String title=op==20?"强制编译":actions[op];
  worker.execute(()->{
   StringBuilder notes=new StringBuilder();int ok=0;
   for(Item i:batch){
    if(isDestroyed())break;
    String result;
    try{
     int code=op;
     if(op==4){
      String old=remote.call(5,i.p,i.uid);
      if(!old.matches("default|allow")){notes.append(i.name+" · 跳过已有或未知策略\n");continue;}
      if(!pref.edit().putString(i.key(),old).commit())throw new Exception();
     }
     if(op==5)code="allow".equals(pref.getString(i.key(),""))?7:6;
     result=remote.call(code,i.p,i.uid);
     if(result.equals("OK")){ok++;if(op==5)pref.edit().remove(i.key()).commit();}
     else if(op==4&&result.startsWith("跳过"))pref.edit().remove(i.key()).commit();
    }catch(Exception e){result="连接异常，请核查";}
    notes.append(i.name+" · "+(result.equals("OK")?"已执行":result)+"\n");
    int current=batch.indexOf(i)+1;runOnUiThread(()->selected.setText(title+"   "+current+" / "+batch.size()));
   }
   String summary=title+"   "+ok+" / "+batch.size()+" 已执行";
   String log=android.text.format.DateFormat.format("MM-dd HH:mm",System.currentTimeMillis())+"  "+summary+"\n"+notes+"\n"+pref.getString("log","");
   pref.edit().putString("log",log.substring(0,Math.min(14000,log.length()))).apply();
   runOnUiThread(()->{busy=false;if(!isDestroyed()){report(summary,notes.toString());refresh();}});
  });
 }

 FrameLayout pages;
 ScrollView overview,scenes;
 LinearLayout taskPage,sceneRoot;
 TextView[] nav=new TextView[4],metric=new TextView[8],caption=new TextView[8];
 int page,round;boolean live,reading;
 long prevSum,prevIdle,energy=-1,stamp;
 PowerMonitor gpu;
 TextView freq,probe,taskCount;
 Chart[] charts=new Chart[2];
 class Chart extends View{
  float[] v=new float[60];int size;Paint paint=new Paint(1);
  Chart(){super(Main.this);}
  void push(float x){if(size==60){System.arraycopy(v,1,v,0,59);size--;}v[size++]=Math.min(1,Math.max(0,x));invalidate();}
  protected void onDraw(Canvas c){
   float w=getWidth()-d(10),h=getHeight()-d(12);paint.setStrokeWidth(d(1));paint.setColor(0x33ffffff);
   for(int i=0;i<4;i++)c.drawLine(d(4),d(6)+h*i/3,w+d(4),d(6)+h*i/3,paint);
   paint.setColor(0xffabffe7);paint.setStrokeWidth(d(2));float px=0,py=0;
   for(int j=0;j<size;j++){float x=d(4)+w*(60-size+j)/59,y=d(6)+(1-v[j])*h;if(j>0)c.drawLine(px,py,x,y,paint);px=x;py=y;}
   if(size>0)c.drawCircle(px,py,d(4),paint);
  }
 }
 LinearLayout panel(int bg){
  LinearLayout x=box(true);x.setBackground(shape(bg,19));x.setPadding(d(16),d(13),d(16),d(13));return x;
 }

 TextView floatButton,guide;
 boolean waitingOverlay;
 void startFloat(){
  if(FloatMeter.active){stopService(new Intent(this,FloatMeter.class));status.postDelayed(this::syncFloat,350);return;}
  if(api==null){toast("请先连接 Shizuku");connect(true);return;}
  if(!Settings.canDrawOverlays(this)){
   new AlertDialog.Builder(this).setTitle("在其他应用上显示帧迹").setMessage("请在系统设置里找到「帧迹」，允许显示悬浮窗。返回后会开启监测。\n\n只读取性能指标和前台窗口标识，不录屏。点 × 可随时停止。").setPositiveButton("打开设置",(x,y)->{
    waitingOverlay=true;try{startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));}catch(Exception e){waitingOverlay=false;toast("请在设置里搜索悬浮窗");}
   }).setNegativeButton("取消",null).show();return;
  }
  FloatMeter.remote=api;startForegroundService(new Intent(this,FloatMeter.class).setAction(requestRecording?"record":"show"));requestRecording=false;status.postDelayed(this::syncFloat,400);
 }
 void syncFloat(){if(floatButton!=null)floatButton.setText(FloatMeter.active?"关闭悬浮窗":"开启悬浮窗");for(TabIcon i:iconsBar)if(i!=null)i.invalidate();}
 void spotlight(LinearLayout parent){
  LinearLayout strip=box(false);strip.setPadding(d(20),d(15),d(17),d(15));
  GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{0xffcfeee3,0xffebf3dd,0xffffe9dc});bg.setCornerRadius(d(26));strip.setBackground(bg);
  LinearLayout left=box(true);
  add(left,txt("悬浮监测",22,INK,true),-1,34,0,0);
  add(left,txt("切到游戏也能看帧率。拖动换位置，轻点只看 FPS，点 × 关闭。",14,0xff445c58,false),-1,-2,0,0);
  add(strip,left,0,-2,1,3);
  add(strip,floatButton=button("开启悬浮窗",DARK,-1,v->startFloat()),128,48,0,4);
  add(parent,strip,-1,-2,0,6);
 }
 void actionsPanel(){
  LinearLayout summary=panel(0xffdceee6);
  add(summary,selected=txt("先选择应用",19,INK,true),-1,32,0,0);
  add(summary,guide=txt("勾选应用后，再选择要做的操作。",14,SOFT,false),-1,-2,0,2);
  add(side,summary,-1,-2,0,5);
  String[] notes={"","回收闲置进程，应用可以再次启动","停止整个应用，可能中断任务","腾出存储空间，不会增加运行内存","持续减少后台活动，通知可能延迟","撤销帧迹保存的后台限制"};
  for(int op:new int[]{1,4,3,2,5}){
   LinearLayout r=box(false);r.setBackground(shape(WHITE,18));r.setPadding(d(14),d(10),d(12),d(10));
   LinearLayout text=box(true);add(text,txt(actions[op],16,op==2?0xffa73e26:INK,true),-1,26,0,0);
   add(text,txt(notes[op],13,SOFT,false),-1,-2,0,0);add(r,text,0,-2,1,0);
   add(r,txt("›",24,DARK,false),18,36,0,0);r.setOnClickListener(v->confirm(op));add(side,r,-1,-2,0,4);
  }
  add(side,button("保存选择为常用方案",DARK,-1,v->go(3)),-1,44,0,5);
  add(side,button("操作说明与恢复方法",BG,SOFT,v->help()),-1,42,0,3);
 }

 void dashboard(){
  overview=new ScrollView(this);LinearLayout root=box(true);overview.addView(root);spotlight(root);
  LinearLayout h=box(false);add(h,txt("设备状态     "+Build.MODEL+"   ·   Android "+Build.VERSION.RELEASE,17,INK,true),0,36,1,3);
  add(h,txt("前台每 2 秒采样",12,SOFT,false),-2,36,0,3);add(root,h,-1,40,0,5);
  String[] labels={"CPU 使用率","可用内存","GPU 功耗","GPU 温度","电池温度","屏幕刷新率","交换空间已用","存储空间可用"};
  int cols=getResources().getConfiguration().screenWidthDp>850?3:2;for(int k=0;k<1+6/cols;k++){
   LinearLayout row=box(false);
   for(int j=k==0?0:2+(k-1)*cols;j<2+k*cols;j++){
    boolean big=k==0;LinearLayout card=panel(big?(j==0?DARK:0xff245e78):WHITE);
    add(card,txt(labels[j],14,big?MINT:SOFT,true),-1,22,0,0);
    add(card,metric[j]=txt("—",big?30:24,big?-1:INK,true),-1,big?46:37,0,0);
    if(big)add(card,charts[j]=new Chart(),-1,59,0,0);
    add(card,caption[j]=txt("等待采样",12,big?0xffedefff:SOFT,false),-1,24,0,0);caption[j].setSingleLine();
    add(row,card,0,-2,1,5);
   }
   add(root,row,-1,-2,0,0);
   if(k==0){
    LinearLayout line=box(false);line.setBackground(shape(0xfffce4d8,16));line.setPadding(d(14),d(9),d(10),d(9));
    add(line,freq=txt("GPU 频率   ·   按需采集变频事件",15,INK,true),0,-2,1,2);
    add(line,probe=button("采样 2.25 秒",DARK,-1,v->trace()),113,42,0,2);add(root,line,-1,-2,0,5);
   }
  }
  add(root,txt("悬浮窗按前台画面估算 FPS。静止画面或不支持的应用会显示横线。GPU 温度取当前最高值。",12,SOFT,false),-1,-2,0,8);
  if(Build.VERSION.SDK_INT>=35)try{
   getSystemService(android.os.health.SystemHealthManager.class).getSupportedPowerMonitors(getMainExecutor(),ms->{
    for(PowerMonitor p:ms)if(p.getName().toLowerCase(Locale.ROOT).contains("gpu")){gpu=p;if(p.getType()==PowerMonitor.POWER_MONITOR_TYPE_MEASUREMENT)break;}
   });
  }catch(Exception ignored){}
 }
 void trace(){
  if(api==null){connect(true);return;}probe.setEnabled(false);freq.setText("采集中   ·   可滑动页面触发渲染");probe.setText("采集中…");
  worker.execute(()->{
   String result="本次没有变频事件，请重试";
   try{String[] a=api.call(11,"",0).split(" ");if(a.length==3&&!a[0].equals("0"))result="GPU 最近 "+Long.parseLong(a[1])/1000+" MHz   ·   峰值 "+Long.parseLong(a[2])/1000+" MHz   ·   "+a[0]+" 次   "+android.text.format.DateFormat.format("HH:mm:ss",System.currentTimeMillis());else if(a.length!=3)result="设备未返回频率数据";}catch(Exception ignored){}
   String message=result;runOnUiThread(()->{probe.setEnabled(true);probe.setText("重新采样");freq.setText(message);board.clock=message.startsWith("GPU 最近 ")?message.substring(7).split("   ")[0]+"   ·   "+message.substring(message.length()-8):"未捕获变频，点按重试";board.invalidate();});
  });
 }
 void watts(){
  if(gpu==null){caption[2].setText("系统未提供 GPU 电量计");return;}
  try{getSystemService(android.os.health.SystemHealthManager.class).getPowerMonitorReadings(Collections.singletonList(gpu),getMainExecutor(),new OutcomeReceiver<PowerMonitorReadings,RuntimeException>(){
    public void onResult(PowerMonitorReadings r){
     long t=r.getTimestampMillis(gpu),e=r.getConsumedEnergy(gpu);
     if(e<=0||t<=0){metric[2].setText("不可用");caption[2].setText("系统未提供有效能耗");energy=-1;return;}
     if(energy>=0&&t>stamp&&e>energy){
      metric[2].setText(fmt("%.3f W",(e-energy)/1000./(t-stamp)));
      caption[2].setText(fmt("%.1f 秒均值  ·  ",(t-stamp)/1000.)+gpu.getName());
     }else if(energy>=0&&e==energy&&t>stamp){metric[2].setText("—");caption[2].setText("系统能耗计未变化");}else if(energy<0||e<energy){metric[2].setText("—");caption[2].setText("等待第二次有效读数");}
     energy=e;stamp=t;
    }
    public void onError(RuntimeException e){caption[2].setText("功耗读取受限");metric[2].setText("—");}
   });}catch(Exception ignored){caption[2].setText("功耗读取受限");}
 }
 String fmt(String f,double x){return String.format(Locale.US,f,x);}
 void tick(){
  if(!live||page!=4)return;syncFloat();
  status.removeCallbacks(loop);status.postDelayed(loop,Sample.interval(pref,2000));
  ActivityManager.MemoryInfo m=new ActivityManager.MemoryInfo();getSystemService(ActivityManager.class).getMemoryInfo(m);
  metric[1].setText(fmt("%.2f GiB",m.availMem/1073741824.));caption[1].setText(fmt("物理内存  %.2f GiB",m.totalMem/1073741824.));charts[1].push((float)m.availMem/m.totalMem);
  Intent b=registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
  if(b!=null){metric[4].setText(fmt("%.1f °C",b.getIntExtra("temperature",0)/10.));caption[4].setText("电量 "+b.getIntExtra("level",0)+"%   ·   "+b.getIntExtra("voltage",0)+" mV");}
  metric[5].setText(fmt("%.0f Hz",getDisplay().getRefreshRate()));caption[5].setText("当前显示模式 · 非游戏帧率");
  StatFs fs=new StatFs(getFilesDir().getPath());metric[7].setText(fmt("%.1f GiB",fs.getAvailableBytes()/1073741824.));caption[7].setText(fmt("数据分区共 %.1f GiB",fs.getTotalBytes()/1073741824.));
  watts();IBridge a=api;if(a==null||reading||busy){if(a==null)caption[0].setText("请连接 Shizuku");return;}
  reading=true;boolean temp=round++%3==0;
  worker.execute(()->{
   try{
    String[] raw=a.call(8,"",0).split("\n");String data=temp?a.call(10,"",0):"";
    int current=data.indexOf("Current temperatures from HAL:");
    String thermal=current<0?"":data.substring(current).split("Current cooling devices",2)[0];
    runOnUiThread(()->{try{
     String[] c=raw[0].trim().split("\\s+");long sum=0;for(int j=1;j<=8;j++)sum+=Long.parseLong(c[j]);long idle=Long.parseLong(c[4])+Long.parseLong(c[5]);
     if(prevSum!=0&&sum>prevSum){double load=Math.max(0,1-(idle-prevIdle)*1./(sum-prevSum));metric[0].setText(fmt("%.1f %%",100*load));charts[0].push((float)load);}
     prevSum=sum;prevIdle=idle;
     String clocks="";for(String clock:raw[1].trim().split("\\s+"))if(clock.matches("\\d+"))clocks+=fmt("%.2f GHz   ",Double.parseDouble(clock)/1000000);
     caption[0].setText(clocks.isEmpty()?"CPU 集群频率不可用":clocks);
     long total=number(raw[2],"SwapTotal"),free=number(raw[2],"SwapFree");
     metric[6].setText(fmt("%.2f GiB",(total-free)/1048576.));caption[6].setText(fmt("逻辑容量 %.1f GiB",total/1048576.));
    }catch(Exception ignored){caption[0].setText("CPU 数据不可用");}
    if(temp){
     java.util.regex.Matcher mt=java.util.regex.Pattern.compile("mValue=([0-9.]+), mType=1, mName=GPU").matcher(thermal);
     float high=-1;int n=0;while(mt.find()){high=Math.max(high,Float.parseFloat(mt.group(1)));n++;}
     metric[3].setText(n==0?"—":fmt("%.1f °C",high));caption[3].setText(n+" 个 GPU 传感器 · 每 6 秒刷新");
    }});
   }catch(Exception ignored){}finally{runOnUiThread(()->reading=false);}
  });
 }
 long number(String s,String k){java.util.regex.Matcher m=java.util.regex.Pattern.compile(k+":\\s+(\\d+)").matcher(s);return m.find()?Long.parseLong(m.group(1)):0;}
 Runnable loop=()->tick();
 protected void onPause(){energy=-1;prevSum=0;live=false;status.removeCallbacks(loop);super.onPause();}

 static class Proc{int pid,parent,uid,kb;String name,state;}
 ArrayList<Proc> procs=new ArrayList<>(),visible=new ArrayList<>();
 Map<Integer,Item> owners=new HashMap<>();
 Map<Integer,Proc> byPid=new HashMap<>();
 EditText find;
 boolean includeSystem=false;
 BaseAdapter tasks;
 TextView scope;
 void tasksPage(){
  taskPage=box(true);
  LinearLayout line=box(false);
  add(line,taskCount=txt("进程",18,INK,true),0,42,1,5);
  add(line,scope=button("第三方",WHITE,INK,v->{includeSystem=!includeSystem;scope.setText(includeSystem?"全部进程":"第三方");filterProc();}),96,40,0,4);
  add(line,button("刷新快照",DARK,-1,v->loadProc()),103,40,0,4);
  add(taskPage,line,-1,-2,0,2);
  find=new EditText(this);find.setHint("按进程名、应用名、PID 或 UID 搜索");find.setTextSize(15);find.setSingleLine();find.setBackground(shape(WHITE,13));find.setPadding(d(14),0,0,0);
  add(taskPage,find,-1,44,0,5);
  find.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int b,int c){}public void onTextChanged(CharSequence s,int a,int b,int c){filterProc();}public void afterTextChanged(Editable e){}});
  add(taskPage,txt("按 RSS 降序排列   ·   点击进程查看父子关系和同应用进程   ·   系统进程只读",13,SOFT,false),-1,-2,0,8);
  ListView l=new ListView(this);l.setDivider(null);l.setDividerHeight(d(3));l.setAdapter(tasks=new BaseAdapter(){
   public int getCount(){return visible.size();}
   public Object getItem(int n){return visible.get(n);}
   public long getItemId(int n){return visible.get(n).pid;}
   public View getView(int n,View old,ViewGroup par){
    Proc p=visible.get(n);Item i=owners.get(p.uid);
    LinearLayout row=box(false);row.setBackground(shape(WHITE,11));row.setPadding(d(12),d(5),d(12),d(5));
    if(i!=null){ImageView iconView=new ImageView(Main.this);iconView.setImageDrawable(icon(i.p));add(row,iconView,32,32,0,5);}
    LinearLayout col=box(true);TextView title=txt(p.name,15,INK,true);title.setSingleLine();title.setEllipsize(TextUtils.TruncateAt.MIDDLE);add(col,title,-1,24,0,0);
    add(col,txt("PID "+p.pid+"    PPID "+p.parent+"    UID "+p.uid+"    "+p.state,12,SOFT,false),-1,20,0,0);
    add(row,col,0,-2,1,5);add(row,txt(fmt("%.1f MiB",p.kb/1024.),14,INK,true),96,40,0,1);
    add(row,txt("›",22,SOFT,false),14,40,0,0);row.setOnClickListener(v->tree(p));return row;
   }
  });add(taskPage,l,-1,0,1,5);
 }
 void loadProc(){
  if(api==null){taskCount.setText("请先连接 Shizuku");return;}
  taskCount.setText("正在读取…");
  worker.execute(()->{
   ArrayList<Proc> out=new ArrayList<>();
   try{for(String row:api.call(9,"",0).split("\n")){
    String[] c=row.trim().split("\\s+",6);if(c.length!=6||!c[0].matches("\\d+"))continue;
    Proc p=new Proc();p.uid=Integer.parseInt(c[0]);p.pid=Integer.parseInt(c[1]);p.parent=Integer.parseInt(c[2]);p.kb=Integer.parseInt(c[3]);p.state=c[4];p.name=c[5];out.add(p);
   }}catch(Exception ignored){}
   Collections.sort(out,(a,b)->Integer.compare(b.kb,a.kb));
   runOnUiThread(()->{procs=out;byPid.clear();for(Proc p:out)byPid.put(p.pid,p);filterProc();});
  });
 }
 void filterProc(){
  owners.clear();for(Item i:all)owners.put(i.uid,i);
  String query=find.getText().toString().trim().toLowerCase(Locale.ROOT);visible.clear();
  for(Proc p:procs){Item i=owners.get(p.uid);if(!includeSystem&&i==null)continue;
   if((p.name+" "+p.pid+" "+p.uid+" "+(i==null?"":i.name)).toLowerCase(Locale.ROOT).contains(query))visible.add(p);
  }
  taskCount.setText("进程  "+visible.size()+"  /  "+procs.size());tasks.notifyDataSetChanged();
 }
 void branch(Proc p,String pad,StringBuilder b,int depth){
  b.append(pad+"└ "+p.name+"  ["+p.pid+"]\n");if(depth>10)return;
  for(Proc child:procs)if(child.parent==p.pid&&child!=p)branch(child,pad+"    ",b,depth+1);
 }
 void tree(Proc p){
  Item i=owners.get(p.uid);StringBuilder b=new StringBuilder();
  b.append("PID "+p.pid+"    UID "+p.uid+"    "+p.state+fmt("    %.1f MiB\n\n",p.kb/1024.));
  Proc parent=byPid.get(p.parent);b.append("父子关系\n"+(parent==null?"父进程":parent.name)+"  ["+p.parent+"]\n");branch(p,"  ",b,0);
  AlertDialog.Builder a=new AlertDialog.Builder(this).setTitle(i==null?p.name:i.name).setNegativeButton("返回",null);
  if(i!=null){
   b.append("\n同应用进程组  ·  "+i.p+"\n");for(Proc q:procs)if(q.uid==p.uid)b.append(q.pid+"    "+q.name+fmt("   %.1f MiB\n",q.kb/1024.));
   if(!i.guard){
    b.append("\n关闭整组会强停该应用及其服务，可能丢失未保存内容。不会结束系统父进程或其他应用。");
    a.setPositiveButton("关闭应用进程组",(dlg,w)->{
     if(busy||i.guard)return;
     new AlertDialog.Builder(this).setTitle("强停 "+i.name+"？").setMessage("操作对象为整个应用 "+i.p+"，包括快照后新建的应用进程。通知可能暂时停止。").setNegativeButton("取消",null).setPositiveButton("确认强停",(z,j)->runBatch(2,new ArrayList<>(Collections.singletonList(i)))).show();
    });
   }else b.append("\n应用已保护。可在应用页中查看。");
  }else b.append("\n系统、隔离或未识别进程仅供查看。");
  a.setMessage(b.toString()).show();
 }
 void sceneList(){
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
    search.setText("");tab=0;chosen.clear();for(Item i:all)if(!i.guard&&saved.contains(i.p))chosen.add(i.p);filter();go(1);toast("已选 "+chosen.size()+" 项，自动跳过受保护应用");
   }),0,42,1,3);add(card,controls,-1,-2,0,1);add(sceneRoot,card,-1,-2,0,6);
  }
 }

 Board board;FeatureHub hub;TabIcon[] iconsBar=new TabIcon[9];
 void launchScene(){
  try{
   Intent i=getPackageManager().getLaunchIntentForPackage("com.omarea.vtools");if(i==null)throw new IllegalStateException();
   startActivity(i);
  }catch(Exception e){toast("未找到可启动的 Scene");}
 }
 void settings(){
  String[] menu={status.getText().toString(),FloatMeter.active?"关闭悬浮窗":"开启悬浮窗","打开 Scene","操作记录","使用说明"};
  new AlertDialog.Builder(this).setTitle("帧迹  3.6.2").setItems(menu,(dialog,n)->{
   switch(n){case 0:connect(true);break;case 1:startFloat();break;case 2:launchScene();break;case 3:report("操作记录",pref.getString("log","暂无记录"));break;case 4:help();break;}
  }).show();
 }
 void go(int n){
  page=n;for(int j=0;j<pages.getChildCount();j++)pages.getChildAt(j).setVisibility(j==n?View.VISIBLE:View.GONE);
  for(TabIcon i:iconsBar)if(i!=null)i.invalidate();
  if(n==5)lab.home();else if(n==0)board.update();else if(n==4){energy=-1;prevSum=0;round=0;tick();}else if(n==1)memory();else if(n==2)loadProc();else if(n==3)sceneList();else if(n==6&&hub!=null)hub.scrollTo(0,0);
 }
 protected void onActivityResult(int req,int res,Intent data){super.onActivityResult(req,res,data);if(req==91&&res==RESULT_OK&&data!=null&&data.getData()!=null)lab.export(data.getData());}
 @Override public void onBackPressed(){if(page==5&&lab.root.getChildCount()>0&&!lab.atHome)lab.home();else if(page!=0)go(0);else super.onBackPressed();}
}
