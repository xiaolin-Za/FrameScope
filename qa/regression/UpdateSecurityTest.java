package local.calmpad;

import java.lang.reflect.Method;
import java.net.URL;

/** JVM checks for updater metadata rules; device tests cover Android IPC and installation. */
public final class UpdateSecurityTest {
 private static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);}
 private static String repeat(char c,int n){StringBuilder b=new StringBuilder();for(int i=0;i<n;i++)b.append(c);return b.toString();}
 public static void main(String[] args)throws Exception{
  String lower=repeat('a',64),upper=repeat('A',64);
  check(UpdateChecker.parseSha256Digest("sha256:"+lower).equals(lower),"valid lowercase digest");
  check(UpdateChecker.parseSha256Digest("  SHA256:"+upper+" ").equals(lower),"valid uppercase digest normalized");
  check(UpdateChecker.parseSha256Digest(null).isEmpty(),"null digest rejected");
  check(UpdateChecker.parseSha256Digest("sha256:"+repeat('a',63)).isEmpty(),"short digest rejected");
  check(UpdateChecker.parseSha256Digest("sha256:"+repeat('a',65)).isEmpty(),"long digest rejected");
  check(UpdateChecker.parseSha256Digest("sha256:"+repeat('g',64)).isEmpty(),"non-hex digest rejected");
  check(UpdateChecker.parseSha256Digest("sha512:"+lower).isEmpty(),"other algorithm rejected");
  String good="https://github.com/xiaolin-Za/FrameScope/releases/download/v4.7.0/FrameScope-4.7.0.apk";
  check(UpdateChecker.isOfficialAsset(good),"official asset accepted");
  check(!UpdateChecker.isOfficialAsset("http://github.com/xiaolin-Za/FrameScope/releases/download/v4.7.0/a.apk"),"http rejected");
  check(!UpdateChecker.isOfficialAsset("https://github.com.evil.invalid/xiaolin-Za/FrameScope/releases/download/v4.7.0/a.apk"),"lookalike host rejected");
  check(!UpdateChecker.isOfficialAsset("https://github.com/other/FrameScope/releases/download/v4.7.0/a.apk"),"other repository rejected");
  check(!UpdateChecker.isOfficialAsset("https://github.com/xiaolin-Za/FrameScope/releases/download/v4.7.0/a.apk?redirect=https://evil.invalid"),"query rejected");
  check(!UpdateChecker.isOfficialAsset("https://user@github.com/xiaolin-Za/FrameScope/releases/download/v4.7.0/a.apk"),"user info rejected");
  check(!UpdateChecker.isOfficialAsset("https://github.com:444/xiaolin-Za/FrameScope/releases/download/v4.7.0/a.apk"),"port rejected");
  UpdateChecker.Info valid=new UpdateChecker.Info("v4.7.0","4.6.9","4.7.0","n","notes","release","a.apk",good,123,lower);
  check(valid.newer(),"newer version recognized");
  check(valid.canInstallInApp(),"complete metadata accepted");
  check(!new UpdateChecker.Info("v4.7.0","4.6.9","4.7.0","n","notes","r","a.apk",good,123,"").canInstallInApp(),"missing digest blocks install");
  check(!new UpdateChecker.Info("v4.7.0","4.6.9","4.7.0","n","notes","r","a.apk",good,0,lower).canInstallInApp(),"missing size blocks install");
  check(!new UpdateChecker.Info("v4.7.0","4.6.9","4.7.0","n","notes","r","a.apk",good,UpdateDownloader.MAX_APK_BYTES+1,lower).canInstallInApp(),"oversize blocks install");
  Method m=UpdateDownloader.class.getDeclaredMethod("allowedRedirect",URL.class,boolean.class);m.setAccessible(true);
  check((Boolean)m.invoke(null,new URL(good),true),"initial official redirect allowed");
  check((Boolean)m.invoke(null,new URL("https://release-assets.githubusercontent.com/github-production-release-asset/x"),false),"GitHub asset redirect allowed");
  check(!(Boolean)m.invoke(null,new URL("https://githubusercontent.com.evil.invalid/x"),false),"untrusted redirect host rejected");
  check(!(Boolean)m.invoke(null,new URL("https://evilgithubusercontent.com/x"),false),"suffix lookalike redirect host rejected");
  check(!(Boolean)m.invoke(null,new URL("http://objects.githubusercontent.com/x"),false),"plain HTTP redirect rejected");
  check(!(Boolean)m.invoke(null,new URL("https://x@objects.githubusercontent.com/x"),false),"credentials in redirect rejected");
  check(!(Boolean)m.invoke(null,new URL("https://github.com:444/x"),false),"custom port redirect rejected");
  System.out.println("PASS UpdateSecurityTest");
 }
}
