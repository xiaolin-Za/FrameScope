package local.calmpad;

import android.animation.*;
import android.view.*;
import android.view.animation.LinearInterpolator;
import android.widget.*;

/** One continuous gesture owns either the outer page or one list viewport. */
final class FlowPager {
 final Main a;
 final int[] xy=new int[2];
 final int slop;
 final float density;
 VelocityTracker tracker;
 float x0,y0,offset,grab;
 int scope,dir,to=-1,width;
 boolean tracking,owned,blocked,outer,commit,grabbed;
 View front,back;
 ValueAnimator animator;
 FlowPager(Main a){
  this.a=a;density=a.getResources().getDisplayMetrics().density;
  slop=ViewConfiguration.get(a).getScaledTouchSlop();
 }
 boolean moving(){return front!=null;}
 View page(int i){return a.pages.getChildAt(i<4?i:i-1);}
 boolean inside(View v,float x,float y){
  if(v==null||!v.isShown())return false;
  v.getLocationOnScreen(xy);
  return x>=xy[0]&&x<xy[0]+v.getWidth()&&y>=xy[1]&&y<xy[1]+v.getHeight();
 }
 boolean reserved(View v,float x,float y){
  if(!inside(v,x,y))return false;
  if(v instanceof Plot||v instanceof FramePlot||v instanceof ArchiveChartView||v instanceof AbsSeekBar||v instanceof EditText||
     v instanceof HorizontalScrollView||v instanceof android.widget.Switch)return true;
  if(v instanceof ViewGroup){
   ViewGroup g=(ViewGroup)v;
   for(int j=g.getChildCount()-1;j>=0;j--){
    View child=g.getChildAt(j);
    if(inside(child,x,y))return reserved(child,x,y);
   }
  }
  return false;
 }
 void recycle(){if(tracker!=null){tracker.recycle();tracker=null;}tracking=false;}
 void cancelChild(MotionEvent e){
  MotionEvent copy=MotionEvent.obtain(e);copy.setAction(MotionEvent.ACTION_CANCEL);
  a.deliver(copy);copy.recycle();
 }
 boolean dispatch(MotionEvent e){
  int act=e.getActionMasked();float x=e.getRawX(),y=e.getRawY();
  if(act==MotionEvent.ACTION_DOWN){
   recycle();owned=blocked=grabbed=false;grab=0;
   boolean top=inside(a.tabHost,x,y);
   if(moving()&&animator!=null){
    if(!top&&inside(front.getParent() instanceof View?(View)front.getParent():a.pages,x,y)){
     freeze();grab=offset;grabbed=true;owned=true;
    }else finish(commit);
   }
   if(!grabbed){
    if(!top&&(!inside(a.pages,x,y)||reserved(a.pages,x,y)))return a.deliver(e);
    scope=top?0:PageSwipe.innerCount(a.page)>0?a.page:0;
   }
   tracker=VelocityTracker.obtain();tracker.addMovement(e);tracking=true;x0=x;y0=y;
   return owned||a.deliver(e);
  }
  if(blocked)return true;
  if(!tracking)return a.deliver(e);
  if(e.getPointerCount()!=1||act==MotionEvent.ACTION_POINTER_DOWN){
   boolean consumed=owned;recycle();blocked=consumed;
   if(consumed)settle(false,0);
   return consumed||a.deliver(e);
  }
  tracker.addMovement(e);
  float dx=x-x0,dy=y-y0;
  if(act==MotionEvent.ACTION_MOVE){
   if(!owned){
    if(Math.abs(dy)>slop&&Math.abs(dy)>=Math.abs(dx)*.8f){recycle();return a.deliver(e);}
    if(Math.abs(dx)<=slop||Math.abs(dx)<1.3f*Math.abs(dy))return a.deliver(e);
    owned=true;cancelChild(e);x0+=Math.copySign(slop,dx);dx=x-x0;
   }
   float drag=dx+grab;
   int side=drag<0?1:-1;
   if(front==null||side!=dir){
    resetViews();begin(scope,side,-1);
   }
   draw(back==null?PageSwipe.edge(drag,width):Math.max(-width,Math.min(width,drag)));
   return true;
  }
  if(act==MotionEvent.ACTION_UP||act==MotionEvent.ACTION_CANCEL){
   if(!owned){recycle();return a.deliver(e);}
   tracker.computeCurrentVelocity(1000);float vx=tracker.getXVelocity();recycle();
   boolean accept=act==MotionEvent.ACTION_UP&&back!=null&&
    (grabbed&&Math.abs(dx)<slop?commit:PageSwipe.commit(Math.abs(offset)/density,-dir*vx/density,width/density));
   settle(accept,vx);
   return true;
  }
  return owned||a.deliver(e);
 }
 void begin(int type,int direction,int target){
  scope=type;dir=direction;offset=0;
  to=target;
  if(type!=0&&to<0)to=PageSwipe.innerDestination(type,a.section(type),direction);
  outer=type==0||to<0;
  if(outer){
   if(to<0)to=PageSwipe.destination(a.page,direction);
   front=page(a.page);
   if(to>=0){a.preparePage(to);back=page(to);}
  }else{
   front=type==5?a.lab.scroll:type==1?a.list:a.procList;
   back=type==5?a.stageLab(to):a.prepareList(type,to);
   a.rail(type).start(to);
  }
  width=Math.max(1,front.getWidth());
  if(back!=null){
   back.setTranslationX(dir*width);back.setVisibility(View.VISIBLE);
   back.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
  }
  if(outer&&back!=null)a.startMarker(to);
 }
 void draw(float px){
  offset=px;front.setTranslationX(px);
  if(back!=null){
   back.setTranslationX(px+dir*width);
   float progress=Math.min(1f,Math.abs(px)/width);
   if(outer)a.markerAt(progress);else a.rail(scope).at(progress);
  }
 }
 void freeze(){ValueAnimator old=animator;animator=null;if(old!=null)old.cancel();}
 void settle(boolean accept,float vx){
  freeze();commit=accept&&back!=null;
  float end=commit?-dir*width:0;
  float from=offset,delta=end-from;
  if(Math.abs(delta)<.5f||!ValueAnimator.areAnimatorsEnabled()){finish(commit);return;}
  int ms=a.navTime(PageSwipe.duration(Math.abs(delta)/width,vx/width));
  float slope=Math.min(3f,Math.max(0f,vx*ms/1000f/delta));
  if(Math.abs(vx)<density*160)slope=owned?.74f:.36f;
  final float s=slope;
  ValueAnimator next=ValueAnimator.ofFloat(0,1);animator=next;
  next.setDuration(ms);next.setInterpolator(new LinearInterpolator());
  next.addUpdateListener(v->{if(animator==next)draw(from+delta*PageSwipe.position(v.getAnimatedFraction(),s));});
  next.addListener(new AnimatorListenerAdapter(){public void onAnimationEnd(Animator anim){if(animator==anim)finish(commit);}});
  next.start();
 }
 void resetViews(){
  if(front!=null)front.setTranslationX(0);
  if(back!=null){back.setVisibility(View.INVISIBLE);back.setTranslationX(0);back.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);}
  if(outer&&back!=null)a.markerAt(0);
  else if(!outer&&back!=null)a.rail(scope).select(a.section(scope),false);
  front=back=null;offset=0;
 }
 void finish(boolean accept){
  freeze();if(front==null)return;
  boolean enabled=accept&&back!=null;
  if(enabled){
   front.setVisibility(View.INVISIBLE);front.setTranslationX(0);back.setTranslationX(0);
   back.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
   if(outer)a.markerAt(1);
   front=back=null;
   if(outer)a.arrive(to,true);else if(scope==5)a.landLab(to);else a.swapList(scope,to);
  }else{
   boolean marker=outer&&back!=null;resetViews();
   if(marker)a.updateTabs(false);
  }
  offset=0;owned=grabbed=false;to=-1;
  a.afterMotion();
 }
 void stop(){recycle();if(moving())finish(false);blocked=owned=false;}
 void tap(int type,int target){
  if(moving())finish(commit);
  int current=type==0?a.page:a.section(type);
  if(current==target){if(type==0)a.go(target);return;}
  int dir=type==0?Integer.compare(a.tabIndexForPage(target),a.tabIndexForPage(current)):Integer.compare(target,current);
  if(dir==0)dir=Integer.compare(target,current);
  begin(type,dir,target);draw(0);settle(true,0);
 }
}
