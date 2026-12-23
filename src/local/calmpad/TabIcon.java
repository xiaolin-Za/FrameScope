package local.calmpad;
import android.graphics.*;
import android.view.*;
class TabIcon extends View{
 final int id;final String name;final Main main;Paint p=new Paint(1);
 TabIcon(Main a,int i,String n){super(a);main=a;id=i;name=n;setContentDescription(n);}
 protected void onDraw(Canvas c){
  float u=getResources().getDisplayMetrics().density;boolean compact=getWidth()/u<64;
  boolean active=id==main.page||id==5&&FloatMeter.active;
  float w=getWidth()/u,h=getHeight()/u;
  c.save();c.scale(u,u);
  if(active||id==5){p.setColor(active?0xff103e3b:0xffcfede1);c.drawRoundRect(2,h/2-19,w-2,h/2+19,21,21,p);}
  p.setColor(active?-1:id==5?0xff096556:0xff475f5b);p.setTextAlign(Paint.Align.CENTER);
  p.setTypeface(Typeface.DEFAULT_BOLD);p.setTextSize(compact?12:15);
  String label=name;
  if(id==4)label="详情";
  if(id==5)label=compact?"监测":FloatMeter.active?"监测中":"悬浮监测";
  c.drawText(label,w/2,(h-p.ascent()-p.descent())/2,p);c.restore();
 }
}

