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
 final NavPaint fx=new NavPaint();
 final float unit;
 final Shader glass=new LinearGradient(0,0,0,1,new int[]{AppTheme.tone(0xffd0f3e6,0xff204e43),AppTheme.tone(0xffaee6d3,0xff204e43)},null,Shader.TileMode.CLAMP);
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
  int old=index;float resume=to==target&&from==index?phase:0;index=target;clearAnim();
  for(int i=0;i<getChildCount();i++){View item=getChildAt(i);item.setSelected(i==index);item.setBackground(null);}
  from=old;to=index;
  if(slide&&old!=target&&ValueAnimator.areAnimatorsEnabled()){
   animator=ValueAnimator.ofFloat(resume,1);animator.setDuration(NavTrack.duration(getContext(),Math.round(295*(1-resume))));animator.setInterpolator(NavTrack.EASE);
   animator.addUpdateListener(v->at((Float)v.getAnimatedValue()));animator.start();
  }else at(1);
 }
 void start(int destination){clearAnim();from=index;to=destination;at(0);}
 void at(float p){
  phase=p;
  for(int i=0;i<getChildCount();i++){
   if(!(getChildAt(i) instanceof TextView))continue;
   TextView item=(TextView)getChildAt(i);
   float mix=from==to?(i==to?1:0):i==from?1-p:i==to?p:0;
   int color=mode==0?Motion.blend(AppTheme.tone(0xff29453f,0xffe9f6f2),0xffffffff,mix):Motion.blend(AppTheme.tone(0xff4a625b,0xffacbfb9),AppTheme.tone(0xff00553e,0xff8debcc),mix);
   if(color!=item.getCurrentTextColor())item.setTextColor(color);
   float lift=mode==2&&from!=to?mix*4*p*(1-p):0;
   item.setTranslationY(mode==3?-unit*1.5f:mode==1?unit*1.0f:-unit*2.6f*lift);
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
   c.save();c.scale(u,u);
   fx.light(c,x/u,3,h/u-4,Math.min(115,width/u*1.11f),-Math.signum(x1-x0)*spin*span/u*.69f);
   c.restore();
  }else if(mode==2){
   float half=Math.min(width*.455f,69*u)*(1-.23f*spin);
   float y=h*.51f-spin*u*2.7f;
   float ry=Math.min(h*.395f,half);
   c.save();c.translate(x,y);c.scale(half,ry);
   paint.setColor(-1);paint.setShader(glass);c.drawRoundRect(-1,-1,1,1,ry/half,1,paint);paint.setShader(null);c.restore();
   if(spin>.001f){
    float gap=half+4*u;
    r(c,x-gap,y,u*4,spin*12*u,0xff68caae);r(c,x+gap,y,u*4,spin*12*u,0xff68caae);
   }
  }else{
   // Use the same continuous ink contour at underline scale.
   float scale=Math.min(1.25f,span/(27*u)),s=scale*(1f-.66f*spin);
   c.save();c.translate(x,h-u*5);c.scale(u*s,u*.54f);
   fx.ink(c,(x0-x)/(u*s),(x1-x)/(u*s),0,8.3f,p);
   c.restore();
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
   else if(to!=index&&phase>0&&ValueAnimator.areAnimatorsEnabled()){
    clearAnim();animator=ValueAnimator.ofFloat(phase,0);animator.setDuration(165);animator.setInterpolator(NavTrack.EASE);
    animator.addUpdateListener(v->at((Float)v.getAnimatedValue()));animator.start();
   }else select(index,false);
  }
  return true;
 }
 @Override protected void onDetachedFromWindow(){clearAnim();super.onDetachedFromWindow();}
}
