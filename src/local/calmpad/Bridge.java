package local.calmpad;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;
import android.os.Binder;

public final class Bridge extends IBridge.Stub {
 static final String OP="RUN_ANY_IN_BACKGROUND";
 private static final ThreadLocal<Boolean> ROOT_CALL=new ThreadLocal<>();
 static volatile String rootSu="/system/bin/su";
 static volatile boolean rootMountMaster=true;
 public Bridge(){}
 public void destroy(){System.exit(0);}
 static boolean privileged(){return android.os.Process.myUid()==2000||Boolean.TRUE.equals(ROOT_CALL.get());}
 static String shellQuote(String s){return "'"+s.replace("'","'\\''")+"'";}
 static String exec(String...args)throws Exception{
  ProcessBuilder pb;
  boolean asRoot=Boolean.TRUE.equals(ROOT_CALL.get());
  if(asRoot){
   String su=rootSu;if(su==null)throw new IOException("未找到 Root 授权程序");
   StringBuilder cmd=new StringBuilder();
   for(String arg:args){if(cmd.length()>0)cmd.append(' ');cmd.append(shellQuote(arg));}
   List<String> argv=new ArrayList<>();argv.add(su);if(rootMountMaster)argv.add("-M");argv.add("-c");argv.add(cmd.toString());
   pb=new ProcessBuilder(argv);
  }else pb=new ProcessBuilder(args);
  Process p=pb.redirectErrorStream(true).start();
  FutureTask<String> ft=new FutureTask<>(()->{
   BufferedReader in=new BufferedReader(new InputStreamReader(p.getInputStream()));
   StringBuilder b=new StringBuilder();String s;
   while((s=in.readLine())!=null){if(b.length()>2500000)throw new IOException();b.append(s).append('\n');}
   return b.toString().trim();
  });
  new Thread(ft).start();
  try{
   if(args.length>1&&args[1].equals("compile")){
    // pm waits for artd's job; killing only this client leaves dex2oat running
    // while the caller starts another package. Wait for the real completion.
    p.waitFor();
   }else if(!p.waitFor(15,TimeUnit.SECONDS))throw new IOException("系统响应超时");
   String s=ft.get(2,TimeUnit.SECONDS);
   if(p.exitValue()!=0||s.startsWith("Error")||s.contains("SecurityException")||s.startsWith("Exception"))throw new IOException("系统拒绝操作");
   return s;
  }finally{p.destroyForcibly();}
 }
 static String mode(String pkg)throws Exception{
  String m=exec("cmd","appops","get","--user","0","--uid",pkg,OP);
  if(m.contains("No operations.")&&m.contains("Default mode: allow"))return "default";
  Matcher a=Pattern.compile("RUN_ANY_IN_BACKGROUND: (allow|ignore|default|deny)\\b").matcher(m);
  return a.find()?a.group(1):"unknown";
 }
 static boolean userWhitelisted(String pkg)throws Exception{
  for(String row:exec("cmd","deviceidle","whitelist").split("\n"))if(row.startsWith("user,"+pkg+","))return true;
  return false;
 }
 static String keepAlive(String pkg)throws Exception{
  String before=mode(pkg);
  if(!before.matches("allow|default|ignore|deny"))return "无法读取后台策略";
  boolean already=userWhitelisted(pkg);
  if(!already)exec("cmd","deviceidle","whitelist","+"+pkg);
  if(!before.matches("allow|default"))exec("cmd","appops","set","--user","0","--uid",pkg,OP,"allow");
  if(!userWhitelisted(pkg))return "未加入电池优化白名单";
  if(!mode(pkg).matches("allow|default"))return "后台运行策略未生效";
  return "OK|"+before+"|"+(already?"1":"0");
 }
 static String dropKeepAlive(String pkg)throws Exception{
  if(userWhitelisted(pkg))exec("cmd","deviceidle","whitelist","-"+pkg);
  return userWhitelisted(pkg)?"白名单未移除":"OK";
 }
 static String restoreAppOp(String pkg,int action)throws Exception{
  String target=action==24?"ignore":action==25?"default":action==26?"allow":"deny";
  exec("cmd","appops","set","--user","0","--uid",pkg,OP,target);
  String now=mode(pkg);
  return now.equals(target)||(action==25&&now.matches("default|allow"))?"OK":"请核对系统策略";
 }
 static volatile String activeApp="";static String layer="",layerApp="";static long layerAt;
 static final class FrameStats{
  double fps=Double.NaN,p95Ms=Double.NaN,p99Ms=Double.NaN,low1Fps=Double.NaN,jitterMs=Double.NaN;int frames=0;long[] times=new long[0];
 }
 static FrameStats frameStats(){
  FrameStats out=new FrameStats();activeApp="";
  try{
   Matcher focus=Pattern.compile("mCurrentFocus=Window\\{[^\\n]*? u0 ([\\w.]+)/").matcher(exec("dumpsys","window","displays"));
   if(!focus.find())return out;
   String pkg=activeApp=focus.group(1);
   String best="";int rank=0;
   if(pkg.equals(layerApp)&&System.nanoTime()-layerAt<3000000000L){best=layer;rank=1;}else for(String row:exec("dumpsys","SurfaceFlinger","--list").split("\n")){
    if(!row.contains(pkg+"/"))continue;
    Matcher m=Pattern.compile("(?:RequestedLayerState\\{)?(.+?#\\d+)(?:\\s|\\}|$)").matcher(row.trim());
    if(!m.find())continue;
    String name=m.group(1);
    int score=name.contains("SurfaceView")?(name.contains("BLAST")?4:3):name.startsWith("VRI-")?2:0;
    if(score>rank&&name.length()<300){rank=score;best=name;}
   }
   if(rank==0)return out;if(rank>1){layer=best;layerApp=pkg;layerAt=System.nanoTime();}
   String rows=exec("dumpsys","SurfaceFlinger","--latency",best);
   long[] stamps=FrameWindow.timestamps(rows,System.nanoTime());
   out.times=stamps;int n=stamps.length;
   if(n<2||stamps[n-1]-stamps[0]<150000000L)return out;
   double fps=(n-1)*1e9/(stamps[n-1]-stamps[0]);
   if(!(fps>0&&fps<=300))return out;
   double[] intervals=new double[n-1];
   for(int i=1;i<n;i++)intervals[i-1]=(stamps[i]-stamps[i-1])/1e6;
   Arrays.sort(intervals);
   out.fps=fps;out.frames=n;
   out.p95Ms=percentile(intervals,.95);out.p99Ms=percentile(intervals,.99);
   if(out.p99Ms>0)out.low1Fps=1000d/out.p99Ms;
   double mean=0;for(double v:intervals)mean+=v;mean/=intervals.length;
   double variance=0;for(double v:intervals){double d=v-mean;variance+=d*d;}
   out.jitterMs=Math.sqrt(variance/Math.max(1,intervals.length));
   return out;
  }catch(Exception ignored){return out;}
 }
 static double percentile(double[] sorted,double q){
  if(sorted.length==0)return Double.NaN;
  int idx=Math.min(sorted.length-1,Math.max(0,(int)Math.ceil(sorted.length*q)-1));
  return sorted[idx];
 }
 static synchronized String frames(){
  FrameStats s=frameStats();
  return Double.isFinite(s.fps)?String.format(Locale.US,"%.2f",s.fps):"-";
 }


