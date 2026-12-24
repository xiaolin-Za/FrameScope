package local.calmpad;
import java.nio.*;
import java.io.*;
import java.util.Random;
import android.content.res.AssetManager;

/** Deterministic industrial geometry, in world-space metres. Vertex w carries a material ID. */
final class TideVK {
 static native long open(ByteBuffer v,int length,byte[] spv);
 static native boolean draw(long p,int w,int h,float phase,float time,int quality);
 static native ByteBuffer pixels(long p);
 static native void close(long p);
 static boolean supported;
 static{try{System.loadLibrary("tide");supported=true;}catch(LinkageError ignored){}}
 static final int[] faces={0,1,3,0,3,2,4,6,7,4,7,5,0,4,5,0,5,1,2,3,7,2,7,6,0,2,6,0,6,4,1,5,7,1,7,3};
 final float[] xyz=new float[24];ByteBuffer v;
 Random rng=new Random(937);long handle;ByteBuffer image;
 static int triangleCount;
 void cube(double x,double y,double z,double rx,double ry,double rz,double a,int mat){
  double co=Math.cos(a),si=Math.sin(a);
  for(int k=0;k<8;k++){
   double u=(k%2==0?-rx:rx),w=(k%4<2?-ry:ry);
   xyz[k*3]=(float)(x+u*co-w*si);xyz[k*3+1]=(float)(y+u*si+w*co);xyz[k*3+2]=(float)(z+(k<4?-rz:rz));
  }
  for(int i:faces)v.putFloat(xyz[i*3]).putFloat(xyz[i*3+1]).putFloat(xyz[i*3+2]).putFloat(mat);
 }
 void band(int n,double r,double offset,double w,double z,double d,int m,double gap){
  for(int i=0;i<n;i++){double a=i*2*Math.PI/n+offset;if(Math.sin(a)*r < -6.35)continue;
   cube(Math.cos(a)*r,6.1+Math.sin(a)*r,z,w,r*Math.tan(Math.PI/n)*gap,d,a,m);}
 }
 double rnd(){return rng.nextDouble();}
 void hull(){
  band(192,7.76,0,.47,0,.93,1,1.03);
  for(int side:new int[]{-1,1}){
   band(180,7.18,0,.064,side*.74,.08,3,1.04);
   band(180,7.03,0,.055,side*.69,.14,0,1.03);
   band(180,8.55,0,.07,side*.76,.09,2,1.03);
   band(180,8.76,0,.025,side*.68,.032,4,1.03);
   band(96,6.9,.028,.16,side*.32,.16,1,.73);
   band(96,6.86,0,.025,side*.52,.05,3,.54);
   band(144,7.38,0,.026,side*1.16,.045,3,.93);
   band(144,8.12,0,.025,side*1.15,.053,0,1.02);
   for(int i=0;i<96;i++){
    double a=i*Math.PI/48,si=Math.sin(a),co=Math.cos(a);
    if(si<-.8)continue;
    int mat=i%8==0?5:i%3==0?2:1;
    cube(co*7.9,6.1+si*7.9,side,.547,.239,.14,a,mat);
    cube(co*8.18,6.1+si*8.18,side*1.145,.231,.216,.051,a,i%11==0?5:2);
    cube(co*7.71,6.1+si*7.71,side*1.16,.132,.222,.025,a,0);
    for(int j=0;j<4;j++){
     double r=7.58+.079*j;
     cube(co*r,6.1+si*r,side*1.2,.017,.171,.021,a,(i+j)%13==0?4:1);
    }
    cube(co*8.45,6.1+si*8.45,0,.23,.078,1.18,a,1);
    if(i%4==0){
     cube(co*8.59,6.1+si*8.59,side*.52,.44,.158,.88,a,0);
     cube(co*8.78,6.1+si*8.78,side*.55,.246,.115,.91,a,5);
     cube(co*8.86,6.1+si*8.86,side*1.47,.046,.106,.028,a,4);
    }
    for(int j=0;j<6;j++){
     double r=8.3+rnd()*.24,ang=a+.052*rnd();
     cube(Math.cos(ang)*r,6.1+Math.sin(ang)*r,side*(.4+rnd()*.5),.035+rnd()*.11,.038+rnd()*.07,.29,ang,j%3);
    }
   }
  }
 }
 void tower(double x,double z,double h,double w){
  cube(x,h*.44,z,w*.78,h*.48,w*.78,0,0);
  for(int i=0;i<4;i++){
   double ox=(i%2==0?-1:1)*w*.84,oz=(i<2?-1:1)*w*.84;
   cube(x+ox,.46*h,z+oz,w*.087,.48*h,w*.087,0,2);
   cube(x+ox*.56,.44*h,z+oz,w*.045,.43*h,w*.053,0,i%2==0?5:2);
  }
  for(double y=.34;y<h*.92;y+=.47){
   cube(x,y,z,w,.048,w,0,1);
   cube(x,y+.08,z,w*.83,.018,w*.83,0,y%1.6<.55?4:2);
   for(int k:new int[]{-1,1})cube(x+k*.36*w,y+.23,z+w*.935,.035,.427*w,.025,k*.81,1);
  }
  cube(x,h*.93,z,1.3*w,.16,w*1.3,0,2);
  cube(x,h*.93+.23,z,.92*w,.10,.92*w,0,4);
  cube(x,h*.93+.39,z,w*1.04,.065,w*1.04,0,0);
  for(int i=0;i<6;i++){
   double u=x+(rnd()-.5)*w,t=h*.93+.4+rnd()*1.2;
   cube(u,t,z+i*.05,.023,.92,.024,0,1);cube(u,t+.92,z+i*.05,.03,.038,.03,0,6);
  }
 }
 void port(double x,double z){
  cube(x,.69,z,3.1,.145,2.2,0,0);
  cube(x,.467,z,3.2,.035,2.25,0,5);
  for(int i=-4;i<=4;i++){
   cube(x+.67*i,.33,z+2,.1,.42,.13,0,1);
   cube(x+.67*i,.72,z+2.22,.145,.022,.019,0,4);
   cube(x+.67*i,1,z+2.12,.014,.18,.013,0,2);
  }
  cube(x,1.16,z+2.12,2.8,.012,.012,0,2);
  for(int i=0;i<48;i++){
   double u=x-2.4+i%8*.66,y=.98+(i/24)*.29,w=z-1.1+(i/8%3)*.83;
   if(i>=24&&rnd()<.53)continue;
   cube(u,y,w,.307,.133,.29,0,i%4==0?5:1);
   for(int k=0;k<5;k++)cube(u-.24+k*.12,y,w+.299,.014,.12,.012,0,0);
  }
  cube(x+1.3,2.29,z,.15,1.55,.18,0,5);
  cube(x+.87,3.81,z,1.77,.09,.12,0,5);
  cube(x+.57,4.14,z,1.36,.023,.05,-.231,1);
  cube(x-.64,3.12,z,.015,.65,.015,0,0);
  cube(x-.64,2.5,z,.06,.09,.053,0,4);
 }
 void generate(){
  hull();
  for(int side:new int[]{-1,1}){
   tower(side*7.6,0,6.4,1.25);tower(side*12.8,side*4,side>0?8.7:11.7,.67);
   port(side*9.3,3.1);port(side*14.4,-4.);
   for(int j=0;j<8;j++){
    double x=side*3.7,z=16.-4*j;
    cube(x,.12,z,.21,.17,.21,0,0);cube(x,.47,z,.079,.28,.079,0,5);cube(x,.82,z,.06,.116,.06,0,3);
   }
   for(int j=0;j<128;j++){
    double x=(9.+rnd()*38.)*side,z=-13-rnd()*22,h=.5+Math.pow(rnd(),3)*12;
    cube(x,h*.5,z,.31+rnd(),h*.5,.53,0,1);
    cube(x,h,z,.18,.44,.18,0,2);
    if(j%4==0)cube(x,h+.49,z,.055,.05,.055,0,6);
   }
  }
 }
 boolean prepare(AssetManager assets){
  if(handle!=0)return true;
  if(!supported)return false;
  try(InputStream input=assets.open("tidal.spv")){
   byte[] bytes=new byte[input.available()];new DataInputStream(input).readFully(bytes);
   v=ByteBuffer.allocateDirect(12*1024*1024).order(ByteOrder.nativeOrder());rng.setSeed(937);generate();triangleCount=v.position()/48;
   handle=open(v,v.position(),bytes);if(handle!=0)image=pixels(handle);return handle!=0;
  }catch(Exception|LinkageError e){android.util.Log.e("TideVK","initialization",e);return false;}finally{v=null;}
 }
 void release(){if(handle!=0)close(handle);handle=0;image=null;}
}