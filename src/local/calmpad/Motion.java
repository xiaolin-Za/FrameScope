package local.calmpad;

import android.animation.AnimatorListenerAdapter;
import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.MotionEvent;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.LinearInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.AbsListView;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.ArrayDeque;
import java.util.WeakHashMap;

/** Shared, lightweight interaction feedback and in-place state transitions. */
final class Motion {
 private Motion(){}
 private static final TimeInterpolator EASE_OUT=new PathInterpolator(.16f,1f,.3f,1f);
 private static final WeakHashMap<View,Boolean> ATTACHED=new WeakHashMap<>();

 /** Installs one layout watcher per Activity. Newly built pages and recycled rows are picked up automatically. */
 static void install(final Activity activity){
  final View decor=activity.getWindow().getDecorView();
  decor.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener(){
   @Override public void onGlobalLayout(){decorate(decor);}
  });
  decorate(decor);
 }

 private static void decorate(View root){
  if(root==null)return;
  ArrayDeque<View> todo=new ArrayDeque<>();todo.add(root);
  while(!todo.isEmpty()){
   View v=todo.removeFirst();
   if(eligible(v)&&!ATTACHED.containsKey(v)){
    ATTACHED.put(v,Boolean.TRUE);v.setOnTouchListener(new JellyTouch());
   }
   if(v instanceof ViewGroup){
    ViewGroup group=(ViewGroup)v;for(int i=0;i<group.getChildCount();i++)todo.addLast(group.getChildAt(i));
   }
  }
 }

 private static boolean eligible(View v){
  if(!v.isClickable()&&!(v instanceof Board))return false;
  if(v instanceof EditText||v instanceof SeekBar||v instanceof SurfaceView||v instanceof TextureView
   ||v instanceof AbsListView||v instanceof ScrollView||v instanceof HorizontalScrollView)return false;
  return true;
 }

 /** A quick squash, then two damped bounces. The card and button branches use different strengths. */
 private static final class JellyTouch implements View.OnTouchListener{
  private ValueAnimator anim;
  private boolean held;

  @Override public boolean onTouch(View v,MotionEvent event){
   if(!ValueAnimator.areAnimatorsEnabled())return false;
   int action=event.getActionMasked();
   if(action==MotionEvent.ACTION_DOWN){
    if(v.isEnabled()){held=true;press(v);}
   }else if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){
    if(held){held=false;if(action==MotionEvent.ACTION_CANCEL){cancel();v.setScaleX(1f);v.setScaleY(1f);}else spring(v);}
   }
   return false;
  }

  private void cancel(){
   ValueAnimator old=anim;anim=null;if(old!=null)old.cancel();
  }

  private void press(View v){
   cancel();
   boolean card=v instanceof ViewGroup||v instanceof Board;
   final float targetX=card?.982f:.94f,targetY=card?.968f:.91f;
   final float fromX=v.getScaleX(),fromY=v.getScaleY();
   final ValueAnimator next=ValueAnimator.ofFloat(0f,1f);
   next.setDuration(95);next.setInterpolator(EASE_OUT);
   next.addUpdateListener(a->{
    float f=(Float)a.getAnimatedValue();
    v.setScaleX(fromX+(targetX-fromX)*f);v.setScaleY(fromY+(targetY-fromY)*f);
   });
   anim=next;next.start();
  }

  private void spring(View v){
   cancel();
   final float fromX=v.getScaleX(),fromY=v.getScaleY();
   final ValueAnimator next=ValueAnimator.ofFloat(0f,1f);
   next.setDuration(460);next.setInterpolator(new LinearInterpolator());
   next.addUpdateListener(a->{
    float t=(Float)a.getAnimatedValue();
    // Slightly different damping and frequency gives horizontal stretch and vertical bounce a jelly wobble.
    float sx=(float)(1.0-Math.exp(-5.8*t)*Math.cos(11.6*t));
    float sy=(float)(1.0-Math.exp(-5.0*t)*Math.cos(12.8*t));
    v.setScaleX(fromX+(1f-fromX)*sx);v.setScaleY(fromY+(1f-fromY)*sy);
   });
   next.addListener(new AnimatorListenerAdapter(){
    @Override public void onAnimationEnd(android.animation.Animator animation){
     if(anim==next){anim=null;v.setScaleX(1f);v.setScaleY(1f);}
    }
   });
   anim=next;next.start();
  }
 }

  private static final WeakHashMap<View,ValueAnimator> TINTS=new WeakHashMap<>();

  static int blend(int from,int to,float f){
   f=Math.max(0f,Math.min(1f,f));
   return android.graphics.Color.argb(
    Math.round(android.graphics.Color.alpha(from)+(android.graphics.Color.alpha(to)-android.graphics.Color.alpha(from))*f),
    Math.round(android.graphics.Color.red(from)+(android.graphics.Color.red(to)-android.graphics.Color.red(from))*f),
    Math.round(android.graphics.Color.green(from)+(android.graphics.Color.green(to)-android.graphics.Color.green(from))*f),
    Math.round(android.graphics.Color.blue(from)+(android.graphics.Color.blue(to)-android.graphics.Color.blue(from))*f));
  }

  /** Interpolates a solid rounded background and its label instead of swapping selection colours. */
  static void tint(View v,int background,int foreground){
   if(v==null)return;
   GradientDrawable shape=null;int oldBg=background;
   Drawable d=v.getBackground();
   if(d instanceof GradientDrawable){
    shape=(GradientDrawable)d.mutate();
    if(v.getBackground()!=shape)v.setBackground(shape);
    ColorStateList cs=shape.getColor();
    if(cs!=null)oldBg=cs.getDefaultColor();else shape=null;
   }
   final GradientDrawable drawable=shape;
   final TextView label=v instanceof TextView?(TextView)v:null;
   int oldFg=label==null?foreground:label.getCurrentTextColor();
   if(oldBg==background&&oldFg==foreground&&!TINTS.containsKey(v))return;
   ValueAnimator old=TINTS.remove(v);if(old!=null)old.cancel();
   if(!ValueAnimator.areAnimatorsEnabled()){
    if(drawable!=null)drawable.setColor(background);if(label!=null)label.setTextColor(foreground);return;
   }
   final int fromBg=oldBg,fromFg=oldFg;
   final ValueAnimator next=ValueAnimator.ofFloat(0f,1f);
   next.setDuration(230);next.setInterpolator(EASE_OUT);
   next.addUpdateListener(a->{
    float f=(Float)a.getAnimatedValue();
    if(drawable!=null)drawable.setColor(blend(fromBg,background,f));
    if(label!=null)label.setTextColor(blend(fromFg,foreground,f));
   });
   next.addListener(new AnimatorListenerAdapter(){
    private boolean cancelled;
    @Override public void onAnimationCancel(android.animation.Animator animation){cancelled=true;}
    @Override public void onAnimationEnd(android.animation.Animator animation){
     if(cancelled)return;
     if(TINTS.get(v)==animation)TINTS.remove(v);
     if(drawable!=null)drawable.setColor(background);if(label!=null)label.setTextColor(foreground);
    }
   });
   TINTS.put(v,next);next.start();
  }
}
