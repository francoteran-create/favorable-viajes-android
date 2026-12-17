package com.vigia.app;

/** Detects local changes in camera Y (luma) samples, ignoring global light shifts. */
public final class VisionDetector {
 private byte[] previous;
 private int confirmation;
 private int samplesAcross,samplesDown;
 private final int sensitivity;
 public VisionDetector(int sensitivity){this.sensitivity=Math.max(0,Math.min(2,sensitivity));}
 public void reset(){previous=null;confirmation=0;}
 public boolean detect(byte[] nv21,int width,int height){
  if(nv21==null||width<32||height<32||nv21.length<width*height)return false;
  int step=Math.max(8,width/64),stepY=Math.max(8,height/48);
  int across=(width-1)/step+1,down=(height-1)/stepY+1;
  byte[] current=new byte[across*down];int k=0;
  for(int y=0;y<height;y+=stepY)for(int x=0;x<width;x+=step)current[k++]=nv21[y*width+x];
  if(previous==null||previous.length!=current.length||samplesAcross!=across||samplesDown!=down){
   previous=current;samplesAcross=across;samplesDown=down;confirmation=0;return false;
  }
  int sumShift=0;
  for(int i=0;i<current.length;i++)sumShift+=(current[i]&255)-(previous[i]&255);
  double globalShift=(double)sumShift/current.length;
  int changed=0;
  for(int i=0;i<current.length;i++){
   int local=(current[i]&255)-(previous[i]&255);
   if(Math.abs(local-globalShift)>28)changed++;
  }
  previous=current;
  double fraction=(double)changed/current.length;
  double threshold=sensitivity==0?.26:sensitivity==2?.085:.16;
  confirmation=fraction>=threshold?confirmation+1:0;
  if(confirmation>=2){confirmation=0;return true;}
  return false;
 }
}