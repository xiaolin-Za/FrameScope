package local.calmpad;

import android.animation.ValueAnimator;
import android.app.AlertDialog;
import android.graphics.*;
import android.view.*;
import android.view.animation.PathInterpolator;
import android.widget.*;

/** A single renderer shared by the live tab strip and the three settings previews.
 * Positions use fractional tab indices. Only paint and transform state changes during drag. */
final class NavTrack extends View {
 static final String KEY="nav_transition";
 static final String[] NAMES={"经典滑块","聚光追踪","双岛开合","墨滴相连"};
 static final String[] LABELS={"功能","概览","应用","进程","方案","监测"};
 static final PathInterpolator EASE=new PathInterpolator(.22f,.76f,.24f,1f);
 final Main a;
 final boolean preview;
 final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
 final Path path=new Path();
 final Path[] glyph=new Path[6];
 final RectF rect=new RectF();
 final float dp;
 final Shader lamp=new RadialGradient(0,0,1,0x8041cea3,0x000e3028,Shader.TileMode.CLAMP);
 final Shader cone=new LinearGradient(0,0,0,1,0x808ee9c6,0x0027ddba,Shader.TileMode.CLAMP);
 final Shader orb=new LinearGradient(-.4f,-1,.4f,1,0xff23b795,0xff006457,Shader.TileMode.CLAMP);
 final Shader ink=new LinearGradient(0,-1,0,1,0xff1b514a,0xff062f2e,Shader.TileMode.CLAMP);
 int mode;
 float begin,end,progress=1,slot,height,r;
 ValueAnimator tween;
 NavTrack(Main owner,int style,boolean sample){
  super(owner);a=owner;dp=getResources().getDisplayMetrics().density;mode=style;preview=sample;
  setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
  p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeCap(Paint.Cap.ROUND);p.setTextAlign(Paint.Align.CENTER);p.setTypeface(Typeface.DEFAULT_BOLD);
  for(int j=0;j<6;j++)glyph[j]=icon(j);
 }
 Path icon(int j){
  Path g=new Path();
  switch(j){
   case 0:
    for(int y=-9;y<=2;y+=11)for(int x=-9;x<=2;x+=11)g.addRoundRect(x,y,x+7,y+7,1.6f,1.6f,Path.Direction.CW);
    break;
   case 1:
    g.moveTo(-9,-1);g.lineTo(0,-9);g.lineTo(9,-1);g.lineTo(9,8);g.lineTo(3,8);g.lineTo(3,2);g.lineTo(-3,2);g.lineTo(-3,8);g.lineTo(-9,8);g.close();break;
   case 2:
    g.addRoundRect(-8,-9,8,9,3,3,Path.Direction.CW);g.moveTo(-4,-4);g.lineTo(4,-4);g.moveTo(-4,0);g.lineTo(2,0);g.moveTo(-4,4);g.lineTo(0,4);break;
   case 3:
    g.moveTo(-9,8);g.lineTo(9,8);g.moveTo(-7,4);g.lineTo(-7,-3);g.moveTo(0,4);g.lineTo(0,-9);g.moveTo(7,4);g.lineTo(7,0);break;
   case 4:
    g.moveTo(-9,-4);g.lineTo(0,-9);g.lineTo(9,-4);g.lineTo(0,1);g.close();
    for(int y=0;y<5;y+=4){g.moveTo(-9,y);g.lineTo(0,y+5);g.lineTo(9,y);}break;
   default:
    g.addRoundRect(-10,-8,10,8,3,3,Path.Direction.CW);
    g.moveTo(-7,1);g.lineTo(-4,1);g.lineTo(-2,-4);g.lineTo(1,4);g.lineTo(4,0);g.lineTo(7,0);
  }
  return g;
 }
 void stop(){if(tween!=null){tween.cancel();tween=null;}}
 void show(int idx,boolean animate){
  float old=begin+(end-begin)*progress;stop();
  begin=old;end=idx;progress=1;
  if(animate&&Math.abs(old-idx)>.01f&&ValueAnimator.areAnimatorsEnabled()){
   tween=ValueAnimator.ofFloat(0,1);tween.setDuration(325);tween.setInterpolator(EASE);
   tween.addUpdateListener(v->move(v.getAnimatedFraction()));tween.start();
  }
  invalidate();
 }
 void start(int first,int last){stop();begin=first;end=last;move(0);}
 void move(float t){progress=Math.min(1,Math.max(0,t));invalidate();}
 protected void onDetachedFromWindow(){stop();super.onDetachedFromWindow();}
 void solid(int color){p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(color);}
 void shadow(Canvas c,float x,float y,float w,float h,Shader shader){
  c.save();c.translate(x,y);c.scale(w,h);solid(-1);p.setShader(shader);c.drawRect(-1,-1,1,1,p);p.setShader(null);c.restore();
 }
 void disc(Canvas c,float x,float cy,float rx,float ry,Shader shader){
  if(rx<=.15f)return;
  c.save();c.translate(x,cy);c.scale(rx,ry);solid(-1);p.setShader(shader);c.drawCircle(0,0,1,p);p.setShader(null);c.restore();
 }
 static float smooth(float v){v=Math.max(0,Math.min(v,1));return v*v*(3-2*v);}
 void iconAt(Canvas c,int j,float x,float y,float size,int color){
  c.save();c.translate(x,y);c.scale(size,size);solid(color);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.85f);c.drawPath(glyph[j],p);c.restore();
 }
 void light(Canvas c,float left,float right,float cy,float x,float intensity,float direction){
  float half=Math.min(28,height*.43f);
  float top=cy-half,beam=Math.min(15,slot*.30f)*(1+.22f*intensity);
  float tail=x-direction*intensity*slot*.24f;
  shadow(c,x,top,beam*2.7f,13,lamp);
  c.save();c.clipRect(left,top,right,cy+half);
  c.translate(0,top);c.scale(1,half*2);
  path.rewind();path.moveTo(x-beam,0);path.lineTo(x+beam,0);
  path.lineTo(tail+beam*2.1f,1);path.lineTo(tail-beam*2.1f,1);path.close();
  solid(-1);p.setShader(cone);c.drawPath(path,p);p.setShader(null);c.restore();
  solid(0xff087e60);c.drawRoundRect(x-beam,top-1.5f,x+beam,top+1.5f,2,2,p);
 }
 void islands(Canvas c,float left,float right,float cy,float x,float jump){
  float gap=(r+4)*(1+.06f*jump);
  float y=cy-jump*5;
  if(jump>.005f){
   solid(Color.argb((int)(174*jump),38,170,126));
   float lead=jump*r*.6f;
   if(x-gap>left+lead)c.drawRoundRect(x-gap-lead,cy-1.4f,x-gap,cy+1.4f,2,2,p);
   if(x+gap<right-lead)c.drawRoundRect(x+gap,cy-1.4f,x+gap+lead,cy+1.4f,2,2,p);
  }
  disc(c,x,y,r*(1+.115f*jump),r,orb);
  solid(0x83ffffff);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(.95f);
  rect.set(x-r+2,y-r+2,x+r-2,y+r-2);c.drawArc(rect,207,94,false,p);
 }
 void drop(Canvas c,float x,float y,float z){disc(c,x,y,z,z,ink);}
 float joinDistance(float a0,float a1,float t){
  return Math.min(Math.min(1.7f*slot,Math.abs(a1-a0)*.78f)*4*t*(1-t),Math.abs(a1-a0)*2*Math.min(t,1-t));
 }
 void liquid(Canvas c,float left,float right,float cy,float a0,float a1,float t,float stretch){

  float mid=a0+(a1-a0)*t;
  float sign=Math.signum(a1-a0);
  float len=joinDistance(a0,a1,t);
  float q=Math.min(1,len/(1.35f*r));
  float x=mid-sign*len*.5f,z=mid+sign*len*.5f;
  float r0=r*(1-q*(.08f+.40f*t)),r1=r*(1-q*(.48f-.40f*t));
  if(len<.8f){drop(c,mid,cy,r);return;}
  float waist=r*(1-.9f*smooth(len/(r*2.9f))),m=(x+z)/2;
  path.rewind();path.moveTo(x,cy-r0);
  path.cubicTo(x+(m-x)*.42f,cy-r0,m-(m-x)*.35f,cy-waist,m,cy-waist);
  path.cubicTo(m+(z-m)*.35f,cy-waist,z-(z-m)*.42f,cy-r1,z,cy-r1);
  path.lineTo(z,cy+r1);
  path.cubicTo(z-(z-m)*.42f,cy+r1,m+(z-m)*.35f,cy+waist,m,cy+waist);
  path.cubicTo(m-(m-x)*.35f,cy+waist,x+(m-x)*.42f,cy+r0,x,cy+r0);path.close();
  solid(0xff123e3a);c.drawPath(path,p);drop(c,x,cy,r0);drop(c,z,cy,r1);
 }
 protected void onDraw(Canvas c){
  if(!preview&&(a.iconsBar[0]==null||a.iconsBar[0].getWidth()==0))return;
  float left=preview?0:a.iconsBar[0].getLeft()/dp;
  float right=preview?getWidth()/dp:a.iconsBar[5].getRight()/dp;
  slot=(right-left)/6;if(slot<1)return;
  height=getHeight()/dp;
  c.save();c.scale(dp,dp);
  boolean labels=!preview&&a.navLabels;
  float cy=height*.5f-(labels&&mode!=1?7:0);
  r=Math.min(slot*.41f,preview?16:height<60?15.5f:18.5f);
  float t=progress,from=left+slot*(begin+.5f),dest=left+slot*(end+.5f);
  float x=from+(dest-from)*t;
  float stretch=begin==end?0:4*t*(1-t);
  float margin=Math.max(1,(slot-2*r-8)*.5f);
  if(mode==1)light(c,left+2,right-2,cy,x,stretch,Math.signum(dest-from));
  else if(mode==2)islands(c,left+margin,right-margin,cy,x,stretch);
  else liquid(c,left+margin,right-margin,cy,from,dest,t,stretch);
  float ratio=Math.min(1,r/17.2f);
  for(int i=0;i<6;i++){
   float center=left+(i+.5f)*slot;
   if(mode==2)center+=Math.signum(center-x)*Math.min(1,Math.abs(center-x)/r)*stretch*slot*.12f*Math.max(0,1-Math.abs(center-x)/(slot*1.45f));
   float activation=1-smooth(Math.abs(center-x)/(r*1.44f));
   int off=0xff435d56;
   float ht=cy;
   if(mode==1&&labels)ht-=7;
   if(mode==2)ht-=5*stretch*activation;
   if(mode==3){
    float len=joinDistance(from,dest,t);
    float dist=Math.min(Math.abs(center-x-len*.5f),Math.abs(center-x+len*.5f));
    activation=1-smooth(Math.max(0,dist-r*.48f)/(r*.65f));
   }
   iconAt(c,i,center,ht,ratio*(.82f+.13f*activation),Motion.blend(off,mode==1?0xff00533c:-1,activation));
   if(labels){
    solid(mode==1?Motion.blend(0xff4b655e,0xff00533c,activation):Motion.blend(0xff506463,0xff0f443b,activation));
    p.setTextSize(Math.min(slot*.302f,11.5f));
    c.drawText(i==5&&!preview&&FloatMeter.active&&slot>54?"监测中":LABELS[i],center,mode==1?cy+18:height-4,p);
   }
   if(i==5&&!preview&&FloatMeter.active){solid(0xffff985c);c.drawCircle(center+r*.67f,cy-r*.68f,3,p);}
  }
  c.restore();
 }
}
