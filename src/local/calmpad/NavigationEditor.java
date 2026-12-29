package local.calmpad;

import android.animation.ValueAnimator;
import android.app.Dialog;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;

/** Navigation editor. Pick a mode, then drag its live preview. */
final class NavigationEditor extends Dialog {
 final Main a;
 final NavTrack preview;
 final LinearLayout[] choices=new LinearLayout[4];
 final TextView[] names=new TextView[4],speeds=new TextView[3];
 final ImageView[] checks=new ImageView[4];
 final TextView detail;
 final String[] notes={"纯文字标签，选中项用深绿滑块标记。","柔光跟随手势，松手时光束回到图标正中。","圆钮抬起落下，两侧图标随它向外让位。","墨滴先拉出细线，再收成一滴。"};
 int current,hover=1;
 boolean demoPaused;
 float downX;
 final int[] seq={3,4,2,0,1,5,1};
 int step;
 final Runnable demo=new Runnable(){
  public void run(){
   if(!isShowing()||a.isDestroyed()||!ValueAnimator.areAnimatorsEnabled()||demoPaused)return;
   int dest=seq[step++%seq.length];if(dest==hover)dest=(dest+1)%6;
   preview.show(dest,true);hover=dest;preview.postDelayed(this,a.navTime(1460));
  }
 };
 NavigationEditor(Main owner){
  super(owner);a=owner;
  requestWindowFeature(Window.FEATURE_NO_TITLE);
  getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
  getWindow().setDimAmount(.38f);
  LinearLayout panel=a.box(true);panel.setBackground(a.shape(AppTheme.tone(0xfff7f9f6,0xff101918),27));
  int m=a.d(20);panel.setPadding(m,a.d(16),m,a.d(18));
  LinearLayout top=a.box(false);
  a.add(top,a.txt("导航动效",22,Main.INK,true),0,42,1,0);
  a.add(top,a.button("完成",0xff103e3b,-1,v->dismiss()),77,37,0,0);
  a.add(panel,top,-1,-2,0,0);
  ScrollView scroll=new ScrollView(a);scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
  LinearLayout inner=a.box(true);scroll.addView(inner);a.add(panel,scroll,-1,-2,1,0);
  preview=new NavTrack(a,a.navStyle,true);
  preview.setOnTouchListener((v,e)->touch(e));preview.setContentDescription("拖动或点按预览");
  a.add(inner,preview,-1,78,0,3);
  detail=a.txt("",13,Main.SOFT,false);detail.setGravity(Gravity.CENTER);
  a.add(inner,detail,-1,42,0,0);
  for(int j=0;j<2;j++){
   LinearLayout line=a.box(false);
   for(int k=0;k<2;k++){
    int id=(2*j+k+1)%4;
    LinearLayout cell=choices[id]=a.box(false);cell.setPadding(a.d(10),0,a.d(9),0);
    names[id]=a.txt(NavTrack.NAMES[id],a.metrics.widthDp<390?13:15,Main.INK,true);
    a.add(cell,names[id],0,48,1,2);
    a.add(cell,checks[id]=new ImageView(a),19,19,0,1);
    cell.setOnClickListener(v->{a.selectStyle(id);paint();play();});
    a.add(line,cell,0,52,1,4);
   }
   a.add(inner,line,-1,-2,0,0);
  }
  a.add(inner,a.txt("切换速度",15,Main.INK,true),-1,36,0,4);
  LinearLayout pace=a.box(false);
  String[] captions={"轻快","标准","舒展"};
  for(int j=0;j<3;j++){
   int k=j;speeds[j]=a.button(captions[j],Main.BG,Main.INK,v->{
    a.speed=k;a.pref.edit().putInt("nav_speed",k).apply();paint();play();
   });a.add(pace,speeds[j],0,40,1,4);
  }
  a.add(inner,pace,-1,-2,0,0);
  Switch sw=new Switch(a);sw.setText("显示导航文字");sw.setTextSize(15);sw.setTextColor(Main.INK);
  sw.setChecked(a.navLabels);sw.setOnCheckedChangeListener((v,on)->{
   a.navLabels=on;a.pref.edit().putBoolean("nav_labels",on).apply();
   a.track.invalidate();for(TabIcon i:a.iconsBar)i.invalidate();preview.invalidate();
  });
  a.add(inner,sw,-1,46,0,5);
  TextView tip=a.txt("顶部和副分页同步生效。可在上方预览区左右滑动。",12,Main.SOFT,false);a.add(inner,tip,-1,-2,0,5);
  setContentView(panel);paint();preview.show(hover,false);
 }
 void play(){
  preview.removeCallbacks(demo);demoPaused=false;preview.show(hover,false);preview.postDelayed(demo,100);
 }
 void paint(){
  current=a.navStyle;preview.mode=current;detail.setText(notes[current]);preview.invalidate();
  for(int j=0;j<4;j++){
   boolean on=j==current;
   GradientDrawable g=a.shape(on?AppTheme.tone(0xffd9f2e7,0xff204e43):AppTheme.tone(0xffe9eeea,0xff243834),15);
   if(on)g.setStroke(a.d(1),0xff76c1a8);
   choices[j].setBackground(g);choices[j].setSelected(on);names[j].setTextColor(on?AppTheme.tone(0xff004e3e,0xff8debcc):AppTheme.tone(0xff3d5550,0xffe9f6f2));
   checks[j].setImageDrawable(new Check(on));
  }
  for(int i=0;i<3;i++){
   speeds[i].setBackground(a.shape(i==a.speed?Main.DARK:AppTheme.tone(0xffe9eeea,0xff243834),14));speeds[i].setTextColor(i==a.speed?-1:Main.INK);
   speeds[i].setSelected(i==a.speed);
  }
 }
 boolean touch(MotionEvent event){
  float pos=event.getX()/Math.max(1,preview.getWidth())*6-.5f;
  switch(event.getActionMasked()){
   case 0:preview.removeCallbacks(demo);demoPaused=true;downX=event.getX();preview.stop();break;
   case 2:
    if(Math.abs(event.getX()-downX)>a.d(4)){
     preview.getParent().requestDisallowInterceptTouchEvent(true);
     pos=Math.max(0,Math.min(5,pos));int left=(int)pos;
     preview.start(left,Math.min(5,left+1));preview.move(pos-left);
    }break;
   case 1:case 3:
    hover=Math.max(0,Math.min(5,Math.round(pos)));preview.show(hover,true);demoPaused=false;
    preview.postDelayed(demo,2300);break;
  }
  return true;
 }
 public void show(){
  super.show();Window w=getWindow();w.setLayout(Math.min(a.d(494),a.getResources().getDisplayMetrics().widthPixels-a.d(22)),-2);
  preview.postDelayed(demo,480);
 }
 public void onStop(){preview.removeCallbacks(demo);preview.stop();super.onStop();}
 static final class Check extends Drawable{
  final boolean on;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
  Check(boolean active){on=active;}
  public void draw(Canvas c){
   c.save();c.translate(getBounds().left,getBounds().top);c.scale(getBounds().width()/20f,getBounds().height()/20f);
   p.setStyle(on?Paint.Style.FILL:Paint.Style.STROKE);p.setStrokeWidth(1.4f);p.setColor(on?AppTheme.tone(0xff0a7662,0xff8debcc):0xff9aaea6);c.drawCircle(10,10,8.6f,p);
   if(on){p.setColor(-1);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(1.9f);c.drawLine(6,10,9,13,p);c.drawLine(9,13,14.5f,7.5f,p);}
   c.restore();
  }
  public void setAlpha(int a){p.setAlpha(a);}
  public void setColorFilter(ColorFilter f){p.setColorFilter(f);}
  public int getOpacity(){return PixelFormat.TRANSLUCENT;}
 }
}