 static String deviceSnapshot()throws Exception{return deviceSnapshot(true);}
 static String deviceSnapshot(boolean tasks)throws Exception{
  StringBuilder out=new StringBuilder();
  boolean asRoot=Boolean.TRUE.equals(ROOT_CALL.get());
  if(asRoot){
   for(String s:exec("head","-n","9","/proc/stat").split("\n"))if(s.startsWith("cpu"))out.append(s).append('\n');
  }else{
   try(BufferedReader in=new BufferedReader(new FileReader("/proc/stat"))){
    for(int j=0;j<=8;j++){String s=in.readLine();if(s==null||!s.startsWith("cpu"))break;out.append(s).append('\n');}
   }
  }
  String[] clocks=null;
  if(asRoot)try{clocks=ClockSnapshot.parse(exec(ClockSnapshot.COMMAND));}catch(IOException ignored){}
  if(clocks!=null)ClockSnapshot.append(out,clocks);
  else for(int k=0;k<8;k++){
   String dir="/sys/devices/system/cpu/cpu"+k+"/cpufreq/";
   out.append("freq ").append(k).append(" ").append(line(dir+"scaling_cur_freq")).append(" ").append(line(dir+"scaling_min_freq")).append(" ").append(line(dir+"scaling_max_freq")).append('\n');
  }
  out.append("gpu ").append(line("/sys/class/kgsl/kgsl-3d0/gpubusy")).append('\n');
  if(asRoot){
   for(String s:exec("cat","/proc/meminfo").split("\n"))if(s.startsWith("Swap")||s.startsWith("Mem"))out.append(s).append('\n');
  }else{
   try(BufferedReader r=new BufferedReader(new FileReader("/proc/meminfo"))){
    String s;while((s=r.readLine())!=null)if(s.startsWith("Swap")||s.startsWith("Mem"))out.append(s).append('\n');
   }
  }
  String t=exec("dumpsys","thermalservice");
  Matcher status=Pattern.compile("Thermal Status:\\s*(\\d+)").matcher(t);
  if(status.find())out.append("thermal_status ").append(status.group(1)).append('\n');
  int start=t.indexOf("Current temperatures from HAL:");
  if(start>=0){
   Matcher m=Pattern.compile("mValue=([0-9.]+), mType=([01]), mName=(CPU|GPU)").matcher(t.substring(start));
   Matcher extra=Pattern.compile("mValue=([0-9.]+), mType=\\d+, mName=(skin|ddr)\\b",Pattern.CASE_INSENSITIVE).matcher(t.substring(start));
   while(extra.find())out.append(extra.group(2).toLowerCase(Locale.ROOT)).append(" ").append(extra.group(1)).append('\n');
   while(m.find())out.append("thermal ").append(m.group(2)).append(" ").append(m.group(1)).append('\n');
  }
  if(!tasks)return out.toString();return out.append("===\n").append(exec("ps","-A","-o","PID,TIME+,NAME")).toString();
 }

