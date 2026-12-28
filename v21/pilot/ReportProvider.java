package br.microtexa.cluster;
import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

public final class ReportProvider extends ContentProvider {
 static final String AUTH="br.microtexa.cluster.reports";
 public boolean onCreate(){return true;}
 static File dir(Context context){return new File(context.getCacheDir(),"reports");}
 static Uri uri(File f){return Uri.parse("content://"+AUTH+"/"+f.getName());}
 private File resolve(Uri uri){
  String name=uri.getLastPathSegment();
  if(!AUTH.equals(uri.getAuthority())||uri.getPathSegments().size()!=1||name==null||!name.matches("Cluster-[0-9]{8}-[0-9]{6}-[a-f0-9-]{36}\\.txt"))throw new IllegalArgumentException();
  return new File(dir(getContext()),name);
 }
 public String getType(Uri uri){return "text/plain";}
 public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
  if(!"r".equals(mode))throw new FileNotFoundException();
  return ParcelFileDescriptor.open(resolve(uri),ParcelFileDescriptor.MODE_READ_ONLY);
 }
 public Cursor query(Uri uri,String[] fields,String selection,String[] args,String order){
  File f=resolve(uri);
  if(fields==null)fields=new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
  MatrixCursor c=new MatrixCursor(fields); MatrixCursor.RowBuilder row=c.newRow();
  for(String key:fields)row.add(OpenableColumns.SIZE.equals(key)?(Object)f.length():OpenableColumns.DISPLAY_NAME.equals(key)?f.getName():null);
  return c;
 }
 public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
 public int update(Uri u,ContentValues v,String w,String[] a){throw new UnsupportedOperationException();}
 public int delete(Uri u,String w,String[] a){throw new UnsupportedOperationException();}
}
