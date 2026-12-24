package local.calmpad;
import android.content.*;
import android.graphics.*;
import android.view.*;
import java.util.*;

/** Scene-style flat FPS oval: only the number; recording state is shown on the hardware HUD. */
public class FpsHud extends View{
 FloatMeter svc;SharedPreferences prefs;Paint p=new Paint(1);
 float scale,w=42,h=27,alpha;
 final GestureDetector tap;
 FpsHud(FloatMeter s){
  super(s);svc=s;prefs=s.prefs;setContentDescription("帧迹帧率椭圆");
  tap=new GestureDetector(s,new GestureDetector.SimpleOnGestureListener(){
   @Override public boolean onDown(MotionEvent e){return true;}
   @Override public boolean onSingleTapConfirmed(MotionEvent e){if(!move)svc.record();return true;}
   @Override public boolean onDoubleTap(MotionEvent e){post(svc::closeFps);return true;}
  });
  configure();
 }
 int pxW(){return (int)Math.ceil(w*scale);}
 int pxH(){return (int)Math.ceil(h*scale);}
 void configure(){
  alpha=prefs.getInt("opacity",75)/100f;
  float want=getResources().getDisplayMetrics().density;
  Rect bounds=svc.wm.getMaximumWindowMetrics().getBounds();
  scale=Math.min(want,Math.min((bounds.width()-12)/w,(bounds.height()-svc.dp(60))/h));
  invalidate();
 }
 void text(Canvas c,String str,float x,float y,float size,int color,boolean right){
  p.setStyle(Paint.Style.FILL);p.setColor(color);p.setTextSize(size);p.setTextAlign(right?Paint.Align.RIGHT:Paint.Align.LEFT);
  p.setTypeface(Typeface.create("sans-serif-medium",0));c.drawText(str,x,y-(p.ascent()+p.descent())/2,p);
 }
 @Override protected void onDraw(Canvas c){
  c.save();c.scale(scale,scale);
  float cx=w/2,cy=h/2,r=h/2;
  // Scene's separate frame-rate oval is a khaki capsule with no outline, independent of the rings' backdrop.
  p.setStyle(Paint.Style.FILL);p.setColor(0xb37e6900);c.drawRoundRect(0,0,w,h,r,r,p);
  float fps=svc.root==null?Float.NaN:svc.root.sample.v[0];
  boolean ok=Float.isFinite(fps)&&fps>=0;
  String s=ok?String.format(Locale.US,"%.1f",fps):"—";
  p.setTextSize(s.length()>4?13.5f:14.5f);p.setTextAlign(Paint.Align.CENTER);p.setTypeface(Typeface.DEFAULT_BOLD);
  float baseline=cy-(p.ascent()+p.descent())/2;
  p.setStyle(Paint.Style.FILL);p.setColor(0xffe3e3e3);c.drawText(s,cx,baseline,p);
  c.restore();
 }
 float ox,oy;int x,y;boolean move;
 @Override public boolean onTouchEvent(MotionEvent e){
  if(e.getAction()==0){x=svc.fpsLp.x;y=svc.fpsLp.y;ox=e.getRawX();oy=e.getRawY();move=false;}
  tap.onTouchEvent(e);
  float dx=e.getRawX()-ox,dy=e.getRawY()-oy;
  if(e.getAction()==2){
   if(Math.abs(dx)+Math.abs(dy)>svc.dp(5))move=true;
   if(move){svc.fpsLp.x=x+Math.round(dx);svc.fpsLp.y=y+Math.round(dy);svc.fitFps(false);}
  }
  if(e.getAction()==1){
   if(move){
    svc.fitFps(true);
    prefs.edit().putInt("fps_x",svc.fpsLp.x).putInt("fps_y",svc.fpsLp.y).apply();
   }
  }
  return true;
 }
}
