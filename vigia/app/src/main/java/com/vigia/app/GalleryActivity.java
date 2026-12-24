package com.vigia.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.content.Intent;
import android.net.Uri;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.LruCache;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;

import java.io.File;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Dark private gallery: list/thumbnail view, multi-select, recoverable trash. */
@SuppressWarnings("deprecation")
public final class GalleryActivity extends Activity {
 private static final int PICK_PHOTO_FOLDER=421;
 private static final int BG=Color.rgb(12,15,20),FG=Color.rgb(238,244,244);
 private static final int PANEL=Color.rgb(35,44,51),ACCENT=Color.rgb(160,235,105);
 private LinearLayout root;
 private ListView fileList;
 private GridView grid;
 private VideoView player;
 private ImageView image;
 private TextView info;
 private Button folder,viewMode,selectAll,action,erase;
 private Switch publish;
 private TextView photoFolderInfo;
 private File preview;
 private boolean inTrash=false,asGrid=false,selectMode=false;
 private final ArrayList<File> files=new ArrayList<>();
 private final LinkedHashSet<String> chosen=new LinkedHashSet<>();
 private final ExecutorService thumbnailWorker=Executors.newSingleThreadExecutor();
 private final LruCache<String,Bitmap> cache=new LruCache<String,Bitmap>(6144){
  @Override protected int sizeOf(String k,Bitmap b){return Math.max(1,b.getByteCount()/1024);}
 };
 private BaseAdapter adapter;

