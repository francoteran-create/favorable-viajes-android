package com.vigia.app;
import org.junit.Test;
import static org.junit.Assert.*;
public class MotionPolicyTest{
 @Test public void continuesWhileMotionRemains(){assertFalse(MotionPolicy.shouldStopForInactivity(12000,5000));}
 @Test public void stopsAfterEightSeconds(){assertTrue(MotionPolicy.shouldStopForInactivity(13000,5000));}
 @Test public void doesNotStopWithoutAnEvent(){assertFalse(MotionPolicy.shouldStopForInactivity(100000,0));}
 @Test public void normalFilesRotateAfterFiveMinutes(){assertFalse(MotionPolicy.shouldRotate(299999,SafetyLimits.Mode.NORMAL));assertTrue(MotionPolicy.shouldRotate(300000,SafetyLimits.Mode.NORMAL));}
 @Test public void lowResourcesFilesRotateAfterThirtySeconds(){assertTrue(MotionPolicy.shouldRotate(30000,SafetyLimits.Mode.SEGMENT_30_SECONDS));}
 @Test public void lowResourcesStillRecordUntilMotionEnds(){assertFalse(MotionPolicy.shouldStopForInactivity(70000,64000));}
}
