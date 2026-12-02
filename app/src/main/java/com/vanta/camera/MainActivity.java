package com.vanta.camera;

import android.Manifest;
import android.content.ContentValues;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CaptureRequest;
import android.content.res.Configuration;
import android.util.Range;
import androidx.camera.camera2.interop.Camera2CameraControl;
import androidx.camera.camera2.interop.Camera2CameraInfo;
import androidx.camera.camera2.interop.CaptureRequestOptions;
import androidx.camera.camera2.interop.ExperimentalCamera2Interop;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.speech.tts.TextToSpeech;
import android.view.*;
import android.widget.*;
import androidx.activity.ComponentActivity;
import androidx.camera.core.*;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.exifinterface.media.ExifInterface;
import com.google.mediapipe.framework.image.BitmapImageBuilder;
import com.google.mediapipe.framework.image.MPImage;
import com.google.mediapipe.tasks.core.BaseOptions;
import com.google.mediapipe.tasks.vision.objectdetector.ObjectDetector;
import com.google.common.util.concurrent.ListenableFuture;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

@ExperimentalCamera2Interop
public class MainActivity extends ComponentActivity implements SensorEventListener {
 final int ink=0xffe5eaf0, muted=0xffa8b3c1, gold=0xffe7c48b, bg=0xff101318;
 final ExecutorService analysis=Executors.newSingleThreadExecutor(), io=Executors.newSingleThreadExecutor();
 PreviewView preview; Guide overlay; TextView status, advice, lensTip, exposure, zoomText, aiState; Button voice, shutter, evMinus, evPlus, precision, proButton, applyPro;
 TextView proInfo; SensorManager sensors; Sensor gravity; float roll=Float.NaN;
 int proProfile=0; float lastLight=.3f,lastHighlights=0; boolean measuredLight=false, manualExposure=false, changingExposure=false;
 int requestedIso; long requestedNs; ProGuide.Setting recommendation;
 androidx.camera.core.Camera camera; ImageCapture capture; ProcessCameraProvider cameraProvider; boolean returningFromAR=false; ObjectDetector detector; TextToSpeech tts;
 volatile int mode=0, preset=1; volatile boolean speak=true, ready=false, busy=false, closing=false; long lastFrame, lastSpeech; String previousSpeech="";
 final String[] modes={"전면 45°","후면 45°","휠 강조","로우앵글","풍경","야경"}, presets={"원본","내추럴","시네마 웜","쿨 메탈","야간"};
 final float[] zooms={.6f,1,3,5}; final Button[] zoomButtons=new Button[4]; final Button[] modeButtons=new Button[6];
 @Override public void onCreate(Bundle state){ super.onCreate(state); getWindow().setStatusBarColor(bg); getWindow().setNavigationBarColor(bg); getWindow().getDecorView().setSystemUiVisibility(0); getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  if(state!=null){mode=state.getInt("mode",0);preset=state.getInt("preset",1);proProfile=state.getInt("pro",0);speak=state.getBoolean("voice",true);}
  sensors=(SensorManager)getSystemService(SENSOR_SERVICE);if(sensors!=null){gravity=sensors.getDefaultSensor(Sensor.TYPE_GRAVITY);if(gravity==null)gravity=sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);}
  makeUi();
  tts=new TextToSpeech(this, result->{ if(result==TextToSpeech.SUCCESS && tts!=null){int lang=tts.setLanguage(Locale.KOREAN); ready=lang>=TextToSpeech.LANG_AVAILABLE; } });
  analysis.execute(()->{try{detector=ObjectDetector.createFromOptions(this,ObjectDetector.ObjectDetectorOptions.builder().setBaseOptions(BaseOptions.builder().setModelAssetPath("efficientdet.tflite").build()).setScoreThreshold(.35f).setMaxResults(8).build());runOnUiThread(()->aiState.setText(mode>=4?"풍경 · 구도 분석":"AI · 차량 감지"));}catch(Exception e){runOnUiThread(()->aiState.setText("AI 초기화 실패 · 수동 가이드"));}});
  if(checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED) startCamera(); else requestPermissions(new String[]{Manifest.permission.CAMERA},42);
 }
 int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);} TextView text(String s,int sp,int color){TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(sp);t.setPadding(dp(5),dp(3),dp(5),dp(3));return t;}
 Button button(String s,Runnable r){Button b=new Button(this);b.setText(s);b.setTextSize(12);b.setTextColor(ink);b.setAllCaps(false);b.setPadding(dp(4),0,dp(4),0);b.setMinWidth(0);b.setMinimumWidth(0);b.setOnClickListener(v->r.run());return b;}
 LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
 void cell(LinearLayout l,View v){l.addView(v,new LinearLayout.LayoutParams(0,dp(46),1));}
 void makeUi(){boolean wide=getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE;LinearLayout outer=new LinearLayout(this);outer.setOrientation(wide?0:1);outer.setBackgroundColor(bg);
  LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setBackgroundColor(bg);root.setPadding(dp(8),dp(8),dp(8),dp(8));outer.setOnApplyWindowInsetsListener((v,insets)->{if(Build.VERSION.SDK_INT>=30){android.graphics.Insets ins=insets.getInsets(WindowInsets.Type.systemBars());v.setPadding(ins.left,ins.top,ins.right,ins.bottom);}return insets;});
  LinearLayout header=row();TextView brand=text("VANTA FRAME\nCAMERA AI",17,ink);brand.setTypeface(null,Typeface.BOLD);header.addView(brand,new LinearLayout.LayoutParams(0,-2,1));aiState=text("AI 초기화 중",12,gold);header.addView(aiState);root.addView(header);
  LinearLayout m=row();for(int i=0;i<4;i++){final int j=i;modeButtons[i]=button(modes[i],()->chooseMode(j));cell(m,modeButtons[i]);}root.addView(m);
  LinearLayout extra=row();for(int i=4;i<6;i++){final int j=i;modeButtons[i]=button(modes[i],()->chooseMode(j));cell(extra,modeButtons[i]);}
  proButton=button("야간 PRO",this::proDialog);cell(extra,proButton);root.addView(extra);
  precision=button("AR 정밀 측정 · 각도 / 휠 / 높이",this::openPrecision);root.addView(precision,new LinearLayout.LayoutParams(-1,dp(40)));
  FrameLayout view=new FrameLayout(this);preview=new PreviewView(this);preview.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);preview.setScaleType(PreviewView.ScaleType.FIT_CENTER);view.addView(preview,new FrameLayout.LayoutParams(-1,-1));overlay=new Guide();view.addView(overlay,new FrameLayout.LayoutParams(-1,-1));if(wide)outer.addView(view,new LinearLayout.LayoutParams(0,-1,1));else root.addView(view,new LinearLayout.LayoutParams(-1,0,1));
  status=text(mode>=4?"풍경을 화면에 담아 주세요":"차량을 화면에 넣어 주세요",16,gold);status.setGravity(Gravity.CENTER);root.addView(status);advice=text(modeHint(mode),12,ink);advice.setGravity(Gravity.CENTER);root.addView(advice);lensTip=text("추천 렌즈 1×",12,ink);root.addView(lensTip);exposure=text("노출 분석 중",12,muted);root.addView(exposure);
  proInfo=text("",12,gold);root.addView(proInfo);
  applyPro=button("추천 ISO/S 적용",()->{if(manualExposure)restoreAuto();else applyRecommendation();});root.addView(applyPro,new LinearLayout.LayoutParams(-1,dp(40)));
  LinearLayout z=row();for(int i=0;i<4;i++){final int j=i;zoomButtons[i]=button((i==0?"0.6":i==1?"1":i==2?"3":"5")+"×",()->setZoom(zooms[j]));cell(z,zoomButtons[i]);}root.addView(z);zoomText=text("배율은 기기 지원 범위에 따릅니다",11,muted);root.addView(zoomText);
  LinearLayout controls=row();voice=button(speak?"음성 ON":"음성 OFF",()->{speak=!speak;voice.setText(speak?"음성 ON":"음성 OFF");if(!speak&&tts!=null)tts.stop();else say("음성 안내를 시작합니다",true);});cell(controls,voice);evMinus=button("EV −",()->changeEv(-1));cell(controls,evMinus);evPlus=button("EV +",()->changeEv(1));cell(controls,evPlus);root.addView(controls);
  LinearLayout bottom=row();Spinner sp=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,presets);sp.setAdapter(adapter);sp.setSelection(preset);sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> a,View v,int p,long id){preset=p;}public void onNothingSelected(AdapterView<?> a){}});bottom.addView(sp,new LinearLayout.LayoutParams(0,dp(54),1));shutter=button("●  촬영",this::takePhoto);shutter.setTextSize(19);shutter.setTextColor(gold);bottom.addView(shutter,new LinearLayout.LayoutParams(0,dp(62),1));root.addView(bottom);
  if(wide){ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.addView(root,new ScrollView.LayoutParams(-1,-2));outer.addView(scroll,new LinearLayout.LayoutParams(dp(340),-1));}
  else outer.addView(root,new LinearLayout.LayoutParams(-1,-1));
  setContentView(outer);selectModes();updatePro();
  preview.setOnTouchListener((v,event)->{if(event.getAction()==MotionEvent.ACTION_UP&&camera!=null){MeteringPoint point=preview.getMeteringPointFactory().createPoint(event.getX(),event.getY());camera.getCameraControl().startFocusAndMetering(new FocusMeteringAction.Builder(point).build());v.performClick();}return true;});overlay.setClickable(false);
 }
 void selectModes(){for(int i=0;i<6;i++)modeButtons[i].setTextColor(i==mode?gold:ink);precision.setVisibility(mode>=4?View.GONE:View.VISIBLE);proButton.setText(proProfile==0?"야간 PRO":proProfile==1?"PRO 손촬영":"PRO 삼각대");proButton.setTextColor(proProfile==0?ink:gold);}
 void chooseMode(int m){if(changingExposure||busy)return;if(manualExposure)restoreAuto();mode=m;if(m==5&&proProfile==0)proProfile=1;overlay.detected=null;overlay.invalidate();selectModes();advice.setText(modeHint(m));aiState.setText(mode>=4?"풍경 · 구도 분석":"AI · 차량 감지");updatePro();say(modeHint(m),true);}
 void proDialog(){if(changingExposure||busy)return;new android.app.AlertDialog.Builder(this).setTitle("야간 PRO 촬영 설정").setSingleChoiceItems(new String[]{"기본 자동 노출","손촬영 · 야경 / 차량","삼각대 · 도시 야경","삼각대 · 빛 궤적","삼각대 · 별 촬영"},proProfile,(d,i)->{if(manualExposure)restoreAuto();proProfile=i;selectModes();updatePro();d.dismiss();}).setNegativeButton("닫기",null).show();}
 void updatePro(){
  if(proInfo==null||applyPro==null)return;
  proInfo.setVisibility(proProfile==0?View.GONE:View.VISIBLE);applyPro.setVisibility(proProfile==0?View.GONE:View.VISIBLE);
  applyPro.setEnabled(camera!=null&&!changingExposure&&!busy&&(manualExposure||measuredLight));
  applyPro.setText(manualExposure?"자동 노출 복귀":"추천 ISO / 셔터 적용");
  if(proProfile==0)return;
  if(!manualExposure)recommendation=ProGuide.recommend(proProfile,lastLight,lastHighlights);
  if(!measuredLight&&!manualExposure){proInfo.setText("PRO · 밝기 분석 중");return;}
  if(recommendation==null)return;
  String summary=recommendation.description();
  if(manualExposure)summary="적용 요청 ISO "+requestedIso+" · "+ProGuide.shutter(requestedNs)+"\nWB 권장 "+recommendation.wb+"K · "+recommendation.focus+"\n실제 값은 저장 사진 EXIF에서 확인";
  else summary+="\n초기 추천값 · WB/초점은 안내만 제공";
  proInfo.setText(summary);
 }
 void applyRecommendation(){
  if(camera==null||busy||changingExposure||recommendation==null||!measuredLight)return;
  try{
   final androidx.camera.core.Camera active=camera;
   Camera2CameraInfo info=Camera2CameraInfo.from(active.getCameraInfo());
   int[] caps=info.getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES);
   boolean supported=false;if(caps!=null)for(int c:caps)if(c==CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR)supported=true;
   Range<Integer> iso=info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE);
   Range<Long> shutter=info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE);
   if(!supported||iso==null||shutter==null){Toast.makeText(this,"현재 카메라가 수동 노출을 지원하지 않습니다. 추천값을 참고하세요.",Toast.LENGTH_LONG).show();return;}
   requestedIso=iso.clamp(recommendation.iso);requestedNs=shutter.clamp(recommendation.ns);
   CaptureRequestOptions options=new CaptureRequestOptions.Builder().setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE,CaptureRequest.CONTROL_AE_MODE_OFF).setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY,requestedIso).setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME,requestedNs).build();
   changingExposure=true;updatePro();
   ListenableFuture<Void> f=Camera2CameraControl.from(active.getCameraControl()).setCaptureRequestOptions(options);
   f.addListener(()->{changingExposure=false;if(camera!=active||closing)return;try{f.get();manualExposure=true;evMinus.setEnabled(false);evPlus.setEnabled(false);Toast.makeText(this,"수동 노출 요청 완료 · 기기별 적용값은 EXIF 확인",Toast.LENGTH_SHORT).show();}catch(Exception e){manualExposure=false;try{Camera2CameraControl.from(active.getCameraControl()).clearCaptureRequestOptions();}catch(Exception ignored){}Toast.makeText(this,"수동 노출 적용 실패",Toast.LENGTH_LONG).show();}updatePro();},getMainExecutor());
  }catch(Exception e){changingExposure=false;updatePro();Toast.makeText(this,"수동 노출을 사용할 수 없습니다",Toast.LENGTH_LONG).show();}
 }
 void restoreAuto(){if(camera==null){manualExposure=false;changingExposure=false;return;}final androidx.camera.core.Camera active=camera;try{changingExposure=true;updatePro();ListenableFuture<Void> f=Camera2CameraControl.from(active.getCameraControl()).clearCaptureRequestOptions();f.addListener(()->{changingExposure=false;if(camera!=active||closing)return;try{f.get();manualExposure=false;evMinus.setEnabled(true);evPlus.setEnabled(true);}catch(Exception e){Toast.makeText(this,"자동 노출 복귀 실패 · 카메라 재시작 권장",Toast.LENGTH_LONG).show();}updatePro();},getMainExecutor());}catch(Exception e){changingExposure=false;updatePro();}}
 @Override protected void onSaveInstanceState(Bundle b){b.putInt("mode",mode);b.putInt("preset",preset);b.putInt("pro",proProfile);b.putBoolean("voice",speak);super.onSaveInstanceState(b);}
 @Override public void onSensorChanged(SensorEvent e){float x=e.values[0],y=e.values[1];if(Math.hypot(x,y)<2){roll=Float.NaN;}else{switch(getWindowManager().getDefaultDisplay().getRotation()){case Surface.ROTATION_90:{float t=x;x=-y;y=t;break;}case Surface.ROTATION_180:x=-x;y=-y;break;case Surface.ROTATION_270:{float t=x;x=y;y=-t;break;}default:break;}float a=(float)Math.toDegrees(Math.atan2(x,y));if(a>90)a-=180;if(a<-90)a+=180;roll=a;}if(mode>=4&&overlay!=null)overlay.invalidate();}
 @Override public void onAccuracyChanged(Sensor s,int accuracy){}
 @Override protected void onPause(){if(sensors!=null)sensors.unregisterListener(this);if(tts!=null)tts.stop();super.onPause();}
 String modeHint(int m){return new String[]{"앞면과 측면을 함께 보이게 이동 · 실제 각도는 눈으로 확인","뒷면과 측면이 함께 보이게 이동 · 실제 각도는 눈으로 확인","휠을 중앙 십자선에 배치 · 3배부터 시도","카메라를 낮게 들고 수평 유지 · 안전한 위치에서 촬영","수평계와 삼분할선으로 하늘·지면 배치 · 광각 추천","밝은 조명 과노출 주의 · 야간 PRO로 ISO/S 확인"}[m];}
 @Override public void onRequestPermissionsResult(int req,String[] perms,int[] grants){super.onRequestPermissionsResult(req,perms,grants);if(req==42&&grants.length>0&&grants[0]==PackageManager.PERMISSION_GRANTED)startCamera();else status.setText("카메라 권한을 허용해 주세요");}
 void startCamera(){ListenableFuture<ProcessCameraProvider> f=ProcessCameraProvider.getInstance(this);f.addListener(()->{try{ProcessCameraProvider provider=f.get();cameraProvider=provider;if(returningFromAR||closing)return;Preview p=new Preview.Builder().setTargetAspectRatio(AspectRatio.RATIO_4_3).build();p.setSurfaceProvider(preview.getSurfaceProvider());capture=new ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).setTargetAspectRatio(AspectRatio.RATIO_4_3).build();ImageAnalysis a=new ImageAnalysis.Builder().setTargetResolution(new android.util.Size(640,480)).setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build();a.setAnalyzer(analysis,this::analyze);provider.unbindAll();camera=provider.bindToLifecycle(this,CameraSelector.DEFAULT_BACK_CAMERA,p,capture,a);manualExposure=false;changingExposure=false;evMinus.setEnabled(true);evPlus.setEnabled(true);updatePro();camera.getCameraInfo().getZoomState().observe(this,z->{if(z==null)return;zoomText.setText(String.format(Locale.US,"현재 %.2f× · 물리 렌즈 전환은 기기 결정",z.getZoomRatio()));for(int i=0;i<4;i++){zoomButtons[i].setEnabled(zooms[i]>=z.getMinZoomRatio()&&zooms[i]<=z.getMaxZoomRatio());zoomButtons[i].setTextColor(Math.abs(z.getZoomRatio()-zooms[i])<.06?gold:ink);}});}catch(Exception e){status.setText("카메라 연결 실패: "+e.getClass().getSimpleName());}},getMainExecutor());}
 void openPrecision(){if(busy||returningFromAR||changingExposure||mode>=4)return;if(tts!=null)tts.stop();returningFromAR=true;if(cameraProvider!=null)cameraProvider.unbindAll();camera=null;capture=null;manualExposure=false;changingExposure=false;android.content.Intent intent=new android.content.Intent(this,com.vanta.geometry.MainActivity.class);intent.putExtra("mode",mode);startActivity(intent);}
 @Override protected void onResume(){super.onResume();if(sensors!=null&&gravity!=null)sensors.registerListener(this,gravity,SensorManager.SENSOR_DELAY_UI);if(returningFromAR){returningFromAR=false;startCamera();}}
 void setZoom(float z){if(manualExposure||changingExposure){Toast.makeText(this,"자동 노출로 복귀 후 배율 변경",Toast.LENGTH_SHORT).show();return;}if(camera!=null){ZoomState s=camera.getCameraInfo().getZoomState().getValue();if(s!=null&&z>=s.getMinZoomRatio()&&z<=s.getMaxZoomRatio())camera.getCameraControl().setZoomRatio(z);}}
 void changeEv(int d){if(camera==null||manualExposure||changingExposure)return;ExposureState s=camera.getCameraInfo().getExposureState();if(!s.isExposureCompensationSupported())return;int x=Math.max(s.getExposureCompensationRange().getLower(),Math.min(s.getExposureCompensationRange().getUpper(),s.getExposureCompensationIndex()+d));camera.getCameraControl().setExposureCompensationIndex(x);Toast.makeText(this,String.format(Locale.US,"EV %+.2f",x*s.getExposureCompensationStep().floatValue()),Toast.LENGTH_SHORT).show();}
 void analyze(ImageProxy image){Bitmap raw=null, upright=null;MPImage mp=null;try{long now=SystemClock.elapsedRealtime();if(now-lastFrame<450)return;lastFrame=now;raw=image.toBitmap();Matrix matrix=new Matrix();matrix.postRotate(image.getImageInfo().getRotationDegrees());upright=Bitmap.createBitmap(raw,0,0,raw.getWidth(),raw.getHeight(),matrix,true);int w=upright.getWidth(),h=upright.getHeight();float light=luma(upright),highlights=highlightFraction(upright);RectF best=null;float bestScore=0;if(mode<4&&detector!=null){mp=new BitmapImageBuilder(upright).build();for(var detection:detector.detect(mp).detections()){for(var category:detection.categories()){String name=category.categoryName().toLowerCase(Locale.ROOT);if(!name.equals("car")&&!name.equals("truck")&&!name.equals("bus"))continue;RectF b=detection.boundingBox();float score=category.score()*b.width()*b.height();if(score>bestScore){bestScore=score;best=new RectF(b.left/w,b.top/h,b.right/w,b.bottom/h);}}}}final RectF found=best;final float brightness=light;runOnUiThread(()->renderAnalysis(found,brightness,highlights,w,h));}catch(Exception e){runOnUiThread(()->aiState.setText("프레임 분석 오류 · 수동 가이드"));}finally{if(mp!=null)mp.close();if(upright!=null&&upright!=raw)upright.recycle();if(raw!=null)raw.recycle();image.close();}}
 static float luma(Bitmap b){double sum=0;int count=0;for(int y=0;y<b.getHeight();y+=Math.max(1,b.getHeight()/32))for(int x=0;x<b.getWidth();x+=Math.max(1,b.getWidth()/32)){int p=b.getPixel(x,y);sum+=.2126*Color.red(p)+.7152*Color.green(p)+.0722*Color.blue(p);count++;}return (float)(sum/Math.max(1,count)/255);}
 static float highlightFraction(Bitmap b){int high=0,n=0;for(int y=0;y<b.getHeight();y+=Math.max(1,b.getHeight()/32))for(int x=0;x<b.getWidth();x+=Math.max(1,b.getWidth()/32)){int p=b.getPixel(x,y);if(Math.max(Color.red(p),Math.max(Color.green(p),Color.blue(p)))>=248)high++;n++;}return high/(float)Math.max(n,1);}
 void renderAnalysis(RectF box,float l,float highlights,int w,int h){if(closing||returningFromAR)return;lastLight=l;lastHighlights=highlights;measuredLight=true;updatePro();if(mode>=4){overlay.detected=null;overlay.imageW=w;overlay.imageH=h;overlay.invalidate();boolean level=Float.isFinite(roll)&&Math.abs(roll)<=2;String levelText=!Float.isFinite(roll)?"수평계 대기":String.format(Locale.KOREA,"기울기 %.1f° · %s",Math.abs(roll),level?"수평 양호":"카메라 수평 조정");status.setText(levelText);lensTip.setText(mode==5||l<.22?"추천 1× · 저조도 메인 렌즈":"추천 0.6× / 1× · 넓은 풍경, 3× · 원경 압축");exposure.setText(mode==5?"야경 · 밝은 간판과 가로등의 노출 주의":highlights>.10?"밝은 영역 많음 · 하이라이트 확인":"삼분할선에 지평선 또는 주요 피사체 배치");say(!Float.isFinite(roll)?"삼분할 구도를 확인하세요":level?"수평 구도가 좋습니다":"카메라 수평을 맞춰 주세요",false);return;}overlay.detected=box;overlay.imageW=w;overlay.imageH=h;overlay.invalidate();String msg;float recommendation=1;ZoomState zs=camera==null?null:camera.getCameraInfo().getZoomState().getValue();float z=zs==null?1:zs.getZoomRatio();if(box==null){msg=mode==2?"휠을 중앙에 맞춰 주세요":"차량 전체를 화면에 넣어 주세요";recommendation=mode==2?3:1;}else{float fill=box.width();if(mode==2){msg="차량 감지 · 휠 위치는 직접 맞춰 주세요";recommendation=3;}else if(box.left<.035||box.right>.965||box.top<.035||box.bottom>.965){msg="차량이 잘립니다. 조금 뒤로 이동하세요";recommendation=fill>.85?.6f:1;}else if(box.centerX()<.39){msg="카메라를 왼쪽으로 조금 돌리세요";recommendation=z;}else if(box.centerX()>.61){msg="카메라를 오른쪽으로 조금 돌리세요";recommendation=z;}else if(fill<.48){msg="조금 가까이 이동하거나 배율을 높이세요";recommendation=z<1.5?3:5;}else{msg="차량 배치 양호 · 각도와 수평을 확인하세요";recommendation=z>=2.5?3:1;}}
 if(l<.22&&mode!=2)recommendation=1; if(zs!=null&&(recommendation<zs.getMinZoomRatio()||recommendation>zs.getMaxZoomRatio()))recommendation=1;status.setText(msg);lensTip.setText(String.format(Locale.US,"추천 %.1f×  |  %s",recommendation,l<.22?"저조도: 1배 우선":"배율은 거리·프레임 기준"));exposure.setText(l<.14?"매우 어두움 · 삼각대 1/4~1초 / ISO 100~400":l<.32?"저조도 · 손촬영 1/30~1/60초 / ISO 400~1600": "밝기 양호 · 1/125초 이상 / ISO 50~200 권장");say(msg,false);}
 void say(String msg,boolean force){if(!speak||!ready||tts==null)return;long now=SystemClock.elapsedRealtime();if(!force&&(now-lastSpeech<4500||msg.equals(previousSpeech)))return;lastSpeech=now;previousSpeech=msg;tts.speak(msg,TextToSpeech.QUEUE_FLUSH,null,"vanta-"+now);}
 void takePhoto(){if(capture==null||busy||changingExposure)return;busy=true;shutter.setEnabled(false);updatePro();final int p=preset;File file=new File(getCacheDir(),"capture-"+System.currentTimeMillis()+".jpg");capture.takePicture(new ImageCapture.OutputFileOptions.Builder(file).build(),io,new ImageCapture.OnImageSavedCallback(){public void onImageSaved(ImageCapture.OutputFileResults output){String stamp=String.valueOf(System.currentTimeMillis());try{saveOriginal(file,"VANTA_"+stamp+"_original.jpg");if(p!=0)saveGrade(file,p,"VANTA_"+stamp+"_"+presets[p]+".jpg");finishPhoto(p==0?"원본 저장 완료":"원본 + 보정본 저장 완료");}catch(Exception e){finishPhoto("저장/보정 오류 · 갤러리 원본 확인");}finally{file.delete();}}public void onError(ImageCaptureException e){file.delete();finishPhoto("촬영 실패: "+e.getMessage());}});}
 void finishPhoto(String s){runOnUiThread(()->{busy=false;shutter.setEnabled(true);updatePro();Toast.makeText(this,s,Toast.LENGTH_LONG).show();});}
 Uri newPhoto(String name)throws IOException{ContentValues v=new ContentValues();v.put(MediaStore.Images.Media.DISPLAY_NAME,name);v.put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg");v.put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/VANTA Camera");v.put(MediaStore.Images.Media.IS_PENDING,1);Uri uri=getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,v);if(uri==null)throw new IOException("MediaStore insert failed");return uri;}
 void publish(Uri uri){ContentValues v=new ContentValues();v.put(MediaStore.Images.Media.IS_PENDING,0);getContentResolver().update(uri,v,null,null);}
 void saveOriginal(File f,String name)throws IOException{Uri u=newPhoto(name);try{try(InputStream in=new FileInputStream(f);OutputStream out=getContentResolver().openOutputStream(u)){if(out==null)throw new IOException("output");byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);}publish(u);}catch(Exception e){getContentResolver().delete(u,null,null);throw new IOException(e);}}
 void saveGrade(File f,int p,String name)throws IOException{BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeFile(f.getPath(),o);o.inSampleSize=1;while((long)o.outWidth*o.outHeight/o.inSampleSize/o.inSampleSize>20000000)o.inSampleSize*=2;o.inJustDecodeBounds=false;Bitmap src=BitmapFactory.decodeFile(f.getPath(),o);if(src==null)throw new IOException("decode");Bitmap result=null;Uri u=null;try{int orient=new ExifInterface(f.getPath()).getAttributeInt(ExifInterface.TAG_ORIENTATION,1);Matrix rot=new Matrix();switch(orient){case 2:rot.setScale(-1,1);break;case 3:rot.setRotate(180);break;case 4:rot.setScale(1,-1);break;case 5:rot.setRotate(90);rot.postScale(-1,1);break;case 6:rot.setRotate(90);break;case 7:rot.setRotate(-90);rot.postScale(-1,1);break;case 8:rot.setRotate(-90);break;}Bitmap rotated=Bitmap.createBitmap(src,0,0,src.getWidth(),src.getHeight(),rot,true);if(rotated!=src){src.recycle();src=rotated;}float l=luma(src);float sat=new float[]{1,1.08f,.94f,.82f,.92f}[p];float c=new float[]{1,1.04f,1.10f,1.12f,1.03f}[p];float lift=Math.max(-8,Math.min(24,(.42f-l)*52));float offset=128*(1-c)+lift;float r=p==2?9:p==3?-5:0,b=p==2?-9:p==3?8:0;ColorMatrix cm=new ColorMatrix();cm.setSaturation(sat);cm.postConcat(new ColorMatrix(new float[]{c,0,0,0,offset+r,0,c,0,0,offset,0,0,c,0,offset+b,0,0,0,1,0}));result=Bitmap.createBitmap(src.getWidth(),src.getHeight(),Bitmap.Config.ARGB_8888);Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);paint.setColorFilter(new ColorMatrixColorFilter(cm));new Canvas(result).drawBitmap(src,0,0,paint);u=newPhoto(name);try(OutputStream out=getContentResolver().openOutputStream(u)){if(out==null||!result.compress(Bitmap.CompressFormat.JPEG,95,out))throw new IOException("encode");}publish(u);}catch(Exception e){if(u!=null)getContentResolver().delete(u,null,null);throw new IOException(e);}finally{src.recycle();if(result!=null)result.recycle();}}
 @Override protected void onDestroy(){closing=true;if(tts!=null){tts.stop();tts.shutdown();}analysis.execute(()->{if(detector!=null)detector.close();});analysis.shutdown();io.shutdown();super.onDestroy();}
 class Guide extends View{Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);RectF detected;int imageW=3,imageH=4;Guide(){super(MainActivity.this);}protected void onDraw(Canvas canvas){super.onDraw(canvas);float scale=Math.min(getWidth()/(float)imageW,getHeight()/(float)imageH);float w=imageW*scale,h=imageH*scale,x=(getWidth()-w)/2,y=(getHeight()-h)/2;p.setStrokeWidth(dp(1));p.setStyle(Paint.Style.STROKE);p.setColor(0x70ffffff);for(int i=1;i<3;i++){canvas.drawLine(x+w*i/3,y,x+w*i/3,y+h,p);canvas.drawLine(x,y+h*i/3,x+w,y+h*i/3,p);}if(mode>=4){if(Float.isFinite(roll)){p.setColor(Math.abs(roll)<=2?0xff8ce0bc:gold);p.setStrokeWidth(dp(2));canvas.save();canvas.rotate(roll,x+w/2,y+h/2);canvas.drawLine(x+w*.32f,y+h*.5f,x+w*.68f,y+h*.5f,p);canvas.restore();}return;}p.setColor(gold);p.setStrokeWidth(dp(2));RectF target=mode==2?new RectF(x+w*.22f,y+h*.28f,x+w*.78f,y+h*.72f):new RectF(x+w*.08f,y+h*.32f,x+w*.92f,y+h*.78f);canvas.drawRoundRect(target,dp(10),dp(10),p);if(mode==2){canvas.drawLine(target.centerX()-dp(12),target.centerY(),target.centerX()+dp(12),target.centerY(),p);canvas.drawLine(target.centerX(),target.centerY()-dp(12),target.centerX(),target.centerY()+dp(12),p);}if(detected!=null){p.setColor(0xff8ce0bc);canvas.drawRect(x+detected.left*w,y+detected.top*h,x+detected.right*w,y+detected.bottom*h,p);}}}
}
