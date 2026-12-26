package local.calmpad;

import android.os.RemoteException;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * Built-in backend for temporary or persistent root managers.
 * No daemon or socket is created: each privileged call runs the same
 * whitelisted Bridge action through su and clears root mode afterwards.
 */
final class RootBackend implements IBridge {
 private final Bridge local=new Bridge();
 private volatile boolean active;

 boolean isActive(){return active;}

 /** Finds a working per-app Root entry and checks it can read system telemetry. */
 synchronized boolean activate(){
  if(active)return true;
  for(String su:new String[]{"su","/system/bin/su","/system/xbin/su","/sbin/su","/su/bin/su","/data/adb/ksu/bin/su","/data/adb/ksu/bin/ksud"}){
   for(boolean master:new boolean[]{true,false}){
    Process p=null;
    try{
     List<String> argv=new ArrayList<>();argv.add(su);if(master)argv.add("-M");argv.add("-c");argv.add("id; head -n 1 /proc/stat");
     p=new ProcessBuilder(argv).redirectErrorStream(true).start();
     if(!p.waitFor(45,TimeUnit.SECONDS))return false;
     StringBuilder out=new StringBuilder();
     try(BufferedReader r=new BufferedReader(new InputStreamReader(p.getInputStream()))){
      String line;while((line=r.readLine())!=null)if(out.length()<4096)out.append(line).append('\n');
     }
     active=p.exitValue()==0&&out.indexOf("uid=0")>=0&&out.indexOf("cpu ")>0;
     if(active){Bridge.rootSu=su;Bridge.rootMountMaster=master;return true;}
    }catch(Exception ignored){
    }finally{
     if(p!=null)p.destroyForcibly();
    }
   }
  }
  return false;
 }

 @Override public String call(int action,String pkg,int uid)throws RemoteException{
  if(!active)return "内置 Root 未启用";
  return local.callAsRoot(action,pkg,uid);
 }

 @Override public android.os.IBinder asBinder(){return local.asBinder();}
 @Override public void destroy(){active=false;}
}
