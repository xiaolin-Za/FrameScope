package local.calmpad;

import android.content.Context;
import android.content.pm.PackageInfo;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import org.json.*;

/** Reads only the public GitHub Releases metadata; it never uploads device or usage data. */
final class UpdateChecker {
 static final String REPO="xiaolin-Za/FrameScope";
 static final String LATEST="https://api.github.com/repos/"+REPO+"/releases/latest";

 static final class Info {
  final String tag,currentVersion,version,name,notes,releaseUrl,apkName,apkUrl;
  final String apkSha256;
  final long apkSize;
  Info(String tag,String current,String version,String name,String notes,String releaseUrl,
       String apkName,String apkUrl,long apkSize,String apkSha256){
   this.tag=tag;this.currentVersion=current;this.version=version;this.name=name;this.notes=notes;
   this.releaseUrl=releaseUrl;this.apkName=apkName;this.apkUrl=apkUrl;this.apkSize=apkSize;
   this.apkSha256=apkSha256;
  }
  boolean newer(){return compare(version,currentVersion)>0;}
  /** In-app installation requires an official asset, its exact size and a SHA-256 digest. */
  boolean canInstallInApp(){return UpdateChecker.isOfficialAsset(apkUrl)&&apkSize>0&&
   apkSize<=UpdateDownloader.MAX_APK_BYTES&&apkSha256!=null&&apkSha256.matches("[0-9a-f]{64}");}
 }

 private UpdateChecker(){}
 static String installedVersion(Context c){
  try{PackageInfo p=c.getPackageManager().getPackageInfo(c.getPackageName(),0);return p.versionName==null?"0":p.versionName;}
  catch(Exception e){return "0";}
 }
 static String normalize(String value){return value==null?"":value.trim().replaceFirst("^[vV]","");}
 static int[] numbers(String value){
  String[] p=normalize(value).split("[.\\-+ ]+");int[] out=new int[p.length];
  for(int i=0;i<p.length;i++){try{out[i]=Integer.parseInt(p[i].replaceAll("[^0-9].*$",""));}catch(Exception ignored){out[i]=0;}}
  return out;
 }
 /** Numeric dotted comparison; installed/local tags such as v4.5.0 and 4.5.0 are equal. */
 static int compare(String newer,String older){
  int[] a=numbers(newer),b=numbers(older);int n=Math.max(a.length,b.length);
  for(int i=0;i<n;i++){int x=i<a.length?a[i]:0,y=i<b.length?b[i]:0;if(x!=y)return x<y?-1:1;}
  return 0;
 }
 static String parseSha256Digest(String digest){
  if(digest==null)return "";
  String value=digest.trim();
  if(!value.toLowerCase(java.util.Locale.US).startsWith("sha256:"))return "";
  value=value.substring(7).trim();
  if(!value.matches("[0-9a-fA-F]{64}"))return "";
  return value.toLowerCase(java.util.Locale.US);
 }
 /** Only this repository's public GitHub release downloads may enter the updater. */
 static boolean isOfficialAsset(String url){
  if(url==null||url.isEmpty())return false;
  try{
   URL u=new URL(url);
   return "https".equalsIgnoreCase(u.getProtocol())&&"github.com".equalsIgnoreCase(u.getHost())
    &&u.getUserInfo()==null&&u.getPort()==-1&&u.getQuery()==null&&u.getRef()==null
    &&u.getPath().startsWith("/xiaolin-Za/FrameScope/releases/download/");
  }catch(Exception ignored){return false;}
 }
 static Info fetch(Context context)throws Exception{
  String current=installedVersion(context);
  HttpURLConnection c=null;
  try{
   c=(HttpURLConnection)new URL(LATEST).openConnection();
   c.setConnectTimeout(9000);c.setReadTimeout(10000);
   c.setRequestMethod("GET");c.setInstanceFollowRedirects(true);
   c.setRequestProperty("User-Agent","FrameScope/"+current+" (Android update check)");
   c.setRequestProperty("Accept","application/vnd.github+json");
   c.setRequestProperty("X-GitHub-Api-Version","2022-11-28");
   int code=c.getResponseCode();if(code!=200)throw new IOException("GitHub 返回 HTTP "+code);
   StringBuilder sb=new StringBuilder();char[] buf=new char[4096];
   try(BufferedReader in=new BufferedReader(new InputStreamReader(c.getInputStream(),StandardCharsets.UTF_8))){int n;while((n=in.read(buf))>0)sb.append(buf,0,n);}
   JSONObject o=new JSONObject(sb.toString());String tag=o.optString("tag_name","").trim();
   String version=normalize(tag);if(version.isEmpty())throw new IOException("发布信息没有版本号");
   String name=o.optString("name","").trim();if(name.isEmpty())name="帧迹 "+version;
   String notes=o.optString("body","").trim();
   String releaseUrl=o.optString("html_url","");if(releaseUrl.isEmpty())releaseUrl="https://github.com/"+REPO+"/releases/tag/"+tag;
   String apkName="",apkUrl="",apkSha256="";long apkSize=0;
   JSONArray assets=o.optJSONArray("assets");
   if(assets!=null)for(int i=0;i<assets.length();i++){
    JSONObject asset=assets.optJSONObject(i);if(asset==null)continue;String n=asset.optString("name","");
    if(n.toLowerCase(java.util.Locale.US).endsWith(".apk")){
     apkName=n;apkUrl=asset.optString("browser_download_url","");apkSize=asset.optLong("size",0);
     Object digest=asset.opt("digest");
     apkSha256=digest instanceof String?parseSha256Digest((String)digest):"";
     if(!isOfficialAsset(apkUrl))apkUrl="";
     break;
    }
   }
   return new Info(tag,current,version,name,notes,releaseUrl,apkName,apkUrl,apkSize,apkSha256);
  }finally{if(c!=null)c.disconnect();}
 }
}
