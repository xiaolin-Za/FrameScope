package local.calmpad;

import android.content.Context;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;

/**
 * Downloads one public FrameScope release asset over HTTPS into app-private cache and verifies
 * its exact size and SHA-256 digest before exposing the file to the system package installer.
 * It sends no account data, cookies or credentials, and never follows a redirect off GitHub.
 */
final class UpdateDownloader {
 static final long MAX_APK_BYTES=128L*1024*1024;
 interface Listener {
  void onProgress(long downloaded,long total);
  void onVerified(File apk);
  void onFailed(String message);
  void onCancelled();
 }

 private final Context app;
 private final UpdateChecker.Info info;
 private final Listener listener;
 private final File directory,part,output;
 private final Object lock=new Object();
 private volatile boolean cancelled;
 private volatile HttpURLConnection connection;
 private Thread thread;

 UpdateDownloader(Context context,UpdateChecker.Info info,Listener listener){
  this.app=context.getApplicationContext();this.info=info;this.listener=listener;
  this.directory=new File(app.getCacheDir(),"updates");this.part=new File(directory,"update.apk.part");this.output=new File(directory,"update.apk");
 }

 void start(){
  thread=new Thread(this::runDownload,"framescope-update-download");thread.start();
 }

 void cancel(){
  cancelled=true;HttpURLConnection c=connection;
  if(c!=null)try{c.disconnect();}catch(Exception ignored){}
  if(thread!=null)thread.interrupt();
 }

 private boolean isCancelled(){return cancelled||Thread.currentThread().isInterrupted();}

 private static void delete(File file)throws IOException{
  if(file.exists()&&!file.delete())throw new IOException("无法清理旧的更新文件");
 }

 private void runDownload(){
  boolean verified=false;
  try{
   if(info==null||!info.canInstallInApp())throw new IOException("发布信息未提供可验证的官方安装包");
   if(!directory.exists()&&!directory.mkdirs()&&!directory.isDirectory())throw new IOException("无法创建应用内更新缓存");
   synchronized(lock){delete(part);delete(output);}
   download();
   if(isCancelled())throw new InterruptedIOException("已取消");
   synchronized(lock){
    if(cancelled)throw new InterruptedIOException("已取消");
    if(output.exists())delete(output);
    if(!part.renameTo(output))throw new IOException("无法保存已校验的安装包");
    verified=true;
   }
   listener.onVerified(output);
  }catch(Throwable failure){
   synchronized(lock){try{if(part.exists())part.delete();if(!verified&&output.exists())output.delete();}catch(Exception ignored){}}
   if(isCancelled()||failure instanceof InterruptedException)listener.onCancelled();
   else{
    String message=failure.getMessage();
    if(message==null||message.trim().isEmpty())message=failure.getClass().getSimpleName();
    listener.onFailed(message);
   }
  }finally{
   HttpURLConnection c=connection;if(c!=null)try{c.disconnect();}catch(Exception ignored){}
   connection=null;
  }
 }

 private void download()throws Exception{
  if(info.apkSize<=0||info.apkSize>MAX_APK_BYTES)throw new IOException("发布安装包大小异常");
  URL current=new URL(info.apkUrl);
  for(int hop=0;hop<=6;hop++){
   if(isCancelled())throw new InterruptedIOException("已取消");
   if(!allowedRedirect(current,hop==0))throw new IOException("下载地址不是官方 GitHub Release 资源");
   HttpURLConnection c=(HttpURLConnection)current.openConnection();
   connection=c;
   c.setConnectTimeout(15000);c.setReadTimeout(30000);c.setInstanceFollowRedirects(false);c.setUseCaches(false);
   c.setRequestProperty("User-Agent","FrameScope/"+info.currentVersion+" (Android in-app update)");
   c.setRequestProperty("Accept","application/octet-stream");
   c.setRequestProperty("Cache-Control","no-cache");
   int code=c.getResponseCode();
   if(code==301||code==302||code==303||code==307||code==308){
    String location=c.getHeaderField("Location");c.disconnect();connection=null;
    if(location==null||location.trim().isEmpty())throw new IOException("GitHub 下载重定向缺少地址");
    if(hop==6)throw new IOException("GitHub 下载重定向次数过多");
    current=new URL(current,location);continue;
   }
   if(code!=200)throw new IOException("GitHub 下载服务器返回 HTTP "+code);
   long announced=c.getContentLengthLong();
   if(announced>=0&&announced!=info.apkSize)throw new IOException("服务器文件大小与 Release 记录不一致");
   MessageDigest digest=MessageDigest.getInstance("SHA-256");
   long total=0,lastReportedAt=0;
   try(InputStream in=c.getInputStream();OutputStream raw=new FileOutputStream(part);
       OutputStream out=new BufferedOutputStream(raw)){
    byte[] buffer=new byte[16384];
    while(true){
     if(isCancelled())throw new InterruptedIOException("已取消");
     int read=in.read(buffer);
     if(read<0)break;
     if(read==0)continue;
     total+=read;
     if(total>info.apkSize)throw new IOException("下载内容超过 Release 记录的大小，已中止");
     out.write(buffer,0,read);digest.update(buffer,0,read);
     long now=System.currentTimeMillis();
     if(now-lastReportedAt>=70){lastReportedAt=now;listener.onProgress(total,info.apkSize);}
    }
    out.flush();
   }
   if(total!=info.apkSize)throw new IOException("下载不完整：收到 "+total+" 字节，应为 "+info.apkSize+" 字节");
   String actual=hex(digest.digest());
   if(!MessageDigest.isEqual(actual.getBytes(StandardCharsets.US_ASCII),info.apkSha256.getBytes(StandardCharsets.US_ASCII)))
    throw new IOException("SHA-256 校验失败：下载文件与 GitHub Release 摘要不一致，文件已丢弃");
   if(isCancelled())throw new InterruptedIOException("已取消");
   listener.onProgress(total,info.apkSize);
   return;
  }
  throw new IOException("GitHub 下载重定向次数过多");
 }

 /** The first URL must be this repository's release asset; redirects stay on GitHub HTTPS hosts. */
 private static boolean allowedRedirect(URL u,boolean first){
  if(!"https".equalsIgnoreCase(u.getProtocol())||u.getUserInfo()!=null||u.getPort()!=-1)return false;
  if(first)return UpdateChecker.isOfficialAsset(u.toString());
  String host=u.getHost().toLowerCase(Locale.US);
  return "github.com".equals(host)||host.endsWith(".githubusercontent.com");
 }

 private static String hex(byte[] bytes){
  StringBuilder out=new StringBuilder(bytes.length*2);
  for(byte b:bytes)out.append(String.format(Locale.US,"%02x",b&0xff));
  return out.toString();
 }
}
