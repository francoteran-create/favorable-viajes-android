package com.vigia.app;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.SurfaceTexture;
import android.graphics.ImageFormat;
import android.hardware.*;
import android.media.CamcorderProfile;
import android.media.MediaRecorder;
import android.os.*;
import java.io.File;
import java.io.RandomAccessFile;
import java.util.List;

/** User-initiated foreground monitoring: camera scene, device movement and light changes. */
@SuppressWarnings("deprecation")
public class MotionCaptureService extends Service implements SensorEventListener, Camera.PreviewCallback {
 public static final String START="com.vigia.app.START_MOTION", STOP="com.vigia.app.STOP_MOTION";
 private static final String CHANNEL="vigia_monitor", STATUS_FILE="vigia_status";
 private static final int NOTIFICATION_ID=70;
 private final Handler handler=new Handler(Looper.getMainLooper());
 private final Runnable ticker=new Runnable(){@Override public void run(){
  if(!monitoring)return;
  if(SafetyLimits.currentMode(MotionCaptureService.this)==SafetyLimits.Mode.STOP_AND_FINALIZE){
   if(recording)finishRecording("Límite de batería o espacio");
   stopSelf();return;
  }
  if(recording&&SystemClock.elapsedRealtime()>=recordUntil)finishRecording("Duración finalizada");
  handler.postDelayed(this,1000);
 }};
 private SensorManager sensorManager;
 private Sensor accelerometer, light;
 private PowerManager.WakeLock wakeLock;
 private Camera camera;
 private SurfaceTexture cameraTexture;
 private MediaRecorder recorder;
 private VisionDetector detector;
 private File partial,output;
 private boolean monitoring,recording,startingRecording;
 private int cameraId=-1,frameWidth,frameHeight;
 private long lastFrame=0,lastPreviewSave=0,ignoreUntil=0,recordUntil=0,lastLightEvent=0;
 private float gravityX,gravityY,gravityZ,lastLux=-1;
 private boolean gravityReady=false;

