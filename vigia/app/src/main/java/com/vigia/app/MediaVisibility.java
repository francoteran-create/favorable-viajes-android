package com.vigia.app;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileInputStream;
import java.io.OutputStream;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Publish user-approved copies in MediaStore. Originals stay in app-private
 * folders; deleting published copies on disable does not touch originals.
 * Only media created by VIGIA is managed, no broad storage permission needed.
 */
public final class MediaVisibility {
 private static final String PREF="vigia_media_visibility";
 private static final String KEY="enabled";
 private static final String URI_PREFIX="published_";
 private static final ExecutorService worker=Executors.newSingleThreadExecutor();
 private MediaVisibility(){}

 public static boolean isEnabled(Context c){
  return c.getSharedPreferences(PREF,Context.MODE_PRIVATE).getBoolean(KEY,false);
 }
 public static void setEnabled(Context context,boolean enabled){
  Context c=context.getApplicationContext();
  c.getSharedPreferences(PREF,Context.MODE_PRIVATE).edit().putBoolean(KEY,enabled).apply();
  worker.execute(()->{
   if(!isEnabled(c)){unpublishAll(c);return;}
   for(File f:list(MediaStorage.photos(c)))publish(c,f);
   for(File f:list(MediaStorage.videos(c)))publish(c,f);
  });
 }
 public static void publishIfEnabled(Context context,File file){
  Context c=context.getApplicationContext();
  worker.execute(()->{if(isEnabled(c))publish(c,file);});
 }
 public static void unpublish(Context context,File file){
  Context c=context.getApplicationContext();
  String k=key(file);
  worker.execute(()->unpublishKey(c,k));
 }
 private static File[] list(File dir){
  File[] all=dir.listFiles();
  return all==null?new File[0]:all;
 }
 private static String key(File f){
  return URI_PREFIX+f.getName();
 }
 private static void publish(Context c,File f){
  if(!isEnabled(c)||f==null||!f.isFile())return;
  String name=f.getName(),lower=name.toLowerCase(java.util.Locale.ROOT);
  boolean photo=lower.endsWith(".jpg")||lower.endsWith(".jpeg");
  boolean video=lower.endsWith(".mp4");
  if(!photo&&!video)return; // never publish incomplete recordings
  String k=key(f);
  SharedPreferences pref=c.getSharedPreferences(PREF,Context.MODE_PRIVATE);
  String prior=pref.getString(k,null);
  if(prior!=null)return;
  ContentResolver resolver=c.getContentResolver();
  ContentValues values=new ContentValues();
  values.put(MediaStore.MediaColumns.DISPLAY_NAME,name);
  values.put(MediaStore.MediaColumns.MIME_TYPE,photo?"image/jpeg":"video/mp4");
  values.put(MediaStore.MediaColumns.RELATIVE_PATH,(photo?"Pictures/":"Movies/")+"VIGIA");
  values.put(MediaStore.MediaColumns.IS_PENDING,1);
  Uri dest=null;
  try{
   Uri collection=photo?MediaStore.Images.Media.EXTERNAL_CONTENT_URI:MediaStore.Video.Media.EXTERNAL_CONTENT_URI;
   dest=resolver.insert(collection,values);
   if(dest==null)return;
   try(FileInputStream in=new FileInputStream(f);OutputStream out=resolver.openOutputStream(dest)){
    if(out==null)throw new IllegalStateException("No stream");
    byte[] buffer=new byte[65536];int n;
    while((n=in.read(buffer))!=-1)out.write(buffer,0,n);
   }
   ContentValues completed=new ContentValues();completed.put(MediaStore.MediaColumns.IS_PENDING,0);
   resolver.update(dest,completed,null,null);
   pref.edit().putString(k,dest.toString()).commit();
   if(!isEnabled(c))unpublishKey(c,k);
  }catch(Exception ex){
   if(dest!=null)try{resolver.delete(dest,null,null);}catch(Exception ignored){}
  }
 }
 private static void unpublishKey(Context c,String k){
  SharedPreferences pref=c.getSharedPreferences(PREF,Context.MODE_PRIVATE);
  String uri=pref.getString(k,null);
  if(uri==null)return;
  try{
   c.getContentResolver().delete(Uri.parse(uri),null,null);
   pref.edit().remove(k).commit();
  }catch(Exception ignored){/* Keep the id to retry rather than forgetting an exposed copy. */}
 }
 private static void unpublishAll(Context c){
  Map<String,?> keys=c.getSharedPreferences(PREF,Context.MODE_PRIVATE).getAll();
  for(String key:keys.keySet())if(key.startsWith(URI_PREFIX))unpublishKey(c,key);
 }
}
