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
 static final class ChargeSession {
  File file;
  long startWall,durationMs,effectiveMs;
  float startPct=Float.NaN,endPct=Float.NaN,peakTemp=Float.NaN;
  double energyWh,peakW,avgW=Double.NaN;
  int samples;
  boolean active;
  double deltaPct(){return Float.isFinite(startPct)&&Float.isFinite(endPct)?endPct-startPct:Double.NaN;}
 }
 final Mode charge=new Mode(),discharge=new Mode();int files,usedFiles,autoFiles,autoUsedFiles;
 static BatteryHistory load(File[] fs){
  BatteryHistory h=new BatteryHistory();h.files=fs==null?0:fs.length;if(fs==null)return h;
  for(File f:fs)try{
   boolean automatic=f.getName().startsWith("charge-");
   if(automatic)h.autoFiles++;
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
   if(automatic&&(localC||localD))h.autoUsedFiles++;
  }catch(Exception ignored){}
  return h;
 }
 static ArrayList<ChargeSession> chargeSessions(File[] fs){
  ArrayList<ChargeSession> out=new ArrayList<>();if(fs==null)return out;
  for(File f:fs){
   if(!f.getName().startsWith("charge-"))continue;
   try{
    long base=fileTimestamp(f);if(base<=0)continue;
    ChargeSession session=new ChargeSession();session.file=f;
    Sample prev=null;long first=-1,last=-1;double energy=0,peakW=0;int count=0;
    for(Sample s:rows(f)){
     float watts=Float.isFinite(s.v[9])?Math.abs(s.v[9]):Float.NaN;
     if(!(s.v[32]>0f)||!Float.isFinite(watts)){prev=null;continue;}
     if(first<0){first=s.time;session.startPct=s.v[10];}
     last=s.time;session.endPct=s.v[10];count++;
     if(Float.isFinite(s.v[8]))session.peakTemp=Float.isFinite(session.peakTemp)?Math.max(session.peakTemp,s.v[8]):s.v[8];
     peakW=Math.max(peakW,watts);
     if(prev!=null){long dt=s.time-prev.time;if(dt>0&&dt<=11000){session.effectiveMs+=dt;energy+=watts*dt/3600000.0;}}
     prev=s;
    }
    if(first<0||count==0)continue;
    session.startWall=base+first;session.durationMs=Math.max(0,last-first);session.samples=count;
    session.energyWh=energy;session.peakW=peakW;
    session.avgW=session.effectiveMs>0?energy/(session.effectiveMs/3600000.0):Double.NaN;
    session.active=f.equals(ChargeLogService.activeFile);
    out.add(session);
   }catch(Exception ignored){}
  }
  return out;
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
  try{String n=f.getName();long stamp=Long.parseLong(n.substring(n.lastIndexOf('-')+1,n.lastIndexOf('.')));return new SimpleDateFormat("MM-dd HH:mm",Locale.CHINA).format(new Date(stamp))+(n.startsWith("charge-")?" 自动充电":" 录制");}
  catch(Exception e){return "最近一次录制";}
 }
 private static long fileTimestamp(File f){
  try{String n=f.getName();return Long.parseLong(n.substring(n.lastIndexOf('-')+1,n.lastIndexOf('.')));}
  catch(Exception e){return 0L;}
 }
}