 @Override public void onCreate(){super.onCreate();
  sensorManager=(SensorManager)getSystemService(SENSOR_SERVICE);
  if(sensorManager!=null){accelerometer=sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);light=sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT);}
  createChannel();
 }
 @Override public int onStartCommand(Intent intent,int flags,int startId){
  if(intent!=null&&STOP.equals(intent.getAction())){stopSelf();return START_NOT_STICKY;}
  if(monitoring)return START_NOT_STICKY;
  monitoring=true;
  startForeground(NOTIFICATION_ID,notification("Iniciando vigilancia"));
  if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){setStatus("Falta permiso de cámara");stopSelf();return START_NOT_STICKY;}
  if(SafetyLimits.currentMode(this)==SafetyLimits.Mode.STOP_AND_FINALIZE){setStatus("Batería o espacio insuficiente");stopSelf();return START_NOT_STICKY;}
  try{
   PowerManager p=(PowerManager)getSystemService(POWER_SERVICE);
   if(p!=null){wakeLock=p.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"VIGIA:Monitoring");wakeLock.setReferenceCounted(false);wakeLock.acquire();}
  }catch(RuntimeException e){setStatus("Sin bloqueo de CPU: "+e.getMessage());}
  if(sensorManager!=null){
   if(accelerometer!=null)sensorManager.registerListener(this,accelerometer,SensorManager.SENSOR_DELAY_NORMAL);
   if(light!=null)sensorManager.registerListener(this,light,SensorManager.SENSOR_DELAY_NORMAL);
  }
  detector=new VisionDetector(RecordingPreferences.get(this).getInt("sensitivity",1));
  getSharedPreferences(STATUS_FILE,MODE_PRIVATE).edit().putLong("last_frame_wall",0).apply();
  ignoreUntil=SystemClock.elapsedRealtime()+2500;
  setStatus("Vigilando con cámara y sensores");
  handler.post(this::openCameraPreview);handler.postDelayed(ticker,1000);
  return START_NOT_STICKY;
 }
 private void openCameraPreview(){
  if(!monitoring||recording||camera!=null)return;
  try{
   if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)throw new SecurityException("Permiso de cámara denegado");
   cameraId=-1;Camera.CameraInfo info=new Camera.CameraInfo();
   for(int i=0;i<Camera.getNumberOfCameras();i++){
    Camera.getCameraInfo(i,info);
    if(info.facing==Camera.CameraInfo.CAMERA_FACING_BACK){cameraId=i;break;}
   }
   if(cameraId<0)throw new IllegalStateException("No se encontró cámara trasera");
   camera=Camera.open(cameraId);
   Camera.Parameters p=camera.getParameters();
   List<Camera.Size> sizes=p.getSupportedPreviewSizes();
   Camera.Size best=null;
   for(Camera.Size size:sizes){
    if(size.width*size.height<=640*480 && (best==null||size.width*size.height>best.width*best.height))best=size;
   }
   if(best==null)best=p.getPreviewSize();
   frameWidth=best.width;frameHeight=best.height;
   p.setPreviewSize(frameWidth,frameHeight);
   p.setPreviewFormat(ImageFormat.NV21);
   List<String> flash=p.getSupportedFlashModes();
   if(flash!=null&&flash.contains(Camera.Parameters.FLASH_MODE_OFF))p.setFlashMode(Camera.Parameters.FLASH_MODE_OFF);
   List<String> focus=p.getSupportedFocusModes();
   if(focus!=null&&focus.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO))p.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO);
   p.setRecordingHint(true);
   camera.setParameters(p);
   cameraTexture=new SurfaceTexture(10);
   camera.setPreviewTexture(cameraTexture);
   camera.setPreviewCallback(this);
   camera.startPreview();
   detector.reset();lastFrame=0;ignoreUntil=SystemClock.elapsedRealtime()+2500;
   setStatus("Vigilando: imagen, movimiento y luz");
  }catch(Exception e){releaseCamera();setStatus("No se pudo activar cámara: "+e.getClass().getSimpleName()+" "+e.getMessage());}
 }
 @Override public void onPreviewFrame(byte[] data,Camera source){
  if(!monitoring||recording||startingRecording||data==null)return;
  long now=SystemClock.elapsedRealtime();
  if(now-lastFrame<350)return;
  lastFrame=now;
  if(now-lastPreviewSave>3000){getSharedPreferences(STATUS_FILE,MODE_PRIVATE).edit().putLong("last_frame_wall",System.currentTimeMillis()).apply();lastPreviewSave=now;}
  boolean changed=detector.detect(data,frameWidth,frameHeight);
  if(changed&&now>ignoreUntil)handler.post(()->beginRecording("Movimiento en la imagen"));
 }
 @Override public void onSensorChanged(SensorEvent event){
  if(!monitoring||recording||startingRecording)return;
  long now=SystemClock.elapsedRealtime();
  if(now<ignoreUntil)return;
  if(event.sensor.getType()==Sensor.TYPE_ACCELEROMETER){
   float x=event.values[0],y=event.values[1],z=event.values[2];
   if(!gravityReady){gravityX=x;gravityY=y;gravityZ=z;gravityReady=true;return;}
   gravityX=.86f*gravityX+.14f*x;gravityY=.86f*gravityY+.14f*y;gravityZ=.86f*gravityZ+.14f*z;
   float delta=(float)Math.sqrt((x-gravityX)*(x-gravityX)+(y-gravityY)*(y-gravityY)+(z-gravityZ)*(z-gravityZ));
   int sensitivity=RecordingPreferences.get(this).getInt("sensitivity",1);
   if(delta>(sensitivity==0?4.2f:sensitivity==2?1.8f:2.7f))beginRecording("Movimiento del teléfono");
  }else if(event.sensor.getType()==Sensor.TYPE_LIGHT){
   float lux=event.values[0];
   if(lastLux>=0&&now-lastLightEvent>3000&&Math.abs(lux-lastLux)>Math.max(35f,lastLux*.5f)){
    lastLightEvent=now;beginRecording("Cambio importante de luz");
   }
   lastLux=lux;
  }
 }
 @Override public void onAccuracyChanged(Sensor sensor,int accuracy){}
 private void beginRecording(String reason){
  if(!monitoring||recording||startingRecording||SystemClock.elapsedRealtime()<ignoreUntil)return;
  startingRecording=true;
  if(SafetyLimits.currentMode(this)==SafetyLimits.Mode.STOP_AND_FINALIZE){setStatus("Batería o espacio insuficiente");startingRecording=false;return;}
  if(camera==null){setStatus("La cámara no está disponible");startingRecording=false;handler.post(this::openCameraPreview);return;}
  try{
   camera.setPreviewCallback(null);
   int height=RecordingPreferences.get(this).getInt("resolution",720);
   int quality=height==1080?CamcorderProfile.QUALITY_1080P:height==480?CamcorderProfile.QUALITY_480P:CamcorderProfile.QUALITY_720P;
   if(!CamcorderProfile.hasProfile(cameraId,quality))quality=CamcorderProfile.QUALITY_480P;
   CamcorderProfile profile=CamcorderProfile.get(cameraId,quality);
   camera.unlock();
   recorder=new MediaRecorder();recorder.setCamera(camera);
   recorder.setVideoSource(MediaRecorder.VideoSource.CAMERA);
   recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
   recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
   recorder.setVideoSize(profile.videoFrameWidth,profile.videoFrameHeight);
   recorder.setVideoFrameRate(profile.videoFrameRate);
   recorder.setVideoEncodingBitRate(profile.videoBitRate);
   Camera.CameraInfo info=new Camera.CameraInfo();Camera.getCameraInfo(cameraId,info);
   recorder.setOrientationHint(info.orientation);
   output=MediaStorage.nextVideo(this);
   partial=new File(output.getParentFile(),output.getName()+".partial");
   recorder.setOutputFile(partial.getAbsolutePath());
   recorder.prepare();recorder.start();
   recording=true;
   int seconds=RecordingPreferences.get(this).getInt("seconds",30);
   if(SafetyLimits.currentMode(this)==SafetyLimits.Mode.SEGMENT_30_SECONDS)seconds=Math.min(seconds,30);
   recordUntil=SystemClock.elapsedRealtime()+seconds*1000L;
   setStatus("Grabando por "+reason);
   try{WatchAlerts.recordingStarted(this);}catch(RuntimeException ignored){}
  }catch(Exception e){
   setStatus("Falló grabación automática: "+e.getClass().getSimpleName()+" "+e.getMessage());
   releaseRecorder();releaseCamera();
   ignoreUntil=SystemClock.elapsedRealtime()+3000;
   handler.postDelayed(this::openCameraPreview,1200);
  }finally{startingRecording=false;}
 }
 private void finishRecording(String reason){
  if(!recording)return;
  recording=false;
  boolean success=false;
  try{recorder.stop();success=true;}catch(RuntimeException ignored){}
  releaseRecorder();releaseCamera();
  boolean saved=false;
  if(success&&partial!=null&&partial.length()>0){
   try(RandomAccessFile raf=new RandomAccessFile(partial,"rw")){raf.getFD().sync();saved=partial.renameTo(output);}catch(Exception ignored){}
  }
  setStatus(reason+(saved?" · Guardado "+output.getName():" · Archivo parcial conservado"));
  ignoreUntil=SystemClock.elapsedRealtime()+2500;
  if(monitoring)handler.postDelayed(this::openCameraPreview,600);
 }
 private void releaseRecorder(){if(recorder!=null){try{recorder.reset();}catch(RuntimeException ignored){}try{recorder.release();}catch(RuntimeException ignored){}recorder=null;}}
 private void releaseCamera(){if(camera!=null){try{camera.setPreviewCallback(null);}catch(Exception ignored){}try{camera.stopPreview();}catch(Exception ignored){}try{camera.lock();}catch(Exception ignored){}try{camera.release();}catch(Exception ignored){}camera=null;}
  if(cameraTexture!=null){try{cameraTexture.release();}catch(Exception ignored){}cameraTexture=null;}
 }
 private void setStatus(String value){getSharedPreferences(STATUS_FILE,MODE_PRIVATE).edit().putBoolean("running",monitoring).putString("message",value).apply();
  NotificationManager nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
  if(nm!=null&&monitoring)nm.notify(NOTIFICATION_ID,notification(value));
 }
 private void createChannel(){
  NotificationManager nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
  if(nm!=null&&Build.VERSION.SDK_INT>=26){NotificationChannel c=new NotificationChannel(CHANNEL,"Vigilancia VIGÍA",NotificationManager.IMPORTANCE_LOW);c.setSound(null,null);c.enableVibration(false);nm.createNotificationChannel(c);}
 }
 private Notification notification(String message){
  Intent home=new Intent(this,MainActivity.class);home.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
  PendingIntent view=PendingIntent.getActivity(this,70,home,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
  Intent stop=new Intent(this,MotionCaptureService.class).setAction(STOP);
  PendingIntent stopAction=PendingIntent.getService(this,71,stop,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
  return new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.presence_video_online).setContentTitle("VIGÍA · vigilancia activa")
    .setContentText(message).setContentIntent(view).setOngoing(true).setOnlyAlertOnce(true)
    .addAction(android.R.drawable.ic_media_pause,"DETENER",stopAction).build();
 }
 @Override public void onDestroy(){
  monitoring=false;handler.removeCallbacksAndMessages(null);
  if(recording)finishRecording("Vigilancia detenida");
  releaseRecorder();releaseCamera();
  if(sensorManager!=null)sensorManager.unregisterListener(this);
  if(wakeLock!=null&&wakeLock.isHeld())wakeLock.release();
  getSharedPreferences(STATUS_FILE,MODE_PRIVATE).edit().putBoolean("running",false).apply();
  super.onDestroy();
 }
 @Override public IBinder onBind(Intent intent){return null;}
}
