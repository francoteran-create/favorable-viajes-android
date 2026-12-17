package com.vigia.app;
import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.*;

/** Deterministic tests for image motion versus global brightness. */
public class VisionDetectorTest {
 private static final int W=128,H=96;
 private byte[] filled(int value){byte[] b=new byte[W*H*3/2];Arrays.fill(b,0,W*H,(byte)value);return b;}
 @Test public void unchangedSceneDoesNotTrigger(){
  VisionDetector detector=new VisionDetector(1);
  byte[] frame=filled(90);
  for(int i=0;i<8;i++)assertFalse(detector.detect(frame,W,H));
 }
 @Test public void globalLightShiftDoesNotLookLikeMovement(){
  VisionDetector detector=new VisionDetector(2);
  assertFalse(detector.detect(filled(40),W,H));
  assertFalse(detector.detect(filled(100),W,H));
  assertFalse(detector.detect(filled(50),W,H));
 }
 @Test public void movingRegionsTriggerAfterTwoFrames(){
  VisionDetector detector=new VisionDetector(1);
  byte[] base=filled(70),left=filled(70),right=filled(70);
  for(int y=0;y<H;y++)for(int x=0;x<W;x++){
   if(x<W/2)left[y*W+x]=(byte)180;
   else right[y*W+x]=(byte)180;
  }
  assertFalse(detector.detect(base,W,H));
  assertFalse(detector.detect(left,W,H));
  assertTrue(detector.detect(right,W,H));
 }
}