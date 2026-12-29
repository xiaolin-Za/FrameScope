package local.calmpad;
import java.util.*;

/** RAM-only rolling history; a process that disappears loses its history. */
final class ProcessHistory {
 static final int SIZE=30;
 static final class Series {
  final String name;final int uid;
  final float[][] values=new float[3][SIZE];
  int count,next;long stamp;double cpuTime;
  Series(String name,int uid){this.name=name;this.uid=uid;}
  void push(long time,double counter,double cpu,int kb,double net){
   stamp=time;cpuTime=counter;
   values[0][next]=cpu>=0?(float)cpu:Float.NaN;
   values[1][next]=kb/1024f;
   values[2][next]=net>=0?(float)net:Float.NaN;
   next=(next+1)%SIZE;count=Math.min(SIZE,count+1);
  }
  float value(int lane,int position){return values[lane][(next+SIZE-count+position)%SIZE];}
 }
 final HashMap<Integer,Series> series=new HashMap<>();
 Series push(long time,int pid,String name,int uid,double counter,double cpu,int kb,double net){
  Series row=series.get(pid);
  if(row==null||row.uid!=uid||!row.name.equals(name)||time-row.stamp>8000||counter<row.cpuTime){
   row=new Series(name,uid);series.put(pid,row);cpu=-1;
  }
  row.push(time,counter,cpu,kb,net);return row;
 }
 void end(long time){series.values().removeIf(row->row.stamp!=time);}
}
