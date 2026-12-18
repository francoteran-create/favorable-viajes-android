package com.vigia.app;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;
import java.util.List;

/** Only reads Volume+ while the user explicitly activates VIGIA's dim overlay. */
public final class DimAccessibilityService extends AccessibilityService {
 private long firstPress=0;
 private int presses=0;
 public static boolean isEnabled(Context context){
  AccessibilityManager am=(AccessibilityManager)context.getSystemService(Context.ACCESSIBILITY_SERVICE);
  if(am==null)return false;
  String target=new ComponentName(context,DimAccessibilityService.class).flattenToShortString();
  List<AccessibilityServiceInfo> enabled=am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK);
  for(AccessibilityServiceInfo s:enabled)if(target.equals(s.getId()))return true;
  return false;
 }
 @Override protected boolean onKeyEvent(KeyEvent event){
  if(!DimScreenController.isActive(this)){presses=0;return false;}
  if(event.getKeyCode()!=KeyEvent.KEYCODE_VOLUME_UP)return false;
  if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0){
   long now=SystemClock.elapsedRealtime();
   if(now-firstPress>3000){firstPress=now;presses=0;}
   presses++;
   if(presses>=3){
    presses=0;
    getSharedPreferences("vigia_dim",MODE_PRIVATE).edit().putBoolean("active",false).apply();
    try{startService(new Intent(this,MotionCaptureService.class).setAction(MotionCaptureService.DIM_OFF));}
    catch(RuntimeException ignored){}
   }
  }
  return true; // suppress Volume+ while blackout is active, no system volume sound
 }
 @Override public void onAccessibilityEvent(AccessibilityEvent event){}
 @Override public void onInterrupt(){}
}
