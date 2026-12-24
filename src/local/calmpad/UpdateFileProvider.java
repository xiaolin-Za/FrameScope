package local.calmpad;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;

/**
 * Read-only, non-exported provider for the one verified update APK in app-private cache.
 * The package installer receives a temporary read grant; no other file or directory is exposed.
 */
public final class UpdateFileProvider extends ContentProvider {
 static final String AUTHORITY="local.calmpad.updates";
 private static final String APK_NAME="update.apk";
 static final String MIME_APK="application/vnd.android.package-archive";

 static Uri uriForFile(Context context){
  return new Uri.Builder().scheme("content").authority(AUTHORITY).appendPath(APK_NAME).build();
 }

 private File verifiedApk(Uri uri)throws FileNotFoundException{
  if(uri==null||!APK_NAME.equals(uri.getLastPathSegment())||uri.getQuery()!=null||uri.getFragment()!=null)
   throw new FileNotFoundException("未知更新文件");
  Context context=getContext();
  if(context==null)throw new FileNotFoundException("更新服务不可用");
  try{
   File directory=new File(context.getCacheDir(),"updates").getCanonicalFile();
   File apk=new File(directory,APK_NAME).getCanonicalFile();
   if(!directory.equals(apk.getParentFile())||!apk.isFile())throw new FileNotFoundException("更新文件不存在");
   return apk;
  }catch(FileNotFoundException e){throw e;}catch(Exception e){throw new FileNotFoundException("无法读取更新文件");}
 }

 @Override public boolean onCreate(){return true;}
 @Override public String getType(Uri uri){
  return APK_NAME.equals(uri==null?null:uri.getLastPathSegment())?MIME_APK:null;
 }
 @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
  if(!"r".equals(mode))throw new FileNotFoundException("更新文件仅允许只读访问");
  return ParcelFileDescriptor.open(verifiedApk(uri),ParcelFileDescriptor.MODE_READ_ONLY);
 }
 @Override public Cursor query(Uri uri,String[] projection,String selection,String[] selectionArgs,String sortOrder){
  File apk;
  try{apk=verifiedApk(uri);}catch(FileNotFoundException e){return null;}
  String[] requested=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;
  MatrixCursor cursor=new MatrixCursor(requested,1);
  Object[] row=new Object[requested.length];
  for(int i=0;i<requested.length;i++){
   if(OpenableColumns.DISPLAY_NAME.equals(requested[i]))row[i]="FrameScope-update.apk";
   else if(OpenableColumns.SIZE.equals(requested[i]))row[i]=apk.length();
  }
  cursor.addRow(row);return cursor;
 }
 @Override public Uri insert(Uri uri,ContentValues values){throw new UnsupportedOperationException("read only");}
 @Override public int delete(Uri uri,String selection,String[] selectionArgs){return 0;}
 @Override public int update(Uri uri,ContentValues values,String selection,String[] selectionArgs){return 0;}
}
