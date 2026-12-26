package local.calmpad;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.function.IntConsumer;

/** Text-first version of the navigation motion. The rail has no background. */
final class SectionRail extends LinearLayout {
 final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
 final Path path=new Path();
 final float unit;
 final LinearGradient light=new LinearGradient(0,0,0,1,0xa184e5be,0x0077d6bd,Shader.TileMode.CLAMP);
 int mode,index,from,to;
 float phase=1f;
 ValueAnimator animator;
 IntConsumer action;
 boolean swiping;
 float downX,downY;
 int slop;
 SectionRail(Context c,int first){
  super(c);unit=getResources().getDisplayMetrics().density;
  slop=ViewConfiguration.get(c).getScaledTouchSlop();
  mode=c.getSharedPreferences("rules",0).getInt(NavTrack.KEY,1);
  setOrientation(HORIZONTAL);setGravity(Gravity.CENTER_VERTICAL);setWillNotDraw(false);setClipChildren(false);
  from=to=index=first;
 }
 void clearAnim(){if(animator!=null){animator.cancel();animator=null;}}
 void style(int style){mode=style;select(index,false);}
 void select(int target,boolean slide){
  int old=index;index=target;clearAnim();
  for(int i=0;i<getChildCount();i++){View item=getChildAt(i);item.setSelected(i==index);item.setBackground(null);}
  from=old;to=index;
  if(slide&&old!=target&&ValueAnimator.areAnimatorsEnabled()){
   animator=ValueAnimator.ofFloat(0,1);animator.setDuration(280);animator.setInterpolator(NavTrack.EASE);
   animator.addUpdateListener(v->at(v.getAnimatedFraction()));animator.start();
  }else at(1);
 }
 void start(int destination){clearAnim();from=index;to=destination;at(0);}
 void at(float p){
  phase=p;
  for(int i=0;i<getChildCount();i++){
   if(!(getChildAt(i) instanceof TextView))continue;
   TextView item=(TextView)getChildAt(i);
   float mix=from==to?(i==to?1:0):i==from?1-p:i==to?p:0;
   int color=mode==0?Motion.blend(0xff29453f,0xffffffff,mix):Motion.blend(0xff4a625b,0xff00553e,mix);
   if(color!=item.getCurrentTextColor())item.setTextColor(color);
   item.setTranslationY(mode==2&&from!=to&&i==to?-unit*2*4*p*(1-p):0);
  }
  invalidate();
 }
 float center(View v){return (v.getLeft()+v.getRight())*.5f;}
 void r(Canvas c,float x,float y,float w,float h,int color){
  paint.setColor(color);c.drawRoundRect(x-w/2,y-h/2,x+w/2,y+h/2,h*.5f,h*.5f,paint);
 }
 protected void onDraw(Canvas c){
  if(from>=getChildCount()||to>=getChildCount())return;
  View a=getChildAt(from),b=getChildAt(to);
  float p=phase,x0=center(a),x1=center(b),x=x0+(x1-x0)*p,h=getHeight(),u=unit;
  float width=a.getWidth()+(b.getWidth()-a.getWidth())*p;
  float spin=from==to?0:4*p*(1-p);
  float span=Math.min(width*.38f,40*u);
  paint.setStyle(Paint.Style.FILL);
  if(mode==0){
   // Keep the original text-chip transition for the classic setting.
   if(from!=to)r(c,x0,h/2,a.getWidth(),a.getHeight(),Color.argb((int)(255*(1-p)),9,104,94));
   r(c,x1,h/2,b.getWidth(),b.getHeight(),Color.argb((int)(255*p),9,104,94));
  }else if(mode==1){
   float tail=x-Math.signum(x1-x0)*spin*span*.61f,y=h*.07f;
   c.save();c.translate(0,y);c.scale(1,h*.92f);
   path.rewind();path.moveTo(x-span*.51f,0);path.lineTo(x+span*.51f,0);
   path.lineTo(tail+width*.49f,1);path.lineTo(tail-width*.49f,1);path.close();
   paint.setColor(-1);paint.setShader(light);c.drawPath(path,paint);paint.setShader(null);c.restore();
   r(c,x,y,span,3*u,0xff0a8965);
  }else if(mode==2){
   float mid=h*.5f-spin*u*2;
   r(c,x,mid,width*.91f-spin*width*.22f,h*(.82f-.18f*spin),0xffc2efdc);
   float gap=span*(.35f+spin*.5f);
   r(c,x-gap,mid+h*.35f,span*.76f,3*u,0xff10775a);
   r(c,x+gap,mid+h*.35f,span*.76f,3*u,0xff10775a);
  }else{
   float y=h-5*u,radius=3*u,lag=Math.min(width*.54f,Math.abs(x1-x0)*.46f)*spin;
   float len=span*(1-.73f*spin);
   float l=x-lag*.50f-len*.5f,t=x+lag*.50f+len*.5f;
   float rr=radius*(1+.30f*spin),neck=rr*(1-.8f*spin);
   path.rewind();path.moveTo(l,y-rr);path.cubicTo(l+len*.5f,y-rr,x-lag*.19f,y-neck,x,y-neck);
   path.cubicTo(x+lag*.19f,y-neck,t-len*.5f,y-rr,t,y-rr);path.lineTo(t,y+rr);
   path.cubicTo(t-len*.5f,y+rr,x+lag*.19f,y+neck,x,y+neck);path.cubicTo(x-lag*.19f,y+neck,l+len*.5f,y+rr,l,y+rr);path.close();
   paint.setColor(0xff103e3b);c.drawPath(path,paint);c.drawCircle(l,y,rr,paint);c.drawCircle(t,y,rr,paint);
  }
 }
 // In the benchmark Activity only the mode selector itself owns horizontal swipes.
 @Override public boolean onInterceptTouchEvent(MotionEvent e){
  if(action==null)return false;
  if(e.getActionMasked()==0){downX=e.getX();downY=e.getY();swiping=false;}
  if(e.getActionMasked()==2&&e.getPointerCount()==1){
   float dx=e.getX()-downX,dy=e.getY()-downY;
   if(Math.abs(dx)>slop&&Math.abs(dx)>Math.abs(dy)*1.4f){getParent().requestDisallowInterceptTouchEvent(true);swiping=true;return true;}
  }
  return false;
 }
 @Override public boolean onTouchEvent(MotionEvent e){
  if(!swiping||action==null)return super.onTouchEvent(e);
  float dx=e.getX()-downX;int target=index+(dx<0?1:-1);
  if(target<0||target>=getChildCount()||!getChildAt(target).isEnabled())target=index;
  if(e.getActionMasked()==2){if(to!=target)start(target);at(Math.min(1,Math.abs(dx)/Math.max(1,getWidth()/3)));}
  else if(e.getActionMasked()==1||e.getActionMasked()==3){
   swiping=false;
   if(e.getActionMasked()==1&&Math.abs(dx)>30*unit&&target!=index)action.accept(target);
   else select(index,false);
  }
  return true;
 }
 @Override protected void onDetachedFromWindow(){clearAnim();super.onDetachedFromWindow();}
}
