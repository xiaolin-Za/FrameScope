package local.calmpad;

import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.widget.*;

/** Native, scrollable phone overview. Text is never canvas-scaled or stretched. */
final class PhoneOverview extends ScrollView {
 final Main a;final Board b;final Handler ui=new Handler(Looper.getMainLooper());
 final TextView cpuBig,cpuTemp,gpuLoad,gpuTemp,memFree,memTotal,memUse,swapUse;
 final TextView clock,batt,btemp,power,storage;
 final TextView renderer;
 final TextView[] corePct=new TextView[8],coreFreq=new TextView[8],procName=new TextView[5],procPct=new TextView[5];
 final Meter[] coreMeter=new Meter[8];final Meter gpuMeter,memMeter,swapMeter;final LinearLayout procRows;final TextView procEmpty;
 boolean started;
 final Runnable refresh=new Runnable(){
  public void run(){if(!started)return;if(a.live&&a.page==0)sync();ui.postDelayed(this,350);}
 };
 PhoneOverview(Main context,Board board){
  super(context);a=context;b=board;setFillViewport(true);setClipToPadding(false);setVerticalScrollBarEnabled(false);
  int p=dp(12);setPadding(p,dp(4),p,dp(18));
  LinearLayout root=new LinearLayout(context);root.setOrientation(LinearLayout.VERTICAL);addView(root);
  // CPU card: normal-weight native text, four compact core columns per row.
  LinearLayout cpu=card(0xff103e3b,22,16,14);
  LinearLayout cpuHead=row();
  TextView cpuTitle=label("处理器负载",18,0xffffffff,true);cpuHead.addView(cpuTitle,new LinearLayout.LayoutParams(0,-2,1));
  TextView soc=label(Build.SOC_MODEL+" · 6+2 核",11,0xffafd3c8,false);soc.setGravity(Gravity.RIGHT);cpuHead.addView(soc);
  cpu.addView(cpuHead,new LinearLayout.LayoutParams(-1,-2));gap(cpu,5);
  LinearLayout cpuSummary=row();
  cpuBig=label("—",38,0xff05d98d,true);cpuSummary.addView(cpuBig);
  cpuTemp=label("核心最高温度 —",12,0xffa8f2ce,false);cpuTemp.setGravity(Gravity.BOTTOM);LinearLayout.LayoutParams tl=new LinearLayout.LayoutParams(0,-2,1);tl.bottomMargin=dp(6);tl.leftMargin=dp(10);cpuSummary.addView(cpuTemp,tl);
  cpu.addView(cpuSummary,new LinearLayout.LayoutParams(-1,-2));gap(cpu,7);
  for(int row=0;row<2;row++){
   LinearLayout rg=row();
   for(int k=0;k<4;k++){
    final int j=row*4+k;LinearLayout cell=new LinearLayout(context);cell.setOrientation(LinearLayout.VERTICAL);
    LinearLayout top=row();
    top.addView(label("核心"+j,11,0xffc8dfd9,false),new LinearLayout.LayoutParams(0,-2,1));
    corePct[j]=label("—",11,0xff05d98d,false);top.addView(corePct[j]);cell.addView(top,new LinearLayout.LayoutParams(-1,-2));
    coreMeter[j]=new Meter(context,0x26ffffff);LinearLayout.LayoutParams ml=new LinearLayout.LayoutParams(-1,dp(5));ml.topMargin=dp(4);ml.bottomMargin=dp(4);cell.addView(coreMeter[j],ml);
    coreFreq[j]=label("—",12,0xffffffff,true);cell.addView(coreFreq[j]);
    LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,-2,1);if(k>0)cp.leftMargin=dp(6);rg.addView(cell,cp);
   }
   LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,-2);if(row>0)rp.topMargin=dp(9);cpu.addView(rg,rp);
  }
  root.addView(cpu,new LinearLayout.LayoutParams(-1,-2));
  // CPU process ranking.
  LinearLayout proc=card(0xfffdfefb,22,16,13);marginTop(proc,10);
  LinearLayout ph=row();ph.addView(label("CPU 占用排行",18,0xff1d3534,true),new LinearLayout.LayoutParams(0,-2,1));
  TextView all=label("全部进程 ›",12,0xff00776b,true);all.setOnClickListener(v->a.go(2));ph.addView(all);proc.addView(ph);gap(proc,7);
  procEmpty=label("等待第二次采样…",12,0xff58706c,false);proc.addView(procEmpty,new LinearLayout.LayoutParams(-1,-2));
  procRows=new LinearLayout(context);procRows.setOrientation(LinearLayout.VERTICAL);
  for(int j=0;j<5;j++){
   LinearLayout r=row();TextView rank=label("0"+(j+1),12,j==0?0xffb64b2d:0xff58706c,true);r.addView(rank,new LinearLayout.LayoutParams(dp(28),-2));
   procName[j]=label("",13,0xff1d3534,false);procName[j].setSingleLine(true);procName[j].setEllipsize(android.text.TextUtils.TruncateAt.END);r.addView(procName[j],new LinearLayout.LayoutParams(0,-2,1));
   procPct[j]=label("",13,0xff1d3534,true);procPct[j].setGravity(Gravity.RIGHT);r.addView(procPct[j],new LinearLayout.LayoutParams(dp(58),-2));
   procRows.addView(r,new LinearLayout.LayoutParams(-1,dp(29)));}
  proc.addView(procRows,new LinearLayout.LayoutParams(-1,-2));proc.setOnClickListener(v->a.go(2));
  root.addView(proc,new LinearLayout.LayoutParams(-1,-2));
  // Memory card.
  LinearLayout mem=card(0xfffdfefb,22,16,13);marginTop(mem,10);
  LinearLayout mh=row();mh.addView(label("可用内存",18,0xff1d3534,true),new LinearLayout.LayoutParams(0,-2,1));
  TextView manage=label("管理应用 ›",12,0xff00776b,true);mh.addView(manage);mem.addView(mh);gap(mem,4);
  LinearLayout mbig=row();memFree=label("—",28,0xff1d3534,true);mbig.addView(memFree);memTotal=label("",12,0xff58706c,false);memTotal.setGravity(Gravity.BOTTOM);LinearLayout.LayoutParams mt=new LinearLayout.LayoutParams(0,-2,1);mt.bottomMargin=dp(5);mt.leftMargin=dp(8);mbig.addView(memTotal,mt);mem.addView(mbig);gap(mem,5);
  LinearLayout mu=row();mu.addView(label("物理内存已用",12,0xff58706c,false),new LinearLayout.LayoutParams(0,-2,1));memUse=label("—",12,0xff1d3534,true);mu.addView(memUse);mem.addView(mu);
  memMeter=new Meter(context,0xffe8ede9);memMeter.setColor(0xff00776b);LinearLayout.LayoutParams ml=new LinearLayout.LayoutParams(-1,dp(6));ml.topMargin=dp(5);ml.bottomMargin=dp(10);mem.addView(memMeter,ml);
  LinearLayout su=row();su.addView(label("交换空间已用",12,0xff58706c,false),new LinearLayout.LayoutParams(0,-2,1));swapUse=label("—",12,0xff1d3534,true);su.addView(swapUse);mem.addView(su);
  swapMeter=new Meter(context,0xffe8ede9);swapMeter.setColor(0xff9998c9);LinearLayout.LayoutParams sl=new LinearLayout.LayoutParams(-1,dp(6));sl.topMargin=dp(5);mem.addView(swapMeter,sl);
  mem.setOnClickListener(v->a.go(1));
  root.addView(mem,new LinearLayout.LayoutParams(-1,-2));
  // GPU card.
  LinearLayout gpu=card(0xffffe8da,22,16,13);marginTop(gpu,10);
  LinearLayout gh=row();gh.addView(label("图形处理器",18,0xff1d3534,true),new LinearLayout.LayoutParams(0,-2,1));
  TextView probe=label("采样频率 ›",12,0xffb64b2d,true);gh.addView(probe);gpu.addView(gh);gap(gpu,3);
  renderer=label(b.renderer,12,0xff795944,false);renderer.setSingleLine(true);renderer.setEllipsize(android.text.TextUtils.TruncateAt.END);gpu.addView(renderer);gap(gpu,5);
  LinearLayout gs=row();LinearLayout gl=col();gpuLoad=label("—",27,0xff1d3534,true);gl.addView(gpuLoad);gl.addView(label("GPU 负载",11,0xff795944,false));
  LinearLayout gt=col();gpuTemp=label("—",27,0xff1d3534,true);gt.addView(gpuTemp);gt.addView(label("最高温度",11,0xff795944,false));
  gs.addView(gl,new LinearLayout.LayoutParams(0,-2,1));gs.addView(gt,new LinearLayout.LayoutParams(0,-2,1));gpu.addView(gs);
  gpuMeter=new Meter(context,0x33a55430);LinearLayout.LayoutParams gm=new LinearLayout.LayoutParams(-1,dp(6));gm.topMargin=dp(6);gm.bottomMargin=dp(7);gpu.addView(gpuMeter,gm);
  LinearLayout gf=row();gf.addView(label("最近频率",12,0xff795944,false),new LinearLayout.LayoutParams(0,-2,1));clock=label("尚未采样",12,0xffb64b2d,true);gf.addView(clock);gpu.addView(gf);
  gpu.setOnClickListener(v->{if(!a.probing){b.clock="采样中…";if(a.api==null)a.connect(true);else a.trace();}});
  root.addView(gpu,new LinearLayout.LayoutParams(-1,-2));
  // Battery/device card.
  LinearLayout dev=card(0xfffdfefb,22,16,13);marginTop(dev,10);
  LinearLayout dh=row();dh.addView(label("电池与设备",18,0xff1d3534,true),new LinearLayout.LayoutParams(0,-2,1));
  TextView monitor=label(Math.round(a.getDisplay().getRefreshRate())+" Hz · 监测 ›",12,0xff00776b,true);dh.addView(monitor);dev.addView(dh);gap(dev,7);
  devRow(dev,"电池",batt=label("—",13,0xff1d3534,false),null);
  devRow(dev,"电池温度",btemp=label("—",13,0xff1d3534,true),null);
  devRow(dev,"充放功率",power=label("—",13,0xff1d3534,false),null);
  devRow(dev,"存储 / 开机",storage=label("—",12,0xff1d3534,false),null);
  root.addView(dev,new LinearLayout.LayoutParams(-1,-2));dev.setOnClickListener(v->a.go(5));
 }
 void devRow(LinearLayout p,String k,TextView v,Object ignored){LinearLayout r=row();r.addView(label(k,12,0xff58706c,false));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);v.setGravity(Gravity.RIGHT);r.addView(v,lp);p.addView(r,new LinearLayout.LayoutParams(-1,-2));}
 void sync(){
  float cpu=b.filled>0?b.loads[0][9]:Float.NaN;cpuBig.setText(b.filled>0?b.percent(cpu):"—");cpuBig.setTextColor(SignalColors.loadOnDark(cpu*100f));
  cpuTemp.setText(b.ct>=0?String.format(java.util.Locale.US,"核心最高温度 %.1f°C",b.ct):"正在读取温度");
  for(int j=0;j<8;j++){float v=b.filled>0?b.loads[j+1][9]:Float.NaN;int color=SignalColors.loadOnDark(v*100f);corePct[j].setText(b.filled>0?b.percent(v):"—");corePct[j].setTextColor(color);coreMeter[j].setFraction(Float.isFinite(v)?v:0,color);coreFreq[j].setText(b.f[j][0]>0?b.f[j][0]+" MHz":"—");}
  boolean has=b.names[0]!=null;procEmpty.setVisibility(has?GONE:VISIBLE);procRows.setVisibility(has?VISIBLE:GONE);
  for(int j=0;j<5;j++){procName[j].setText(has?b.names[j]:"");procPct[j].setText(has?String.format(java.util.Locale.US,"%.1f%%",b.pct[j]):"");}
  memFree.setText(b.total>0?b.fmt("%.2f GiB",b.free/1048576.):"—");memTotal.setText("共 "+b.fmt("%.2f GiB",b.total/1048576.));
  memUse.setText(b.percent(b.total>0?1-b.free*1f/b.total:0));memMeter.setFraction(b.total>0?Math.max(0,Math.min(1,1-b.free*1f/b.total)):0,0xff00776b);
  swapUse.setText(String.format(java.util.Locale.US,"%.2f / %.1f GiB",(b.swap-b.sfree)/1048576.,b.swap/1048576.));swapMeter.setFraction(b.swap>0?Math.max(0,Math.min(1,1-b.sfree*1f/b.swap)):0,0xff9998c9);
  renderer.setText(b.renderer);float gl=b.gpu>=0?b.gpu*100f:-1;gpuLoad.setText(b.percent(b.gpu));gpuLoad.setTextColor(SignalColors.loadOnLight(gl));gpuMeter.setFraction(Float.isFinite(b.gpu)?b.gpu:0,SignalColors.loadOnLight(gl));gpuTemp.setText(b.gt<0?"—":b.fmt("%.1f°C",b.gt));clock.setText(b.clock);
  batt.setText(b.batt);btemp.setText(b.btemp);btemp.setTextColor(SignalColors.batteryTemperatureOnLight(b.btempC));power.setText(b.power);storage.setText(b.fmt("%.1f GiB",new android.os.StatFs(a.getFilesDir().getPath()).getAvailableBytes()/1073741824.)+" · "+b.uptime);
 }
 @Override protected void onAttachedToWindow(){super.onAttachedToWindow();if(!started){started=true;ui.post(refresh);}}
 @Override protected void onDetachedFromWindow(){started=false;ui.removeCallbacks(refresh);super.onDetachedFromWindow();}
 int dp(int v){return a.d(v);}
 LinearLayout row(){LinearLayout v=new LinearLayout(a);v.setOrientation(LinearLayout.HORIZONTAL);v.setGravity(Gravity.CENTER_VERTICAL);return v;}
 LinearLayout col(){LinearLayout v=new LinearLayout(a);v.setOrientation(LinearLayout.VERTICAL);return v;}
 LinearLayout card(int color,int radius,int hpad,int vpad){LinearLayout v=col();GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));v.setBackground(g);v.setPadding(dp(hpad),dp(vpad),dp(hpad),dp(vpad));return v;}
 TextView label(String s,int size,int color,boolean bold){TextView v=new TextView(a);v.setText(s);v.setTextSize(size);v.setTextColor(color);if(bold)v.setTypeface(Typeface.DEFAULT_BOLD);return v;}
 void gap(LinearLayout p,int h){View v=new View(a);p.addView(v,new LinearLayout.LayoutParams(-1,dp(h)));}
 void marginTop(View v,int top){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(top);v.setLayoutParams(lp);}
 static final class Meter extends View{
  final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);float fraction;int color;final int track;final float density;
  Meter(Main a,int track){super(a);this.track=track;density=a.getResources().getDisplayMetrics().density;}
  void setColor(int c){color=c;}void setFraction(float f,int c){fraction=Math.max(0,Math.min(1,f));color=c;invalidate();}
  protected void onDraw(Canvas c){float u=density,w=getWidth(),h=getHeight();c.save();c.scale(u,u);p.setColor(track);c.drawRoundRect(0,0,w/u,h/u,h/(2*u),h/(2*u),p);if(fraction>0){p.setColor(color);c.drawRoundRect(0,0,Math.max(h/u,w/u*fraction),h/u,h/(2*u),h/(2*u),p);}c.restore();}
 }
}
