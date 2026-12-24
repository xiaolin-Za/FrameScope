package local.calmpad;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Light-theme battery ring used by the unified charge/discharge dashboard. */
final class BatteryRingView extends View {
 private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
 private float percent;private boolean valid,charging;
 BatteryRingView(Context c,BatteryGauge.Reading r){
  super(c);setReading(r);
 }
 void setReading(BatteryGauge.Reading r){
  percent=r.percent;valid=Float.isFinite(percent)&&percent>=0;
  charging=Double.isFinite(r.chargeW)&&r.chargeW>0;
  setContentDescription("当前电量 "+(valid?Math.round(percent)+"%":"未知")+(charging?"，正在充电":""));
  invalidate();
 }
 @Override protected void onDraw(Canvas c){
  float u=getResources().getDisplayMetrics().density,w=getWidth()/u,h=getHeight()/u;
  c.save();c.scale(u,u);
  float size=Math.min(w,h),cx=w/2,cy=h/2,stroke=size*.087f,radius=size/2-stroke/2-u;
  p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(stroke);
  p.setColor(0xffdcebe3);c.drawCircle(cx,cy,radius,p);
  if(valid&&percent>0){
   p.setColor(charging?0xff09685e:0xffff9a63);
   RectF arc=new RectF(cx-radius,cy-radius,cx+radius,cy+radius);
   c.drawArc(arc,-90,Math.min(360f,3.6f*percent),false,p);
  }
  p.setStyle(Paint.Style.FILL);p.setColor(0xff193b38);p.setTypeface(Typeface.DEFAULT_BOLD);
  if(!valid){
   p.setTextAlign(Paint.Align.CENTER);p.setTextSize(size*.24f);c.drawText("—",cx,cy-(p.ascent()+p.descent())/2,p);c.restore();return;
  }
  String n=String.valueOf(Math.round(percent)),sign="%";
  p.setTextAlign(Paint.Align.LEFT);p.setTextSize(size*.285f);float nw=p.measureText(n);
  p.setTextSize(size*.128f);float sw=p.measureText(sign),total=nw+sw;
  p.setTextSize(size*.285f);float baseline=cy-(p.ascent()+p.descent())/2;
  c.drawText(n,cx-total/2f,baseline,p);
  p.setTextSize(size*.128f);c.drawText(sign,cx-total/2f+nw,cy+size*.04f,p);
  c.restore();
 }
}
