package com.vigia.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import java.io.File;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.Locale;

/** Single in-app media library (videos + photos) and recoverable trash. */
public final class GalleryActivity extends Activity {
 private static final int BG=Color.rgb(12,15,20),FG=Color.rgb(238,244,244),BUTTON_BG=Color.rgb(35,44,51);
 private LinearLayout root;
 private ListView list;
 private VideoView player;
 private ImageView image;
 private TextView info;
 private Button folder,action,erase;
 private File selected;
 private boolean inTrash=false;
 private final ArrayList<File> shown=new ArrayList<>();
 private final ArrayList<String> labels=new ArrayList<>();

 @Override public void onCreate(Bundle state){
  super.onCreate(state);
  root=new LinearLayout(this);
  root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(BG);root.setPadding(20,20,20,16);
  TextView title=new TextView(this);title.setText("VIGÍA · Archivos");title.setTextSize(24);title.setTextColor(FG);root.addView(title);
  info=new TextView(this);info.setTextColor(FG);info.setPadding(0,12,0,10);root.addView(info);
  player=new VideoView(this);root.addView(player,new LinearLayout.LayoutParams(-1,0,2));player.setVisibility(View.GONE);
  MediaController controls=new MediaController(this);player.setMediaController(controls);controls.setAnchorView(player);
  player.setOnErrorListener((mp,what,extra)->{info.setText("No se pudo reproducir el video seleccionado.");return true;});
  image=new ImageView(this);image.setScaleType(ImageView.ScaleType.FIT_CENTER);
  root.addView(image,new LinearLayout.LayoutParams(-1,0,2));image.setVisibility(View.GONE);
  folder=new Button(this);folder.setOnClickListener(v->{inTrash=!inTrash;refresh();});decorate(folder);root.addView(folder);
  action=new Button(this);action.setOnClickListener(v->actionSelected());decorate(action);root.addView(action);
  erase=new Button(this);erase.setText("BORRAR DEFINITIVAMENTE");erase.setOnClickListener(v->permanentlyDelete());decorate(erase);root.addView(erase);
  list=new ListView(this);list.setBackgroundColor(BG);list.setCacheColorHint(BG);
  list.setOnItemClickListener((parent,view,position,id)->{if(position<shown.size())show(shown.get(position));});
  root.addView(list,new LinearLayout.LayoutParams(-1,0,5));
  setContentView(root);refresh();
 }
 private void decorate(Button b){b.setTextColor(FG);b.setBackgroundTintList(ColorStateList.valueOf(BUTTON_BG));}
 private void addFiles(File folder){
  File[] files=folder.listFiles();
  if(files==null)return;
  for(File f:files){
   String n=f.getName().toLowerCase(Locale.ROOT);
   if(f.isFile()&&(n.endsWith(".mp4")||n.endsWith(".jpg")||n.endsWith(".jpeg")||n.endsWith(".partial")))shown.add(f);
  }
 }
 private void refresh(){
  clearSelection();
  shown.clear();labels.clear();
  try{
   if(inTrash)addFiles(MediaStorage.trash(this));
   else{addFiles(MediaStorage.videos(this));addFiles(MediaStorage.photos(this));}
  }catch(RuntimeException ex){info.setText("Error al abrir archivos.");return;}
  shown.sort(Comparator.comparingLong(File::lastModified).reversed());
  for(File file:shown){
   String n=file.getName().toLowerCase(Locale.ROOT);
   String kind=n.endsWith(".jpg")||n.endsWith(".jpeg")?"FOTO":n.endsWith(".partial")?"PARCIAL":"VIDEO";
   labels.add(kind+" · "+DateFormat.getDateTimeInstance().format(new Date(file.lastModified()))+"\n"+file.getName());
  }
  ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_list_item_1,labels);
  list.setAdapter(adapter);
  info.setText((inTrash?"Papelera":"Fotos y videos")+" · "+shown.size()+" archivos");
  folder.setText(inTrash?"VOLVER A ARCHIVOS":"PAPELERA DE RECICLAJE");
  action.setText(inTrash?"RESTAURAR ARCHIVO":"ENVIAR A PAPELERA");
  action.setVisibility(View.VISIBLE);
  erase.setVisibility(inTrash?View.VISIBLE:View.GONE);
 }
 private void clearSelection(){
  selected=null;
  if(player!=null){player.stopPlayback();player.setVisibility(View.GONE);}
  if(image!=null){image.setImageDrawable(null);image.setVisibility(View.GONE);}
 }
 private void show(File file){
  clearSelection();selected=file;
  info.setText(file.getName()+" · "+(file.length()/1024)+" KB");
  if(file.getName().toLowerCase(Locale.ROOT).endsWith(".partial")){
   info.append("\nArchivo parcial, su reproducción no está garantizada.");
   return;
  }
  if(file.getName().toLowerCase(Locale.ROOT).endsWith(".mp4")){
   player.setVisibility(View.VISIBLE);player.setVideoPath(file.getAbsolutePath());
   player.setOnPreparedListener(mp->player.start());return;
  }
  BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
  BitmapFactory.decodeFile(file.getAbsolutePath(),bounds);
  BitmapFactory.Options sample=new BitmapFactory.Options();sample.inSampleSize=1;
  while(bounds.outWidth/sample.inSampleSize>1500||bounds.outHeight/sample.inSampleSize>1500)sample.inSampleSize*=2;
  android.graphics.Bitmap bmp=BitmapFactory.decodeFile(file.getAbsolutePath(),sample);
  if(bmp!=null){image.setImageBitmap(bmp);image.setVisibility(View.VISIBLE);}
  else info.setText("No se pudo abrir la imagen.");
 }
 private void actionSelected(){
  final File f=selected;if(f==null){Toast.makeText(this,"Seleccioná un archivo",Toast.LENGTH_SHORT).show();return;}
  if(!inTrash&&f.getName().endsWith(".partial")&&
     getSharedPreferences("vigia_status",MODE_PRIVATE).getBoolean("running",false)){
   info.setText("Detené la vigilancia antes de mover un video que podría estar grabándose.");return;
  }
  if(inTrash){
   boolean ok=MediaStorage.restore(this,f);refresh();
   if(!ok)info.setText("No se pudo restaurar el archivo.");return;
  }
  new AlertDialog.Builder(this).setTitle("Mover a papelera")
   .setMessage("¿Enviar "+f.getName()+" a la papelera? Podés restaurarlo después.")
   .setNegativeButton("Cancelar",null)
   .setPositiveButton("Mover",(d,w)->{
    boolean ok=MediaStorage.toTrash(this,f);refresh();
    if(!ok)info.setText("No se pudo mover a papelera.");
   }).show();
 }
 private void permanentlyDelete(){
  final File f=selected;if(!inTrash||f==null){Toast.makeText(this,"Seleccioná un archivo de la papelera",Toast.LENGTH_SHORT).show();return;}
  new AlertDialog.Builder(this).setTitle("Borrar definitivamente")
   .setMessage("¿Borrar para siempre "+f.getName()+"? No se podrá recuperar desde VIGÍA.")
   .setNegativeButton("Cancelar",null)
   .setPositiveButton("Borrar",(d,w)->{
    boolean ok=MediaStorage.permanentlyDelete(this,f);refresh();
    if(!ok)info.setText("No se pudo borrar el archivo.");
   }).show();
 }
 @Override protected void onResume(){super.onResume();if(list!=null)refresh();}
 @Override protected void onPause(){if(player!=null)player.pause();super.onPause();}
 @Override protected void onDestroy(){clearSelection();super.onDestroy();}
}
