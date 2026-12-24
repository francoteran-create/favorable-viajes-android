package com.vigia.app;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.ImageFormat;
import android.graphics.Rect;
import android.graphics.YuvImage;
import android.hardware.*;
import android.hardware.camera2.*;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.media.MediaRecorder;
import android.os.*;
import android.util.Size;
import android.view.Surface;

import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * User-activated foreground motion recording with a visible Android notification.
 * Camera2 keeps the image-analysis output active while video is being recorded.
 * Video has no audio. Photos come from the camera's YUV stream, without shutter.
 */
@SuppressWarnings("deprecation")
public final class MotionCaptureService extends Service implements SensorEventListener {
 public static final String START="com.vigia.app.START_MOTION";
 public static final String STOP="com.vigia.app.STOP_MOTION";
 public static final String DIM_ON="com.vigia.app.DIM_ON";
 public static final String DIM_OFF="com.vigia.app.DIM_OFF";
 private static final String CHANNEL="check_vig_silent_v4";
 private static final String STATE="vigia_status";
 private static final int NOTICE=70;
 private static final long PHOTO_INTERVAL_MS=5000L;
 private static final long FRAME_INTERVAL_MS=600L;
 private final Runnable pulse=new Runnable(){@Override public void run(){
  if(!monitoring)return;
  long now=SystemClock.elapsedRealtime();
  SafetyLimits.Mode limits=SafetyLimits.currentMode(MotionCaptureService.this);
  if(limits==SafetyLimits.Mode.STOP_AND_FINALIZE){
   stopCurrentVideo("Batería o memoria crítica",false);
   setStatus("Vigilancia detenida por batería o espacio crítico");
   stopSelf();return;
  }
  if(!recording&&!preparing&&camera!=null&&lastFrame>0&&now-lastFrame>12000){
   setStatus("Cámara sin imágenes; intentando recuperar");
   closeCamera();lastFrame=0;handler.postDelayed(MotionCaptureService.this::startCamera,1500);
  }
  if(recording){
   if(MotionPolicy.shouldStopForInactivity(now,lastMotion)){
    stopCurrentVideo("Sin movimiento",false);
   }else if(MotionPolicy.shouldRotate(now-videoStarted,limits)){
    stopCurrentVideo("Cambio de segmento",true);
   }
  }
  if(handler!=null)handler.postDelayed(this,700);
 }};
 private HandlerThread cameraThread;
 private Handler handler;
 private SensorManager sensorManager;
 private Sensor accelerometer,light;
 private PowerManager.WakeLock cpuLock;
 private CameraManager cameraManager;
 private String cameraId;
 private int orientation;
 private Size videoSize,analysisSize;
 private CameraDevice camera;
 private CameraCaptureSession session;
 private ImageReader reader;
 private MediaRecorder recorder;
 private DimScreenController dimController;
 private Surface videoSurface;
 private VisionDetector detector;
 private File output,partial;
 private boolean monitoring,recording,preparing,restartAfterRotate;
 private long lastMotion,videoStarted,lastFrame,lastPhoto,lastStatusFrame,ignoreUntil;
 private float gravityX,gravityY,gravityZ,priorLux=-1;
 private boolean gravityReady;

