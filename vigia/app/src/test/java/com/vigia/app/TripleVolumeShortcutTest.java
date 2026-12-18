package com.vigia.app;
import org.junit.Test;
import static org.junit.Assert.*;

public final class TripleVolumeShortcutTest {
 @Test public void threePressesWithinThreeSecondsExit(){
  TripleVolumeShortcut t=new TripleVolumeShortcut();
  assertFalse(t.press(1000));assertFalse(t.press(2000));assertTrue(t.press(3900));
 }
 @Test public void tooSlowResets(){
  TripleVolumeShortcut t=new TripleVolumeShortcut();
  assertFalse(t.press(1000));assertFalse(t.press(4101));assertFalse(t.press(4200));assertTrue(t.press(4300));
 }
 @Test public void aNewCycleRequiresThreeNewPresses(){
  TripleVolumeShortcut t=new TripleVolumeShortcut();
  t.press(100);t.press(200);assertTrue(t.press(300));
  assertFalse(t.press(400));assertFalse(t.press(500));assertTrue(t.press(600));
 }
 @Test public void resetCancelsPartialSequence(){
  TripleVolumeShortcut t=new TripleVolumeShortcut();
  t.press(100);t.press(200);t.reset();
  assertFalse(t.press(300));assertFalse(t.press(400));assertTrue(t.press(500));
 }
}
