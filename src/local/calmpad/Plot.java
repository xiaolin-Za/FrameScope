package local.calmpad;
import android.graphics.*;
import android.view.*;
import java.util.*;
class Plot extends View {
 final int[] pal={AppTheme.tone(0xff00796a,0xff8debcc),AppTheme.tone(0xffcc5935,0xffffc09b),AppTheme.tone(0xff625ba5,0xffb0cbff),AppTheme.tone(0xff3678ba,0xffb0cbff),AppTheme.tone(0xff9a731f,0xffffc09b),AppTheme.tone(0xff882d62,0xffb0cbff),AppTheme.tone(0xff56821a,0xffb0cbff),AppTheme.tone(0xff067384,0xff8debcc)};
 int[] ids;ArrayList<Sample> rows;ArrayList<Plot> group;int cursor=-1;float max,min;long end;Paint p=new Paint(1);float u;
 Plot(Main a,ArrayList<Sample> values,int[] channels,ArrayList<Plot> all){
  super(a);rows=values;ids=channels;group=all;u=getResources().getDisplayMetrics().density;end=Math.max(1,rows.get(rows.size()-1).time);max=-Float.MAX_VALUE;min=Float.MAX_VALUE;
  for(Sample s:rows)for(int i:ids)if(Float.isFinite(s.v[i])){min=Math.min(min,s.v[i]);max=Math.max(max,s.v[i]);}
  if(max>=min){float pad=Math.max(.1f,(max-min)*.12f);max+=pad;min=min>=0?Math.max(0,min-pad):min-pad;if(Sample.units[ids[0]].equals("%")){max=100;min=0;}}
 }
 protected void onDraw(Canvas c){
  c.save();c.scale(u,u);float w=getWidth()/u,h=getHeight()/u,top=ids.length>3?61:35,bottom=h-30;
  p.setStyle(Paint.Style.FILL);p.setTextSize(12);p.setColor(AppTheme.tone(0xff46635f,0xffacbfb9));
  if(max<min){c.drawText("该时段没有有效读数",12,64,p);c.restore();return;}
  int index=cursor<0?rows.size()-1:cursor;
  for(int j=0;j<ids.length;j++){
   int i=ids[j];p.setColor(pal[j]);float x=8+j%4*(w-8)/Math.min(4,ids.length);c.drawText(Sample.titles[i]+"  "+Sample.fmt(rows.get(index).v[i],i==9||i==31?2:1),x,16+23*(j/4),p);
  }
  for(int j=0;j<5;j++){
   float y=top+j*(bottom-top)/4;p.setColor(AppTheme.tone(0xffdfe7e4,0xff243834));p.setStrokeWidth(1);c.drawLine(56,y,w-12,y,p);p.setColor(AppTheme.tone(0xff516866,0xffacbfb9));c.drawText(Sample.fmt(max-j*(max-min)/4,max>100?0:2),1,y+4,p);
  }
  c.drawText("00:00:00",56,h-7,p);c.drawText(Lab.duration(end),w-71,h-7,p);
  if(cursor>=0)c.drawText(Lab.duration(rows.get(index).time),w/2-25,h-7,p);
  for(int j=0;j<ids.length;j++){
   p.setColor(pal[j]);p.setStrokeWidth(1.6f);float lx=-1,ly=0;long time=-1;
   for(Sample s:rows){
    float value=s.v[ids[j]];if(!Float.isFinite(value)){lx=-1;continue;}
    float x=56+(w-68)*s.time/end,y=bottom-(value-min)/(max-min)*(bottom-top);
    if(lx>=0&&s.time-time<11000)c.drawLine(lx,ly,x,y,p);else c.drawCircle(x,y,2,p);lx=x;ly=y;time=s.time;
   }
  }
  if(cursor>=0){float x=56+(w-68)*rows.get(index).time/end;p.setColor(AppTheme.tone(0xff203936,0xffe9f6f2));c.drawLine(x,top,x,bottom,p);}
  c.restore();
 }
 float x0,y0;
 public boolean onTouchEvent(MotionEvent e){
  if(e.getAction()==0){x0=e.getX();y0=e.getY();}
  if(e.getAction()==2&&Math.abs(x0-e.getX())>Math.abs(y0-e.getY()))getParent().requestDisallowInterceptTouchEvent(true);
  long stamp=(long)((e.getX()/u-56)*end/Math.max(1,getWidth()/u-68));int lo=0,hi=rows.size()-1;
  while(lo<hi){int mid=(lo+hi)/2;if(rows.get(mid).time<stamp)lo=mid+1;else hi=mid;}
  for(Plot plot:group){plot.cursor=lo;plot.invalidate();}return true;
 }
}
