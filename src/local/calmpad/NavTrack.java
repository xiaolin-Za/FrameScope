package local.calmpad;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.view.View;
import android.view.animation.PathInterpolator;

/** The chooser and the real header share the same drawing code and motion timing. */
final class NavTrack extends View {
 static int duration(android.content.Context c,int ms){int rate=c.getSharedPreferences("rules",0).getInt("nav_speed",1);return Math.max(82,Math.round(ms*(rate==0?.76f:rate==2?1.29f:1f)));}
 static final String KEY="nav_transition";
 static final String[] NAMES={"经典滑块","聚光追踪","双岛开合","墨滴相连"};
 static final String[] LABELS={"功能","概览","应用","进程","方案","监测"};
 static final PathInterpolator EASE=new PathInterpolator(.29f,.02f,.18f,1f);
 final Main a;
 final boolean preview;
 final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
 final NavPaint fx=new NavPaint();
 final Path[] glyph=new Path[8];
 final float dp;
 int mode;
 float begin,end,progress=1;
 ValueAnimator tween;
 static final Typeface MEDIUM=Typeface.create("sans-serif-medium",Typeface.NORMAL);
 static final Typeface HEAVY=Typeface.create(Typeface.DEFAULT,650,false);
 NavTrack(Main owner,int style,boolean sample){
  super(owner);a=owner;dp=getResources().getDisplayMetrics().density;mode=style;preview=sample;
  setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
  p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeCap(Paint.Cap.ROUND);p.setTextAlign(Paint.Align.CENTER);
  for(int j=0;j<glyph.length;j++)glyph[j]=icon(j);
 }
 static Path icon(int j){
  Path g=new Path();
  switch(j){
   case 0:
    for(int y=-9;y<=2;y+=11)for(int x=-9;x<=2;x+=11)if(x<0||y>0)g.addRoundRect(x,y,x+7,y+7,1.9f,1.9f,Path.Direction.CW);
    g.moveTo(5.5f,-10);g.lineTo(10,-5.5f);g.lineTo(5.5f,-1);g.lineTo(1,-5.5f);g.close();break;
   case 1:
    g.moveTo(-9,0);g.quadTo(-9,-2,-7,-3.3f);g.lineTo(-1.8f,-8);g.quadTo(0,-9.6f,1.8f,-8);
    g.lineTo(7,-3.3f);g.quadTo(9,-2,9,0);g.lineTo(9,6);g.quadTo(9,9,6,9);g.lineTo(-6,9);g.quadTo(-9,9,-9,6);g.close();
    g.moveTo(-3,4.7f);g.lineTo(3,4.7f);break;
   case 2:
    g.addRoundRect(-9,-9,9,9,4,4,Path.Direction.CW);g.moveTo(-8,-3);g.lineTo(8,-3);g.moveTo(-3,-3);g.lineTo(-3,8);
    g.moveTo(1,1);g.lineTo(5,1);g.moveTo(1,5);g.lineTo(4,5);break;
   case 3:
    g.moveTo(-9,7);g.lineTo(9,7);g.moveTo(-7,3);g.lineTo(-7,-2);g.moveTo(-2.3f,3);g.lineTo(-2.3f,-8);g.moveTo(2.3f,3);g.lineTo(2.3f,-4);g.moveTo(7,3);g.lineTo(7,-6);break;
   case 4:
    g.moveTo(-9,-4);g.lineTo(0,-9);g.lineTo(9,-4);g.lineTo(0,1);g.close();
    for(int y=0;y<=4;y+=4){g.moveTo(-9,y);g.lineTo(0,y+5);g.lineTo(9,y);}break;
   case 5:
    g.addRoundRect(-10,-8,10,8,3,3,Path.Direction.CW);
    g.moveTo(-7,1);g.lineTo(-4,1);g.lineTo(-2,-4);g.lineTo(1,4);g.lineTo(4,0);g.lineTo(7,0);break;
   case 6:
    for(int k=0;k<3;k++){
     float y=k*6-6, x=k==1?4:-4;
     g.moveTo(-9,y);g.lineTo(x-2,y);g.moveTo(x+2,y);g.lineTo(9,y);g.addCircle(x,y,2.25f,Path.Direction.CW);
    }break;
   default:
    g.moveTo(-9,-6);g.lineTo(-9,-1);g.lineTo(-4,-1);
    g.addArc(-8.5f,-8.5f,8.5f,8.5f,195,307);
    g.moveTo(0,-4);g.lineTo(0,.5f);g.lineTo(3.6f,2.5f);break;
  }
  return g;
 }
 void stop(){if(tween!=null){tween.cancel();tween=null;}}
 void show(int idx,boolean animate){
  float old=begin+(end-begin)*progress;stop();
  begin=old;end=idx;progress=1;
  if(animate&&Math.abs(old-idx)>.01f&&ValueAnimator.areAnimatorsEnabled()){
   tween=ValueAnimator.ofFloat(0,1);tween.setDuration(a.navTime(365));tween.setInterpolator(EASE);
   tween.addUpdateListener(v->move(v.getAnimatedFraction()));tween.start();
  }
  invalidate();
 }
 void start(int first,int last){stop();begin=first;end=last;move(0);}
 void move(float t){progress=Math.min(1,Math.max(0,t));invalidate();}
 protected void onDetachedFromWindow(){stop();super.onDetachedFromWindow();}
 void solid(int color){p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(color);}

