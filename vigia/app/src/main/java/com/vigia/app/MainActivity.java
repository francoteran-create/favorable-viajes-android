package com.vigia.app;

import android.Manifest;
import android.app.AlertDialog;
import android.net.Uri;
import android.provider.Settings;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.*;

/** Minimal dark dashboard; explicit start and stop keep the foreground service independent of UI. */
public final class MainActivity extends Activity {
 private static final int BG=Color.rgb(12,15,20);
 private static final int FG=Color.rgb(240,243,245);
 private static final int PANEL=Color.rgb(38,47,54);
 private static final int ACCENT=Color.rgb(160,235,105);
 private final Handler ui=new Handler(Looper.getMainLooper());
 private TextView status;
 private Button mode;
 private boolean armed=false;
 private final Runnable updater=new Runnable(){@Override public void run(){
  boolean active=getSharedPreferences("vigia_status",MODE_PRIVATE).getBoolean("running",false);
  String msg=getSharedPreferences("vigia_status",MODE_PRIVATE).getString("message","Desactivado");
  long latest=getSharedPreferences("vigia_status",MODE_PRIVATE).getLong("last_frame_wall",0);
  String frames=active ? latest>0
   ?"\nÚltima imagen analizada: hace "+Math.max(0,(System.currentTimeMillis()-latest)/1000)+" s"
   :"\nEsperando imagen de la cámara" : "";
  status.setText((active?"VIGILANCIA ACTIVA":"DETENIDO")+"\n"+msg+frames);
  ui.postDelayed(this,1200);
 }};
 @Override public void onCreate(Bundle state){
  super.onCreate(state);
  LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
  root.setPadding(28,40,28,24);root.setBackgroundColor(BG);
  TextView title=new TextView(this);title.setText("VIGÍA");title.setTextColor(FG);title.setTextSize(32);root.addView(title);
  TextView subtitle=new TextView(this);subtitle.setText("Monitor de movimiento");subtitle.setTextColor(ACCENT);
  subtitle.setPadding(0,0,0,30);root.addView(subtitle);
  status=new TextView(this);status.setTextColor(FG);status.setTextSize(17);
  status.setPadding(0,0,0,28);root.addView(status);
  mode=new Button(this);mode.setText("DETECCIÓN DE MOVIMIENTOS");
  decorate(mode,false);
  mode.setOnClickListener(v->{
   armed=true;
   mode.setText("✓ DETECCIÓN DE MOVIMIENTOS");
   if(!getSharedPreferences("vigia_status",MODE_PRIVATE).getBoolean("running",false))
    status.setText("Modo preparado. Tocá COMENZAR.");
  });
  root.addView(mode,new LinearLayout.LayoutParams(-1,-2));
  LinearLayout controls=new LinearLayout(this);controls.setOrientation(LinearLayout.HORIZONTAL);
  Button start=new Button(this);start.setText("COMENZAR");decorate(start,true);
  start.setOnClickListener(v->{
   if(!armed){Toast.makeText(this,"Primero elegí Detección de movimientos",Toast.LENGTH_SHORT).show();return;}
   startMonitoring();
  });
  controls.addView(start,new LinearLayout.LayoutParams(0,-2,1));
  Button stop=new Button(this);stop.setText("TERMINAR");decorate(stop,false);
  stop.setOnClickListener(v->{
   Intent command=new Intent(this,MotionCaptureService.class).setAction(MotionCaptureService.STOP);
   startService(command); // cleanly finalizes a pending MP4 in the running service
   armed=false;mode.setText("DETECCIÓN DE MOVIMIENTOS");
   status.setText("Deteniendo vigilancia…");
  });
  controls.addView(stop,new LinearLayout.LayoutParams(0,-2,1));root.addView(controls);
  Button files=new Button(this);files.setText("VER ARCHIVOS");decorate(files,false);
  files.setOnClickListener(v->startActivity(new Intent(this,GalleryActivity.class)));
  root.addView(files,new LinearLayout.LayoutParams(-1,-2));
  Button dim=new Button(this);dim.setText("OSCURIDAD EXTREMA");decorate(dim,false);
  dim.setOnClickListener(v->activateDim());
  root.addView(dim,new LinearLayout.LayoutParams(-1,-2));
  TextView note=new TextView(this);
  note.setText("Fotos cada 5 s · Videos de 5 min · Sin sonido");
  note.setTextColor(Color.rgb(144,153,158));note.setPadding(0,22,0,0);root.addView(note);
  setContentView(root);
 }
 private void activateDim(){
  if(!getSharedPreferences("vigia_status",MODE_PRIVATE).getBoolean("running",false)){
   Toast.makeText(this,"Primero tocá COMENZAR para mantener la pantalla oscura en segundo plano",Toast.LENGTH_LONG).show();return;
  }
  if(!Settings.canDrawOverlays(this)){
   new AlertDialog.Builder(this).setTitle("Permiso de pantalla oscura")
    .setMessage("Para oscurecer también otras aplicaciones, Android necesita autorizar Mostrar sobre otras apps. Después volvé a VIGÍA y tocá el botón.")
    .setNegativeButton("Ahora no",null)
    .setPositiveButton("Autorizar",(d,w)->startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
       Uri.parse("package:"+getPackageName())))).show();
   return;
  }
  if(!DimAccessibilityService.isEnabled(this)){
   new AlertDialog.Builder(this).setTitle("Activar salida con Volumen +")
    .setMessage("Activá el servicio de accesibilidad VIGÍA: restaurar pantalla. Se usa únicamente para reconocer tres pulsaciones de Volumen + cuando está encendida Oscuridad Extrema. También podés salir manteniendo presionada la pantalla 3 segundos.")
    .setNegativeButton("Cancelar",null)
    .setPositiveButton("Configurar",(d,w)->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))).show();
   return;
  }
  Toast.makeText(this,"Volumen + tres veces para restaurar. Alternativa: mantener la pantalla 3 s.",Toast.LENGTH_LONG).show();
  startService(new Intent(this,MotionCaptureService.class).setAction(MotionCaptureService.DIM_ON));
 }
 private void decorate(Button b,boolean green){
  b.setTextColor(green?Color.BLACK:FG);
  b.setBackgroundTintList(ColorStateList.valueOf(green?ACCENT:PANEL));
 }
 private void startMonitoring(){
  if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){
   requestPermissions(new String[]{Manifest.permission.CAMERA},22);return;
  }
  startForegroundService(new Intent(this,MotionCaptureService.class).setAction(MotionCaptureService.START));
 }
 @Override public void onRequestPermissionsResult(int req,String[] perm,int[] results){
  super.onRequestPermissionsResult(req,perm,results);
  if(req==22&&results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED&&armed)startMonitoring();
 }
 @Override protected void onResume(){
  super.onResume();ui.removeCallbacks(updater);ui.post(updater);
 }
 @Override protected void onPause(){ui.removeCallbacks(updater);super.onPause();}
}
