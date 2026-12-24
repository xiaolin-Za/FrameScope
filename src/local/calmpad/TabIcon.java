package local.calmpad;
import android.graphics.*;
import android.view.*;
class TabIcon extends View{
 final int target;final String name;final Main main;Paint p=new Paint(1);
 TabIcon(Main a,int i,String n,int t){super(a);main=a;target=t;name=n;setContentDescription(n);}
 protected void onDraw(Canvas c){
  float u=getResources().getDisplayMetrics().density;boolean compact=getWidth()/u<64;
  boolean active=target>=0&&(target==main.page||target==6&&main.page==7||target==5&&FloatMeter.active);
  float w=getWidth()/u,h=getHeight()/u;
  c.save();c.scale(u,u);
  if(active||target==5){p.setColor(active?0xff103e3b:0xffcfede1);c.drawRoundRect(2,h/2-19,w-2,h/2+19,21,21,p);}
  p.setColor(active?-1:target==5?0xff096556:0xff475f5b);p.setTextAlign(Paint.Align.CENTER);
  p.setTypeface(Typeface.DEFAULT_BOLD);p.setTextSize(compact?12:15);
  String label=name;
  if(target==4)label="详情";
  if(target==5)label=compact?"监测":FloatMeter.active?"监测中":"悬浮监测";
  c.drawText(label,w/2,(h-p.ascent()-p.descent())/2,p);c.restore();
 }
}
