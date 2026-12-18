package com.vigia.app;

/** Testable three-press within three seconds state machine. */
public final class TripleVolumeShortcut {
 private long first=-1;
 private int presses=0;
 public boolean press(long elapsedMs){
  if(first<0||elapsedMs<first||elapsedMs-first>3000){
   first=elapsedMs;presses=0;
  }
  presses++;
  if(presses>=3){reset();return true;}
  return false;
 }
 public void reset(){first=-1;presses=0;}
}
