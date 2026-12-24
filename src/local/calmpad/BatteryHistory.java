package local.calmpad;

import java.io.File;
import java.io.BufferedReader;
import java.io.FileReader;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

/** Whole-history battery accounting, split by the sign of the calibrated battery current. */
final class BatteryHistory {
 static final class Curve {
  final String label;long t0=-1;
  final ArrayList<Long> times=new ArrayList<>();
  final ArrayList<Float> power=new ArrayList<>();
  final ArrayList<Float> percent=new ArrayList<>();
  final ArrayList<Float> temp=new ArrayList<>();
  Curve(String label){this.label=label;}
  void add(Sample s){
   if(s.time<0)return;
   long rel=t0<0?0:s.time-t0;
   if(!times.isEmpty()&&rel<=times.get(times.size()-1))return;
   if(t0<0)t0=s.time;
   times.add(rel);power.add(Math.abs(s.v[9]));percent.add(s.v[10]);temp.add(s.v[8]);
  }
  void addLive(long elapsed,float watts,float pct,float tempC){times.add(elapsed);power.add(watts);percent.add(pct);temp.add(tempC);}
  void trim(long window){
   while(times.size()>2&&times.get(times.size()-1)-times.get(0)>window){times.remove(0);power.remove(0);percent.remove(0);temp.remove(0);}
   long base=times.get(0);if(base>0)for(int i=0;i<times.size();i++)times.set(i,times.get(i)-base);
  }
  boolean enough(){return times.size()>=2&&times.get(times.size()-1)>times.get(0);}
 }
 static final class Mode {
  long durationMs;double energyWh,mah,peakW,peakTemp=Double.NaN,tempWeighted,tempWeight;int sessions;
  Curve curve;
  boolean hasData(){return durationMs>0;}
  double avgW(){return durationMs>0?energyWh/(durationMs/3600000.):Double.NaN;}
  double avgTemp(){return tempWeight>0?tempWeighted/tempWeight:Double.NaN;}
 }
 final Mode charge=new Mode(),discharge=new Mode();int files,usedFiles;
 static BatteryHistory load(File[] fs){
  BatteryHistory h=new BatteryHistory();h.files=fs==null?0:fs.length;if(fs==null)return h;
  for(File f:fs)try{
   ArrayList<Sample> rows=rows(f);Curve cc=null,cd=null;boolean localC=false,localD=false;Sample prev=null;
   String stamp=fileStamp(f);
   for(Sample s:rows){
    long dt=prev==null?0:s.time-prev.time;Sample before=prev;prev=s;
    if(dt<=0||dt>11000||!finite(s.v[9])||!finite(before.v[9])||!finite(s.v[32])||!finite(before.v[32]))continue;
    boolean charging=s.v[32]>0&&before.v[32]>0,discharging=s.v[32]<0&&before.v[32]<0;
    if(!charging&&!discharging)continue;
    Mode m=charging?h.charge:h.discharge;
    double watts=Math.abs((s.v[9]+before.v[9])*.5),amps=Math.abs((s.v[32]+before.v[32])*.5);
    m.durationMs+=dt;m.energyWh+=watts*dt/3600000.;m.mah+=amps*dt/3600000.;m.peakW=Math.max(m.peakW,watts);
    if(finite(s.v[8])){m.peakTemp=Double.isNaN(m.peakTemp)?s.v[8]:Math.max(m.peakTemp,s.v[8]);m.tempWeighted+=s.v[8]*dt;m.tempWeight+=dt;}
    if(charging){
     localC=true;if(h.charge.curve==null){if(cc==null)cc=new Curve(stamp);cc.add(before);cc.add(s);}
    }else{
     localD=true;if(h.discharge.curve==null){if(cd==null)cd=new Curve(stamp);cd.add(before);cd.add(s);}
    }
   }
   if(localC){h.charge.sessions++;if(h.charge.curve==null)h.charge.curve=cc;}
   if(localD){h.discharge.sessions++;if(h.discharge.curve==null)h.discharge.curve=cd;}
   if(localC||localD)h.usedFiles++;
  }catch(Exception ignored){}
  return h;
 }
 private static boolean finite(float v){return Float.isFinite(v);}
 private static ArrayList<Sample> rows(File f)throws Exception{
  ArrayList<Sample> values=new ArrayList<>();
  try(BufferedReader in=new BufferedReader(new FileReader(f))){
   in.readLine();String row;while((row=in.readLine())!=null)try{Sample s=Sample.read(row);if(s!=null)values.add(s);}catch(Exception ignored){}
  }
  return values;
 }
 private static String fileStamp(File f){
  try{return new SimpleDateFormat("MM-dd HH:mm",Locale.CHINA).format(new Date(Long.parseLong(f.getName().substring(4,f.getName().length()-4))))+" 录制";}
  catch(Exception e){return "最近一次录制";}
 }
}
