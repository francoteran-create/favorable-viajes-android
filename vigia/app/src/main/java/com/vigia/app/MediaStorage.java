package com.vigia.app;

import android.content.Context;
import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Local app-specific storage, not media-scanned. Keeps recoverable trash separately. */
public final class MediaStorage {
 private MediaStorage(){}
 private static File root(Context c){
  File dir=c.getExternalFilesDir(null);
  if(dir==null)throw new IllegalStateException("Almacenamiento no disponible");
  return ensure(dir);
 }
 public static File videos(Context c){return ensure(new File(root(c),"Videos"));}
 public static File photos(Context c){return ensure(new File(root(c),"Fotos"));}
 public static File trash(Context c){return ensure(new File(root(c),"Papelera"));}
 private static File ensure(File dir){
  if(!dir.isDirectory()&&!dir.mkdirs())throw new IllegalStateException("No se pudo crear "+dir);
  File nomedia=new File(dir,".nomedia");
  if(!nomedia.exists())try{if(!nomedia.createNewFile()&&!nomedia.isFile())throw new IOException("nomedia");}
  catch(IOException ex){throw new IllegalStateException(ex);}
  return dir;
 }
 public static File nextVideo(Context c){return new File(videos(c),filename("VID_",".mp4"));}
 public static File nextPhoto(Context c){return new File(photos(c),filename("IMG_",".jpg"));}
 private static String filename(String prefix,String ext){
  return prefix+new SimpleDateFormat("yyyyMMdd_HHmmss_SSS",Locale.US).format(new Date())+ext;
 }
 private static boolean in(File file,File folder){
  if(file==null||!file.isFile())return false;
  try{return file.getCanonicalFile().getParentFile().equals(folder.getCanonicalFile());}
  catch(IOException ex){return false;}
 }
 public static boolean toTrash(Context c,File file){
  final String prefix;
  if(in(file,videos(c)))prefix="V__";
  else if(in(file,photos(c)))prefix="P__";
  else return false;
  File dest=new File(trash(c),prefix+file.getName());
  return !dest.exists()&&file.renameTo(dest);
 }
 public static boolean restore(Context c,File file){
  if(!in(file,trash(c)))return false;
  String n=file.getName();
  File destDir;
  if(n.startsWith("V__"))destDir=videos(c);
  else if(n.startsWith("P__"))destDir=photos(c);
  else return false;
  String originalName=n.substring(3);
  File destination=new File(destDir,originalName);
  return !destination.exists()&&file.renameTo(destination);
 }
 public static boolean permanentlyDelete(Context c,File file){
  return in(file,trash(c))&&file.delete();
 }
}
