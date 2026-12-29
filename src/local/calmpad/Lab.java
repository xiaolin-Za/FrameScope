package local.calmpad;
import android.app.*;
import android.content.*;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import android.os.*;
import android.graphics.*;
import java.util.*;
import java.io.*;
import static local.calmpad.Main.*;
class Lab {
 final Main a;final SharedPreferences prefs;
 ScrollView scroll;LinearLayout root;File export;
 static final long BATTERY_LIVE_WINDOW=180000;
 final Handler batteryHandler=new Handler(Looper.getMainLooper());
 boolean batteryLive;Runnable batteryTick;BatteryHistory.Curve liveCurve;long liveStart;
 BatteryRingView liveRing;BatteryTrendView livePowerChart,liveLevelChart;
 TextView liveState,livePowerValue,liveDetail,liveTempValue,liveVoltValue,livePlugValue,livePowerTitle,liveLevelTitle;
 TextView liveAutoState,autoToggle;
 boolean chargeSessionsExpanded;
 int batteryListScroll;
 int pendingBatteryScroll=-1;
 Lab(Main a){this.a=a;prefs=a.pref;scroll=new ScrollView(a);root=a.box(true);scroll.addView(root);}
 boolean atHome;Runnable warningRefresh;void clear(){stopBatteryLive();atHome=false;warningRefresh=null;root.removeAllViews();scroll.scrollTo(0,0);}
 LinearLayout card(LinearLayout parent){LinearLayout v=a.panel(WHITE);a.add(parent,v,parent==root?-1:0,-2,parent==root?0:1,6);return v;}
 void txt(LinearLayout p,String s,int size,boolean bold){a.add(p,a.txt(s,size,bold?INK:SOFT,bold),-1,-2,0,5);}
 LinearLayout row(LinearLayout p){LinearLayout v=a.box(false);a.add(p,v,-1,-2,0,0);return v;}
 TextView btn(LinearLayout p,String label,boolean primary,Runnable r){TextView t=a.button(label,primary?DARK:MINT,primary?-1:INK,v->r.run());boolean hor=p.getOrientation()==0;a.add(p,t,hor?0:-1,44,hor?1:0,4);return t;}
 void change(){if(FloatMeter.instance!=null)FloatMeter.instance.reconfigure();a.syncFloat();}
 void start(boolean rec){
  if(rec&&FloatMeter.instance!=null){FloatMeter.instance.record();home();return;}
  a.requestRecording=rec;a.startFloat();a.status.postDelayed(()->{if(a.page==5&&a.lab==this)home();},550);
 }
 void choose(String title,String key,String[] desc,int[] values,int def){
  int active=0;for(int j=0;j<values.length;j++)if(values[j]==prefs.getInt(key,def))active=j;
  new AlertDialog.Builder(a).setTitle(title).setSingleChoiceItems(desc,active,(d,n)->{prefs.edit().putInt(key,values[n]).apply();change();d.dismiss();home();}).setNegativeButton("取消",null).show();
 }
 static final String[] SPEED_LABELS={"默认（沿用原速度）","0.5 秒","1 秒","1.5 秒","2 秒","3 秒","5 秒"};
 static final int[] SPEED_VALUES={0,500,1000,1500,2000,3000,5000};
 void chooseSpeed(boolean returnHome){
  int active=0;int current=prefs.getInt("interval",0);for(int j=0;j<SPEED_VALUES.length;j++)if(SPEED_VALUES[j]==current)active=j;
  new AlertDialog.Builder(a).setTitle("采样速度（概览、详情、悬浮窗与录制）").setSingleChoiceItems(SPEED_LABELS,active,(d,n)->{
   prefs.edit().putInt("interval",SPEED_VALUES[n]).apply();change();d.dismiss();if(returnHome)home();else updateLabels();
  }).setNegativeButton("取消",null).show();
 }
 void sizeDialog(){
  final int[] values={50,60,70,80,90,100,110,120,130,150,175,200,250};
  String[] labels=new String[values.length+1];labels[0]="自定义…";
  int active=0;
  for(int j=0;j<values.length;j++){labels[j+1]=values[j]+"%";if(values[j]==prefs.getInt("scale",100))active=j+1;}
  new AlertDialog.Builder(a).setTitle("面板大小").setSingleChoiceItems(labels,active,(d,n)->{
   d.dismiss();
   if(n==0)customSize();else{prefs.edit().putInt("scale",values[n-1]).apply();change();home();}
  }).setNegativeButton("取消",null).show();
 }
 void customSize(){
  EditText input=new EditText(a);input.setInputType(InputType.TYPE_CLASS_NUMBER);input.setSingleLine();
  input.setHint("例如 140");input.setText(String.valueOf(prefs.getInt("scale",100)));input.setSelection(input.getText().length());
  new AlertDialog.Builder(a).setTitle("自定义大小（30–300%）").setMessage("输入整数百分比，应用到主摘要与展开面板。").setView(input)
   .setPositiveButton("应用",(d,w)->{
    try{
     int v=Integer.parseInt(input.getText().toString().trim().replace("%","").trim());
     if(v<30||v>300){a.toast("请输入 30–300 的整数百分比");return;}
     prefs.edit().putInt("scale",v).apply();change();home();
    }catch(Exception e){a.toast("请输入 30–300 的整数百分比");}
   }).setNegativeButton("取消",null).setNeutralButton("快捷档位",(d,w)->sizeDialog()).show();
 }
 String speed(){int n=prefs.getInt("interval",0);return n>0?n+" ms":"默认";}
 void fields(){
  long[] mask={prefs.getLong("fields",Sample.DEFAULT)};boolean[] check=new boolean[Sample.titles.length];String[] items=Sample.titles.clone();
  for(int i=0;i<check.length;i++){check[i]=(mask[0]&(1L<<i))!=0;if(i>=15&&i<=22)items[i]+=" 频率";if(!Sample.units[i].isEmpty())items[i]+="  ·  "+Sample.units[i];}
  new AlertDialog.Builder(a).setTitle("自由组合指标").setMultiChoiceItems(items,check,(d,i,on)->{if(on)mask[0]|=1L<<i;else mask[0]&=~(1L<<i);}).setPositiveButton("应用",(d,j)->{if(mask[0]==0){a.toast("至少选择一个指标");return;}prefs.edit().putLong("fields",mask[0]).apply();change();home();}).setNegativeButton("取消",null).show();
 }
 void toggle(LinearLayout p,String key,String name,String note){
  LinearLayout line=row(p);LinearLayout t=a.box(true);a.add(line,t,0,-2,1,3);txt(t,name,16,true);txt(t,note,13,false);
  boolean def=key.equals("compact")||key.equals("hud_window")||key.equals("fps_window");
  Switch sw=new Switch(a);sw.setChecked(prefs.getBoolean(key,def));sw.setOnCheckedChangeListener((v,on)->{prefs.edit().putBoolean(key,on).apply();change();});a.add(line,sw,-2,48,0,5);line.setOnClickListener(v->sw.toggle());
 }
 void preset(long mask,boolean compact){prefs.edit().putLong("fields",mask).putInt("primary",Long.numberOfTrailingZeros(mask)).putBoolean("compact",compact).apply();change();home();}

