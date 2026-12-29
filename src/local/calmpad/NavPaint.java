package local.calmpad;

import android.graphics.*;

/** Shared Canvas shapes. All positions are in logical dp; draw calls don't create bitmaps. */
final class NavPaint {
 final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG | Paint.FILTER_BITMAP_FLAG);
 final Path body=new Path();
 private final RectF box=new RectF();
 private final Shader pool=new RadialGradient(0,0,1,new int[]{0x6418af88,0x2818af88,0x0018af88},new float[]{0,.47f,1},Shader.TileMode.CLAMP);
 private final Shader focus=new LinearGradient(-1,0,1,0,new int[]{0xff0e7760,0xff22c790,0xff095f55},null,Shader.TileMode.CLAMP);
 private final Shader jade=new RadialGradient(-.31f,-.70f,1.85f,new int[]{0xff37c29c,0xff087e6d,0xff034c48,0xff073d39},new float[]{0,.52f,.92f,1},Shader.TileMode.CLAMP);
 private final Shader gloss=new LinearGradient(0,-1,0,1,0x95f5ffff,0x05cdfaea,Shader.TileMode.CLAMP);
 private final Shader shadow=new RadialGradient(0,0,1,0x59002f27,0x00002f27,Shader.TileMode.CLAMP);
 private final Shader river=new LinearGradient(0,-1,0,1,new int[]{0xff236759,0xff10473f,0xff092f31},null,Shader.TileMode.CLAMP);
 private static final Bitmap BEAM=beamTexture();
 static float sat(float x){return Math.max(0,Math.min(1,x));}
 static float ramp(float x){x=sat(x);return x*x*(3-2*x);}
 private static Bitmap beamTexture(){
  // A feathered trapezoid, rasterized once and reused by every bar.
  int w=192,h=128;int[] argb=new int[w*h];
  for(int j=0;j<h;j++)for(int i=0;i<w;i++){
   float y=(float)j/h,x=Math.abs(2f*i/w-1);
   float core=.32f+.57f*y;
   float edge=1-ramp((x-core+.045f)/(.095f+.125f*y));
   float a=(.57f-.24f*x)*edge*(1-ramp(y))+.12f*(1-x)*(1-y);
   argb[j*w+i]=Color.argb(Math.round(255*a),69,213,165);
  }
  return Bitmap.createBitmap(argb,w,h,Bitmap.Config.ARGB_8888);
 }
 void color(int c){p.setStyle(Paint.Style.FILL);p.setShader(null);p.setColor(c);}
 void blur(Canvas c,float x,float y,float w,float h,Shader s){
  c.save();c.translate(x,y);c.scale(w,h);color(-1);p.setShader(s);c.drawRect(-1,-1,1,1,p);p.setShader(null);c.restore();
 }
 void light(Canvas c,float x,float top,float height,float width,float lag){
  float w=width*.5f;
  c.save();c.translate(x,top);c.skew(lag/height,0);
  box.set(-w,0,w,height);color(-1);c.drawBitmap(BEAM,null,box,p);c.restore();
  blur(c,x,top+1,w*.86f,10,pool);
  c.save();c.translate(x,top);c.scale(w*.38f,1);
  color(-1);p.setShader(focus);c.drawRoundRect(-1,-1.75f,1,1.75f,.16f,1.75f,p);
  color(0xa5d3ffe7);c.drawRoundRect(-.68f,-1.3f,.68f,-.55f,.4f,.38f,p);
  c.restore();
 }
 void island(Canvas c,float x,float y,float r,float zoom,float direction){
  float u=r*(1+.115f*zoom),v=r*(1-.072f*zoom);
  float cy=y-zoom*r*.27f;
  blur(c,x,y+r*.89f,r*1.07f,r*.35f,shadow);
  body.rewind();box.set(x-u,cy-v,x+u,cy+v);body.addOval(box,Path.Direction.CW);
  c.save();c.translate(x,cy);c.scale(u,v);
  color(-1);p.setShader(jade);c.drawCircle(0,0,1,p);
  p.setStyle(Paint.Style.STROKE);p.setShader(gloss);p.setStrokeWidth(.058f);
  c.drawCircle(0,0,.936f,p);
  color(0xa1edfffa);p.setStrokeWidth(.041f);p.setStyle(Paint.Style.STROKE);
  box.set(-.85f,-.85f,.85f,.85f);c.drawArc(box,209-direction*zoom*22,79,false,p);c.restore();
  if(zoom>.001f){
   for(int j=-1;j<=1;j+=2){
    float edge=x+j*(u+3+zoom*3);
    color(Color.argb((int)(155*zoom),19,159,126));
    box.set(edge-r*.16f,cy-r*.52f,edge+r*.16f,cy+r*.52f);
    p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.85f);p.setStrokeCap(Paint.Cap.ROUND);
    c.drawArc(box,j==1?138:-42,84,false,p);
   }
  }
 }
 // One closed contour; each side of the neck is tangent to the arc at the lobe.
 void ink(Canvas c,float from,float to,float y,float r,float t){
  float dx=to-from;
  float center=from+t*dx;
  float pull=Math.min(1,Math.abs(dx)/(3*r))*4*t*(1-t);
  float len=Math.min(Math.abs(dx)*.82f,4.15f*r)*pull;
  len=Math.min(len,Math.abs(dx)*2*Math.min(t,1-t));
  float left=center-len*.5f,right=center+len*.5f;
  float squeeze=ramp(len/(2.5f*r));
  float f=dx>=0?t:1-t;
  float lr=r*(1-squeeze*(.07f+.62f*f));
  float rr=r*(1-squeeze*(.07f+.62f*(1-f)));
  float neck=r*(1-.88f*ramp(len/(3.4f*r)));
  body.rewind();
  if(len<.15f)body.addCircle(center,y,r,Path.Direction.CW);
  else{
   float l=.24f*len,m=.128f*len;
   body.moveTo(left,y-lr);
   body.cubicTo(left+l,y-lr,center-m,y-neck,center,y-neck);
   body.cubicTo(center+m,y-neck,right-l,y-rr,right,y-rr);
   box.set(right-rr,y-rr,right+rr,y+rr);body.arcTo(box,-90,180,false);
   body.cubicTo(right-l,y+rr,center+m,y+neck,center,y+neck);
   body.cubicTo(center-m,y+neck,left+l,y+lr,left,y+lr);
   box.set(left-lr,y-lr,left+lr,y+lr);body.arcTo(box,90,180,false);body.close();
  }
  color(-1);p.setShader(river);

  if(lastR!=r||lastY!=y){matrix.setScale(1,r);matrix.postTranslate(0,y);river.setLocalMatrix(matrix);lastR=r;lastY=y;}
  c.drawPath(body,p);
  color(0x508fdec6);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(.68f);c.drawPath(body,p);
 }
 float lastR,lastY;
 final Matrix matrix=new Matrix();
}
