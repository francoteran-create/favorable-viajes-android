package com.vigia.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.*;

/** Visible controls for a user-started monitoring foreground service. */
public class MainActivity extends Activity {
 private final Handler ui=new Handler(Looper.getMainLooper());
 private TextView status;
 private final Runnable updater=new Runnable(){@Override public void run(){
  boolean on=getSharedPreferences("vigia_status",MODE_PRIVATE).getBoolean("running",false);
  String msg=getSharedPreferences("vigia_status",MODE_PRIVATE).getString("message","Sin iniciar");
  long latest=getSharedPreferences("vigia_status",MODE_PRIVATE).getLong("last_frame_wall",0);
  String cameraDiagnostic="";
  if(on&&msg.startsWith("Vigilando")){
   cameraDiagnostic=latest==0?"\nCámara: aún sin fotogramas de análisis":
    "\nÚltimo fotograma: hace "+Math.max(0,(System.currentTimeMillis()-latest)/1000)+" s";
  }
  if(status!=null)status.setText((on?"VIGILANCIA ACTIVA\n":"Vigilancia detenida\n")+msg+cameraDiagnostic);
  ui.postDelayed(this,900);
 }};
 @Override public void onCreate(Bundle state){super.onCreate(state);
  LinearLayout layout=new LinearLayout(this);layout.setOrientation(LinearLayout.VERTICAL);layout.setPadding(32,28,32,28);
  TextView title=new TextView(this);title.setText("VIGÍA · detección de movimiento");title.setTextSize(23);layout.addView(title);
  TextView hint=new TextView(this);hint.setText("La vigilancia usa la cámara trasera y los sensores. Puede seguir funcionando al bloquear la pantalla en Android 10, con notificación visible. Probalo en este teléfono.");layout.addView(hint);
  status=new TextView(this);status.setTextSize(17);layout.addView(status);
  Button start=new Button(this);start.setText("ACTIVAR DETECCIÓN AUTOMÁTICA");start.setOnClickListener(v->startMonitoring());layout.addView(start);
  Button stop=new Button(this);stop.setText("DETENER VIGILANCIA");stop.setOnClickListener(v->{Intent i=new Intent(this,MotionCaptureService.class).setAction(MotionCaptureService.STOP);startService(i);});layout.addView(stop);
  TextView config=new TextView(this);config.setText("Configuración de las grabaciones");layout.addView(config);
  Spinner quality=new Spinner(this);String[] resolutions={"480p","720p","1080p"};quality.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,resolutions));
  int savedResolution=RecordingPreferences.get(this).getInt("resolution",720);quality.setSelection(savedResolution==480?0:savedResolution==1080?2:1);layout.addView(quality);
  Spinner duration=new Spinner(this);String[] durations={"10 segundos","30 segundos","60 segundos"};duration.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,durations));
  int savedSeconds=RecordingPreferences.get(this).getInt("seconds",30);duration.setSelection(savedSeconds==10?0:savedSeconds==60?2:1);layout.addView(duration);
  Spinner sensitivity=new Spinner(this);String[] sensitivities={"Baja sensibilidad","Sensibilidad media","Alta sensibilidad"};sensitivity.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,sensitivities));
  sensitivity.setSelection(RecordingPreferences.get(this).getInt("sensitivity",1));layout.addView(sensitivity);
  CheckBox photos=new CheckBox(this);photos.setText("Fotos cada 5 segundos (todavía no implementado)");photos.setChecked(RecordingPreferences.get(this).getBoolean("photos",true));layout.addView(photos);
  CheckBox audio=new CheckBox(this);audio.setText("Audio (todavía no implementado)");audio.setChecked(RecordingPreferences.get(this).getBoolean("audio",false));layout.addView(audio);
  Button save=new Button(this);save.setText("GUARDAR CONFIGURACIÓN");save.setOnClickListener(v->{
   int res=new int[]{480,720,1080}[quality.getSelectedItemPosition()];int sec=new int[]{10,30,60}[duration.getSelectedItemPosition()];
   RecordingPreferences.save(this,res,sec,photos.isChecked(),audio.isChecked());
   RecordingPreferences.get(this).edit().putInt("sensitivity",sensitivity.getSelectedItemPosition()).apply();
   Toast.makeText(this,"Guardado. Reiniciá la vigilancia para aplicar sensibilidad.",Toast.LENGTH_LONG).show();
  });layout.addView(save);
  Button record=new Button(this);record.setText("GRABACIÓN MANUAL");record.setOnClickListener(v->{
   if(getSharedPreferences("vigia_status",MODE_PRIVATE).getBoolean("running",false)){Toast.makeText(this,"Detené la vigilancia antes de abrir la cámara manual",Toast.LENGTH_LONG).show();return;}
   startActivity(new Intent(this,RecorderActivity.class));
  });layout.addView(record);
  Button gallery=new Button(this);gallery.setText("VER GRABACIONES");gallery.setOnClickListener(v->startActivity(new Intent(this,GalleryActivity.class)));layout.addView(gallery);
  Button watch=new Button(this);watch.setText("PROBAR ALERTA AL RELOJ");watch.setOnClickListener(v->WatchAlerts.testAlert(this));layout.addView(watch);
  ScrollView scroll=new ScrollView(this);scroll.addView(layout);setContentView(scroll);
 }
 private void startMonitoring(){
  if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.CAMERA},22);return;}
  Intent i=new Intent(this,MotionCaptureService.class).setAction(MotionCaptureService.START);
  startForegroundService(i);
 }
 @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] result){super.onRequestPermissionsResult(request,permissions,result);if(request==22&&checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)startMonitoring();}
 @Override protected void onResume(){super.onResume();ui.post(updater);}
 @Override protected void onPause(){ui.removeCallbacks(updater);super.onPause();}
}