 @Override public void onCreate(){
  super.onCreate();
  cameraThread=new HandlerThread("vigia-camera");
  cameraThread.start();
  handler=new Handler(cameraThread.getLooper());
  sensorManager=(SensorManager)getSystemService(SENSOR_SERVICE);
  if(sensorManager!=null){
   accelerometer=sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
   light=sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT);
  }
  cameraManager=(CameraManager)getSystemService(CAMERA_SERVICE);
  createChannel();
  dimController=new DimScreenController(this);
  dimController.disable(); // a previous process must never leave a stale active flag
 }

 @Override public int onStartCommand(Intent intent,int flags,int startId){
  if(intent!=null&&STOP.equals(intent.getAction())){stopSelf();return START_NOT_STICKY;}
  if(intent!=null&&DIM_OFF.equals(intent.getAction())){
   if(dimController!=null)dimController.disable();
   if(!monitoring)stopSelf();
   return START_NOT_STICKY;
  }
  if(intent!=null&&DIM_ON.equals(intent.getAction())){
   if(monitoring&&dimController!=null&&DimAccessibilityService.isEnabled(this))dimController.enable();
   else if(!monitoring)stopSelf();
   return START_NOT_STICKY;
  }
  if(monitoring)return START_NOT_STICKY;
  monitoring=true;
  startForeground(NOTICE,notification("Vigilancia iniciándose"));
  if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){
   setStatus("Falta permiso de cámara");stopSelf();return START_NOT_STICKY;
  }
  if(SafetyLimits.currentMode(this)==SafetyLimits.Mode.STOP_AND_FINALIZE){
   setStatus("Batería o espacio insuficiente");stopSelf();return START_NOT_STICKY;
  }
  try{
   PowerManager pm=(PowerManager)getSystemService(POWER_SERVICE);
   if(pm!=null){
    cpuLock=pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"VIGIA:CameraMonitoring");
    cpuLock.setReferenceCounted(false);cpuLock.acquire();
   }
  }catch(RuntimeException e){setStatus("No se pudo mantener CPU activa");}
  handler.post(()->{
   detector=new VisionDetector(1);
   if(sensorManager!=null){
    if(accelerometer!=null)sensorManager.registerListener(this,accelerometer,SensorManager.SENSOR_DELAY_NORMAL,handler);
    if(light!=null)sensorManager.registerListener(this,light,SensorManager.SENSOR_DELAY_NORMAL,handler);
   }
   getSharedPreferences(STATE,MODE_PRIVATE).edit().putLong("last_frame_wall",0).apply();
   ignoreUntil=SystemClock.elapsedRealtime()+2000;
   setStatus("Iniciando cámara y detección");
   startCamera();
   handler.postDelayed(pulse,700);
  });
  return START_NOT_STICKY;
 }

 private void startCamera(){
  if(!monitoring||camera!=null||cameraManager==null)return;
  try{
   for(String id:cameraManager.getCameraIdList()){
    CameraCharacteristics c=cameraManager.getCameraCharacteristics(id);
    Integer facing=c.get(CameraCharacteristics.LENS_FACING);
    if(facing!=null&&facing==CameraCharacteristics.LENS_FACING_BACK){
     cameraId=id;Integer sensorOrientation=c.get(CameraCharacteristics.SENSOR_ORIENTATION);
     orientation=sensorOrientation==null?90:sensorOrientation;
     StreamConfigurationMap map=c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
     if(map==null)throw new IllegalStateException("Sin configuraciones de cámara");
     analysisSize=chooseAnalysis(map.getOutputSizes(ImageFormat.YUV_420_888));
     videoSize=chooseVideo(map.getOutputSizes(MediaRecorder.class),
      720);
     break;
    }
   }
   if(cameraId==null||analysisSize==null||videoSize==null)throw new IllegalStateException("Cámara trasera no compatible");
   if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)throw new SecurityException("Falta permiso");
   cameraManager.openCamera(cameraId,new CameraDevice.StateCallback(){
    @Override public void onOpened(CameraDevice device){
     if(!monitoring){device.close();return;}
     camera=device;
     reader=ImageReader.newInstance(analysisSize.getWidth(),analysisSize.getHeight(),ImageFormat.YUV_420_888,3);
     reader.setOnImageAvailableListener(MotionCaptureService.this::onFrame,handler);
     detector.reset();
     configureSession(false);
    }
    @Override public void onDisconnected(CameraDevice device){
     device.close();if(camera==device)camera=null;
     handleCameraFailure("Cámara desconectada");
    }
    @Override public void onError(CameraDevice device,int error){
     device.close();if(camera==device)camera=null;
     handleCameraFailure("Error de cámara "+error);
    }
   },handler);
  }catch(Exception e){
   handleCameraFailure("No se pudo abrir cámara: "+e.getMessage());
  }
 }

 private static Size chooseAnalysis(Size[] sizes){
  if(sizes==null||sizes.length==0)return null;
  Size best=null;
  for(Size s:sizes){
   if(s.getWidth()<=640&&s.getHeight()<=480&&s.getWidth()>=320&&s.getHeight()>=240){
    if(best==null||s.getWidth()*s.getHeight()>best.getWidth()*best.getHeight())best=s;
   }
  }
  if(best!=null)return best;
  for(Size s:sizes)if(best==null||Math.abs(s.getWidth()*s.getHeight()-307200)<Math.abs(best.getWidth()*best.getHeight()-307200))best=s;
  return best;
 }

 private static Size chooseVideo(Size[] sizes,int requestedHeight){
  if(sizes==null||sizes.length==0)return null;
  Size best=null;
  double bestScore=Double.MAX_VALUE;
  for(Size s:sizes){
   if(s.getWidth()<320||s.getHeight()<240)continue;
   double score=Math.abs(s.getHeight()-requestedHeight)*4.0+Math.abs((double)s.getWidth()/s.getHeight()-16.0/9.0)*300;
   if(requestedHeight==480)score=Math.abs(s.getHeight()-480)*4.0+Math.abs((double)s.getWidth()/s.getHeight()-4.0/3.0)*300;
   if(score<bestScore){best=s;bestScore=score;}
  }
  return best;
 }

 private void configureSession(boolean forVideo){
  if(!monitoring||camera==null||reader==null)return;
  try{
   closeSession();
   List<Surface> surfaces=new ArrayList<>();
   surfaces.add(reader.getSurface());
   if(forVideo){
    prepareVideo();
    surfaces.add(videoSurface);
   }
   final boolean video=forVideo;
   camera.createCaptureSession(surfaces,new CameraCaptureSession.StateCallback(){
    @Override public void onConfigured(CameraCaptureSession configured){
     if(!monitoring||camera==null){configured.close();return;}
     session=configured;
     try{
      CaptureRequest.Builder request=camera.createCaptureRequest(video?CameraDevice.TEMPLATE_RECORD:CameraDevice.TEMPLATE_PREVIEW);
      request.addTarget(reader.getSurface());
      if(video)request.addTarget(videoSurface);
      request.set(CaptureRequest.CONTROL_AF_MODE,CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO);
      request.set(CaptureRequest.FLASH_MODE,CaptureRequest.FLASH_MODE_OFF);
      if(!video)try{
       android.util.Range<Integer>[] ranges=cameraManager.getCameraCharacteristics(cameraId)
         .get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES);
       android.util.Range<Integer> low=null;
       if(ranges!=null)for(android.util.Range<Integer> range:ranges){
        if(range.getUpper()>=10&&range.getUpper()<=15&&
          (low==null||range.getUpper()<low.getUpper()))low=range;
       }
       if(low!=null)request.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,low);
      }catch(Exception ignored){}
      configured.setRepeatingRequest(request.build(),null,handler);
      if(video){
       recorder.start();
       recording=true;preparing=false;
       videoStarted=SystemClock.elapsedRealtime();lastPhoto=videoStarted-PHOTO_INTERVAL_MS;
       setStatus("Grabando mientras se detecte movimiento");
      }else{
       preparing=false;
       ignoreUntil=SystemClock.elapsedRealtime()+450;
       setStatus("Vigilando: cámara activa, sin grabación");
       if(restartAfterRotate){
        restartAfterRotate=false;
        if(!MotionPolicy.shouldStopForInactivity(SystemClock.elapsedRealtime(),lastMotion))
         startVideo("Continuación por movimiento");
       }
      }
     }catch(Exception e){handleSessionFailure("Sesión de cámara: "+e.getMessage());}
    }
    @Override public void onConfigureFailed(CameraCaptureSession failed){
     failed.close();
     handleSessionFailure("No se pudo configurar cámara "+(video?"y video":""));
    }
   },handler);
  }catch(Exception e){handleSessionFailure("Preparación fallida: "+e.getMessage());}
 }

 private void prepareVideo()throws Exception{
  if(recorder!=null)releaseRecorder();
  output=MediaStorage.nextVideo(this);
  partial=new File(output.getParentFile(),output.getName()+".partial");
  recorder=new MediaRecorder();
  recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
  recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
  recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
  recorder.setVideoSize(videoSize.getWidth(),videoSize.getHeight());
  recorder.setVideoFrameRate(24);
  int pixels=videoSize.getWidth()*videoSize.getHeight();
  recorder.setVideoEncodingBitRate(pixels<=640*480?1800000:pixels<=1280*720?4200000:7500000);
  recorder.setOrientationHint(orientation);
  recorder.setOutputFile(partial.getAbsolutePath());
  recorder.setOnErrorListener((r,what,extra)->{
   if(monitoring&&recording&&r==recorder)handler.post(()->stopCurrentVideo("Error del codificador",false));
  });
  recorder.prepare();
  videoSurface=recorder.getSurface();
 }

 private void onFrame(ImageReader r){
  Image image=null;
  try{
   image=r.acquireLatestImage();
   if(image==null||!monitoring)return;
   long now=SystemClock.elapsedRealtime();
   if(now-lastFrame<FRAME_INTERVAL_MS)return;
   lastFrame=now;
   if(now-lastStatusFrame>3000){
    lastStatusFrame=now;
    getSharedPreferences(STATE,MODE_PRIVATE).edit().putLong("last_frame_wall",System.currentTimeMillis()).apply();
   }
   int width=image.getWidth(),height=image.getHeight();
   byte[] luma=luminance(image);
   boolean moved=detector.detect(luma,width,height);
   if(moved&&now>=ignoreUntil)onMovement("Movimiento en la imagen");
   if(recording && now-lastPhoto>=PHOTO_INTERVAL_MS){
    savePhoto(image);lastPhoto=now;
   }
  }catch(Exception e){setStatus("Problema al procesar imagen: "+e.getClass().getSimpleName());}
  finally{if(image!=null)image.close();}
 }

 private static byte[] luminance(Image image){
  int w=image.getWidth(),h=image.getHeight();
  byte[] y=new byte[w*h];Image.Plane p=image.getPlanes()[0];
  ByteBuffer b=p.getBuffer();int stride=p.getRowStride(),pixel=p.getPixelStride();
  for(int row=0;row<h;row++)for(int x=0;x<w;x++)y[row*w+x]=b.get(row*stride+x*pixel);
  return y;
 }

 /** Convert YUV_420_888 planes to a full-color JPEG without triggering a shutter. */
 private void savePhoto(Image image){
  int w=image.getWidth(),h=image.getHeight();
  if((w&1)!=0||(h&1)!=0)return;
  try{
   Image.Plane[] p=image.getPlanes();
   byte[] nv21=new byte[w*h*3/2];
   ByteBuffer y=p[0].getBuffer(),u=p[1].getBuffer(),v=p[2].getBuffer();
   int yStride=p[0].getRowStride(),yPixel=p[0].getPixelStride();
   int uStride=p[1].getRowStride(),uPixel=p[1].getPixelStride();
   int vStride=p[2].getRowStride(),vPixel=p[2].getPixelStride();
   for(int row=0;row<h;row++)for(int col=0;col<w;col++)
    nv21[row*w+col]=y.get(row*yStride+col*yPixel);
   for(int row=0;row<h/2;row++)for(int col=0;col<w/2;col++){
    int dst=w*h+row*w+col*2;
    nv21[dst]=v.get(row*vStride+col*vPixel);
    nv21[dst+1]=u.get(row*uStride+col*uPixel);
   }
   File photo=MediaStorage.nextPhoto(this);
   try(FileOutputStream out=new FileOutputStream(photo)){
    boolean ok=new YuvImage(nv21,ImageFormat.NV21,w,h,null).compressToJpeg(new Rect(0,0,w,h),85,out);
    out.flush();if(!ok)throw new IllegalStateException("Error JPEG");
   }
   MediaVisibility.publishIfEnabled(this,photo);
   PhotoFolderExport.copyIfSelected(this,photo);
  }catch(Exception e){setStatus("No se pudo guardar foto: "+e.getClass().getSimpleName());}
 }

 @Override public void onSensorChanged(SensorEvent event){
  if(!monitoring)return;
  long now=SystemClock.elapsedRealtime();
  if(now<ignoreUntil)return;
  if(event.sensor.getType()==Sensor.TYPE_ACCELEROMETER){
   float x=event.values[0],y=event.values[1],z=event.values[2];
   if(!gravityReady){gravityX=x;gravityY=y;gravityZ=z;gravityReady=true;return;}
   gravityX=.86f*gravityX+.14f*x;gravityY=.86f*gravityY+.14f*y;gravityZ=.86f*gravityZ+.14f*z;
   float dx=x-gravityX,dy=y-gravityY,dz=z-gravityZ;
   float magnitude=(float)Math.sqrt(dx*dx+dy*dy+dz*dz);
   int sensitivity=1;
   if(magnitude>(sensitivity==0?4.2f:sensitivity==2?1.8f:2.7f))onMovement("Movimiento del teléfono");
  }else if(event.sensor.getType()==Sensor.TYPE_LIGHT){
   float lux=event.values[0];
   if(priorLux>=0&&Math.abs(lux-priorLux)>Math.max(35f,priorLux*.5f)){
    onMovement("Cambio de iluminación");
   }
   priorLux=lux;
  }
 }
 @Override public void onAccuracyChanged(Sensor sensor,int accuracy){}

 private void onMovement(String reason){
  if(!monitoring)return;
  long now=SystemClock.elapsedRealtime();
  if(now<ignoreUntil)return;
  lastMotion=now;
  if(!recording&&!preparing&&camera!=null)startVideo(reason);
 }

 private void startVideo(String reason){
  if(!monitoring||recording||preparing||camera==null)return;
  if(SafetyLimits.currentMode(this)==SafetyLimits.Mode.STOP_AND_FINALIZE){
   setStatus("Grabación bloqueada por batería o espacio crítico");return;
  }
  preparing=true;
  setStatus("Movimiento detectado: preparando grabación");
  configureSession(true);
 }

 private void stopCurrentVideo(String reason,boolean rotate){
  if(!recording&&!preparing)return;
  recording=false;preparing=false;
  restartAfterRotate=rotate;
  closeSession();
  boolean done=false;
  if(recorder!=null){
   try{recorder.stop();done=true;}catch(RuntimeException ignored){}
  }
  releaseRecorder();
  boolean saved=false;
  if(done&&partial!=null&&partial.length()>0){
   try(RandomAccessFile raf=new RandomAccessFile(partial,"rw")){
    raf.getFD().sync();
    saved=partial.renameTo(output);
   }catch(Exception ignored){}
  }
  if(saved)MediaVisibility.publishIfEnabled(this,output);
  setStatus(reason+(saved?" · Guardado "+output.getName():" · Archivo parcial conservado"));
  if(monitoring&&camera!=null&&reader!=null)configureSession(false);
 }

 private void closeSession(){
  if(session!=null){
   try{session.stopRepeating();}catch(Exception ignored){}
   try{session.abortCaptures();}catch(Exception ignored){}
   try{session.close();}catch(Exception ignored){}
   session=null;
  }
 }
 private void releaseRecorder(){
  if(recorder!=null){
   try{recorder.reset();}catch(RuntimeException ignored){}
   try{recorder.release();}catch(RuntimeException ignored){}
   recorder=null;
  }
  videoSurface=null;
 }
 private void closeCamera(){
  closeSession();releaseRecorder();
  if(reader!=null){reader.close();reader=null;}
  if(camera!=null){camera.close();camera=null;}
 }
 private void handleSessionFailure(String reason){
  preparing=false;recording=false;
  closeSession();releaseRecorder();
  setStatus(reason);
  if(monitoring&&camera!=null&&reader!=null)handler.postDelayed(()->configureSession(false),800);
 }
 private void handleCameraFailure(String reason){
  if(recording)stopCurrentVideo(reason,false);
  closeCamera();setStatus(reason);
  if(monitoring)handler.postDelayed(this::startCamera,2500);
 }

 private void setStatus(String msg){
  getSharedPreferences(STATE,MODE_PRIVATE).edit().putBoolean("running",monitoring).putString("message",msg).apply();
  if(monitoring){
   NotificationManager n=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
   if(n!=null)n.notify(NOTICE,notification(msg));
  }
 }
 private void createChannel(){
  NotificationManager n=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
  if(n!=null){
   NotificationChannel channel=new NotificationChannel(CHANNEL,"Check Vig · cámara activa",NotificationManager.IMPORTANCE_LOW);
   channel.setSound(null,null);channel.enableVibration(false);channel.enableLights(false);channel.setShowBadge(false);
   channel.setLockscreenVisibility(Notification.VISIBILITY_SECRET);
   n.createNotificationChannel(channel);
  }
 }
 private Notification notification(String message){
  Intent home=new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
  PendingIntent open=PendingIntent.getActivity(this,70,home,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
  Intent end=new Intent(this,MotionCaptureService.class).setAction(STOP);
  PendingIntent stop=PendingIntent.getService(this,71,end,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
  return new Notification.Builder(this,CHANNEL)
   .setSmallIcon(R.drawable.ic_check_vig)
   .setContentTitle("Check Vig").setContentText("Vigilancia activa")
   .setVisibility(Notification.VISIBILITY_SECRET)
   .setPriority(Notification.PRIORITY_LOW).setDefaults(0).setSound(null).setVibrate(null)
   .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
   .addAction(android.R.drawable.ic_media_pause,"DETENER",stop).build();
 }

 @Override public void onDestroy(){
  if(dimController!=null)dimController.disable();
  monitoring=false;
  getSharedPreferences(STATE,MODE_PRIVATE).edit().putBoolean("running",false).putString("message","Detenida").apply();
  if(sensorManager!=null)sensorManager.unregisterListener(this);
  if(handler!=null){
   handler.removeCallbacks(pulse);
   handler.post(()->{
    if(recording)stopCurrentVideo("Vigilancia detenida",false);
    closeCamera();
    if(cpuLock!=null&&cpuLock.isHeld())cpuLock.release();
    cameraThread.quitSafely();
   });
  }else if(cpuLock!=null&&cpuLock.isHeld())cpuLock.release();
  super.onDestroy();
 }
 @Override public IBinder onBind(Intent intent){return null;}
}
