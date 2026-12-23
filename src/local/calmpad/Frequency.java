package local.calmpad;
import java.io.*;
import java.util.concurrent.TimeUnit;
final class Frequency {
 byte[] data;int at;long last,peak,n;
 long next()throws IOException{
  long r=0;for(int i=0;i<64;i+=7){int a=data[at++]&255;r|=(long)(a&127)<<i;if(a<128)return r;}throw new IOException();
 }
 void read(int depth,int end)throws IOException{
  while(at<end){
   int key=(int)next(),id=key>>>3;
   switch(key&7){
    case 0:long v=next();if(depth==5&&id==2&&v>=1000&&v<=3000000){n++;last=v;peak=Math.max(v,peak);}break;
    case 1:at+=8;break;
    case 5:at+=4;break;
    case 2:int length=(int)next(),stop=at+length;
     if(length<0||stop>end||stop<at)throw new IOException();
     if((depth==0&&id==1)||(depth==1&&id==1)||(depth==2&&id==2)||(depth==3&&id==332))read(depth==3?5:depth+1,stop);
     at=stop;break;
    default:throw new IOException();
   }
  }
 }
 String parse(byte[] raw)throws IOException{data=raw;read(0,raw.length);return n+" "+last+" "+peak;}
 static String trace(){
  try{
   Process p=new ProcessBuilder("perfetto","--txt","-c","-","-o","-").redirectError(new File("/dev/null")).start();
   try{
    try(OutputStream o=p.getOutputStream()){o.write("duration_ms: 2250 buffers { size_kb: 1024 } data_sources { config { name: \"linux.ftrace\" ftrace_config { ftrace_events: \"power/gpu_frequency\" } } }".getBytes("UTF-8"));}
    java.util.concurrent.FutureTask<byte[]> reader=new java.util.concurrent.FutureTask<>(()->{
     ByteArrayOutputStream buf=new ByteArrayOutputStream();byte[] b=new byte[8192];int k;
     while((k=p.getInputStream().read(b))!=-1){if(buf.size()>3000000)throw new IOException();buf.write(b,0,k);}return buf.toByteArray();});
    new Thread(reader).start();if(!p.waitFor(7,TimeUnit.SECONDS)||p.exitValue()!=0)return "";
    return new Frequency().parse(reader.get(1,TimeUnit.SECONDS));
   }finally{p.destroyForcibly();}
  }catch(Exception e){return "";}
 }
}