 static boolean cache;
 static String line(String path){
  if(Boolean.TRUE.equals(ROOT_CALL.get()))try{return exec("head","-n","1",path);}catch(Exception e){return "-";}
  try(BufferedReader r=new BufferedReader(new FileReader(path))){return r.readLine();}catch(Exception e){return "-";}
 }
 static String sample(){
  if(Boolean.TRUE.equals(ROOT_CALL.get()))return rootSample();
  String p="/sys/devices/system/cpu/cpufreq/";
  StringBuilder freqs=new StringBuilder();
  for(int j=0;j<16;j++){
   File dir=new File(p+"policy"+j);
   if(dir.exists())freqs.append(line(dir+"/scaling_cur_freq")).append(" ");
  }
  StringBuilder info=new StringBuilder();
  try(BufferedReader r=new BufferedReader(new FileReader("/proc/meminfo"))){
   String s;while((s=r.readLine())!=null)if(s.matches("^(SwapTotal|SwapFree|Cached|MemAvailable):.*"))info.append(s).append(" ");
  }catch(Exception ignored){}
  return line("/proc/stat")+"\n"+freqs+"\n"+info;
 }
 static String rootSample(){
  String p="/sys/devices/system/cpu/cpufreq/";
  StringBuilder freqs=new StringBuilder();
  for(int j=0;j<16;j++){
   String v=line(p+"policy"+j+"/scaling_cur_freq");
   if(!"-".equals(v))freqs.append(v).append(" ");
  }
  StringBuilder info=new StringBuilder();
  try{
   for(String s:exec("cat","/proc/meminfo").split("\n"))if(s.matches("^(SwapTotal|SwapFree|Cached|MemAvailable):.*"))info.append(s).append(' ');
  }catch(Exception ignored){}
  String stat=line("/proc/stat");
  return stat+"\n"+freqs+"\n"+info.toString().trim();
 }
 /** Cumulative per-UID rx+tx bytes from the system's compact TrafficStats map. */
 static String networkUidBytes()throws Exception{
  String dump=exec("dumpsys","netstats","--uid");
  String marker="mAppUidStatsMap:";
  int start=dump.indexOf(marker);
  if(start<0)return "";
  StringBuilder out=new StringBuilder();
  boolean found=false;
  for(String line:dump.substring(start+marker.length()).split("\n")){
   String t=line.trim();
   if(t.isEmpty()){if(found)break;else continue;}
   String[] c=t.split("\\s+");
   if(c.length==5){
    try{
     long uid=Long.parseLong(c[0]),rx=Long.parseLong(c[1]),tx=Long.parseLong(c[3]);
     if(uid<0||rx<0||tx<0)continue;
     found=true;
     long total=rx>Long.MAX_VALUE-tx?Long.MAX_VALUE:rx+tx;
     out.append(uid).append(' ').append(total).append('\n');
     continue;
    }catch(NumberFormatException ignored){}
   }
   if(found)break;
  }
  return out.toString();
 }
 /** Run one whitelisted Bridge action as root, then clear root mode on this thread. */
 public String callAsRoot(int action,String pkg,int uid){
  if(Boolean.TRUE.equals(ROOT_CALL.get()))return call(action,pkg,uid);
  ROOT_CALL.set(Boolean.TRUE);
  try{return call(action,pkg,uid);}finally{ROOT_CALL.remove();}
 }
 static synchronized String frameReply(){
     FrameStats fs=frameStats();
     String f=Double.isFinite(fs.fps)?String.format(Locale.US,"%.2f",fs.fps):"-";
     String p95=Double.isFinite(fs.p95Ms)?String.format(Locale.US,"%.2f",fs.p95Ms):"-";
     String p99=Double.isFinite(fs.p99Ms)?String.format(Locale.US,"%.2f",fs.p99Ms):"-";
     String low=Double.isFinite(fs.low1Fps)?String.format(Locale.US,"%.2f",fs.low1Fps):"-";
     String jitter=Double.isFinite(fs.jitterMs)?String.format(Locale.US,"%.3f",fs.jitterMs):"-";
     return f+"\n"+activeApp+"\n"+p95+"\n"+p99+"\n"+fs.frames+"\n"+low+"\n"+jitter+"\n"+FrameWindow.encode(fs.times);
 }
 public String call(int action,String pkg,int uid){
  if(action==14)return privileged()?frameReply():"未连接";
  if(action==20)return compilePackage(pkg,uid);
  synchronized(this){return callLocked(action,pkg,uid);}
 }
 /**
  * ART compilation can take minutes. Keep it outside the telemetry lock so
  * CPU/frequency/process reads still return while one package is compiling.
  */
 private String compilePackage(String pkg,int uid){
  try{
   if(!privileged())return "仅支持 ADB 模式";
   if(uid<10000||uid>19999||!pkg.matches("[a-zA-Z][a-zA-Z0-9_.]+")||pkg.equals("local.calmpad")||pkg.equals("moe.shizuku.privileged.api"))return "受保护";
   String list=exec("pm","list","packages","-3","-U","--user","0","--uid",String.valueOf(uid));
   if(!list.equals("package:"+pkg+" uid:"+uid))return "包名变化或共享 UID";
   int state=Integer.parseInt(exec("cmd","activity","get-uid-state",String.valueOf(uid)).split(" ")[0]);
   if(state<10)return "跳过前台或重要服务";
   // Keep ART's original priority: the concurrency fix, not throttling, is
   // what keeps telemetry responsive during forced compilation.
   String r=exec("pm","compile","-f","-m","speed",pkg);
   return r.contains("Success")?"OK":"系统未确认编译结果";
 }catch(Exception e){return "操作未确认，请刷新检查";}
 }
 private synchronized String callLocked(int action,String pkg,int uid){
  try{
   if(!privileged())return "仅支持 ADB 模式";
   if(action==15)return deviceSnapshot(false);
   if(action==16){
    if(!pkg.matches("[a-zA-Z][a-zA-Z0-9_.]+")||!pkg.equals(activeApp))return "";
    String pid=exec("pidof",pkg).split(" ")[0];if(!pid.matches("[0-9]+"))return "";
    return exec("ps","-T","-p",pid,"-o","TID,TIME+,CMD");
   }
   if(action==17||action==18){
    String data=exec("dumpsys","activity",action==17?"activities":"services");
    Matcher m=Pattern.compile(action==17?"ActivityRecord\\{\\S+ u0 ([\\w.$]+/[\\w.$]+)":"(?m)^\\s*\\* ServiceRecord\\{\\S+ u0 ([\\w.$]+/[\\w.$]+)").matcher(data);
    Set<String> out=new TreeSet<>();while(m.find()&&out.size()<1500)out.add(m.group(1));return String.join("\n",out);
   }
   if(action==19){
    String data=exec("dumpsys","thermalservice");int k=data.indexOf("Current temperatures from HAL:");
    if(k<0)return "";Matcher m=Pattern.compile("mValue=([0-9.]+), mType=\\d+, mName=([\\w.-]+),").matcher(data.substring(k));
    StringBuilder b=new StringBuilder();while(m.find())b.append(m.group(2)).append("  ").append(m.group(1)).append(" °C\n");return b.toString();
   }
   if(action==29){
    if(!"true".equals(pkg)&&!"false".equals(pkg))return "参数错误";
    exec("cmd","power","set-fixed-performance-mode-enabled",pkg);
    return "OK";
   }
   if(action==28)return networkUidBytes();if(action==13)return deviceSnapshot();if(action==12)return frames();if(action==9)return exec("ps","-A","-o","UID,PID,PPID,RSS,STAT,TIME+,NAME"); if(action==8)return sample(); if(action==10)return exec("dumpsys","thermalservice"); if(action==0)return exec("ps","-A","-o","UID,RSS")+"\n#\n"+exec("cmd","appops","query-op","--user","0",OP,"ignore");
   if(uid<10000||uid>19999||!pkg.matches("[a-zA-Z][a-zA-Z0-9_.]+")||pkg.equals("local.calmpad")||pkg.equals("moe.shizuku.privileged.api"))return "受保护";
    String list=exec("pm","list","packages","-3","-U","--user","0","--uid",String.valueOf(uid));
    if(!list.equals("package:"+pkg+" uid:"+uid))return "包名变化或共享 UID";
    if(action==5)return mode(pkg);
    if(action==22)return keepAlive(pkg);
    if(action==23)return dropKeepAlive(pkg);
    if(action>=24&&action<=27)return restoreAppOp(pkg,action);
    if(action!=6&&action!=7){
    int state=Integer.parseInt(exec("cmd","activity","get-uid-state",String.valueOf(uid)).split(" ")[0]);
    if(state<10||((action==2||action==3)&&state<15))return "跳过前台或重要服务";
   }
   if(action==1){exec("am","kill","--user","0",pkg);return "OK";}
   if(action==2){exec("am","force-stop","--user","0",pkg);return "OK";}
   if(action==3){
    if(!cache)cache=exec("pm","help").contains("clear [--user USER_ID] [--cache-only] PACKAGE");
    if(!cache)return "不支持仅清缓存";
    return exec("pm","clear","--user","0","--cache-only",pkg).equals("Success")?"OK":"缓存清理未确认";
   }
   if(action==4||action==6||action==7){
    String old=mode(pkg);
    String next=action==4?"ignore":action==6?"default":"allow";
    if(action==4&&!old.matches("default|allow"))return "已有策略，已跳过";
    if(action!=4&&!old.equals("ignore"))return old.matches("allow|default")?"OK":"策略已变化";
    exec("cmd","appops","set","--user","0","--uid",pkg,OP,next);
    String now=mode(pkg);
    return now.equals(next)||(action!=4&&now.matches("default|allow"))?"OK":"请核对系统策略";
   }
   return "不支持";
   }catch(Exception e){return "操作未确认，请刷新检查";}
 }
}