 void iconAt(Canvas c,int i,float x,float y,float scale,int color){
  c.save();c.translate(x,y);c.scale(scale,scale);
  solid(color);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.85f);
  c.drawPath(glyph[i],p);c.restore();
 }
 protected void onDraw(Canvas c){
  if(!preview&&(a.iconsBar[0]==null||a.iconsBar[0].getWidth()==0))return;
  float left=preview?0:a.iconsBar[0].getLeft()/dp;
  float right=preview?getWidth()/dp:a.iconsBar[5].getRight()/dp;
  float slot=(right-left)/6;if(slot<1)return;
  float h=getHeight()/dp;
  c.save();c.scale(dp,dp);
  boolean labels=a.navLabels;
  float cy=h*.5f-(labels?8.5f:0);
  float r=Math.min(slot*.406f,Math.min(cy-2,20f));
  float t=progress,from=left+slot*(begin+.5f),dest=left+slot*(end+.5f);
  float x=from+(dest-from)*t;
  float stretch=begin==end?0:4*t*(1-t);
  float dir=Math.signum(dest-from);
  if(mode==1){
   c.save();c.clipRect(left,0,right,h);
   fx.light(c,x,4.5f,h-5,Math.min(92,slot*1.26f),-dir*slot*.29f*stretch);
   c.restore();
  }else if(mode==2)fx.island(c,x,cy,r,stretch,dir);
  else if(mode==3)fx.ink(c,from,dest,cy,r,t);
  else{
   solid(0xff103e3b);c.drawRoundRect(x-slot*.48f,h/2-18,x+slot*.48f,h/2+18,18,18,p);
  }
  float ratio=Math.min(1.12f,r/17f);
  for(int i=0;i<6;i++){
   float anchor=left+(i+.5f)*slot, center=anchor;
   float amt=1-NavPaint.ramp(Math.abs(anchor-x)/(slot*.78f));
   if(mode==2){
    float proximity=1-NavPaint.ramp(Math.abs(center-x)/(slot*1.55f));
    center+=Math.signum(center-x)*Math.min(1,Math.abs(center-x)/r)*stretch*slot*.17f*proximity;
   }
   float ht=cy-amt*(mode==2?stretch*5:mode==1?-1.7f:.85f);
   float scale=ratio*(.95f+.086f*amt);
   if(mode!=0){
    iconAt(c,i,center,ht,scale,Motion.blend(AppTheme.tone(0xff526861,0xffacbfb9),AppTheme.tone(0xff005e46,0xff8debcc),amt));
    if(mode==2||mode==3){
     float half=12*scale;
     if(Math.abs(center-x)<r*3.6f+half){
      c.save();c.clipPath(fx.body);iconAt(c,i,center,ht,scale,-1);c.restore();
     }
    }
   }
   if(labels||mode==0){
    solid(Motion.blend(AppTheme.tone(0xff536860,0xffacbfb9),mode==0?-1:AppTheme.tone(0xff004937,0xff8debcc),amt));
    p.setTypeface(amt>.60f?HEAVY:MEDIUM);
    p.setTextSize(Math.min(slot*.30f,(mode==0?14f:12.5f)+amt*.45f));
    c.drawText(i==5&&!preview&&FloatMeter.active&&slot>54?"监测中":LABELS[i],anchor,mode==0?h/2+5:h-5-amt*.85f,p);
   }
   if(i==5&&!preview&&FloatMeter.active){
    solid(0xffff8b4b);c.drawCircle(center+r*.74f,cy-r*.68f,3.1f,p);
   }
  }
  if(mode==2&&stretch>0){
   float page=(x-left)/slot-.5f;
   float transit=NavPaint.ramp((Math.abs(page-Math.round(page))-.12f)/.23f);
   if(transit>.01f){
    // The lifted island carries an animated pulse between the stationary glyphs.
    float y=cy-stretch*r*.27f;
    c.save();c.translate(x,y);c.scale(ratio*transit,ratio*transit);
    solid(Color.argb((int)(255*transit),255,255,255));p.setStrokeWidth(2);p.setStrokeCap(Paint.Cap.ROUND);
    c.drawLine(-8,1,-4,1,p);c.drawLine(-4,1,-1,-5,p);c.drawLine(-1,-5,2,5,p);c.drawLine(2,5,5,-1,p);c.drawLine(5,-1,8,-1,p);
    c.restore();
   }
  }
  c.restore();
 }
}
