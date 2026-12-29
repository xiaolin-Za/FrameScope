package local.calmpad;

import android.app.*;
import android.graphics.*;
import android.content.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import static local.calmpad.Main.*;

final class HudEditor {
 final Main a;
 final Lab lab;
 final SharedPreferences prefs;
 final ArrayList<Integer> ids;
 final String[] labels=Sample.titles.clone();
 final Preview preview;
 final TextView status;
 final ScrollView scroll;
 HudEditor(Lab l){
  lab=l;a=l.a;prefs=l.prefs;
  for(int i=15;i<23;i++)labels[i]+=" 频率";
  ids=HudOrder.resolve(prefs.getLong("fields",Sample.DEFAULT),prefs.getInt("primary",0),prefs.getString("hud_order",""),labels.length);
  scroll=new ScrollView(a);
  LinearLayout wrap=a.box(true);int pad=a.d(15);wrap.setPadding(pad,pad,pad,pad);
  LinearLayout bar=a.box(false);
  status=a.txt("",16,INK,true);a.add(bar,status,0,46,1,3);
  a.add(bar,a.button("添加指标",MINT,INK,v->choose()),94,38,0,3);
  a.add(wrap,bar,-1,-2,0,0);
  a.add(wrap,a.txt("按住右侧手柄拖动排序，第一格用于主曲线。轻点移除，横线表示暂无读数。",13,SOFT,false),-1,-2,0,5);
  preview=new Preview(a);scroll.addView(preview);
  a.add(wrap,scroll,-1,Math.min(370,Math.max(132,a.metrics.heightDp-305)),0,4);
  refresh();
  new AlertDialog.Builder(a).setTitle("编辑悬浮窗").setView(wrap)
   .setNeutralButton("取消",null).setPositiveButton("保存并展开",(dialog,n)->{
    prefs.edit().putLong("fields",HudOrder.mask(ids)).putInt("primary",ids.get(0))
      .putString("hud_order",HudOrder.save(ids)).putBoolean("compact",false).apply();
    lab.change();lab.home();
   }).show();
 }
 void refresh(){status.setText("已选 "+ids.size()+" 项");preview.requestLayout();preview.invalidate();}
 void choose(){
  boolean[] selected=new boolean[labels.length];for(int i:ids)selected[i]=true;
  new AlertDialog.Builder(a).setTitle("显示指标").setMultiChoiceItems(labels,selected,(d,i,on)->selected[i]=on)
    .setPositiveButton("应用",(d,j)->{
     long bits=0;for(int i=0;i<selected.length;i++)if(selected[i])bits|=1L<<i;
     if(bits==0){a.toast("请保留一个指标");return;}
     ArrayList<Integer> result=HudOrder.resolve(bits,ids.get(0),HudOrder.save(ids),labels.length);
     ids.clear();ids.addAll(result);refresh();
    }).setNegativeButton("取消",null).show();
 }
 final class Preview extends View{
  final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
  final float dp;int dragging=-1,over=-1;float dx,dy,px,py;boolean moved;
  Preview(Context context){super(context);dp=getResources().getDisplayMetrics().density;setContentDescription("悬浮窗指标排序区");}
  protected void onMeasure(int sw,int sh){setMeasuredDimension(MeasureSpec.getSize(sw),a.d(88+54*(ids.size()/2)));}
  float w(){return getWidth()/dp;}
  RectF slot(int n){
   if(n==0)return new RectF(8,8,w()-8,75);
   float x=8+(n-1)%2*(w()-10)/2,y=81+(n-1)/2*54;
   return new RectF(x,y,x+(w()-22)/2,y+48);
  }
  int hit(float x,float y){for(int i=0;i<ids.size();i++)if(slot(i).contains(x,y))return i;return -1;}
  void cell(Canvas c,int index,boolean floating){
   int id=ids.get(index);RectF b=slot(index);
   if(floating)b.offsetTo(Math.max(5,Math.min(w()-b.width()-5,px-b.width()*.5f)),Math.max(2,py-b.height()*.5f));
   p.setStyle(Paint.Style.FILL);p.setColor(floating?0xff167e69:index==0?0xff1c524b:0xff264542);
   c.drawRoundRect(b,10,10,p);
   if(over==index&&!floating){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2);p.setColor(0xffffb671);c.drawRoundRect(b,10,10,p);p.setStyle(Paint.Style.FILL);}
   Sample sample=FloatMeter.instance!=null&&FloatMeter.instance.root!=null?FloatMeter.instance.root.sample:null;
   String value=sample==null?"—":Sample.value(id,sample.v[id]);
   p.setColor(0xffa6f5d5);p.setTextSize(index==0?14:12);p.setTypeface(Typeface.DEFAULT_BOLD);
   c.drawText((index==0?"主曲线  ·  ":"")+labels[id],b.left+10,b.top+(index==0?24:19),p);
   p.setTextSize(index==0?21:14);p.setColor(-1);c.drawText(value,b.left+10,b.bottom-9,p);
   p.setColor(0x99ffffff);for(int i=0;i<3;i++)for(int j=0;j<2;j++)c.drawCircle(b.right-16+j*5,b.centerY()-5+i*5,1.15f,p);
  }
  protected void onDraw(Canvas c){
   c.save();c.scale(dp,dp);p.setColor(0xff102927);c.drawRoundRect(0,0,w(),getHeight()/dp,15,15,p);
   for(int i=0;i<ids.size();i++)if(!moved||i!=dragging)cell(c,i,false);
   if(moved&&dragging>=0)cell(c,dragging,true);c.restore();
  }
  public boolean onTouchEvent(MotionEvent e){
   px=e.getX()/dp;py=e.getY()/dp;
   switch(e.getActionMasked()){
    case 0:dragging=hit(px,py);dx=px;dy=py;moved=false;
     if(dragging<0)return false;
     if(px>slot(dragging).right-32)getParent().requestDisallowInterceptTouchEvent(true);
     return true;
    case 2:
     if(dragging<0)return false;
     if(Math.hypot(px-dx,py-dy)>6)moved=true;
     if(moved){
      getParent().requestDisallowInterceptTouchEvent(true);
      int edge=scroll.getScrollY();if(py*dp<edge+a.d(26))scroll.scrollBy(0,-a.d(8));
      if(py*dp>edge+scroll.getHeight()-a.d(26))scroll.scrollBy(0,a.d(8));
      over=hit(px,py);invalidate();
     }return true;
    case 1:
     if(moved)HudOrder.move(ids,dragging,hit(px,py));
     else if(dragging>=0&&ids.size()>1)ids.remove(dragging);
     else a.toast("至少保留一个指标");
     break;
    case 3:break;
    default:return true;
   }
   dragging=over=-1;moved=false;refresh();return true;
  }
 }
}
