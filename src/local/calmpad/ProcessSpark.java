package local.calmpad;
import android.view.*;
import android.graphics.*;
final class ProcessSpark extends View {
 final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
 final ProcessHistory.Series data;
 final float unit;
 final String[] labels={"CPU 占用","驻留内存","网络速率 · UID 汇总"};
 final int[] colors=AppTheme.dark?new int[]{0xff81efd0,0xffffbd99,0xffc7c1ff}:new int[]{0xff067660,0xffac471d,0xff5d50a2};
 ProcessSpark(Main owner,ProcessHistory.Series s){super(owner);data=s;unit=getResources().getDisplayMetrics().density;}
 protected void onDraw(Canvas c){
  c.save();c.scale(unit,unit);float w=getWidth()/unit;
  for(int j=0;j<3;j++){
   float top=18+j*79;paint.setTextSize(13);paint.setColor(Main.INK);paint.setTextAlign(Paint.Align.LEFT);
   c.drawText(labels[j],12,top,paint);
   float max=0;for(int i=0;i<data.count;i++){float v=data.value(j,i);if(Float.isFinite(v))max=Math.max(max,v);}
   float v=data.value(j,data.count-1);
   String value=!Float.isFinite(v)?"—":j==2?ProcHighlight.formatRate(v):Sample.fmt(v,1)+(j==0?"%":" MB");
   paint.setTextAlign(Paint.Align.RIGHT);paint.setColor(colors[j]);c.drawText(value,w-12,top,paint);
   paint.setStrokeWidth(1);paint.setColor(0xffd6e5df);c.drawLine(12,top+50,w-12,top+50,paint);
   float px=-1,py=0;paint.setColor(colors[j]);paint.setStrokeWidth(2);
   for(int i=0;i<data.count;i++){
    float valueAt=data.value(j,i);if(!Float.isFinite(valueAt)){px=-1;continue;}
    float x=w-12-(data.count-i-1)*(w-24)/(ProcessHistory.SIZE-1),y=top+50-valueAt/Math.max(.01f,max)*38;
    if(px>=0)c.drawLine(px,py,x,y,paint);else c.drawCircle(x,y,2,paint);
    px=x;py=y;
   }
  }
  c.restore();
 }
}
