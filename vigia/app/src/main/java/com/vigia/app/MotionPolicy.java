package com.vigia.app;
/** Policy for continuous event recording; segment files without a global duration cap. */
public final class MotionPolicy {
 public static final long IDLE_MS=8000L;
 public static final long NORMAL_SEGMENT_MS=120000L;
 public static final long LOW_RESOURCES_SEGMENT_MS=30000L;
 private MotionPolicy(){}
 public static boolean shouldStopForInactivity(long now,long lastMotion){
  return lastMotion>0 && now>=lastMotion && now-lastMotion>=IDLE_MS;
 }
 public static long segmentLength(SafetyLimits.Mode mode){
  return mode==SafetyLimits.Mode.SEGMENT_30_SECONDS?LOW_RESOURCES_SEGMENT_MS:NORMAL_SEGMENT_MS;
 }
 public static boolean shouldRotate(long elapsed,SafetyLimits.Mode mode){
  return elapsed>=segmentLength(mode);
 }
}
