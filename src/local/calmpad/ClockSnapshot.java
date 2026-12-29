package local.calmpad;

import java.util.*;

/** Correlate each reading by the header, never by line position. */
final class ClockSnapshot {
 static final int CORES=8;
 static final String[] FILES={"scaling_cur_freq","scaling_min_freq","scaling_max_freq"};
 static final String[] COMMAND=command();
 static String path(int core,int key){return "/sys/devices/system/cpu/cpu"+core+"/cpufreq/"+FILES[key];}
 static String[] command(){
  String[] out=new String[3+CORES*3];out[0]="head";out[1]="-n";out[2]="1";
  for(int i=0;i<24;i++)out[i+3]=path(i/3,i%3);
  return out;
 }
 static String[] parse(String data){
  String[] values=new String[24];Arrays.fill(values,"-");int pending=-1,n=0;
  for(String line:data.split("\n")){
   String s=line.trim();
   if(s.startsWith("==> ")&&s.endsWith(" <==")){
    pending=-1;
    String file=s.substring(4,s.length()-4);
    for(int i=0;i<24;i++)if(COMMAND[i+3].equals(file)){pending=i;break;}
   }else if(pending>=0&&!s.isEmpty()){
    if(s.matches("[0-9]{1,10}")){values[pending]=s;n++;}
    pending=-1;
   }
  }
  return n==0?null:values;
 }
 static void append(StringBuilder out,String[] values){
  for(int i=0;i<8;i++){
   out.append("freq ").append(i);
   for(int k=0;k<3;k++)out.append(' ').append(values[i*3+k]);
   out.append('\n');
  }
 }
}