 void primary(long mask){
  ArrayList<Integer> ids=new ArrayList<>();ArrayList<String> labels=new ArrayList<>();
  for(int i=0;i<Sample.titles.length;i++)if((mask&(1L<<i))!=0){ids.add(i);labels.add(Sample.titles[i]+"   "+Sample.units[i]);}
  new AlertDialog.Builder(a).setTitle("选择大字与曲线指标").setItems(labels.toArray(new String[0]),(d,j)->{prefs.edit().putInt("primary",ids.get(j)).apply();change();home();}).show();
 }
 void layouts(){
  ArrayList<String> options=new ArrayList<>();options.add("＋  将当前组合另存为…");
  for(String k:prefs.getAll().keySet())if(k.startsWith("layout/"))options.add(k.substring(7));
  new AlertDialog.Builder(a).setTitle("我的监视器").setItems(options.toArray(new String[0]),(d,i)->{
   if(i==0){
    EditText input=new EditText(a);input.setHint("例如  游戏帧率＋温度");input.setSingleLine();
    new AlertDialog.Builder(a).setTitle("保存悬浮窗组合").setView(input).setPositiveButton("保存",(z,w)->{
     String name=input.getText().toString().trim(),key="layout/"+name;
     if(name.isEmpty()||prefs.contains(key)){a.toast("请填写未使用的名称");return;}
     String value=prefs.getLong("fields",Sample.DEFAULT)+","+prefs.getInt("primary",0)+","+prefs.getBoolean("thread",false)+","+prefs.getBoolean("process",false)+","+prefs.getBoolean("compact",true)+","+prefs.getInt("scale",100)+","+prefs.getInt("opacity",75)+","+prefs.getString("hud_order","");
     prefs.edit().putString(key,value).apply();a.toast("已保存 "+name);
    }).setNegativeButton("取消",null).show();
   }else{
    String name=options.get(i),key="layout/"+name;String[] parts=prefs.getString(key,"").split(",",-1);
    new AlertDialog.Builder(a).setTitle(name).setMessage("载入后会替换当前悬浮窗的指标、大小和透明度。").setPositiveButton("载入",(x,y)->{
     prefs.edit().putLong("fields",Long.parseLong(parts[0])).putInt("primary",Integer.parseInt(parts[1])).putBoolean("thread",Boolean.parseBoolean(parts[2])).putBoolean("process",Boolean.parseBoolean(parts[3])).putBoolean("compact",Boolean.parseBoolean(parts[4])).putInt("scale",Integer.parseInt(parts[5])).putInt("opacity",Integer.parseInt(parts[6])).putString("hud_order",parts.length>=8?parts[7]:"").apply();change();home();
    }).setNegativeButton("取消",null).setNeutralButton("删除组合",(x,y)->prefs.edit().remove(key).apply()).show();
   }
  }).show();
 }
  TextView toggleMeter,toggleRecord,speedButton;
  void updateLabels(){
  if(warningRefresh!=null&&a.page==5)warningRefresh.run();
  if(!atHome||toggleMeter==null)return;
  toggleMeter.setText(FloatMeter.active?"关闭悬浮窗":"开启悬浮窗");
  toggleRecord.setText(FloatMeter.instance!=null&&FloatMeter.instance.file!=null?"结束并保存":"开始录制");
  if(speedButton!=null)speedButton.setText("刷新速度     "+speed());
 }
 void home(){
  if(this==a.lab&&a.labIndex!=0&&a.page==5){a.openLab(0);return;}
  clear();atHome=true;LinearLayout head=card(root);LinearLayout bar=row(head);
  boolean phone=a.metrics.widthDp<520;
  a.add(bar,a.txt("监测工作台",phone?21:22,INK,true),0,phone?38:50,1,phone?2:6);
  boolean rec=FloatMeter.instance!=null&&FloatMeter.instance.file!=null;
  if(phone){
   LinearLayout actions=row(head);
   toggleMeter=btn(actions,FloatMeter.active?"关闭悬浮窗":"开启悬浮窗",true,()->start(false));
   toggleRecord=btn(actions,rec?"结束并保存":"开始录制",false,()->start(true));
   btn(actions,"历史记录",false,this::records);
  }else{
   toggleMeter=btn(bar,FloatMeter.active?"关闭悬浮窗":"开启悬浮窗",true,()->start(false));
   toggleRecord=btn(bar,rec?"结束并保存":"开始录制",false,()->start(true));
   btn(bar,"历史记录",false,this::records);
  }
  txt(head,"拖动调整位置，松手靠近左右边缘会自动贴边；轻点三环折叠 / 展开，长按悬浮条开始或结束录制。双击三环栏只关闭三环，双击帧率椭圆只关闭椭圆，互不影响；也可在下方重新打开。帧率椭圆单击开始或结束录制。录制会在本机保存前台应用包名和性能数据；锁屏暂停采样，关闭悬浮窗自动保存。",13,false);
  LinearLayout body=a.metrics.widthDp>=780?row(root):root;
  LinearLayout left=card(body),right=card(body);
  txt(left,"悬浮窗",19,true);LinearLayout presets=row(left);
  btn(presets,"负载",false,()->preset(Sample.DEFAULT,false));btn(presets,"迷你条",false,()->{prefs.edit().putBoolean("compact",true).apply();change();home();});btn(presets,"温度",false,()->preset(448L|(1L<<33),false));btn(presets,"帧率",false,()->preset(1|4096|2048,false));
  long mask=prefs.getLong("fields",Sample.DEFAULT);
  ArrayList<String> list=new ArrayList<>();for(int j=0;j<Sample.titles.length;j++)if((mask&(1L<<j))!=0)list.add(Sample.titles[j]);
  txt(left,android.text.TextUtils.join("  ·  ",list),14,false);
  btn(left,"编辑悬浮窗   ·   拖动排序",true,()->new HudEditor(this));
  btn(left,"＋  自选指标    "+list.size()+" / "+Sample.titles.length,true,this::fields);
  LinearLayout extras=row(left);int primary=prefs.getInt("primary",0);if((mask&(1L<<primary))==0)primary=Long.numberOfTrailingZeros(mask);
  btn(extras,"主曲线 · "+Sample.titles[primary],false,()->primary(mask));btn(extras,"我的监视器",false,this::layouts);
  toggle(left,"process","进程排行","显示占用 CPU 最高的三个进程");
  toggle(left,"thread","前台线程","按 CPU 排序，部分应用不开放线程数据");
  toggle(left,"compact","三环速览","CPU、GPU 负载和电量。下方显示 CPU 频率、GPU 频率与电池温度。无法读取时显示横线。");
  toggle(left,"hud_window","硬件悬浮栏","三环速览与展开面板；双击三环栏只收起它自己，不影响帧率椭圆");
  toggle(left,"fps_window","独立帧率椭圆","扁平的帧率小椭圆，只显示当前 FPS，可拖动；单击开始 / 结束录制（和长按面板同一份记录）");
  txt(right,"采样与外观",19,true);
  speedButton=btn(right,"刷新速度     "+speed(),true,()->chooseSpeed(true));
  txt(right,"默认悬浮窗约 1 秒、概览 1.5 秒。高速采样会增加耗电，系统忙时可能延迟。",13,false);
  LinearLayout r=row(right);
  btn(r,"大小  "+prefs.getInt("scale",100)+"%",false,this::customSize);
  btn(r,"底色不透明度  "+prefs.getInt("opacity",75)+"%",false,()->choose("底色不透明度（只作用于背景）","opacity",new String[]{"45%","60%","75%","90%","100%"},new int[]{45,60,75,90,100},75));
  txt(right,"「底色不透明度」只改变三环摘要和展开面板的黑色半透明底，文字、数字、圆环和录制状态始终实色。帧率椭圆独立使用 Scene 同款暗金底，不随此值变淡。",13,false);
  txt(right,"电池与温控",18,true);
  LinearLayout energy=row(right);btn(energy,"电池统计  ·  充电 / 放电",true,this::battery);
  LinearLayout temp=row(right);btn(temp,"传感器",false,()->inspect(19));btn(temp,"温度告警",false,this::warnings);
  txt(right,"电池统计把充电与放电放在同一页：上方看当前电池，下方分别累计充入与消耗。统计只覆盖录制期间；温度告警只做本机提示与记录，不修改系统温控。",13,false);
  LinearLayout more=card(root);txt(more,"全部功能",17,true);LinearLayout moreRow=row(more);
  a.add(moreRow,a.txt("算力、监测、应用、系统与记录，一处直达。",13,SOFT,false),0,-2,1,0);
  btn(moreRow,"打开功能中心",true,()->a.go(6));
 }
 void warnings(){
  if(this==a.lab&&a.labIndex!=3&&a.page==5){a.openLab(3);return;}
  clear();
  final Runnable[] refresh={null};
  final int[] ids=ThermalAlerts.IDS;
  final TextView[] values=new TextView[3],now=new TextView[3],states=new TextView[3];
  final Switch[] switches=new Switch[3];
  final SeekBar[] sliders=new SeekBar[3];
  LinearLayout head=card(root);
  btn(head,"‹  返回监测",false,this::home);
  txt(head,"温度告警",23,true);
  txt(head,"悬浮窗读数达到阈值后会亮起橙色，并显示“高温”提示。回差 2°C：降到阈值以下 2°C 才解除，避免临界值反复闪烁。",14,false);
  txt(head,"CPU / GPU 读数来自系统热 HAL 当前上报的芯片组测点最高值，不是芯片结温；电池读数来自系统电池温度。本功能只做本地提醒，不调用也不修改系统温控或降频策略。",13,false);
  btn(head,"恢复默认（关闭全部告警）",false,()->{ThermalAlerts.resetDefaults(prefs);refresh[0].run();a.toast("已恢复默认并关闭全部温度告警");});
  final LinearLayout sensors=a.box(false);
  sensors.setGravity(Gravity.TOP);
  boolean wide=a.metrics.widthDp>=900;
  if(wide)a.add(root,sensors,-1,-2,0,0);
  for(int k=0;k<3;k++){
   final int id=ids[k];
   LinearLayout c=a.panel(WHITE);c.setGravity(Gravity.TOP);
   if(wide)a.add(sensors,c,0,-2,1,6);else a.add(root,c,-1,-2,0,6);
   LinearLayout line=a.box(false);
   TextView badge=a.txt(k==0?"C":k==1?"G":"B",16,INK,true);badge.setGravity(Gravity.CENTER);
   badge.setBackground(a.shape(k==0?MINT:k==1?AppTheme.tone(0xffffe2cf,0xff442f26):AppTheme.tone(0xffe6e3f5,0xff38344d),12));
   a.add(line,badge,40,40,0,0);
   LinearLayout names=a.box(true);
   a.add(names,a.txt(ThermalAlerts.NAMES[k],18,INK,true),-1,-2,0,0);
   a.add(names,a.txt(k==0?"热 HAL · 8 个 CPU 测点最高":k==1?"热 HAL · 已上报 GPU 测点最高":"系统电池温度",11,SOFT,false),-1,-2,0,0);
   a.add(line,names,0,-2,1,8);
   Switch sw=new Switch(a);sw.setChecked(ThermalAlerts.enabled(prefs,id));sw.setContentDescription("启用"+ThermalAlerts.NAMES[k]+"告警");
   a.add(line,sw,-2,44,0,0);switches[k]=sw;
   a.add(c,line,-1,-2,0,0);
   a.add(c,a.txt("当前读数",12,SOFT,false),-1,-2,0,4);
   now[k]=a.txt("—",26,INK,true);a.add(c,now[k],-1,-2,0,0);
   states[k]=a.txt("未启用",12,SOFT,false);a.add(c,states[k],-1,-2,0,0);
   LinearLayout threshold=a.box(false);
   a.add(threshold,a.txt("告警阈值",12,SOFT,false),0,-2,1,0);
   values[k]=a.txt("未启用",22,INK,true);values[k].setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
   a.add(threshold,values[k],-2,-2,0,0);
   a.add(c,threshold,-1,-2,0,6);
   sliders[k]=new SeekBar(a);sliders[k].setMax(ThermalAlerts.maxLevel(id)-ThermalAlerts.minLevel(id));
   sliders[k].setProgress(ThermalAlerts.threshold(prefs,id)-ThermalAlerts.minLevel(id));
   sliders[k].setContentDescription("拖动调整"+ThermalAlerts.NAMES[k]+"阈值");
   a.add(c,sliders[k],-1,48,0,0);
   LinearLayout limits=a.box(false);
   a.add(limits,a.txt(ThermalAlerts.minLevel(id)+"°C",11,SOFT,false),0,-2,1,0);
   TextView upper=a.txt(ThermalAlerts.maxLevel(id)+"°C",11,SOFT,false);upper.setGravity(Gravity.END);a.add(limits,upper,-2,-2,0,0);
   a.add(c,limits,-1,-2,0,0);
   sw.setOnCheckedChangeListener((v,on)->{ThermalAlerts.setEnabled(prefs,id,on);refresh[0].run();});
   sliders[k].setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
    public void onProgressChanged(SeekBar bar,int progress,boolean fromUser){if(!fromUser)return;ThermalAlerts.setLevel(prefs,id,ThermalAlerts.minLevel(id)+progress);refresh[0].run();}
    public void onStartTrackingTouch(SeekBar bar){}
    public void onStopTrackingTouch(SeekBar bar){}
   });
  }
  LinearLayout logCard=card(root);
  txt(logCard,"告警记录",18,true);
  final TextView logView=a.txt("暂无告警记录",14,SOFT,false);
  a.add(logCard,logView,-1,-2,0,3);
  btn(logCard,"清空告警记录",false,()->{prefs.edit().putString("alert_log","").apply();refresh[0].run();});
  txt(logCard,"只记录进入告警的时刻，保留最近 12 条；只存本机，不写入性能 CSV，也不上传。",12,false);
  refresh[0]=()->{
   FloatMeter fm=FloatMeter.instance;Hud hud=fm==null?null:fm.root;
   for(int k=0;k<3;k++){
    int id=ids[k];boolean on=ThermalAlerts.enabled(prefs,id);int level=ThermalAlerts.threshold(prefs,id);
    values[k].setText(on?level+"°C":"未启用");values[k].setTextColor(on?INK:SOFT);
    switches[k].setChecked(on);
    int progress=level-ThermalAlerts.minLevel(id);
    if(sliders[k].getProgress()!=progress)sliders[k].setProgress(progress);
    sliders[k].setEnabled(on);sliders[k].setAlpha(on?1f:.38f);
    sliders[k].setContentDescription("拖动调整"+ThermalAlerts.NAMES[k]+"阈值，当前"+level+"°C");
    float temperature=hud==null?Float.NaN:hud.sample.v[id];
    if(Float.isFinite(temperature)){
     now[k].setText(ThermalAlerts.formatTemperature(temperature));now[k].setTextSize(26);
    }else{
     now[k].setText(hud==null?"悬浮窗未开启":"等待读数");now[k].setTextSize(16);
    }
    boolean alarm=Float.isFinite(temperature)&&hud!=null&&hud.hot(id);
    now[k].setTextColor(alarm?AppTheme.tone(0xffb94f31,0xffffc09b):on?INK:SOFT);
    if(!on){states[k].setText("告警未启用");states[k].setTextColor(SOFT);}
    else if(hud==null||!Float.isFinite(temperature)){states[k].setText("开启悬浮窗后更新");states[k].setTextColor(SOFT);}
    else if(alarm){states[k].setText("告警中 · 已高于阈值");states[k].setTextColor(AppTheme.tone(0xffb94f31,0xffffc09b));}
    else{states[k].setText("正常");states[k].setTextColor(AppTheme.tone(0xff1f7c6a,0xff8debcc));}
   }
   String log=prefs.getString("alert_log","");logView.setText(log.isEmpty()?"暂无告警记录":log);
  };
  warningRefresh=refresh[0];
  refresh[0].run();
 }
 void inspect(int action){
  if(a.api==null){a.connect(true);return;}a.worker.execute(()->{
   try{String response=a.api.call(action,"",0);a.runOnUiThread(()->{
    if(a.isDestroyed())return;
    String[] lines=response.isEmpty()?new String[]{"没有可用数据"}:response.split("\n");
    LinearLayout layout=a.box(true);EditText search=new EditText(a);search.setHint("筛选名称或包名");search.setSingleLine();a.add(layout,search,-1,48,0,8);
    ListView lv=new ListView(a);ArrayAdapter<String> adapter=new ArrayAdapter<>(a,android.R.layout.simple_list_item_1,new ArrayList<>(Arrays.asList(lines)));lv.setAdapter(adapter);a.add(layout,lv,-1,355,0,4);
    search.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int f,int l,int n){}public void afterTextChanged(android.text.Editable s){adapter.getFilter().filter(s);}public void onTextChanged(CharSequence s,int f,int l,int n){}});
    new AlertDialog.Builder(a).setTitle((action==19?"当前温度":action==17?"活动快照":"服务快照")+"  ·  "+lines.length).setView(layout).setPositiveButton("关闭",null).setNeutralButton("刷新",(d,j)->inspect(action)).show();
   });}catch(Exception ignored){a.runOnUiThread(()->a.toast("读取失败"));}});
 }
 void compile(){
  if(a.api==null){a.connect(true);return;}
  ArrayList<Main.Item> apps=new ArrayList<>();for(Main.Item i:a.all)if(!i.locked)apps.add(i);
  if(apps.isEmpty()){a.toast("没有可编译的应用");return;}
  Collections.sort(apps,(u,v)->u.name.compareTo(v.name));String[] names=new String[apps.size()];for(int i=0;i<names.length;i++)names[i]=apps.get(i).name+"   ·   "+apps.get(i).p;
  final boolean[] checked=new boolean[apps.size()];
  final AlertDialog dialog=new AlertDialog.Builder(a).setTitle("强制编译 · 选择应用（"+apps.size()+" 个）").setMultiChoiceItems(names,checked,(d,w,on)->checked[w]=on).setNegativeButton("取消",null).setNeutralButton("全选",null).setPositiveButton("下一步",null).create();
  dialog.setOnShowListener(z->{
   dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->{
    boolean all=true;for(boolean c:checked)if(!c){all=false;break;}
    boolean next=!all;Arrays.fill(checked,next);
    for(int i=0;i<checked.length;i++)dialog.getListView().setItemChecked(i,next);
    dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setText(next?"清空":"全选");
   });
   dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
    ArrayList<Main.Item> picked=new ArrayList<>();for(int i=0;i<checked.length;i++)if(checked[i])picked.add(apps.get(i));
    if(picked.isEmpty()){a.toast("请至少选择一个应用");return;}
    dialog.dismiss();
    confirmCompile(picked);
   });
  });
  dialog.show();
 }
 void confirmCompile(ArrayList<Main.Item> picked){
  StringBuilder names=new StringBuilder();
  for(int i=0;i<Math.min(12,picked.size());i++){if(i>0)names.append("、");names.append(picked.get(i).name);}
  if(picked.size()>12)names.append(" 等");
  String message="将使用系统 ART 的 speed 模式逐个强制编译 "+picked.size()+" 个应用：\n"+names+"\n\n可能耗时较久、占用额外存储并发热；不会清除应用数据，也不会强行停止应用。请保持供电，避免同时进行烤机等重负载。";
  new AlertDialog.Builder(a).setTitle("强制编译 "+picked.size()+" 个应用？").setMessage(message).setNegativeButton("返回",null).setPositiveButton("开始编译",(x,y)->{
   if(a.busy||FloatMeter.active){a.toast("请先关闭监测并等待其他操作结束");return;}
   a.toast("开始强制编译，请保持供电");a.go(1);a.runBatch(20,picked);
  }).show();
 }

 File[] files(){
  File[] fs=a.getFilesDir().listFiles((dir,name)->name.matches("run-[0-9]+\\.csv"));
  if(fs==null)return new File[0];Arrays.sort(fs,(x,y)->y.getName().compareTo(x.getName()));return fs;
 }
 File[] batteryFiles(){
  ArrayList<File> all=new ArrayList<>();Collections.addAll(all,files());Collections.addAll(all,ChargeLogService.chargeFiles(a));
  return all.toArray(new File[0]);
 }
 void toggleChargeAuto(){
  boolean enable=!ChargeLogService.isEnabled(a);
  if(enable){prefs.edit().putBoolean(ChargeLogService.PREF_AUTO,true).apply();ChargeLogService.ensure(a);}
  else ChargeLogService.disable(a);
  updateAutoStatus(BatteryGauge.read(a));
 }
 void updateAutoStatus(BatteryGauge.Reading r){
  if(liveAutoState==null)return;
  boolean enabled=ChargeLogService.isEnabled(a);
  File active=ChargeLogService.activeFile;
  boolean recording=enabled&&active!=null;
  if(autoToggle!=null){
   autoToggle.setText(enabled?"自动充电记录：已开启":"自动充电记录：已关闭");
   autoToggle.setBackground(a.shape(enabled?DARK:MINT,14));
   autoToggle.setTextColor(enabled?WHITE:INK);
  }
  if(!enabled)liveAutoState.setText("自动充电记录已关闭；点下方按钮可重新开启。");
  else if(recording){
   double w=ChargeLogService.latestWatts;
   liveAutoState.setText((Double.isFinite(w)?"正在自动记录充电 · "+Sample.fmt(w,2)+" W":"充电短暂波动，记录段保持中")
           +" · 已写入 "+ChargeLogService.samples+" 个样本；离开本页仍继续。");
   liveAutoState.setTextColor(DARK);
  }else{
   boolean plugged=r.plugged!=0;
   liveAutoState.setText(plugged?"已接入电源，等待正向充电电流后自动记录。":"等待插入电源；检测到正向充电电流会自动记录，不需要打开本页。");
   liveAutoState.setTextColor(SOFT);
  }
 }
  String date(File f){return android.text.format.DateFormat.format("yyyy-MM-dd  HH:mm:ss",Long.parseLong(f.getName().substring(4,f.getName().length()-4))).toString();}
  String appLabel(String pkg){
   if(pkg==null||pkg.isEmpty())return "未归属应用";
   try{
    android.content.pm.ApplicationInfo info=a.getPackageManager().getApplicationInfo(pkg,0);
    CharSequence label=a.getPackageManager().getApplicationLabel(info);
    return label+"   ·   "+pkg;
   }catch(Exception e){return pkg;}
  }
  String recordApp(File f){
   String pkg=prefs.getString(FloatMeter.appKey(f),"");
   if(!pkg.isEmpty())return pkg;
   TreeSet<String> apps=new TreeSet<>();
   if(isWriting(f))return "等待采样";
   try(BufferedReader in=new BufferedReader(new FileReader(f))){in.readLine();String row;while((row=in.readLine())!=null){int i=row.indexOf(','),j=row.indexOf(',',i+1);if(i>=0&&j>i+1)apps.add(row.substring(i+1,j));if(apps.size()>1)break;}}catch(Exception ignored){}
   return apps.size()==1?apps.first():"";
  }
  void records(){
  if(this==a.lab&&a.labIndex!=1&&a.page==5){a.openLab(1);return;}
  clear();LinearLayout head=card(root);txt(head,"性能记录",22,true);
  LinearLayout bar=row(head);btn(bar,"返回监测",false,this::home);btn(bar,"刷新记录",false,this::records);
  File[] fs=files();if(fs.length==0)txt(head,"打开悬浮窗，进入游戏后点「录制」，结束时点「停止」。",15,false);
   for(File f:fs){
    LinearLayout cell=card(root);String note=prefs.getString(f.getName(),"");String pkg=recordApp(f);String appName=pkg.isEmpty()?"多应用混录（旧记录）":appLabel(pkg);
    txt(cell,date(f)+(isWriting(f)?"   ·   录制中":"")+"     "+appName+(note.isEmpty()?"":"     "+note),17,true);
   LinearLayout r=row(cell);btn(r,"查看曲线",true,()->load(f));btn(r,"备注",false,()->note(f));btn(r,"导出 CSV",false,()->save(f));btn(r,"删除",false,()->{
    if(isWriting(f)){a.toast("请先结束录制");return;}
    new AlertDialog.Builder(a).setTitle("删除这份记录？").setMessage(date(f)).setNegativeButton("取消",null).setPositiveButton("删除",(d,j)->{int keep=scroll.getScrollY();if(f.delete()){prefs.edit().remove(f.getName()).remove(FloatMeter.appKey(f)).apply();records();restoreScrollAfterLayout(keep);}}).show();
   });
  }
 }
 boolean isWriting(File f){return RecordingSink.busy(f)||FloatMeter.instance!=null&&f.equals(FloatMeter.instance.file);}
 void note(File f){EditText edit=new EditText(a);edit.setText(prefs.getString(f.getName(),""));edit.setSingleLine();new AlertDialog.Builder(a).setTitle("记录备注").setView(edit).setPositiveButton("保存",(d,j)->{prefs.edit().putString(f.getName(),edit.getText().toString()).apply();records();}).setNegativeButton("取消",null).show();}
 void save(File f){if(isWriting(f)){a.toast("录制完成后可导出");return;}resetExport();export=f;a.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("text/csv").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"FrameScope-"+f.getName()),91);}
 void export(android.net.Uri uri){
  File file=export;if(file==null)return;
  a.worker.execute(()->{try(InputStream in=new FileInputStream(file);OutputStream out=a.getContentResolver().openOutputStream(uri)){
   byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);out.flush();a.runOnUiThread(()->a.toast("已导出 CSV"));
  }catch(Exception e){a.runOnUiThread(()->a.toast("无法导出"));}});
 }
 static ArrayList<Sample> read(File f)throws Exception{
  ArrayList<Sample> values=new ArrayList<>();try(BufferedReader in=new BufferedReader(new FileReader(f))){
   in.readLine();String r;while((r=in.readLine())!=null)try{Sample x=Sample.read(r);if(x!=null)values.add(x);}catch(Exception ignored){}
  }return values;
 }
 void load(File f){
  if(isWriting(f)){a.toast("录制完成后可查看");return;}
  a.worker.execute(()->{try{ArrayList<Sample> v=read(f);a.runOnUiThread(()->{if(a.page==5&&a.lab==this)report(f,v,"");});}catch(Exception e){a.runOnUiThread(()->a.toast("记录读取失败"));}});
 }
 static String duration(long ms){long s=ms/1000;return String.format(Locale.US,"%02d:%02d:%02d",s/3600,s/60%60,s%60);}
 RunSummary pdfA,pdfB;
 void resetExport(){export=null;pdfA=pdfB=null;}
 void keepExport(Bundle state){
  if(export!=null)state.putString("pendingCSV",export.getName());
  if(pdfA!=null){state.putSerializable("pendingFirst",pdfA);state.putSerializable("pendingSecond",pdfB);}
 }
 void restoreExport(Bundle state){
  String name=state.getString("pendingCSV","");
  if(name.matches("run-[0-9]+[.]csv"))export=new File(a.getFilesDir(),name);
  pdfA=(RunSummary)state.getSerializable("pendingFirst");
  pdfB=(RunSummary)state.getSerializable("pendingSecond");
 }
 void chooseOther(File first,ArrayList<Sample> rows){
  ArrayList<File> candidates=new ArrayList<>();ArrayList<String> names=new ArrayList<>();
  for(File f:files())if(!f.equals(first)&&!isWriting(f)){
   candidates.add(f);String pkg=prefs.getString(FloatMeter.appKey(f),"");
   names.add(date(f)+"   "+(pkg.isEmpty()?"":appLabel(pkg)));
  }
  if(names.isEmpty()){a.toast("需要另一份已结束的记录");return;}
  new AlertDialog.Builder(a).setTitle("选择记录 B").setItems(names.toArray(new String[0]),(dialog,n)->buildReport(first,rows,candidates.get(n))).setNegativeButton("取消",null).show();
 }
 void buildReport(File first,ArrayList<Sample> rows,File other){
  View token=root.getChildAt(0);
  a.worker.execute(()->{
   try{
    RunSummary x=new RunSummary(date(first),rows);
    RunSummary y=other==null?null:new RunSummary(date(other),read(other));
    a.runOnUiThread(()->{
     if(a.isDestroyed()||a.lab!=this||a.page!=5||root.getChildAt(0)!=token)return;
     clear();LinearLayout tools=card(root);
     LinearLayout actions=row(tools);
     btn(actions,"返回曲线",false,()->load(first));
     btn(actions,"保存 PDF",true,()->saveReport(x,y,true));
     btn(actions,"保存 PNG",false,()->saveReport(x,y,false));
     txt(tools,"PDF 包含总览和十项曲线，PNG 保存总览。导出前请留意应用包名。",13,false);
     if(y!=null&&!x.app.equals(y.app))txt(tools,"两个记录的前台应用不同，请谨慎比较。",14,true);
     for(int j=0;j<3;j++)a.add(root,new ReportSheet(a,x,y,j),-1,-2,0,5);
    });
   }catch(Exception e){a.runOnUiThread(()->a.toast("记录为空或无法读取"));}
  });
 }
 void saveReport(RunSummary x,RunSummary y,boolean pdf){
  resetExport();pdfA=x;pdfB=y;
  Intent request=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
    .setType(pdf?"application/pdf":"image/png").putExtra(Intent.EXTRA_TITLE,"FrameScope-"+System.currentTimeMillis()+(pdf?".pdf":".png"));
  a.startActivityForResult(request,pdf?92:93);
 }
 void output(android.net.Uri uri,boolean pdf){
  RunSummary x=pdfA,y=pdfB;
  if(x==null){a.toast("页面已重建，请重新导出报告");return;}
  a.worker.execute(()->{
   try{
    try(OutputStream out=a.getContentResolver().openOutputStream(uri)){ReportSheet.write(out,x,y,pdf);}
    a.runOnUiThread(()->a.toast("报告已保存"));
   }catch(Exception e){a.runOnUiThread(()->a.toast("写入失败，请检查保存位置"));}
  });
 }
 void frameReport(LinearLayout parent,ArrayList<Sample> rows,ArrayList<Plot> plots){
  LinearLayout panel=card(parent);
  txt(panel,"逐帧分析",18,true);
  TextView message=a.txt("统计画面呈现间隔…",14,SOFT,false);
  a.add(panel,message,-1,-2,0,6);
  a.worker.execute(()->{
   FrameWindow.Summary summary=new FrameWindow.Summary(rows.get(rows.size()-1).time*1000);
   for(Sample row:rows)summary.accept(row.intervals);
   summary.sort();
   a.runOnUiThread(()->{
    if(a.isDestroyed()||panel.getParent()!=root)return;
    if(summary.count==0){message.setText("这份记录没有逐帧时间戳，仍可查看下方采样曲线。");return;}
    message.setText("采集到 "+summary.count+" 个帧间隔，覆盖约 "+Sample.fmt(summary.coveredUs/1e6,2)+" 秒。采样间隙不补帧。");
    txt(panel,"P95  "+Sample.fmt(summary.percentile(.95),2)+" ms     P99  "+Sample.fmt(summary.percentile(.99),2)+" ms     1% Low  "+Sample.fmt(summary.low1(),1)+" FPS",16,true);
    txt(panel,"超过 50 ms 的帧间隔有 "+summary.longCount+" 个。1% Low 用最慢 1% 帧间隔的均值换算，不足 100 个间隔时留空。",13,false);
    FramePlot plotView=new FramePlot(a,summary,rows,plots);
    a.add(panel,plotView,-1,214,0,5);
    txt(panel,"按时间分桶显示峰值，橙色表示超过 50 ms。拖动查看最近的硬件采样。",13,false);
    txt(panel,"耗时最长的画面间隔",15,true);
    for(int i=0;i<5&&summary.worst[i]>0;i++){
     long us=summary.at[i],ms=us/1000;
     final int pick=FramePlot.closestSample(rows,us);
     String title=Sample.fmt(us/1e6,3)+" 秒     ·     "+Sample.fmt(summary.worst[i]/1000.,2)+" ms     ›";
     int peakUs=(int)summary.worst[i];
     btn(panel,title,false,()->{
      plotView.focus(us,peakUs,true);
      Sample snap=rows.get(pick);
      StringBuilder msg=new StringBuilder("最近的硬件采样距离该帧 "+Math.abs(snap.time-ms)+" ms。采样只能反映同时段状态。");
      for(int ch:new int[]{0,1,2,3,4,5,6,7,8,9})msg.append("\n").append(Sample.titles[ch]).append("    ").append(Sample.value(ch,snap.v[ch]));
      new AlertDialog.Builder(a).setTitle("帧间隔结束于 "+Sample.fmt(us/1e6,3)+" 秒").setMessage(msg.toString()).setPositiveButton("查看同步曲线",(d,j)->{
       if(!plots.isEmpty())scroll.smoothScrollTo(0,((View)plots.get(0).getParent()).getTop());
      }).setNegativeButton("关闭",null).show();
     });
    }
   });
  });
 }
 void report(File f,ArrayList<Sample> src,String filter){
  if(src.isEmpty()){a.toast("等待采样");return;}
  clear();ArrayList<Sample> rows=new ArrayList<>();TreeSet<String> packages=new TreeSet<>();
  for(Sample s:src){if(!s.app.isEmpty())packages.add(s.app);if(filter.isEmpty()||s.app.equals(filter))rows.add(s);}
  LinearLayout top=card(root);LinearLayout buttons=row(top);
  btn(buttons,"‹  全部记录",false,this::records);
  btn(buttons,"筛选应用",false,()->{ArrayList<String> m=new ArrayList<>(packages);m.add(0,"所有应用");new AlertDialog.Builder(a).setTitle("按前台应用筛选").setItems(m.toArray(new String[0]),(d,j)->report(f,src,j==0?"":m.get(j))).show();});
  btn(buttons,"备注",false,()->note(f));btn(buttons,"导出 CSV",false,()->save(f));
   txt(top,filter.isEmpty()?(packages.size()==1?appLabel(packages.first()):packages.size()>1?"多个前台应用（旧记录）":"未归属应用"):appLabel(filter),20,true);
  txt(top,date(f)+"   ·   "+Build.SOC_MODEL+"   /   "+Build.MODEL+"   /   Android "+Build.VERSION.RELEASE+"    "+prefs.getString(f.getName(),""),14,false);
  LinearLayout options=row(top);
  btn(options,"生成报告",true,()->buildReport(f,rows,null));
  btn(options,"对比另一份记录",false,()->chooseOther(f,rows));
  ArrayList<Float> fps=new ArrayList<>();double sum=0,sq=0,power=0;int above=0,nw=0;float peak=Float.NaN;
  for(Sample s:rows){
   float v=s.v[0];if(Float.isFinite(v)){fps.add(v);sum+=v;sq+=v*v;if(v>=45)above++;}
   if(Float.isFinite(s.v[8])&&(!Float.isFinite(peak)||peak<s.v[8]))peak=s.v[8];
   if(Float.isFinite(s.v[9])){power+=s.v[9];nw++;}
  }
  Collections.sort(fps);int n=fps.size();double avg=sum/n,low=0;int bottom=(int)Math.ceil(n*.01);for(int i=0;i<bottom;i++)low+=fps.get(i);
  String[] labels={"平均 FPS","最低 FPS","最高 FPS","最低 1% 采样均值","≥45 FPS 占比","方差 FPS²","电池峰温 °C","平均电池功率 W"};
  double[] numbers={avg,n>0?fps.get(0):Double.NaN,n>0?fps.get(n-1):Double.NaN,low/bottom,100.*above/n,Math.max(0,sq/n-avg*avg),peak,power/nw};
  for(int k=0;k<2;k++){LinearLayout r=row(top);for(int j=k*4;j<k*4+4;j++){LinearLayout col=a.box(true);col.setBackground(a.shape(j==0?MINT:BG,14));a.add(r,col,0,-2,1,3);txt(col,labels[j],13,false);txt(col,Sample.fmt(numbers[j],j==7?2:1)+(j==4&&n>0?"%":""),21,true);}}
  txt(top,"记录时长 "+duration(src.get(src.size()-1).time)+"    ·    有效帧率样本 "+n+" / "+rows.size()+"    ·    空缺不计入统计。滑动曲线查看同一时刻的读数。",13,false);
  ArrayList<Plot> charts=new ArrayList<>();
  frameReport(root,rows,charts);
  for(int[] ids:new int[][]{{0},{12},{1,2},{4,5},{6,7,8},{3,14},{9},{31},{32},{15,16,17,18,19,20,21,22},{23,24,25,26,27,28,29,30}}){
   LinearLayout panel=card(root);Plot plot=new Plot(a,rows,ids,charts);charts.add(plot);
   String label=ids.length==8?(ids[0]==15?"各核心频率":"各核心负载"):ids[0]==4?"CPU 集群频率":ids[0]==12?"平均帧时（按采样 FPS 换算）":ids[0]==9?"电池端净功率（带符号）":Sample.titles[ids[0]];
   txt(panel,label+"   /   "+Sample.units[ids[0]],17,true);a.add(panel,plot,-1,ids.length>3?232:205,0,3);
  }
 }
 void battery(){
  if(this==a.lab&&a.labIndex!=2&&a.page==5){a.openLab(2);return;}
  clear();
  LinearLayout top=card(root),nav=row(top);
  TextView back=a.button("‹  返回监测",MINT,INK,v->home());a.add(nav,back,128,42,0,0);
  a.add(nav,new View(a),0,1,1,0);
  TextView refresh=a.button("刷新",MINT,INK,v->battery());a.add(nav,refresh,74,42,0,0);
  txt(top,"电池统计",24,true);
  txt(top,"实时功率、实时电量与录制累计",14,true);
  txt(top,"插电产生正向充电电流时会自动记录，不需要停留本页；深青代表充入，暖橙代表消耗。下方累计包括手动录制与自动充电记录。",13,false);
  liveAutoState=a.txt("",13,INK,true);a.add(top,liveAutoState,-1,-2,0,2);
  autoToggle=a.button("",MINT,INK,v->toggleChargeAuto());a.add(top,autoToggle,-2,40,0,2);
  final BatteryGauge.Reading first=BatteryGauge.read(a);
  batteryHero(first);
  buildLiveBatteryCharts();
  final LinearLayout marker=card(root);
  txt(marker,"正在汇总录制与自动充电记录…",18,true);
  txt(marker,"只累计有效电流区间，自动跳过长时间断档与反向读数。",13,false);
  a.worker.execute(()->{
   BatteryHistory history=BatteryHistory.load(batteryFiles());
   ArrayList<BatteryHistory.ChargeSession> sessions=BatteryHistory.chargeSessions(ChargeLogService.chargeFiles(a));
   a.runOnUiThread(()->{
    if(top.getParent()!=root)return;
    root.removeView(marker);
    renderBatteryHistory(history,sessions);
    if(pendingBatteryScroll>=0){int target=pendingBatteryScroll;pendingBatteryScroll=-1;restoreScrollAfterLayout(target);}
   });
  });
  ChargeLogService.ensure(a);
  startBatteryLive();
 }
 LinearLayout batteryCard(LinearLayout parent){LinearLayout v=a.panel(WHITE);a.add(parent,v,-1,-2,0,6);return v;}
 void batteryHero(BatteryGauge.Reading r){
  LinearLayout hero=batteryCard(root);txt(hero,"当前电池  ·  实时",19,true);
  LinearLayout body=a.box(false);a.add(hero,body,-1,-2,0,0);
  boolean wide=a.metrics.widthDp>=780;
  liveRing=new BatteryRingView(a,r);a.add(body,liveRing,136,136,0,2);
  LinearLayout info=a.box(true);a.add(body,info,0,136,1f,4);
  boolean charging=Double.isFinite(r.chargeW)&&r.chargeW>0,discharging=Double.isFinite(r.dischargeW)&&r.dischargeW>0;
  String state=charging?"正在充电":discharging?(r.plugged!=0?"接电 · 净放电":"正在放电"):r.plugged!=0?"外接电源":"电池状态";
  double watts=charging?r.chargeW:discharging?r.dischargeW:Double.isFinite(r.netW)?Math.abs(r.netW):Double.NaN;
  int accent=charging?DARK:discharging?AppTheme.tone(0xffb45124,0xffffc09b):SOFT;
  liveState=a.txt(state,21,INK,true);a.add(info,liveState,-1,-2,0,0);
  livePowerValue=a.txt(Double.isFinite(watts)?Sample.fmt(watts,2)+" W":"—",wide?30:27,accent,true);a.add(info,livePowerValue,-1,-2,0,0);
  a.add(info,a.txt("电池端功率",12,SOFT,false),-1,-2,0,0);
  String temp=r.temperatureC>=0?Sample.fmt(r.temperatureC,1)+"°C":"温度 —",volt=r.voltageV>0?Sample.fmt(r.voltageV,3)+" V":"电压 —";
  if(wide){
   LinearLayout metrics=a.box(false);metrics.setGravity(Gravity.CENTER_VERTICAL);a.add(body,metrics,0,136,1.35f,0);
   LinearLayout mTemp=batteryMetric("电池温度",temp),mVolt=batteryMetric("电池电压",volt),mPlug=batteryMetric("供电方式",BatteryGauge.plugLabel(r.plugged));
   liveTempValue=(TextView)mTemp.getChildAt(1);liveVoltValue=(TextView)mVolt.getChildAt(1);livePlugValue=(TextView)mPlug.getChildAt(1);
   liveTempValue.setTextColor(AppTheme.battery(r.temperatureC));
   a.add(metrics,mTemp,0,102,1,5);a.add(metrics,mVolt,0,102,1,5);a.add(metrics,mPlug,0,102,1,5);
  }else{
   liveDetail=a.txt(temp+"   ·   "+volt+"   ·   "+BatteryGauge.plugLabel(r.plugged),12,SOFT,false);a.add(info,liveDetail,-1,-2,0,2);
  }
  txt(hero,"本页每秒更新；插电正向充电时后台会自动记录，离开本页不会停止。实时走势最多显示最近 3 分钟。",12,false);
 }
 LinearLayout batteryMetric(String label,String value){
  LinearLayout m=a.box(true);m.setBackground(a.shape(AppTheme.tone(0xfff1f6f2,0xff1b2827),16));m.setPadding(a.d(14),a.d(9),a.d(14),a.d(9));
  a.add(m,a.txt(label,12,SOFT,false),-1,-2,0,0);a.add(m,a.txt(value,20,INK,true),-1,-2,0,2);return m;
 }
 void renderBatteryHistory(BatteryHistory h,ArrayList<BatteryHistory.ChargeSession> sessions){
  a.add(root,a.txt("录制累计",21,INK,true),-1,-2,0,6);
  txt(root,h.files==0?"还没有录制或自动充电记录。插电开始正向充电后会自动记录，也可以手动录制性能数据。":"共 "+h.files+" 份记录（手动录制 + 自动充电）· "+h.usedFiles+" 份含有效电池电流样本 · "+h.autoUsedFiles+" / "+h.autoFiles+" 段自动充电已计入累计。",13,false);
  boolean two=a.metrics.widthDp>=520;
  LinearLayout tiles=two?row(root):root;if(two)tiles.setGravity(Gravity.TOP);
  batteryTile(tiles,h.charge,true,two);batteryTile(tiles,h.discharge,false,two);
  renderChargeSessions(sessions);
  LinearLayout note=batteryCard(root);txt(note,"统计口径",17,true);
  txt(note,"累计包括手动性能录制和后台自动充电记录；只统计连续且方向一致的有效电流区间，相邻样本超过 11 秒视为断档，不计时也不补值。",13,false);
  txt(note,"正电流计充电，负电流计放电。插电但电池端净放电仍计入放电；功率是电池侧净功率，不等于充电器总输出。",13,false);
 }
 static String compactDuration(long ms){
  long s=Math.max(1L,Math.round(ms/1000.0));
  long h=s/3600,m=s%3600/60,sec=s%60;
  return h>0?h+"h"+m+"m":m>0?m+"m"+sec+"s":sec+"s";
 }
 void renderChargeSessions(ArrayList<BatteryHistory.ChargeSession> sessions){
  LinearLayout box=batteryCard(root);
  if(sessions.isEmpty()){
   txt(box,"充电记录",21,true);
   txt(box,"还没有自动充电记录。插电产生正向充电电流时会在这里生成第一条。",14,false);
   return;
  }
  boolean active=false;for(BatteryHistory.ChargeSession s:sessions)if(s.active)active=true;
  LinearLayout header=row(box);header.setPadding(a.d(2),0,a.d(2),0);
  a.add(header,a.txt("充电记录",21,INK,true),0,-2,1,0);
  a.add(header,a.txt("共 "+sessions.size()+" 段"+(active?" · 正在记录":""),12,SOFT,false),-2,-2,0,4);
  TextView toggle=a.txt(chargeSessionsExpanded?"收起 ▴":"展开 ▾",12,AppTheme.tone(DARK,0xffb4f0db),true);
  toggle.setGravity(Gravity.CENTER);toggle.setBackground(a.shape(MINT,12));toggle.setPadding(a.d(10),a.d(5),a.d(10),a.d(5));
  a.add(header,toggle,-2,-2,0,0);
  LinearLayout list=a.box(true);a.add(box,list,-1,-2,0,0);
  list.setVisibility(chargeSessionsExpanded?View.VISIBLE:View.GONE);
  Runnable flip=()->{
   chargeSessionsExpanded=!chargeSessionsExpanded;
   list.setVisibility(chargeSessionsExpanded?View.VISIBLE:View.GONE);
   toggle.setText(chargeSessionsExpanded?"收起 ▴":"展开 ▾");
  };
  header.setOnClickListener(v->flip.run());toggle.setOnClickListener(v->flip.run());
  a.add(list,a.txt("每次自动记录单独保存；点一条查看功率、温度等趋势详情或删除。默认折叠，点「展开」查看每次充电。",13,SOFT,false),-1,-2,0,4);
  for(BatteryHistory.ChargeSession s:sessions){
   LinearLayout item=a.box(false);item.setBackground(a.shape(AppTheme.tone(0xfff4f8f5,0xff1b2827),12));item.setPadding(a.d(12),a.d(4),a.d(8),a.d(4));item.setMinimumHeight(a.d(42));
   a.add(list,item,-1,-2,0,2);
   TextView when=a.txt(android.text.format.DateFormat.format("yyyy-MM-dd HH:mm",s.startWall).toString(),14,INK,true);when.setSingleLine(true);when.setEllipsize(android.text.TextUtils.TruncateAt.END);
   a.add(item,when,0,-2,1,0);
   if(s.active){TextView live=a.txt("记录中",11,AppTheme.tone(DARK,0xffb4f0db),true);live.setGravity(Gravity.CENTER);live.setBackground(a.shape(MINT,9));live.setPadding(a.d(7),a.d(3),a.d(7),a.d(3));a.add(item,live,-2,-2,0,3);}
   double delta=s.deltaPct();String deltaText=Double.isFinite(delta)?(delta>=0?"+":"")+String.format(Locale.US,"%.0f%%",delta):"—";
   TextView summary=a.txt(compactDuration(s.durationMs)+" · "+deltaText+" · "+Sample.fmt(s.energyWh,2)+" Wh",12,SOFT,false);
   summary.setSingleLine(true);summary.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);a.add(item,summary,-2,-2,0,6);
   if(!s.active){
    TextView delete=a.txt("×",19,AppTheme.tone(0xff9a3f2e,0xffffc09b),true);delete.setGravity(Gravity.CENTER);delete.setBackground(a.shape(AppTheme.tone(0xffffe9e0,0xff442f26),12));
    delete.setPadding(a.d(9),a.d(3),a.d(9),a.d(3));delete.setContentDescription("删除这条充电记录");
    // Show the confirmation after this tap has fully finished, so the same
    // pointer-up can never land on the dialog's positive button.
    delete.setOnClickListener(v->{int keepScroll=scroll.getScrollY();v.postDelayed(()->confirmDeleteChargeSession(s,keepScroll),120);});a.add(item,delete,-2,-2,0,2);
   }
   item.setOnClickListener(v->{batteryListScroll=scroll.getScrollY();chargeSessionDetail(s);});
  }
 }
 void chargeSessionDetail(BatteryHistory.ChargeSession s){
  LinearLayout loading=card(root);
  txt(loading,"正在读取这段充电记录…",18,true);
  txt(loading,"正在汇总电池净充入、电池温度、电量与电流趋势，并计算充电时长。",13,false);
  a.worker.execute(()->{
   ArrayList<Sample> rows=null;String error=null;BatteryHistory.ChargeSession fresh=s;
   try{
    rows=read(s.file);
    ArrayList<BatteryHistory.ChargeSession> one=BatteryHistory.chargeSessions(new File[]{s.file});
    if(!one.isEmpty())fresh=one.get(0);
   }catch(Exception e){error=e.toString();}
   final ArrayList<Sample> src=rows;final String failure=error;final BatteryHistory.ChargeSession session=fresh;
   a.runOnUiThread(()->{
    if(loading.getParent()!=root)return;
    if(failure!=null||src==null||src.isEmpty()){a.toast("这段充电记录读取失败");return;}
    renderChargeSession(session,src);
   });
  });
 }
 void renderChargeSession(BatteryHistory.ChargeSession s,ArrayList<Sample> rows){
  clear();
  long endWall=s.startWall+s.durationMs;
  LinearLayout top=card(root),nav=row(top);
  btn(nav,"‹ 电池统计",false,()->refreshBatteryAt(batteryListScroll));
  btn(nav,"刷新",false,()->chargeSessionDetail(s));
  if(!s.active)btn(nav,"删除记录",false,()->confirmDeleteChargeSession(s,batteryListScroll));
  txt(top,"充电记录 · "+android.text.format.DateFormat.format("yyyy-MM-dd HH:mm",s.startWall),23,true);
  txt(top,android.text.format.DateFormat.format("HH:mm:ss",s.startWall)+" → "+android.text.format.DateFormat.format("HH:mm:ss",endWall)
          +(s.active?"   ·   仍在记录，本页为点击时快照；刷新获取最新":"   ·   已结束"),14,true);
  String delta=Double.isFinite(s.deltaPct())?(s.deltaPct()>=0?"+":"")+String.format(Locale.US,"%.0f%%",s.deltaPct()):"—";
  String[] labels={"充电时长","电量变化","充入能量","平均 / 峰值功率","峰值温度","平均温度","峰值电流","正向样本"};
  String[] values={compactDuration(s.durationMs),delta,Sample.fmt(s.energyWh,3)+" Wh",Sample.fmt(s.avgW,2)+" / "+Sample.fmt(s.peakW,2)+" W",
          Float.isFinite(s.peakTemp)?Sample.fmt(s.peakTemp,1)+"°C":"—","—","—",s.samples+" 条"};
  float peakCurrent=Float.NaN;double tempSum=0;int tempCount=0;
  for(Sample row:rows){if(row.v[32]>0f&&Float.isFinite(row.v[32]))peakCurrent=Float.isFinite(peakCurrent)?Math.max(peakCurrent,row.v[32]):row.v[32];if(Float.isFinite(row.v[8])){tempSum+=row.v[8];tempCount++;}}
  values[4]=Float.isFinite(s.peakTemp)?Sample.fmt(s.peakTemp,1)+"°C":"—";
  values[5]=tempCount>0?Sample.fmt(tempSum/tempCount,1)+"°C":"—";
  values[6]=Float.isFinite(peakCurrent)?Sample.fmt(peakCurrent,0)+" mA":"—";
  for(int k=0;k<2;k++){
   LinearLayout stats=row(top);
   for(int j=k*4;j<k*4+4;j++){
    LinearLayout col=a.box(true);col.setBackground(a.shape(j%4==0?MINT:BG,14));col.setPadding(a.d(9),a.d(7),a.d(9),a.d(7));a.add(stats,col,0,-2,1,3);
    a.add(col,a.txt(labels[j],12,SOFT,false),-1,-2,0,0);
    a.add(col,a.txt(values[j],18,INK,true),-1,-2,0,0);
   }
  }
  txt(top,"横轴为该条充电记录的经过时间；触摸任一图可同步查看同一时刻的功率、温度、电量、电流和电压。有效时长 "+compactDuration(s.effectiveMs)+"，断档不计时、不补值。",13,false);
  ArrayList<Plot> charts=new ArrayList<>();
  int[][] ids={{9},{8},{10},{32},{31}};
  String[] titles={"电池端净功率（正值充入）  /  W","电池温度  /  °C","充电电量  /  %","充电电流  /  mA","电池电压  /  V"};
  for(int i=0;i<ids.length;i++){
   LinearLayout panel=card(root);
   txt(panel,titles[i],17,true);
   Plot plot=new Plot(a,rows,ids[i],charts);charts.add(plot);
   a.add(panel,plot,-1,205,0,3);
  }
  scroll.post(()->scroll.scrollTo(0,0));
 }
 void refreshBatteryAt(int y){
  pendingBatteryScroll=Math.max(0,y);
  battery();
 }
 /** Wait for the rebuilt (possibly asynchronous) battery content to be laid out before restoring. */
 void restoreScrollAfterLayout(final int y){
  scroll.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener(){
   @Override public void onGlobalLayout(){
    scroll.getViewTreeObserver().removeOnGlobalLayoutListener(this);
    scroll.post(()->scroll.scrollTo(0,Math.max(0,y)));
   }
  });
 }
 void confirmDeleteChargeSession(BatteryHistory.ChargeSession s,int returnScroll){
  if(s.active){a.toast("这段仍在记录，请先停止充电或关闭自动记录");return;}
  new AlertDialog.Builder(a).setTitle("删除这次充电记录？").setMessage("删除后这份记录不再计入电池统计累计。").setNegativeButton("取消",null).setPositiveButton("删除",(d,w)->{
   if(s.file.delete()){a.toast("已删除");refreshBatteryAt(returnScroll);}else a.toast("删除失败");
  }).show();
 }
 void batteryTile(LinearLayout parent,BatteryHistory.Mode m,boolean charging,boolean two){
  int accent=charging?DARK:AppTheme.tone(0xffb45124,0xffffc09b),fill=charging?AppTheme.tone(0xffe3f2ed,0xff204e43):AppTheme.tone(0xffffeadc,0xff442f26);
  LinearLayout t=a.box(true);t.setOrientation(LinearLayout.VERTICAL);t.setBackground(a.shape(fill,20));t.setPadding(a.d(16),a.d(14),a.d(16),a.d(15));t.setMinimumHeight(a.d(204));
  if(two)a.add(parent,t,0,-2,1,6);else a.add(parent,t,-1,-2,0,6);
  LinearLayout title=row(t);
  TextView badge=a.txt(charging?"充":"放",17,charging?-1:0xff4a2414,true);badge.setGravity(Gravity.CENTER);badge.setBackground(a.shape(charging?DARK:0xffffb77f,12));a.add(title,badge,36,36,0,0);
  a.add(title,a.txt(charging?"充电":"放电",21,INK,true),0,-2,1,4);
  a.add(title,a.txt(charging?"累计充入":"累计消耗",12,accent,true),-2,-2,0,0);
  if(a.metrics.widthDp>=900){
   LinearLayout content=a.box(false);content.setGravity(Gravity.TOP);a.add(t,content,-1,-2,0,2);
   LinearLayout left=a.box(true),right=a.box(true);left.setGravity(Gravity.TOP);right.setGravity(Gravity.TOP);
   a.add(content,left,0,-2,.9f,0);a.add(content,right,0,-2,1.15f,8);
   if(m.hasData()){
    a.add(left,a.txt(Sample.fmt(m.energyWh,3)+" Wh",31,accent,true),-1,-2,0,0);
    a.add(left,a.txt("折合 "+Sample.fmt(m.mah,1)+" mAh",14,INK,false),-1,-2,0,2);
    a.add(right,a.txt("有效时长  "+duration(m.durationMs),14,INK,false),-1,-2,0,1);
    a.add(right,a.txt("平均功率 "+Sample.fmt(m.avgW(),2)+" W   ·   峰值 "+Sample.fmt(m.peakW,2)+" W",14,INK,false),-1,-2,0,1);
    a.add(right,a.txt("峰值温度 "+(Double.isNaN(m.peakTemp)?"—":Sample.fmt(m.peakTemp,1)+"°C")+"   ·   平均 "+(Double.isNaN(m.avgTemp())?"—":Sample.fmt(m.avgTemp(),1)+"°C"),14,INK,false),-1,-2,0,1);
    a.add(right,a.txt(m.sessions+" 段有效记录   ·   只累计有效"+(charging?"充电":"放电")+"区间",12,accent,true),-1,-2,0,1);
   }else{
    a.add(left,a.txt("— Wh",31,accent,true),-1,-2,0,0);
    a.add(left,a.txt("还没有"+(charging?"充电":"放电")+"样本",14,INK,true),-1,-2,0,2);
    a.add(right,a.txt(charging?"插电自动记录的充电区间会在这里累计，手动录制中的有效充电也算。":"手动录制中使用电池或插电净放电且电池端电流为负时，这里会自动累计消耗电量。",14,SOFT,false),-1,-2,0,4);
   }
   return;
  }
  a.add(t,a.txt(m.hasData()?Sample.fmt(m.energyWh,3)+" Wh":"— Wh",29,accent,true),-1,-2,0,3);
  if(m.hasData()){
   a.add(t,a.txt("折合 "+Sample.fmt(m.mah,1)+" mAh",14,INK,false),-1,-2,0,0);
   View line=new View(a);line.setBackgroundColor(Motion.blend(fill,accent,.22f));a.add(t,line,-1,1,0,4);
   a.add(t,a.txt("有效时长  "+duration(m.durationMs)+"   ·   平均 "+Sample.fmt(m.avgW(),2)+" W",14,INK,false),-1,-2,0,1);
   a.add(t,a.txt("峰值功率 "+Sample.fmt(m.peakW,2)+" W   ·   峰值温度 "+(Double.isNaN(m.peakTemp)?"—":Sample.fmt(m.peakTemp,1)+"°C"),13,INK,false),-1,-2,0,1);
   a.add(t,a.txt(m.sessions+" 段有效记录   ·   平均温度 "+(Double.isNaN(m.avgTemp())?"—":Sample.fmt(m.avgTemp(),1)+"°C"),12,accent,true),-1,-2,0,1);
  }else{
   a.add(t,a.txt("还没有"+(charging?"充电":"放电")+"样本",14,INK,true),-1,-2,0,3);
   a.add(t,a.txt(charging?"插电自动记录的充电区间会在这里累计，手动录制中的有效充电也算。":"手动录制中使用电池或插电净放电且电池端电流为负时，这里会自动累计。",13,SOFT,false),-1,-2,0,1);
  }
 }
 void buildLiveBatteryCharts(){
  liveCurve=new BatteryHistory.Curve("实时采样");liveStart=SystemClock.elapsedRealtime();
  hydrateActiveChargeCurve();
  a.add(root,a.txt("实时趋势",21,INK,true),-1,-2,0,6);
  txt(root,"正在进行的自动充电记录会在这里无缝接续；离开本页后后台继续记录，回来不会清空。曲线最多显示最近 3 分钟。",13,false);
  LinearLayout power=batteryCard(root),powerHead=row(power);
  livePowerTitle=a.txt("实时功率",21,INK,true);a.add(powerHead,livePowerTitle,0,-2,1,0);
  TextView powerTag=a.txt("电池端 W",12,INK,true);powerTag.setGravity(Gravity.CENTER);powerTag.setBackground(a.shape(MINT,11));a.add(powerHead,powerTag,92,30,0,3);
  txt(power,"每秒更新电池端净功率；净充入只统计进入电池的部分，净放电（供电缺口）表示电池在补负载。插电时两者都不等于整机功耗。",13,false);
  livePowerChart=new BatteryTrendView(a,liveCurve,DARK,BatteryTrendView.POWER);a.add(power,livePowerChart,-1,300,0,1);
  txt(power,"横轴为当前实时段经过的时间；深青代表充入、暖橙代表消耗。自动充电记录从实际起充时刻连续累计，退出重进不清空。",12,false);
  LinearLayout level=batteryCard(root),levelHead=row(level);
  liveLevelTitle=a.txt("实时电量趋势",21,INK,true);a.add(levelHead,liveLevelTitle,0,-2,1,0);
  TextView levelTag=a.txt("电量 %",12,INK,true);levelTag.setGravity(Gravity.CENTER);levelTag.setBackground(a.shape(MINT,11));a.add(levelHead,levelTag,76,30,0,3);
  txt(level,"每秒更新电量百分比；充电时向上走，使用电池时向下走。图线颜色会跟随当前实际功率方向变化。",13,false);
  liveLevelChart=new BatteryTrendView(a,liveCurve,DARK,BatteryTrendView.LEVEL);a.add(level,liveLevelChart,-1,300,0,1);
  txt(level,"这张图不要求手动录制：插电正向充电时后台自动记录；本页只显示最近 3 分钟，累计会保留。",12,false);
 }
 void hydrateActiveChargeCurve(){
  File active=ChargeLogService.activeFile;
  if(active==null||!active.exists())return;
  long stamp=ChargeLogService.fileTimestamp(active);
  if(stamp<=0L)return;
  long sinceStart=Math.max(0L,System.currentTimeMillis()-stamp);
  liveStart=SystemClock.elapsedRealtime()-sinceStart;
  try{
   for(Sample s:read(active)){
    if(!(s.v[32]>0f)||!(s.v[9]>0f))continue;
    float watts=Float.isFinite(s.v[9])?(float)Math.abs(s.v[9]):Float.NaN;
    liveCurve.addLive(s.time,watts,Float.isFinite(s.v[10])?s.v[10]:Float.NaN,Float.isFinite(s.v[8])?s.v[8]:Float.NaN);
   }
  }catch(Exception ignored){}
  trimLiveCurve();
 }
 void trimLiveCurve(){
  if(liveCurve==null||liveCurve.times.size()<=2)return;
  long before=liveCurve.times.get(0);
  liveCurve.trim(BATTERY_LIVE_WINDOW);
  long after=liveCurve.times.get(0);
  liveStart+=before-after;
 }
 void startBatteryLive(){
  stopBatteryLive();batteryLive=true;
  if(batteryTick==null)batteryTick=new Runnable(){
   @Override public void run(){
    if(!batteryLive||!a.live||a.page!=5||a.lab!=Lab.this||liveRing==null)return;
    updateBatteryLive();
    if(batteryLive&&a.live&&a.page==5)batteryHandler.postDelayed(this,1000);
   }
  };
  batteryHandler.removeCallbacks(batteryTick);batteryHandler.post(batteryTick);
 }
 void stopBatteryLive(){batteryLive=false;if(batteryTick!=null)batteryHandler.removeCallbacks(batteryTick);}
 void pauseBatteryLive(){if(batteryTick!=null)batteryHandler.removeCallbacks(batteryTick);}
 void resumeBatteryLive(){if(batteryLive&&batteryTick!=null&&a.live&&liveRing!=null){batteryHandler.removeCallbacks(batteryTick);batteryHandler.post(batteryTick);}}
 void updateBatteryLive(){
  BatteryGauge.Reading r=BatteryGauge.read(a);
  if(liveRing==null)return;
  updateAutoStatus(r);
  boolean charging=Double.isFinite(r.chargeW)&&r.chargeW>0,discharging=Double.isFinite(r.dischargeW)&&r.dischargeW>0;
  double watts=charging?r.chargeW:discharging?r.dischargeW:Double.isFinite(r.netW)?Math.abs(r.netW):Double.NaN;
  int accent=charging?DARK:discharging?0xffd45f2d:SOFT,inkAccent=charging?DARK:discharging?AppTheme.tone(0xffb45124,0xffffc09b):SOFT;
  liveRing.setReading(r);
  liveState.setText(charging?"正在充电":discharging?(r.plugged!=0?"接电 · 净放电":"正在放电"):r.plugged!=0?"外接电源":"电池状态");
  livePowerValue.setText(Double.isFinite(watts)?Sample.fmt(watts,2)+" W":"—");livePowerValue.setTextColor(inkAccent);
  String temp=r.temperatureC>=0?Sample.fmt(r.temperatureC,1)+"°C":"温度 —",volt=r.voltageV>0?Sample.fmt(r.voltageV,3)+" V":"电压 —",plug=BatteryGauge.plugLabel(r.plugged);
   if(liveTempValue!=null){
    liveTempValue.setText(temp);liveTempValue.setTextColor(AppTheme.battery(r.temperatureC));
    liveVoltValue.setText(volt);livePlugValue.setText(plug);
   }else if(liveDetail!=null){
    String tail="   ·   "+volt+"   ·   "+plug;android.text.SpannableStringBuilder detail=new android.text.SpannableStringBuilder(temp+tail);
    if(r.temperatureC>=0)detail.setSpan(new android.text.style.ForegroundColorSpan(AppTheme.battery(r.temperatureC)),0,temp.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    liveDetail.setText(detail);
   }
  if(liveCurve!=null){
   float pct=Float.isFinite(r.percent)&&r.percent>=0?r.percent:Float.NaN,tempC=r.temperatureC>=0?r.temperatureC:Float.NaN;
   liveCurve.addLive(SystemClock.elapsedRealtime()-liveStart,Double.isFinite(watts)?(float)watts:Float.NaN,pct,tempC);
   trimLiveCurve();
   livePowerChart.setAccent(accent);liveLevelChart.setAccent(accent);
  livePowerTitle.setText(charging?"实时电池净充入":discharging?"实时电池净放电":"实时电池净功率");
   liveLevelTitle.setText(charging?"充电趋势 · 电量":discharging?"耗电趋势 · 电量":"实时电量趋势");
   livePowerChart.onDataArrived();liveLevelChart.onDataArrived();
  }
 }
}
