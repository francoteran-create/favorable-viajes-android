package com.vigia.app;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;

/** Very dark, user-activated overlay. Never bypasses system privacy indicators. */
public final class DimScreenController {
 private final Context context;
 private final Handler main=new Handler(Looper.getMainLooper());
 private WindowManager manager;
 private FrameLayout overlay;
 private final Runnable release=new Runnable(){@Override public void run(){disable();}};
 public DimScreenController(Context context){this.context=context;}
 public static boolean isActive(Context c){
  return c.getSharedPreferences("vigia_dim",Context.MODE_PRIVATE).getBoolean("active",false);
 }
 public void enable(){
  if(overlay!=null)return;
  if(!Settings.canDrawOverlays(context))return;
  manager=(WindowManager)context.getSystemService(Context.WINDOW_SERVICE);
  if(manager==null)return;
  FrameLayout layer=new FrameLayout(context);
  layer.setBackgroundColor(Color.argb(253,0,0,0));
  layer.setClickable(true);layer.setHapticFeedbackEnabled(false);
  TextView guide=new TextView(context);
  guide.setText("Volumen + × 3 para restaurar\nMantener presionado 3 segundos para salir");
  guide.setTextColor(Color.rgb(50,50,50));guide.setTextSize(11);
  guide.setGravity(Gravity.CENTER);
  FrameLayout.LayoutParams g=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);
  g.bottomMargin=40;layer.addView(guide,g);
  layer.setOnTouchListener((v,event)->{
   if(event.getAction()==MotionEvent.ACTION_DOWN){main.removeCallbacks(release);main.postDelayed(release,3000);}
   else if(event.getAction()==MotionEvent.ACTION_UP||event.getAction()==MotionEvent.ACTION_CANCEL){
    main.removeCallbacks(release);
   }
   return true;
  });
  WindowManager.LayoutParams params=new WindowManager.LayoutParams(
   -1,-1,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
   WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
   PixelFormat.TRANSLUCENT
  );
  params.gravity=Gravity.TOP|Gravity.START;
  params.screenBrightness=0.0f; // request lowest backlight if Android honors an overlay window
  try{
   manager.addView(layer,params);
   overlay=layer;
   context.getSharedPreferences("vigia_dim",Context.MODE_PRIVATE).edit().putBoolean("active",true).apply();
  }catch(RuntimeException ex){
   overlay=null;
   context.getSharedPreferences("vigia_dim",Context.MODE_PRIVATE).edit().putBoolean("active",false).apply();
  }
 }
 public void disable(){
  main.removeCallbacks(release);
  if(manager!=null&&overlay!=null){
   try{manager.removeViewImmediate(overlay);}catch(RuntimeException ignored){}
  }
  overlay=null;
  context.getSharedPreferences("vigia_dim",Context.MODE_PRIVATE).edit().putBoolean("active",false).apply();
 }
}
