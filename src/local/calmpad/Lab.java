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
 Lab(Main a){this.a=a;prefs=a.pref;scroll=new ScrollView(a);root=a.box(true);scroll.addView(root);}
 boolean atHome;Runnable warningRefresh;void clear(){atHome=false;warningRefresh=null;root.removeAllViews();scroll.scrollTo(0,0);}
 LinearLayout card(LinearLayout parent){LinearLayout v=a.panel(WHITE);a.add(parent,v,parent==root?-1:0,-2,parent==root?0:1,6);return v;}
 void txt(LinearLayout p,String s,int size,boolean bold){a.add(p,a.txt(s,size,bold?INK:SOFT,bold),-1,-2,0,5);}
 LinearLayout row(LinearLayout p){LinearLayout v=a.box(false);a.add(p,v,-1,-2,0,0);return v;}
 TextView btn(LinearLayout p,String label,boolean primary,Runnable r){TextView t=a.button(label,primary?DARK:MINT,primary?-1:INK,v->r.run());boolean hor=p.getOrientation()==0;a.add(p,t,hor?0:-1,44,hor?1:0,4);return t;}
 void change(){if(FloatMeter.instance!=null)FloatMeter.instance.reconfigure();a.syncFloat();}
 void start(boolean rec){
  if(rec&&FloatMeter.instance!=null){FloatMeter.instance.record();home();return;}
  a.requestRecording=rec;a.startFloat();a.status.postDelayed(()->{if(a.page==5)home();},550);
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
     String value=prefs.getLong("fields",Sample.DEFAULT)+","+prefs.getInt("primary",0)+","+prefs.getBoolean("thread",false)+","+prefs.getBoolean("process",false)+","+prefs.getBoolean("compact",true)+","+prefs.getInt("scale",100)+","+prefs.getInt("opacity",75);
     prefs.edit().putString(key,value).apply();a.toast("已保存 "+name);
    }).setNegativeButton("取消",null).show();
   }else{
    String name=options.get(i),key="layout/"+name;String[] parts=prefs.getString(key,"").split(",");
    new AlertDialog.Builder(a).setTitle(name).setMessage("载入后会替换当前悬浮窗的指标、大小和透明度。").setPositiveButton("载入",(x,y)->{
     prefs.edit().putLong("fields",Long.parseLong(parts[0])).putInt("primary",Integer.parseInt(parts[1])).putBoolean("thread",Boolean.parseBoolean(parts[2])).putBoolean("process",Boolean.parseBoolean(parts[3])).putBoolean("compact",Boolean.parseBoolean(parts[4])).putInt("scale",Integer.parseInt(parts[5])).putInt("opacity",Integer.parseInt(parts[6])).apply();change();home();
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
  clear();atHome=true;LinearLayout head=card(root);LinearLayout bar=row(head);
  a.add(bar,a.txt("监测工作台",22,INK,true),0,50,1,6);
  boolean rec=FloatMeter.instance!=null&&FloatMeter.instance.file!=null;
  btn(bar,FloatMeter.active?"关闭悬浮窗":"开启悬浮窗",true,()->start(false));
  btn(bar,rec?"结束并保存":"开始录制",false,()->start(true));
  btn(bar,"历史记录",false,this::records);toggleMeter=(TextView)bar.getChildAt(1);toggleRecord=(TextView)bar.getChildAt(2);
  txt(head,"拖动调整位置，松手靠近左右边缘会自动贴边；轻点三环折叠 / 展开，长按悬浮条开始或结束录制。双击三环栏只关闭三环，双击帧率椭圆只关闭椭圆，互不影响；也可在下方重新打开。帧率椭圆单击开始或结束录制。录制会在本机保存前台应用包名和性能数据；锁屏暂停采样，关闭悬浮窗自动保存。",13,false);
  LinearLayout body=a.getResources().getConfiguration().screenWidthDp>=780?row(root):root;
  LinearLayout left=card(body),right=card(body);
  txt(left,"悬浮窗",19,true);LinearLayout presets=row(left);
  btn(presets,"负载",false,()->preset(Sample.DEFAULT,false));btn(presets,"迷你条",false,()->{prefs.edit().putBoolean("compact",true).apply();change();home();});btn(presets,"温度",false,()->preset(448L|(1L<<33),false));btn(presets,"帧率",false,()->preset(1|4096|2048,false));
  long mask=prefs.getLong("fields",Sample.DEFAULT);
  ArrayList<String> list=new ArrayList<>();for(int j=0;j<Sample.titles.length;j++)if((mask&(1L<<j))!=0)list.add(Sample.titles[j]);
  txt(left,android.text.TextUtils.join("  ·  ",list),14,false);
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
  LinearLayout energy=row(right);btn(energy,"充电统计",false,()->battery(true));btn(energy,"放电统计",false,()->battery(false));
  LinearLayout temp=row(right);btn(temp,"传感器",false,()->inspect(19));btn(temp,"温度告警",false,this::warnings);
  txt(right,"统计覆盖录制期间。温度告警只做本机提示与记录，不修改系统温控。",13,false);
  LinearLayout more=card(root);txt(more,"全部功能",17,true);LinearLayout moreRow=row(more);
  a.add(moreRow,a.txt("算力、监测、应用、系统与记录，一处直达。",13,SOFT,false),0,-2,1,0);
  btn(moreRow,"打开功能中心",true,()->a.go(6));
 }
 void warnings(){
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
  boolean wide=a.getResources().getConfiguration().screenWidthDp>=900;
  if(wide)a.add(root,sensors,-1,-2,0,0);
  for(int k=0;k<3;k++){
   final int id=ids[k];
   LinearLayout c=a.panel(WHITE);c.setGravity(Gravity.TOP);
   if(wide)a.add(sensors,c,0,-2,1,6);else a.add(root,c,-1,-2,0,6);
   LinearLayout line=a.box(false);
   TextView badge=a.txt(k==0?"C":k==1?"G":"B",16,INK,true);badge.setGravity(Gravity.CENTER);
   badge.setBackground(a.shape(k==0?MINT:k==1?0xffffe2cf:0xffe6e3f5,12));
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
    now[k].setTextColor(alarm?0xffb94f31:on?INK:SOFT);
    if(!on){states[k].setText("告警未启用");states[k].setTextColor(SOFT);}
    else if(hud==null||!Float.isFinite(temperature)){states[k].setText("开启悬浮窗后更新");states[k].setTextColor(SOFT);}
    else if(alarm){states[k].setText("告警中 · 已高于阈值");states[k].setTextColor(0xffb94f31);}
    else{states[k].setText("正常");states[k].setTextColor(0xff1f7c6a);}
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
   try{for(Sample s:read(f))if(s.app!=null&&!s.app.isEmpty())apps.add(s.app);}catch(Exception ignored){}
   return apps.size()==1?apps.first():"";
  }
  void records(){
  clear();LinearLayout head=card(root);txt(head,"性能记录",22,true);
  LinearLayout bar=row(head);btn(bar,"返回监测",false,this::home);btn(bar,"刷新记录",false,this::records);
  File[] fs=files();if(fs.length==0)txt(head,"打开悬浮窗，进入游戏后点「录制」，结束时点「停止」。",15,false);
   for(File f:fs){
    LinearLayout cell=card(root);String note=prefs.getString(f.getName(),"");String pkg=recordApp(f);String appName=pkg.isEmpty()?"多应用混录（旧记录）":appLabel(pkg);
    txt(cell,date(f)+(isWriting(f)?"   ·   录制中":"")+"     "+appName+(note.isEmpty()?"":"     "+note),17,true);
   LinearLayout r=row(cell);btn(r,"查看曲线",true,()->load(f));btn(r,"备注",false,()->note(f));btn(r,"导出 CSV",false,()->save(f));btn(r,"删除",false,()->{
    if(isWriting(f)){a.toast("请先结束录制");return;}
    new AlertDialog.Builder(a).setTitle("删除这份记录？").setMessage(date(f)).setNegativeButton("取消",null).setPositiveButton("删除",(d,j)->{if(f.delete())prefs.edit().remove(f.getName()).remove(FloatMeter.appKey(f)).apply();records();}).show();
   });
  }
 }
 boolean isWriting(File f){return FloatMeter.instance!=null&&f.equals(FloatMeter.instance.file);}
 void note(File f){EditText edit=new EditText(a);edit.setText(prefs.getString(f.getName(),""));edit.setSingleLine();new AlertDialog.Builder(a).setTitle("记录备注").setView(edit).setPositiveButton("保存",(d,j)->{prefs.edit().putString(f.getName(),edit.getText().toString()).apply();records();}).setNegativeButton("取消",null).show();}
 void save(File f){export=f;a.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("text/csv").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"FrameScope-"+f.getName()),91);}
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
  a.worker.execute(()->{try{ArrayList<Sample> v=read(f);a.runOnUiThread(()->{if(a.page==5)report(f,v,"");});}catch(Exception e){a.runOnUiThread(()->a.toast("记录读取失败"));}});
 }
 static String duration(long ms){long s=ms/1000;return String.format(Locale.US,"%02d:%02d:%02d",s/3600,s/60%60,s%60);}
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
  ArrayList<Float> fps=new ArrayList<>();double sum=0,sq=0,power=0;int above=0,nw=0;float peak=Float.NaN;
  for(Sample s:rows){
   float v=s.v[0];if(Float.isFinite(v)){fps.add(v);sum+=v;sq+=v*v;if(v>=45)above++;}
   if(Float.isFinite(s.v[8])&&(!Float.isFinite(peak)||peak<s.v[8]))peak=s.v[8];
   if(Float.isFinite(s.v[9])){power+=s.v[9];nw++;}
  }
  Collections.sort(fps);int n=fps.size();double avg=sum/n,low=0;int bottom=(int)Math.ceil(n*.01);for(int i=0;i<bottom;i++)low+=fps.get(i);
  String[] labels={"平均 FPS","最低 FPS","最高 FPS","最低 1% 均值","≥45 FPS 占比","方差 FPS²","电池峰温 °C","平均电池功率 W"};
  double[] numbers={avg,n>0?fps.get(0):Double.NaN,n>0?fps.get(n-1):Double.NaN,low/bottom,100.*above/n,Math.max(0,sq/n-avg*avg),peak,power/nw};
  for(int k=0;k<2;k++){LinearLayout r=row(top);for(int j=k*4;j<k*4+4;j++){LinearLayout col=a.box(true);col.setBackground(a.shape(j==0?MINT:BG,14));a.add(r,col,0,-2,1,3);txt(col,labels[j],13,false);txt(col,Sample.fmt(numbers[j],j==7?2:1)+(j==4&&n>0?"%":""),21,true);}}
  txt(top,"记录时长 "+duration(src.get(src.size()-1).time)+"    ·    有效帧率样本 "+n+" / "+rows.size()+"    ·    空缺不计入统计。滑动曲线查看同一时刻的读数。",13,false);
  ArrayList<Plot> charts=new ArrayList<>();
  for(int[] ids:new int[][]{{0},{12},{1,2},{4,5},{6,7,8},{3,14},{9},{31},{32},{15,16,17,18,19,20,21,22},{23,24,25,26,27,28,29,30}}){
   LinearLayout panel=card(root);Plot plot=new Plot(a,rows,ids,charts);charts.add(plot);
   String label=ids.length==8?(ids[0]==15?"各核心频率":"各核心负载"):ids[0]==4?"CPU 集群频率":ids[0]==12?"平均帧时（按采样 FPS 换算）":ids[0]==9?"电池端净功率（带符号）":Sample.titles[ids[0]];
   txt(panel,label+"   /   "+Sample.units[ids[0]],17,true);a.add(panel,plot,-1,ids.length>3?232:205,0,3);
  }
 }
  void battery(boolean charging){
   clear();LinearLayout head=card(root);btn(head,"‹  返回监测",false,this::home);txt(head,charging?"充电统计":"放电统计",21,true);
   txt(head,"仅分析录制期间校准后的电池端电流。正电流计充电，负电流计放电（插电但净放电仍计入放电）；长时间无数据的间隔不计入。接电时读数是电池侧净功率，不等于充电器总输出。",14,false);
  a.worker.execute(()->{
   ArrayList<String> result=new ArrayList<>();long total=0;double watt=0,mah=0;
   for(File f:files())try{
    long ms=0;double wh=0,q=0;float peak=Float.NaN;Sample prev=null;
    for(Sample s:read(f)){
     long dt=prev==null?0:s.time-prev.time;Sample before=prev;prev=s;
     if(dt<=0||dt>11000||!Float.isFinite(s.v[9])||!Float.isFinite(before.v[9])||(charging?s.v[32]<=0||before.v[32]<=0:s.v[32]>=0||before.v[32]>=0))continue;
     ms+=dt;wh+=Math.abs(s.v[9]+before.v[9])*.5*dt/3600000.;q+=Math.abs(s.v[32]+before.v[32])*.5*dt/3600000.;
     if(Float.isFinite(s.v[8])&&(!Float.isFinite(peak)||peak<s.v[8]))peak=s.v[8];
    }
    if(ms>0){total+=ms;watt+=wh;mah+=q;result.add(date(f)+"    ·    "+duration(ms)+"    ·    "+Sample.fmt(wh,4)+" Wh    ·    "+Sample.fmt(q,2)+" mAh    ·    峰温 "+Sample.fmt(peak,1)+"°C");}
   }catch(Exception ignored){}
   String summary=total==0?"还没有相应的电流样本，请在充电或使用电池时录制。":duration(total)+"    /    "+Sample.fmt(watt,3)+" Wh    /    "+Sample.fmt(mah,1)+" mAh";
   a.runOnUiThread(()->{if(head.getParent()!=root)return;txt(head,summary,19,true);for(String item:result)txt(card(root),item,15,false);});
  });
 }
}
