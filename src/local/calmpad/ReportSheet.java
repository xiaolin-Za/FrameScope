package local.calmpad;
import android.graphics.*;
import android.graphics.pdf.PdfDocument;
import android.view.*;
import java.io.*;
import java.util.*;

final class ReportSheet extends View {
 static final int W=1120,H=1584,INK=0xff143b36,GRAY=0xff58716b,A=0xff007965,B=0xffc45332;
 final RunSummary first,second;
 final Paint p=new Paint(3);
 final int page;
 ReportSheet(Main a,RunSummary f,RunSummary s,int number){super(a);first=f;second=s;page=number;}
 protected void onMeasure(int ws,int hs){int w=MeasureSpec.getSize(ws);setMeasuredDimension(w,Math.round(w*H/(float)W));}
 protected void onDraw(Canvas c){c.save();c.scale(getWidth()/(float)W,getHeight()/(float)H);drawPage(c,first,second,page,p);c.restore();}
 static void label(Canvas c,Paint p,String text,float x,float y,int size,int color,boolean bold){
  p.setStyle(Paint.Style.FILL);p.setColor(color);p.setTextSize(size);p.setTypeface(bold?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);c.drawText(text,x,y,p);
 }
 static void drawPage(Canvas c,RunSummary one,RunSummary two,int page,Paint p){
  c.drawColor(0xfff2f6f3);
  p.setColor(INK);p.setStyle(Paint.Style.FILL);c.drawRoundRect(36,34,1084,227,25,25,p);
  label(c,p,"帧迹    /    "+(two==null?"性能报告":"双记录对比"),74,103,42,-1,true);
  label(c,p,(page+1)+" / 3",939,99,26,0xffa2f0c7,true);
  RunSummary[] runs={one,two};
  for(int j=0;j<2;j++){
   RunSummary r=runs[j];if(r==null)continue;
   String info=r.app.length()>35?r.app.substring(0,32)+"…":r.app;
   label(c,p,(j==0?"A    ":"B    ")+r.title+"    ·    "+Lab.duration(r.duration)+"    ·    "+info,74,152+42*j,21,j==0?0xffbaffdf:0xffffb999,false);
  }
  if(page==0){
   p.setColor(-1);c.drawRoundRect(36,254,1084,1190,22,22,p);
   int[] x={70,481,689,882};
   label(c,p,"指标",x[0],315,26,INK,true);label(c,p,"A",x[1],315,26,A,true);
   if(two!=null){label(c,p,"B",x[2],315,26,B,true);label(c,p,"B − A",x[3],315,26,GRAY,true);}
   for(int i=0;i<RunSummary.LABELS.length;i++){
    int y=386+69*i;p.setColor(0xffd9e9e1);c.drawRect(68,y-45,1052,y-44,p);
    label(c,p,RunSummary.LABELS[i],x[0],y,24,INK,false);
    label(c,p,one.display(i),x[1],y,25,A,true);
    if(two!=null){label(c,p,two.display(i),x[2],y,25,B,true);label(c,p,two.delta(one,i),x[3],y,23,GRAY,false);}
   }
   label(c,p,"统计方法",65,1262,29,INK,true);
   String[] notes={"帧率为有效采样窗口的算术平均值。百分比差值按百分点显示。","P95 与 P99 基于可读的去重呈现间隔。采样缺口不补帧。","1% Low 按耗时最长的 1% 间隔均值换算，少于 100 个间隔时不显示。","电池功率为带符号的净功率。横线表示没有有效数据。","建议在相同设备、场景和画质下对比，时间相关不等于因果关系。"};
   for(int j=0;j<notes.length;j++)label(c,p,notes[j],65,1316+43*j,23,GRAY,false);
  }else{
   for(int j=0;j<5;j++){
    int index=(page-1)*5+j,id=RunSummary.CHANNELS[index],top=251+247*j;
    p.setColor(-1);p.setStyle(Paint.Style.FILL);c.drawRoundRect(36,top,1084,top+229,18,18,p);
    label(c,p,Sample.titles[id]+"    /    "+Sample.units[id],70,top+40,24,INK,true);
    float lo=Float.MAX_VALUE,hi=-Float.MAX_VALUE;
    for(RunSummary r:runs)if(r!=null)for(float v:r.buckets[index])if(Float.isFinite(v)){lo=Math.min(lo,v);hi=Math.max(hi,v);}
    if(lo>hi){label(c,p,"无有效采样",71,top+137,23,GRAY,false);continue;}
    if(hi==lo){lo-=.5f;hi+=.5f;}
    for(int k=0;k<3;k++){
     float y=top+65+k*65;p.setColor(0xffd6e1dc);c.drawRect(182,y,1040,y+1,p);
     label(c,p,Sample.fmt(hi-(hi-lo)*k/2.,id==4||id==5?0:2),67,y+7,19,GRAY,false);
    }
    for(int k=0;k<2;k++){
     if(runs[k]==null)continue;
     float px=0,py=0;int prev=-1;p.setColor(k==0?A:B);p.setStrokeWidth(3);
     for(int z=0;z<240;z++){
      float v=runs[k].buckets[index][z];if(!Float.isFinite(v))continue;
      float x=182+858*z/239f,y=top+65+130*(hi-v)/(hi-lo);
      if(prev>=0&&z-prev<=2)c.drawLine(px,py,x,y,p);else c.drawCircle(x,y,3,p);
      prev=z;px=x;py=y;
     }
    }
   }
   label(c,p,"横轴按各自录制进度对齐（0% – 100%）    ·    每段取均值，缺失数据留空",58,1523,22,GRAY,false);
  }
 }
 static void write(OutputStream out,RunSummary a,RunSummary b,boolean pdf)throws IOException{
  Paint ink=new Paint(3);
  if(pdf){
   PdfDocument doc=new PdfDocument();try{
    for(int i=0;i<3;i++){
     PdfDocument.Page page=doc.startPage(new PdfDocument.PageInfo.Builder(W,H,i+1).create());
     try{drawPage(page.getCanvas(),a,b,i,ink);}finally{doc.finishPage(page);}
    }
    doc.writeTo(out);
   }finally{doc.close();
   }
  }else{
   Bitmap bitmap=Bitmap.createBitmap(W,H,Bitmap.Config.ARGB_8888);
   try{drawPage(new Canvas(bitmap),a,b,0,ink);if(!bitmap.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException("PNG");}finally{bitmap.recycle();}
  }
 }
}
