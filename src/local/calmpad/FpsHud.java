package local.calmpad;
import android.content.*;
import android.graphics.*;
import android.view.*;
import java.util.*;

/** Scene-style flat FPS oval: only the number, draggable, single tap toggles recording. */
public class FpsHud extends View{
 FloatMeter svc;SharedPreferences prefs;Paint p=new Paint(1);
 float scale,w=42,h=27,alpha;
 final int white=0xfff7fafc;
 FpsHud(FloatMeter s){super(s);svc=s;prefs=s.prefs;setContentDescription("帧迹帧率椭圆");configure();}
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
  int a=(int)(255*alpha);
  boolean rec=svc.file!=null;float cx=w/2,cy=h/2,r=h/2;
  p.setStyle(Paint.Style.FILL);
  p.setShader(new LinearGradient(0,0,w,h,rec?new int[]{Color.argb(a,112,48,46),Color.argb(a,54,27,35)}:new int[]{Color.argb(a,61,72,86),Color.argb(a,24,31,41)},null,Shader.TileMode.CLAMP));
  c.drawRoundRect(0,0,w,h,r,r,p);
  p.setShader(null);
  p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(rec?2f:1.4f);p.setColor(rec?0xffff9b7d:0xff7df2b1);
  c.drawRoundRect(1,1,w-1,h-1,r-1,r-1,p);
  float fps=svc.root==null?Float.NaN:svc.root.sample.v[0];
  boolean ok=Float.isFinite(fps)&&fps>=0;
  String s=ok?String.format(Locale.US,"%.0f",fps):"—";
  p.setTextSize(s.length()>3?13.5f:17.5f);p.setTextAlign(Paint.Align.CENTER);p.setTypeface(Typeface.create("sans-serif-medium",0));
  float baseline=cy-(p.ascent()+p.descent())/2;
  p.setStyle(Paint.Style.STROKE);p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeWidth(1.4f);p.setColor(0xff081019);c.drawText(s,cx,baseline,p);
  p.setStyle(Paint.Style.FILL);p.setColor(rec?0xffffe4d6:white);c.drawText(s,cx,baseline,p);
  c.restore();
 }
 float ox,oy;int x,y;boolean move;
 @Override public boolean onTouchEvent(MotionEvent e){
  if(e.getAction()==0){x=svc.fpsLp.x;y=svc.fpsLp.y;ox=e.getRawX();oy=e.getRawY();move=false;}
  float dx=e.getRawX()-ox,dy=e.getRawY()-oy;
  if(e.getAction()==2){
   if(Math.abs(dx)+Math.abs(dy)>svc.dp(5))move=true;
   if(move){svc.fpsLp.x=x+Math.round(dx);svc.fpsLp.y=y+Math.round(dy);svc.fitFps(false);}
  }
  if(e.getAction()==1){
   if(move){
    svc.fitFps(true);
    prefs.edit().putInt("fps_x",svc.fpsLp.x).putInt("fps_y",svc.fpsLp.y).apply();
   }else svc.record();
  }
  return true;
 }
}
