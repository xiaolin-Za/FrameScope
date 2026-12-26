package local.calmpad;
import android.animation.ValueAnimator;
import android.graphics.*;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
class TabIcon extends View{
 final int target;final String name;final Main main;Paint p=new Paint(1);float activeAmount;ValueAnimator activeAnim;
 TabIcon(Main a,int i,String n,int t){super(a);main=a;target=t;name=n;setContentDescription(n);}
 boolean isActive(){
  return target>=0&&(target==main.page||target==6&&main.page==7||target==5&&FloatMeter.active);
 }
 void animateActive(boolean on,boolean animate){
  float want=on?1f:0f;
  if(activeAnim!=null){activeAnim.cancel();activeAnim=null;}
  if(!animate||Math.abs(activeAmount-want)<.0001f){activeAmount=want;invalidate();return;}
  final ValueAnimator next=ValueAnimator.ofFloat(activeAmount,want);
  next.setDuration(250);next.setInterpolator(new DecelerateInterpolator(1.6f));
  next.addUpdateListener(a->{activeAmount=(Float)a.getAnimatedValue();invalidate();});
  activeAnim=next;next.start();
 }
 protected void onDraw(Canvas c){
  if(main.navStyle!=0&&target>=0)return;
  float u=getResources().getDisplayMetrics().density;boolean compact=getWidth()/u<64;
  float w=getWidth()/u,h=getHeight()/u;
  c.save();c.scale(u,u);
  int plain=target==5?0xff096556:0xff475f5b;
  p.setColor(Motion.blend(plain,0xffffffff,activeAmount));p.setTextAlign(Paint.Align.CENTER);
  p.setTypeface(Typeface.DEFAULT_BOLD);p.setTextSize(compact?12:15);
  String label=name;

  if(target==5)label=compact?"监测":FloatMeter.active?"监测中":"悬浮监测";
  c.drawText(label,w/2,(h-p.ascent()-p.descent())/2,p);c.restore();
 }
}