 @Override public void onCreate(Bundle state){
  super.onCreate(state);
  root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(BG);root.setPadding(18,16,18,12);
  TextView title=new TextView(this);title.setText("VIGÍA · Archivos");title.setTextSize(23);title.setTextColor(FG);root.addView(title);
  info=new TextView(this);info.setTextColor(FG);info.setPadding(0,10,0,6);root.addView(info);
  player=new VideoView(this);root.addView(player,new LinearLayout.LayoutParams(-1,0,2));player.setVisibility(View.GONE);
  MediaController controller=new MediaController(this);player.setMediaController(controller);controller.setAnchorView(player);
  player.setOnErrorListener((mp,what,extra)->{info.setText("No se pudo reproducir el video.");return true;});
  image=new ImageView(this);image.setScaleType(ImageView.ScaleType.FIT_CENTER);
  root.addView(image,new LinearLayout.LayoutParams(-1,0,2));image.setVisibility(View.GONE);

  LinearLayout row1=new LinearLayout(this);row1.setOrientation(LinearLayout.HORIZONTAL);
  folder=new Button(this);folder.setText("PAPELERA");paint(folder);
  folder.setOnClickListener(v->{inTrash=!inTrash;refresh();});
  row1.addView(folder,new LinearLayout.LayoutParams(0,-2,1));
  viewMode=new Button(this);viewMode.setText("MINIATURAS");paint(viewMode);
  viewMode.setOnClickListener(v->{asGrid=!asGrid;applyViewMode();});
  row1.addView(viewMode,new LinearLayout.LayoutParams(0,-2,1));root.addView(row1);

  LinearLayout row2=new LinearLayout(this);row2.setOrientation(LinearLayout.HORIZONTAL);
  selectAll=new Button(this);selectAll.setText("SELECCIONAR TODO");paint(selectAll);
  selectAll.setOnClickListener(v->{
   if(chosen.size()==files.size()&&!files.isEmpty())chosen.clear();
   else{chosen.clear();for(File f:files)chosen.add(f.getAbsolutePath());}
   selectMode=!chosen.isEmpty();updateActions();adapter.notifyDataSetChanged();
  });
  row2.addView(selectAll,new LinearLayout.LayoutParams(0,-2,1));
  action=new Button(this);paint(action);action.setOnClickListener(v->actSelected());
  row2.addView(action,new LinearLayout.LayoutParams(0,-2,1));root.addView(row2);

  erase=new Button(this);erase.setText("BORRAR DEFINITIVAMENTE");paint(erase);
  erase.setOnClickListener(v->deleteSelected());root.addView(erase);

  publish=new Switch(this);publish.setText("Mostrar en Galería del teléfono");publish.setTextColor(FG);
  publish.setChecked(MediaVisibility.isEnabled(this));
  publish.setOnCheckedChangeListener((v,on)->{
   MediaVisibility.setEnabled(this,on);
   Toast.makeText(this,on?"Publicando copias en Galería; puede ocupar más espacio":
    "Quitando las copias de la Galería del teléfono",Toast.LENGTH_LONG).show();
  });
  root.addView(publish);
  photoFolderInfo=new TextView(this);
  photoFolderInfo.setTextColor(FG);photoFolderInfo.setTextSize(12);
  photoFolderInfo.setPadding(0,8,0,5);root.addView(photoFolderInfo);
  LinearLayout folderTools=new LinearLayout(this);
  folderTools.setOrientation(LinearLayout.HORIZONTAL);
  Button choosePhotos=new Button(this);choosePhotos.setText("ELEGIR CARPETA DE FOTOS");paint(choosePhotos);
  choosePhotos.setOnClickListener(v->choosePhotoFolder());
  folderTools.addView(choosePhotos,new LinearLayout.LayoutParams(0,-2,2));
  Button internal=new Button(this);internal.setText("SOLO INTERNA");paint(internal);
  internal.setOnClickListener(v->{
   if(PhotoFolderExport.selected(this)==null)return;
   new AlertDialog.Builder(this).setTitle("Guardar solo en VIGÍA")
    .setMessage("¿Dejar de copiar las fotos nuevas a la carpeta elegida? Las copias que ya existen allí no se borrarán.")
    .setNegativeButton("Cancelar",null)
    .setPositiveButton("Confirmar",(dialog,which)->{
     PhotoFolderExport.disable(this);refreshPhotoFolder();
    }).show();
  });
  folderTools.addView(internal,new LinearLayout.LayoutParams(0,-2,1));
  root.addView(folderTools);

  adapter=new BaseAdapter(){
   @Override public int getCount(){return files.size();}
   @Override public Object getItem(int i){return files.get(i);}
   @Override public long getItemId(int i){return i;}
   @Override public View getView(int i,View reused,ViewGroup parent){return tile(files.get(i));}
  };
  fileList=new ListView(this);fileList.setBackgroundColor(BG);
  fileList.setOnItemClickListener((p,v,pos,id)->tap(files.get(pos)));
  fileList.setOnItemLongClickListener((p,v,pos,id)->{select(files.get(pos));return true;});
  root.addView(fileList,new LinearLayout.LayoutParams(-1,0,5));
  grid=new GridView(this);grid.setNumColumns(3);grid.setHorizontalSpacing(8);grid.setVerticalSpacing(8);
  grid.setBackgroundColor(BG);grid.setOnItemClickListener((p,v,pos,id)->tap(files.get(pos)));
  grid.setOnItemLongClickListener((p,v,pos,id)->{select(files.get(pos));return true;});
  root.addView(grid,new LinearLayout.LayoutParams(-1,0,5));
  fileList.setAdapter(adapter);grid.setAdapter(adapter);
  setContentView(root);refresh();
 }
 private void choosePhotoFolder(){
  Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
  picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|
   Intent.FLAG_GRANT_WRITE_URI_PERMISSION|
   Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
  try{startActivityForResult(picker,PICK_PHOTO_FOLDER);}
  catch(RuntimeException ex){
   Toast.makeText(this,"No se pudo abrir el selector de carpetas",Toast.LENGTH_LONG).show();
  }
 }
 @Override protected void onActivityResult(int request,int result,Intent data){
  super.onActivityResult(request,result,data);
  if(request!=PICK_PHOTO_FOLDER||result!=RESULT_OK||data==null||data.getData()==null)return;
  Uri uri=data.getData();
  if(PhotoFolderExport.select(this,uri,data.getFlags())){
   Toast.makeText(this,"Las próximas fotos se copiarán también a la carpeta seleccionada",Toast.LENGTH_LONG).show();
  }else{
   Toast.makeText(this,"No se pudo autorizar la carpeta para escribir fotos",Toast.LENGTH_LONG).show();
  }
  refreshPhotoFolder();
 }
 private void refreshPhotoFolder(){
  if(photoFolderInfo==null)return;
  if(PhotoFolderExport.selected(this)==null)
   photoFolderInfo.setText("Fotos: almacenamiento privado de VIGÍA. Podés elegir una segunda carpeta.");
  else photoFolderInfo.setText("Carpeta elegida: "+PhotoFolderExport.label(this)+
   "\nSe copian allí las fotos nuevas y se conserva el original interno. Las copias pueden aparecer en Galería aunque desactives «Mostrar en Galería»."+
   "\n"+PhotoFolderExport.lastStatus(this));
 }
 private void paint(Button b){b.setTextColor(FG);b.setBackgroundTintList(ColorStateList.valueOf(PANEL));}
 private int dp(int dp){return (int)(getResources().getDisplayMetrics().density*dp+.5f);}
 private View tile(File f){
  LinearLayout card=new LinearLayout(this);card.setOrientation(asGrid?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
  card.setPadding(dp(6),dp(5),dp(6),dp(5));
  card.setBackgroundColor(chosen.contains(f.getAbsolutePath())?Color.rgb(57,80,43):PANEL);
  if(asGrid){
   ImageView thumb=new ImageView(this);thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
   thumb.setBackgroundColor(Color.rgb(23,30,36));
   card.addView(thumb,new LinearLayout.LayoutParams(-1,dp(110)));
   thumbnail(thumb,f);
  }
  TextView text=new TextView(this);text.setTextColor(FG);text.setTextSize(asGrid?11:14);
  String kind=kind(f);
  String displayName=asGrid?kind+"\n"+DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(new Date(f.lastModified())):
   (chosen.contains(f.getAbsolutePath())?"✓ ":"")+kind+" · "+DateFormat.getDateTimeInstance().format(new Date(f.lastModified()))+"\n"+f.getName();
  text.setText(displayName);text.setMaxLines(asGrid?2:3);
  text.setPadding(dp(6),dp(8),dp(6),dp(8));
  card.addView(text,new LinearLayout.LayoutParams(-1,-2));
  return card;
 }
 private String kind(File f){
  String n=f.getName().toLowerCase(Locale.ROOT);
  return n.endsWith(".jpg")||n.endsWith(".jpeg")?"FOTO":n.endsWith(".partial")?"PARCIAL":"VIDEO";
 }
 private void thumbnail(ImageView view,File f){
  final String key=f.getAbsolutePath()+"|"+f.lastModified();
  view.setTag(key);
  Bitmap cached=cache.get(key);
  if(cached!=null){view.setImageBitmap(cached);return;}
  view.setImageResource("VIDEO".equals(kind(f))?android.R.drawable.ic_media_play:android.R.drawable.ic_menu_gallery);
  thumbnailWorker.execute(()->{
   Bitmap bitmap=null;
   try{
    if("FOTO".equals(kind(f))){
     BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;
     BitmapFactory.decodeFile(f.getAbsolutePath(),options);
     options.inSampleSize=1;
     while(options.outWidth/options.inSampleSize>280||options.outHeight/options.inSampleSize>280)options.inSampleSize*=2;
     options.inJustDecodeBounds=false;bitmap=BitmapFactory.decodeFile(f.getAbsolutePath(),options);
    }else if("VIDEO".equals(kind(f))){
     bitmap=android.media.ThumbnailUtils.createVideoThumbnail(f.getAbsolutePath(),MediaStore.Video.Thumbnails.MINI_KIND);
    }
   }catch(Exception ignored){}
   if(bitmap!=null){
    cache.put(key,bitmap);
    Bitmap result=bitmap;
    runOnUiThread(()->{if(key.equals(view.getTag()))view.setImageBitmap(result);});
   }
  });
 }
 private void tap(File f){
  if(selectMode){select(f);return;}
  clearPreview();preview=f;
  info.setText(f.getName()+" · "+f.length()/1024+" KB");
  if("PARCIAL".equals(kind(f)))info.append("\nArchivo incompleto: puede no ser reproducible.");
  else if("VIDEO".equals(kind(f))){
   player.setVisibility(View.VISIBLE);player.setVideoPath(f.getAbsolutePath());player.setOnPreparedListener(mp->player.start());
  }else{
   BitmapFactory.Options b=new BitmapFactory.Options();b.inJustDecodeBounds=true;
   BitmapFactory.decodeFile(f.getAbsolutePath(),b);
   BitmapFactory.Options o=new BitmapFactory.Options();o.inSampleSize=1;
   while(b.outWidth/o.inSampleSize>1600||b.outHeight/o.inSampleSize>1600)o.inSampleSize*=2;
   Bitmap bmp=BitmapFactory.decodeFile(f.getAbsolutePath(),o);
   if(bmp!=null){image.setImageBitmap(bmp);image.setVisibility(View.VISIBLE);}
  }
  updateActions();
 }
 private void select(File f){
  clearPreview();selectMode=true;
  String k=f.getAbsolutePath();
  if(!chosen.add(k))chosen.remove(k);
  if(chosen.isEmpty())selectMode=false;
  updateActions();adapter.notifyDataSetChanged();
 }
 private void clearPreview(){
  preview=null;player.stopPlayback();player.setVisibility(View.GONE);image.setImageDrawable(null);image.setVisibility(View.GONE);
 }
 private ArrayList<File> selectedFiles(){
  ArrayList<File> result=new ArrayList<>();
  for(File f:files)if(chosen.contains(f.getAbsolutePath()) || (chosen.isEmpty()&&f.equals(preview)))result.add(f);
  return result;
 }
 private void updateActions(){
  int n=selectedFiles().size();
  info.setText((inTrash?"Papelera":"Fotos y videos")+" · "+files.size()+" archivos"+(n>0?" · "+n+" seleccionados":""));
  folder.setText(inTrash?"VOLVER A ARCHIVOS":"PAPELERA");
  viewMode.setText(asGrid?"VISTA LISTA":"MINIATURAS");
  selectAll.setText(!files.isEmpty()&&chosen.size()==files.size()?"QUITAR SELECCIÓN":"SELECCIONAR TODO");
  action.setText(inTrash?"RESTAURAR":"A PAPELERA");
  erase.setVisibility(inTrash?View.VISIBLE:View.GONE);
 }
 private void applyViewMode(){
  grid.setVisibility(asGrid?View.VISIBLE:View.GONE);
  fileList.setVisibility(asGrid?View.GONE:View.VISIBLE);
  updateActions();adapter.notifyDataSetChanged();
 }
 private void addFiles(File dir){
  File[] all=dir.listFiles();if(all==null)return;
  for(File f:all){
   String n=f.getName().toLowerCase(Locale.ROOT);
   if(f.isFile()&&(n.endsWith(".mp4")||n.endsWith(".jpg")||n.endsWith(".jpeg")||n.endsWith(".partial")))files.add(f);
  }
 }
 private void refresh(){
  clearPreview();files.clear();chosen.clear();selectMode=false;
  try{
   if(inTrash)addFiles(MediaStorage.trash(this));
   else{addFiles(MediaStorage.photos(this));addFiles(MediaStorage.videos(this));}
  }catch(Exception ex){info.setText("No se pudo leer la galería");return;}
  files.sort(Comparator.comparingLong(File::lastModified).reversed());
  applyViewMode();
 }
 private void actSelected(){
  ArrayList<File> targets=selectedFiles();
  if(targets.isEmpty()){Toast.makeText(this,"Seleccioná uno o varios archivos",Toast.LENGTH_SHORT).show();return;}
  if(!inTrash&&getSharedPreferences("vigia_status",MODE_PRIVATE).getBoolean("running",false)){
   for(File f:targets)if(f.getName().endsWith(".partial")){
    info.setText("Detené primero la grabación para mover archivos parciales.");return;
   }
  }
  new AlertDialog.Builder(this).setTitle(inTrash?"Restaurar archivos":"Enviar a papelera")
   .setMessage("¿Procesar "+targets.size()+" archivos?")
   .setNegativeButton("Cancelar",null).setPositiveButton("Continuar",(d,w)->{
    int done=0;
    for(File f:targets){
     if(inTrash){
      if(MediaStorage.restore(this,f)){done++;MediaVisibility.publishIfEnabled(this,restoredFile(f));}
     }else if(MediaStorage.toTrash(this,f)){
      done++;MediaVisibility.unpublish(this,f);
     }
    }
    refresh();Toast.makeText(this,done+" archivos procesados",Toast.LENGTH_SHORT).show();
   }).show();
 }
 private File restoredFile(File f){
  String n=f.getName();if(n.startsWith("V__"))return new File(MediaStorage.videos(this),n.substring(3));
  return new File(MediaStorage.photos(this),n.substring(3));
 }
 private void deleteSelected(){
  ArrayList<File> targets=selectedFiles();
  if(!inTrash||targets.isEmpty()){Toast.makeText(this,"Seleccioná archivos en la papelera",Toast.LENGTH_SHORT).show();return;}
  new AlertDialog.Builder(this).setTitle("Borrado definitivo")
   .setMessage("¿Eliminar para siempre "+targets.size()+" archivos? No se pueden recuperar.")
   .setNegativeButton("Cancelar",null).setPositiveButton("Borrar",(d,w)->{
    int done=0;for(File f:targets)if(MediaStorage.permanentlyDelete(this,f))done++;
    refresh();Toast.makeText(this,done+" archivos eliminados",Toast.LENGTH_SHORT).show();
   }).show();
 }
 @Override protected void onResume(){super.onResume();refreshPhotoFolder();if(adapter!=null)refresh();}
 @Override protected void onPause(){if(player!=null)player.pause();super.onPause();}
 @Override protected void onDestroy(){clearPreview();thumbnailWorker.shutdownNow();super.onDestroy();}
}
