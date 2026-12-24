package com.vigia.app;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileInputStream;
import java.io.OutputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * User-selected destination for copies of newly captured photos.
 * Originals remain private to VIGIA, keeping the in-app gallery/trash reliable.
 * Uses Android Storage Access Framework; never needs broad storage access.
 */
public final class PhotoFolderExport {
 private static final String PREF="vigia_photo_folder";
 private static final String KEY_URI="tree_uri";
 private static final String KEY_LABEL="tree_label";
 private static final String KEY_STATUS="last_status";
 private static final ExecutorService queue=Executors.newSingleThreadExecutor();
 private PhotoFolderExport(){}

 public static Uri selected(Context context) {
  String saved=context.getSharedPreferences(PREF,Context.MODE_PRIVATE).getString(KEY_URI,null);
  return saved==null?null:Uri.parse(saved);
 }
 public static String label(Context context){
  return context.getSharedPreferences(PREF,Context.MODE_PRIVATE).getString(KEY_LABEL,"Carpeta interna de VIGÍA");
 }
 public static String lastStatus(Context context){
  return context.getSharedPreferences(PREF,Context.MODE_PRIVATE).getString(KEY_STATUS,"");
 }
 public static boolean select(Context context,Uri folder,int grantFlags){
  if(folder==null)return false;
  ContentResolver resolver=context.getContentResolver();
  int rights=Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
  if((grantFlags & rights)!=rights)return false;
  try{
   resolver.takePersistableUriPermission(folder,rights);
   String title=readName(context,folder);
   context.getSharedPreferences(PREF,Context.MODE_PRIVATE).edit()
    .putString(KEY_URI,folder.toString())
    .putString(KEY_LABEL,title)
    .putString(KEY_STATUS,"Lista para copiar nuevas fotos a esta carpeta")
    .apply();
   return true;
  }catch(RuntimeException ex){return false;}
 }
 public static void disable(Context context){
  SharedPreferences p=context.getSharedPreferences(PREF,Context.MODE_PRIVATE);
  String old=p.getString(KEY_URI,null);
  p.edit().remove(KEY_URI).putString(KEY_LABEL,"Carpeta interna de VIGÍA")
   .putString(KEY_STATUS,"Las fotos nuevas se guardan solo en VIGÍA").apply();
  if(old!=null){
   try{context.getContentResolver().releasePersistableUriPermission(
     Uri.parse(old),Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
   }catch(Exception ignored){}
  }
 }
 private static String readName(Context c,Uri tree){
  try{
   Uri doc=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
   try(Cursor cursor=c.getContentResolver().query(doc,new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME},null,null,null)){
    if(cursor!=null&&cursor.moveToFirst()&&!cursor.isNull(0))return cursor.getString(0);
   }
  }catch(Exception ignored){}
  return "Carpeta seleccionada";
 }
 public static void copyIfSelected(Context context,File photo){
  Context c=context.getApplicationContext();
  if(photo==null||!photo.isFile()||!photo.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".jpg"))return;
  Uri target=selected(c);
  if(target==null)return;
  // SAF operations can be slow (SD/cloud); never block camera frame processing.
  queue.execute(()->copy(c,photo,target));
 }
 private static void copy(Context c,File photo,Uri tree){
  if(!photo.isFile())return;
  // A folder change while a copy is queued should not export to a stale location.
  if(!tree.equals(selected(c)))return;
  ContentResolver resolver=c.getContentResolver();Uri destination=null;
  try{
   Uri folder=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
   destination=DocumentsContract.createDocument(resolver,folder,"image/jpeg",photo.getName());
   if(destination==null)throw new IllegalStateException("No se puede crear imagen en esa carpeta");
   try(FileInputStream in=new FileInputStream(photo);OutputStream out=resolver.openOutputStream(destination,"w")){
    if(out==null)throw new IllegalStateException("Sin permiso para escribir");
    byte[] b=new byte[32768];int len;
    while((len=in.read(b))!=-1)out.write(b,0,len);
    out.flush();
   }
   setStatus(c,"Última foto copiada: "+photo.getName());
  }catch(Exception ex){
   if(destination!=null)try{DocumentsContract.deleteDocument(resolver,destination);}catch(Exception ignored){}
   setStatus(c,"No se pudo copiar a la carpeta elegida. El original sigue en VIGÍA.");
  }
 }
 private static void setStatus(Context c,String status){
  c.getSharedPreferences(PREF,Context.MODE_PRIVATE).edit().putString(KEY_STATUS,status).apply();
 }
}
