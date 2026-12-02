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
import com.google.mediapipe.tasks.core.Delegate;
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
 boolean guideVisible=true,histVisible=false; Button guideToggle,timerButton,rawButton,nrButton; boolean rawMode=false, rawSupported=false, nightNR=true, binding=false; volatile String backend="AI 준비 중"; androidx.camera.core.CameraInfo observedInfo; int timerSeconds=0; boolean countdown=false; final Handler mainHandler=new Handler(Looper.getMainLooper()); int proProfile=0; float lastLight=.3f,lastHighlights=0; boolean measuredLight=false, manualExposure=false, changingExposure=false;
 int requestedIso; long requestedNs; ProGuide.Setting recommendation;
 androidx.camera.core.Camera camera; ImageCapture capture; ProcessCameraProvider cameraProvider; boolean returningFromAR=false; ObjectDetector detector; TextToSpeech tts;
 volatile int mode=0, preset=1; volatile RectF trackingBox; volatile String trackingLabel=""; int stableFrames=0; volatile boolean speak=true, ready=false, busy=false, closing=false; long lastFrame, lastSpeech; String previousSpeech="";
 final String[] modes={"전면 45°","후면 45°","휠 강조","로우앵글","풍경","야경","일반 AI"}, presets={"원본","내추럴","시네마 웜","쿨 메탈","야간"};
 final float[] zooms={.6f,1,3,5}; final Button[] zoomButtons=new Button[4]; final Button[] modeButtons=new Button[7];
 @Override public void onCreate(Bundle state){ super.onCreate(state); getWindow().setStatusBarColor(bg); getWindow().setNavigationBarColor(bg); getWindow().getDecorView().setSystemUiVisibility(0); getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  if(state!=null){mode=state.getInt("mode",0);preset=state.getInt("preset",1);proProfile=state.getInt("pro",0);speak=state.getBoolean("voice",true);guideVisible=state.getBoolean("guide",true);histVisible=state.getBoolean("hist",false);timerSeconds=state.getInt("timer",0);}
  sensors=(SensorManager)getSystemService(SENSOR_SERVICE);if(sensors!=null){gravity=sensors.getDefaultSensor(Sensor.TYPE_GRAVITY);if(gravity==null)gravity=sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);}
  makeUi();
  tts=new TextToSpeech(this, result->{ if(result==TextToSpeech.SUCCESS && tts!=null){int lang=tts.setLanguage(Locale.KOREAN); ready=lang>=TextToSpeech.LANG_AVAILABLE; } });
  analysis.execute(()->initDetector(true));watchThermal();
  if(checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED) startCamera(); else requestPermissions(new String[]{Manifest.permission.CAMERA},42);
 }
 ObjectDetector buildDetector(Delegate d){return ObjectDetector.createFromOptions(this,ObjectDetector.ObjectDetectorOptions.builder().setBaseOptions(BaseOptions.builder().setModelAssetPath("efficientdet.tflite").setDelegate(d).build()).setScoreThreshold(.35f).setMaxResults(8).build());}
 void initDetector(boolean gpu){try{detector=buildDetector(gpu?Delegate.GPU:Delegate.CPU);backend=gpu?"Lite2 · GPU 요청":"Lite2 · CPU";}catch(Exception e){if(gpu){initDetector(false);return;}detector=null;backend="AI 사용 불가";}runOnUiThread(()->{if(!closing)aiState.setText(backend);});}
 int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);} TextView text(String s,int sp,int color){TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(sp);t.setPadding(dp(5),dp(3),dp(5),dp(3));return t;}
 Button button(String s,Runnable r){Button b=new Button(this);b.setText(s);b.setTextSize(12);b.setTextColor(ink);b.setAllCaps(false);b.setPadding(dp(4),0,dp(4),0);b.setMinWidth(0);b.setMinimumWidth(0);b.setOnClickListener(v->r.run());return b;}
 LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
 void cell(LinearLayout l,View v){l.addView(v,new LinearLayout.LayoutParams(0,dp(46),1));}
 android.app.Dialog moreDialog;
 android.graphics.drawable.GradientDrawable round(int color,int radius){android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
 Button flat(String value,Runnable action){Button b=button(value,action);b.setBackground(round(Color.TRANSPARENT,20));b.setMinHeight(0);b.setMinimumHeight(0);b.setPadding(dp(10),0,dp(10),0);return b;}
 void makeUi(){
  boolean wide=getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE;
  getWindow().setStatusBarColor(Color.BLACK);getWindow().setNavigationBarColor(Color.BLACK);
  LinearLayout outer=new LinearLayout(this);outer.setOrientation(wide?0:1);outer.setBackgroundColor(Color.BLACK);
  outer.setOnApplyWindowInsetsListener((v,insets)->{android.graphics.Insets ins=insets.getInsets(WindowInsets.Type.systemBars());v.setPadding(ins.left,ins.top,ins.right,ins.bottom);return insets;});
  LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setBackgroundColor(Color.BLACK);
    LinearLayout header=row();aiState=text("AI 초기화 중",12,gold);aiState.setMaxLines(2);aiState.setOnClickListener(v->new android.app.AlertDialog.Builder(this).setTitle("AI 진단 · 현재 스냅샷").setMessage((mode==4||mode==5)?semanticStatus:backend).setNeutralButton("복사",(d,i)->{android.content.ClipboardManager cm=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);if(cm!=null)cm.setPrimaryClip(android.content.ClipData.newPlainText("VANTA AI",(mode==4||mode==5)?semanticStatus:backend));}).setPositiveButton("닫기",null).show());header.addView(aiState,new LinearLayout.LayoutParams(0,dp(44),1));guideToggle=flat(guideVisible?"구도 ON":"구도 OFF",()->{guideVisible=!guideVisible;guideToggle.setText(guideVisible?"구도 ON":"구도 OFF");overlay.invalidate();});header.addView(guideToggle,new LinearLayout.LayoutParams(dp(75),dp(40)));
  root.addView(header,new LinearLayout.LayoutParams(-1,dp(44)));
  FrameLayout view=new FrameLayout(this);preview=new PreviewView(this);preview.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);preview.setScaleType(PreviewView.ScaleType.FIT_CENTER);view.addView(preview,new FrameLayout.LayoutParams(-1,-1));overlay=new Guide();view.addView(overlay,new FrameLayout.LayoutParams(-1,-1));
  status=text("",14,gold);status.setGravity(Gravity.CENTER);status.setBackground(round(0xd9101318,12));status.setVisibility(View.GONE);view.addView(status,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));
  if(wide){AspectFrame frame=new AspectFrame(this,true);frame.addView(view,new FrameLayout.LayoutParams(-1,-1));outer.addView(frame,new LinearLayout.LayoutParams(0,-1,1));}else root.addView(view,new LinearLayout.LayoutParams(-1,0,1));
  LinearLayout zoomBar=row();zoomBar.setGravity(Gravity.CENTER);LinearLayout z=row();z.setBackground(round(0xff24262a,32));for(int i=0;i<4;i++){final int j=i;zoomButtons[i]=flat(i==0?".6":i==1?"1×":i==2?"3":"5",()->setZoom(zooms[j]));zoomButtons[i].setTextSize(15);z.addView(zoomButtons[i],new LinearLayout.LayoutParams(dp(48),dp(40)));}zoomBar.addView(z,new LinearLayout.LayoutParams(-2,-2));Button more=flat("•••",this::showMore);more.setTextSize(18);more.setContentDescription("더보기");more.setBackground(round(0xff24262a,24));LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(dp(44),dp(40));mp.leftMargin=dp(10);zoomBar.addView(more,mp);root.addView(zoomBar,new LinearLayout.LayoutParams(-1,dp(50)));
  LinearLayout bottom=row();bottom.setGravity(Gravity.CENTER);bottom.setPadding(dp(14),0,dp(14),0);Button gallery=flat("갤러리",this::openLastPhoto);gallery.setBackground(round(0xff24262a,26));bottom.addView(gallery,new LinearLayout.LayoutParams(dp(64),dp(48)));bottom.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));shutter=flat("",this::requestPhoto);shutter.setContentDescription("사진 촬영");shutter.setTextSize(20);shutter.setTextColor(Color.BLACK);shutter.setBackground(round(Color.WHITE,100));bottom.addView(shutter,new LinearLayout.LayoutParams(dp(72),dp(72)));bottom.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));Button settings=flat("동영상",this::openNightVideo);settings.setBackground(round(0xff24262a,26));bottom.addView(settings,new LinearLayout.LayoutParams(dp(64),dp(48)));root.addView(bottom,new LinearLayout.LayoutParams(-1,dp(82)));
  HorizontalScrollView modeScroll=new HorizontalScrollView(this);modeScroll.setHorizontalScrollBarEnabled(false);modeScroll.setFillViewport(true);LinearLayout modesRow=row();modesRow.setGravity(Gravity.CENTER);for(int i:new int[]{6,0,1,2,3,4,5}){final int j=i;modeButtons[i]=flat(modes[i],()->chooseMode(j));modeButtons[i].setTextSize(14);modesRow.addView(modeButtons[i],new LinearLayout.LayoutParams(-2,dp(44)));}modeScroll.addView(modesRow,new HorizontalScrollView.LayoutParams(-2,-1));root.addView(modeScroll,new LinearLayout.LayoutParams(-1,dp(44)));
  moreDialog=new android.app.Dialog(this);ScrollView scroll=new ScrollView(this);LinearLayout panel=new LinearLayout(this);panel.setOrientation(1);panel.setPadding(dp(12),dp(12),dp(12),dp(16));panel.setBackground(round(0xff191b1f,24));scroll.addView(panel,new ScrollView.LayoutParams(-1,-2));moreDialog.setContentView(scroll);
  LinearLayout heading=row();heading.addView(text("더보기 · VANTA FRAME",17,ink),new LinearLayout.LayoutParams(0,-2,1));heading.addView(flat("닫기",()->moreDialog.dismiss()));panel.addView(heading);
  LinearLayout mode1=row();for(int i:new int[]{0,1,2,3}){final int j=i;cell(mode1,button(modes[i],()->{chooseMode(j);moreDialog.dismiss();}));}panel.addView(mode1);LinearLayout mode2=row();for(int i:new int[]{4,5,6}){final int j=i;cell(mode2,button(modes[i],()->{chooseMode(j);moreDialog.dismiss();}));}panel.addView(mode2);panel.addView(button("야간 동영상 · NIGHT DRIVE",()->{moreDialog.dismiss();openNightVideo();}),new LinearLayout.LayoutParams(-1,dp(48)));
  LinearLayout special=row();precision=button("AR 정밀 측정",()->{moreDialog.dismiss();openPrecision();});cell(special,precision);proButton=button("야간 PRO",()->{moreDialog.dismiss();proDialog();});cell(special,proButton);panel.addView(special);
  advice=text(modeHint(mode),12,ink);panel.addView(advice);lensTip=text("추천 렌즈 1×",12,ink);panel.addView(lensTip);exposure=text("노출 분석 중",12,muted);panel.addView(exposure);zoomText=text("배율은 기기 지원 범위에 따릅니다",11,muted);panel.addView(zoomText);
  proInfo=text("",12,gold);panel.addView(proInfo);applyPro=button("추천 ISO/S 적용",()->{if(manualExposure)restoreAuto();else applyRecommendation();});panel.addView(applyPro,new LinearLayout.LayoutParams(-1,dp(40)));
    LinearLayout controls=row();voice=button(speak?"음성 ON":"음성 OFF",()->{speak=!speak;voice.setText(speak?"음성 ON":"음성 OFF");if(!speak&&tts!=null)tts.stop();else say("음성 안내를 시작합니다",true);});cell(controls,voice);evMinus=button("EV −",()->changeEv(-1));cell(controls,evMinus);evPlus=button("EV +",()->changeEv(1));cell(controls,evPlus);panel.addView(controls);LinearLayout tools=row();timerButton=button(timerSeconds==0?"타이머 OFF":"타이머 "+timerSeconds+"초",()->{if(countdown||busy)return;timerSeconds=timerSeconds==0?2:timerSeconds==2?5:0;timerButton.setText(timerSeconds==0?"타이머 OFF":"타이머 "+timerSeconds+"초");});cell(tools,timerButton);Button histogram=button(histVisible?"히스토그램 ON":"히스토그램 OFF",()->{});histogram.setOnClickListener(v->{histVisible=!histVisible;histogram.setText(histVisible?"히스토그램 ON":"히스토그램 OFF");overlay.invalidate();});cell(tools,histogram);panel.addView(tools);LinearLayout quality=row();rawButton=button("JPEG",()->{if(binding||busy||countdown||changingExposure||!rawSupported)return;rawMode=!rawMode;startCamera();});rawButton.setEnabled(false);cell(quality,rawButton);nrButton=button(nightNR?"야간 NR ON":"야간 NR OFF",()->{nightNR=!nightNR;nrButton.setText(nightNR?"야간 NR ON":"야간 NR OFF");});cell(quality,nrButton);panel.addView(quality);
    LinearLayout filters=row();Spinner sp=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,presets);sp.setAdapter(adapter);sp.setSelection(preset);sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> a,View v,int p,long id){preset=p;}public void onNothingSelected(AdapterView<?> a){}});filters.addView(sp,new LinearLayout.LayoutParams(0,dp(54),1));panel.addView(filters);
  if(wide)outer.addView(root,new LinearLayout.LayoutParams(dp(300),-1));else outer.addView(root,new LinearLayout.LayoutParams(-1,-1));
  setContentView(outer);selectModes();updatePro();modeScroll.post(()->{View selected=modeButtons[mode];modeScroll.smoothScrollTo(Math.max(0,selected.getLeft()-(modeScroll.getWidth()-selected.getWidth())/2),0);});
  preview.setOnTouchListener((v,event)->{if(event.getAction()==MotionEvent.ACTION_UP&&camera!=null){MeteringPoint point=preview.getMeteringPointFactory().createPoint(event.getX(),event.getY());camera.getCameraControl().startFocusAndMetering(new FocusMeteringAction.Builder(point).build());v.performClick();}return true;});overlay.setClickable(false);
 }
 void openNightVideo(){if(binding||busy||countdown||returningFromAR||changingExposure)return;if(tts!=null)tts.stop();returningFromAR=true;if(cameraProvider!=null)cameraProvider.unbindAll();camera=null;capture=null;manualExposure=false;changingExposure=false;startActivity(new android.content.Intent(this,NightVideoActivity.class));}
 void showMore(){if(isFinishing()||moreDialog==null)return;moreDialog.show();Window w=moreDialog.getWindow();if(w!=null){w.setBackgroundDrawableResource(android.R.color.transparent);w.setGravity(Gravity.BOTTOM);w.setLayout(-1,Math.min(dp(640),(int)(getResources().getDisplayMetrics().heightPixels*.78f)));w.setDimAmount(.20f);}}
 void openLastPhoto(){String last=getPreferences(MODE_PRIVATE).getString("lastPhoto",null);try{android.content.Intent i=new android.content.Intent(android.content.Intent.ACTION_VIEW);if(last!=null){Uri u=Uri.parse(last);String type=getContentResolver().getType(u);i.setDataAndType(u,type==null?"image/*":type);i.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);}else i.setDataAndType(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,"image/*");startActivity(i);}catch(Exception e){Toast.makeText(this,"갤러리 앱에서 Pictures/VANTA Camera 폴더를 확인하세요",Toast.LENGTH_LONG).show();}}
 void selectModes(){for(int i=0;i<7;i++)modeButtons[i].setTextColor(i==mode?gold:ink);precision.setVisibility(mode>=4?View.GONE:View.VISIBLE);proButton.setText(proProfile==0?"야간 PRO":proProfile==1?"PRO 손촬영":"PRO 삼각대");proButton.setTextColor(proProfile==0?ink:gold);}
 void chooseMode(int m){if(changingExposure||busy||countdown)return;if(manualExposure)restoreAuto();mode=m;overlay.thirds=null;overlay.scene=null;lastSceneKind=0;trackingBox=null;trackingLabel="";stableFrames=0;overlay.resetAim();if(m==5&&proProfile==0)proProfile=1;overlay.detected=null;overlay.horizon=null;overlay.message="구도 분석 중";overlay.invalidate();selectModes();advice.setText(modeHint(m));aiState.setText(backend);updatePro();say(modeHint(m),true);}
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
 @Override protected void onSaveInstanceState(Bundle b){b.putInt("mode",mode);b.putInt("preset",preset);b.putInt("pro",proProfile);b.putBoolean("voice",speak);b.putBoolean("guide",guideVisible);b.putBoolean("hist",histVisible);b.putInt("timer",timerSeconds);super.onSaveInstanceState(b);}
 @Override public void onSensorChanged(SensorEvent e){float x=e.values[0],y=e.values[1];if(Math.hypot(x,y)<2){roll=Float.NaN;}else{switch(getWindowManager().getDefaultDisplay().getRotation()){case Surface.ROTATION_90:{float t=x;x=-y;y=t;break;}case Surface.ROTATION_180:x=-x;y=-y;break;case Surface.ROTATION_270:{float t=x;x=y;y=-t;break;}default:break;}float a=(float)Math.toDegrees(Math.atan2(x,y));if(a>90)a-=180;if(a<-90)a+=180;roll=a;}if(mode>=4&&overlay!=null)overlay.invalidate();}
 @Override public void onAccuracyChanged(Sensor s,int accuracy){}
 @Override protected void onPause(){if(sensors!=null)sensors.unregisterListener(this);mainHandler.removeCallbacksAndMessages(null);countdown=false;if(shutter!=null&&!busy){shutter.setEnabled(true);shutter.setText("");}if(tts!=null)tts.stop();super.onPause();}
 String modeHint(int m){return new String[]{"앞면과 측면을 함께 보이게 이동 · 실제 각도는 눈으로 확인","뒷면과 측면이 함께 보이게 이동 · 실제 각도는 눈으로 확인","휠을 중앙 십자선에 배치 · 3배부터 시도","카메라를 낮게 들고 수평 유지 · 안전한 위치에서 촬영","수평계와 삼분할선으로 하늘·지면 배치 · 광각 추천","밝은 조명 과노출 주의 · 야간 PRO로 ISO/S 확인","사람·동물·물체 인식 · 삼분할 교차점에 배치"}[m];}
 @Override public void onRequestPermissionsResult(int req,String[] perms,int[] grants){super.onRequestPermissionsResult(req,perms,grants);if(req==42&&grants.length>0&&grants[0]==PackageManager.PERMISSION_GRANTED)startCamera();else {status.setVisibility(View.VISIBLE);status.setText("카메라 권한을 허용해 주세요");}}
 void startCamera(){ListenableFuture<ProcessCameraProvider> f=ProcessCameraProvider.getInstance(this);f.addListener(()->{try{ProcessCameraProvider provider=f.get();cameraProvider=provider;if(returningFromAR||closing)return;binding=true;capture=null;rawButton.setEnabled(false);shutter.setEnabled(false);androidx.camera.core.CameraInfo selected=provider.getCameraInfo(CameraSelector.DEFAULT_BACK_CAMERA);rawSupported=ImageCapture.getImageCaptureCapabilities(selected).getSupportedOutputFormats().contains(ImageCapture.OUTPUT_FORMAT_RAW);if(!rawSupported)rawMode=false;boolean wide=getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE&&!rawMode;int ratio=wide?AspectRatio.RATIO_16_9:AspectRatio.RATIO_4_3;int rotation=getWindowManager().getDefaultDisplay().getRotation();preview.setScaleType(wide?PreviewView.ScaleType.FILL_CENTER:PreviewView.ScaleType.FIT_CENTER);overlay.imageW=wide?16:rawMode&&getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE?4:3;overlay.imageH=wide?9:rawMode&&getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE?3:4;overlay.invalidate();Preview p=new Preview.Builder().setTargetAspectRatio(ratio).setTargetRotation(rotation).build();p.setSurfaceProvider(preview.getSurfaceProvider());ImageCapture.Builder cb=new ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).setTargetAspectRatio(ratio).setTargetRotation(rotation);if(rawMode)cb.setOutputFormat(ImageCapture.OUTPUT_FORMAT_RAW);capture=cb.build();ImageAnalysis a=new ImageAnalysis.Builder().setTargetResolution(wide?new android.util.Size(640,360):new android.util.Size(640,480)).setTargetRotation(rotation).setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build();a.setAnalyzer(analysis,this::analyze);provider.unbindAll();if(wide){ViewPort vp=new ViewPort.Builder(new android.util.Rational(16,9),rotation).setScaleType(ViewPort.FILL_CENTER).build();camera=provider.bindToLifecycle(this,CameraSelector.DEFAULT_BACK_CAMERA,new UseCaseGroup.Builder().setViewPort(vp).addUseCase(p).addUseCase(capture).addUseCase(a).build());}else camera=provider.bindToLifecycle(this,CameraSelector.DEFAULT_BACK_CAMERA,p,capture,a);binding=false;status.setVisibility(View.GONE);rawButton.setEnabled(rawSupported);rawButton.setText(rawMode?"RAW DNG":rawSupported?"JPEG":"JPEG · RAW 미지원");shutter.setEnabled(true);manualExposure=false;changingExposure=false;evMinus.setEnabled(true);evPlus.setEnabled(true);updatePro();if(observedInfo!=null)observedInfo.getZoomState().removeObservers(this);observedInfo=camera.getCameraInfo();observedInfo.getZoomState().observe(this,z->{if(z==null)return;zoomText.setText(String.format(Locale.US,"현재 %.2f× · 물리 렌즈 전환은 기기 결정",z.getZoomRatio()));for(int i=0;i<4;i++){zoomButtons[i].setEnabled(zooms[i]>=z.getMinZoomRatio()&&zooms[i]<=z.getMaxZoomRatio());boolean selectedZoom=Math.abs(z.getZoomRatio()-zooms[i])<.06;zoomButtons[i].setTextColor(selectedZoom?Color.WHITE:ink);zoomButtons[i].setBackground(round(selectedZoom?0xff4a4d52:Color.TRANSPARENT,22));}});}catch(Exception e){binding=false;capture=null;if(rawMode&&!closing){rawMode=false;Toast.makeText(this,"RAW 동시 분석 세션 미지원 · JPEG로 복귀",Toast.LENGTH_LONG).show();startCamera();return;}rawButton.setEnabled(false);status.setVisibility(View.VISIBLE);status.setText("카메라 연결 실패: "+e.getClass().getSimpleName());}},getMainExecutor());}
 void openPrecision(){if(binding||busy||countdown||returningFromAR||changingExposure||mode>=4)return;if(tts!=null)tts.stop();returningFromAR=true;if(cameraProvider!=null)cameraProvider.unbindAll();camera=null;capture=null;manualExposure=false;changingExposure=false;android.content.Intent intent=new android.content.Intent(this,com.vanta.geometry.MainActivity.class);intent.putExtra("mode",mode);startActivity(intent);}
 @Override protected void onResume(){super.onResume();if(sensors!=null&&gravity!=null)sensors.registerListener(this,gravity,SensorManager.SENSOR_DELAY_UI);if(returningFromAR){returningFromAR=false;startCamera();}}
 void setZoom(float z){if(manualExposure||changingExposure){Toast.makeText(this,"자동 노출로 복귀 후 배율 변경",Toast.LENGTH_SHORT).show();return;}if(camera!=null){ZoomState s=camera.getCameraInfo().getZoomState().getValue();if(s!=null&&z>=s.getMinZoomRatio()&&z<=s.getMaxZoomRatio())camera.getCameraControl().setZoomRatio(z);}}
 void changeEv(int d){if(camera==null||manualExposure||changingExposure)return;ExposureState s=camera.getCameraInfo().getExposureState();if(!s.isExposureCompensationSupported())return;int x=Math.max(s.getExposureCompensationRange().getLower(),Math.min(s.getExposureCompensationRange().getUpper(),s.getExposureCompensationIndex()+d));camera.getCameraControl().setExposureCompensationIndex(x);Toast.makeText(this,String.format(Locale.US,"EV %+.2f",x*s.getExposureCompensationStep().floatValue()),Toast.LENGTH_SHORT).show();}
 void analyze(ImageProxy image){Bitmap raw=null, upright=null;MPImage mp=null;try{long now=SystemClock.elapsedRealtime();if(now-lastFrame<(mode==4||mode==5?semanticDelay:objectDelay()))return;lastFrame=now;raw=image.toBitmap();Rect crop=image.getCropRect();if(raw.getWidth()==image.getWidth()&&raw.getHeight()==image.getHeight()&&crop.width()>0&&crop.height()>0&&crop.left>=0&&crop.top>=0&&crop.right<=raw.getWidth()&&crop.bottom<=raw.getHeight()&&(crop.width()!=raw.getWidth()||crop.height()!=raw.getHeight())){Bitmap clipped=Bitmap.createBitmap(raw,crop.left,crop.top,crop.width(),crop.height());if(clipped!=raw){raw.recycle();raw=clipped;}}Matrix matrix=new Matrix();matrix.postRotate(image.getImageInfo().getRotationDegrees());upright=Bitmap.createBitmap(raw,0,0,raw.getWidth(),raw.getHeight(),matrix,true);int w=upright.getWidth(),h=upright.getHeight();float light=luma(upright),highlights=highlightFraction(upright);final int analyzedMode=mode;Composition.Scene scene=analyzedMode==4||analyzedMode==5?findScene(upright,light,highlights,analyzedMode==5):null;int[] histogram=histogram(upright);RectF best=null;String label="";float bestScore=0;if((analyzedMode<4||analyzedMode==6)&&detector!=null){mp=new BitmapImageBuilder(upright).build();for(var detection:detectWithFallback(mp).detections()){for(var category:detection.categories()){String name=category.categoryName().toLowerCase(Locale.ROOT);if(analyzedMode<4&&!name.equals("car")&&!name.equals("truck")&&!name.equals("bus"))continue;RectF b=detection.boundingBox();RectF candidate=new RectF(Math.max(0,b.left/w),Math.max(0,b.top/h),Math.min(1,b.right/w),Math.min(1,b.bottom/h));float score=category.score()*candidate.width()*candidate.height();RectF previous=trackingBox;if(previous!=null&&name.equals(trackingLabel)&&RectF.intersects(previous,candidate))score*=1.8f;if(score>bestScore){bestScore=score;best=candidate;label=name;}}}}final RectF found=best;final String subject=label;final float brightness=light;runOnUiThread(()->{if(mode==analyzedMode){trackingBox=found;trackingLabel=subject;overlay.hist=histogram;overlay.subject=subject;renderAnalysis(found,brightness,highlights,w,h,scene);}});}catch(Exception e){runOnUiThread(()->aiState.setText("프레임 분석 오류 · 수동 가이드"));}finally{if(mp!=null)mp.close();if(upright!=null&&upright!=raw)upright.recycle();if(raw!=null)raw.recycle();image.close();}}
 com.google.mediapipe.tasks.vision.objectdetector.ObjectDetectorResult detectWithFallback(MPImage image){try{return detector.detect(image);}catch(RuntimeException e){if(!backend.contains("GPU"))throw e;detector.close();detector=null;initDetector(false);if(detector==null)throw e;return detector.detect(image);}}
 static int[] histogram(Bitmap b){int[] bins=new int[32];for(int y=0;y<b.getHeight();y+=Math.max(1,b.getHeight()/48))for(int x=0;x<b.getWidth();x+=Math.max(1,b.getWidth()/48)){int c=b.getPixel(x,y);int l=(int)(.2126f*Color.red(c)+.7152f*Color.green(c)+.0722f*Color.blue(c));bins[Math.min(31,l/8)]++;}return bins;}
 static float luma(Bitmap b){double sum=0;int count=0;for(int y=0;y<b.getHeight();y+=Math.max(1,b.getHeight()/32))for(int x=0;x<b.getWidth();x+=Math.max(1,b.getWidth()/32)){int p=b.getPixel(x,y);sum+=.2126*Color.red(p)+.7152*Color.green(p)+.0722*Color.blue(p);count++;}return (float)(sum/Math.max(1,count)/255);}
 static float highlightFraction(Bitmap b){int high=0,n=0;for(int y=0;y<b.getHeight();y+=Math.max(1,b.getHeight()/32))for(int x=0;x<b.getWidth();x+=Math.max(1,b.getWidth()/32)){int p=b.getPixel(x,y);if(Math.max(Color.red(p),Math.max(Color.green(p),Color.blue(p)))>=248)high++;n++;}return high/(float)Math.max(n,1);}
 volatile int lastSceneKind=0;
 SemanticLandscape semantic; volatile String semanticStatus="분할 모델 준비 중", geometryHint="";
 final long[] semanticTimes=new long[60]; int timingCount,timingIndex; long nextSemanticRetry, semanticDelay=650;
 // v2.8: cached thermal status (listener) instead of a system call per frame; drives analysis throttling.
 volatile int thermal=0; PowerManager.OnThermalStatusChangedListener thermalListener;
 int heat(){return thermal;}
 void watchThermal(){PowerManager p=(PowerManager)getSystemService(POWER_SERVICE);if(p==null)return;thermal=p.getCurrentThermalStatus();thermalListener=status->{thermal=status;};try{p.addThermalStatusListener(getMainExecutor(),thermalListener);}catch(Exception e){thermalListener=null;}}
 void unwatchThermal(){PowerManager p=(PowerManager)getSystemService(POWER_SERVICE);if(p!=null&&thermalListener!=null){try{p.removeThermalStatusListener(thermalListener);}catch(Exception ignored){}}thermalListener=null;}
 /** Object-detection interval: 180ms normally, slower when the device heats up. */
 long objectDelay(){int t=thermal;return t>=PowerManager.THERMAL_STATUS_SEVERE?1500:t>=PowerManager.THERMAL_STATUS_MODERATE?450:t>=PowerManager.THERMAL_STATUS_LIGHT?260:180;}
 String timings(long ms){semanticTimes[timingIndex++%60]=ms;timingCount=Math.min(60,timingCount+1);long[] a=Arrays.copyOf(semanticTimes,timingCount);Arrays.sort(a);return String.format(Locale.US,"분석 %dms · P50 %d / P95 %dms · n=%d · 열상태 %d",ms,a[(timingCount-1)/2],a[(int)Math.ceil(.95*timingCount)-1],timingCount,heat());}
 Composition.Scene findScene(Bitmap b,float light,float highlights,boolean night){
  geometryHint="";int thermal=heat();long t=SystemClock.elapsedRealtime();
  if(thermal>=PowerManager.THERMAL_STATUS_SEVERE){semanticDelay=1000;semanticStatus="발열 보호 · AI 일시 중단 · 열상태 "+thermal;}
  else if(t>=nextSemanticRetry)try{
   if(semantic==null)semantic=new SemanticLandscape(this);
   long start=SystemClock.elapsedRealtime();SemanticLandscape.Result r=semantic.infer(b,light,highlights,roll,night);
   long elapsed=SystemClock.elapsedRealtime()-start;
   semanticDelay=Math.max(thermal>=PowerManager.THERMAL_STATUS_MODERATE?1600:650,elapsed*2);
   semanticStatus=r.summary+"\n"+timings(elapsed);geometryHint=r.hint;
   android.util.Log.i("VantaAI",semanticStatus.replace('\n',' '));
   if(r.scene!=null)return r.scene;
  }catch(Exception|LinkageError e){semanticStatus="분할 실패 · 30초 후 재시도 · "+e.getClass().getSimpleName();nextSemanticRetry=SystemClock.elapsedRealtime()+30000;semanticDelay=1000;if(semantic!=null){semantic.close();semantic=null;}}
  else {semanticStatus="분할 재시도 대기 · 경계 가이드";}
  final int size=48;int[][] pixels=new int[size][size];for(int y=0;y<size;y++)for(int x=0;x<size;x++)pixels[y][x]=b.getPixel(Math.min(b.getWidth()-1,(int)((x+.5f)*b.getWidth()/size)),Math.min(b.getHeight()-1,(int)((y+.5f)*b.getHeight()/size)));
  return Composition.landscape(pixels,light,highlights,roll,night,lastSceneKind);
 }
 void renderAnalysis(RectF box,float l,float highlights,int w,int h,Composition.Scene scene){if(closing||returningFromAR)return;lastLight=l;lastHighlights=highlights;measuredLight=true;updatePro();if(mode==6){overlay.detected=box;overlay.horizon=null;overlay.imageW=w;overlay.imageH=h;overlay.lens=l<.22?"1×":"1× / 3×";overlay.thirds=box==null?null:Composition.thirds(box.left,box.top,box.right,box.bottom,false,overlay.thirds);float[] aim=overlay.thirds==null?null:overlay.thirds.aim;overlay.good=box!=null&&overlay.thirds.safe&&Composition.fitsCurrent(box.left,box.top,box.right,box.bottom);overlay.setAim(aim,overlay.good);overlay.message=box==null?"피사체를 화면에 넣으세요":!overlay.good?"여백 확보 · 조금 뒤로 이동":Composition.aimMessage(aim);lensTip.setText("추천 렌즈 "+overlay.lens);exposure.setText(highlights>.1f?"하이라이트 과노출 주의":l<.22?"저조도 · 1배 및 안정적인 자세 권장":"노출 양호 · 히스토그램 확인");overlay.invalidate();say(overlay.message,false);return;}if(mode>=4){overlay.thirds=null;overlay.detected=null;overlay.imageW=w;overlay.imageH=h;overlay.scene=scene;overlay.horizon=null;boolean level=Float.isFinite(roll)&&Math.abs(roll)<=2;
 lastSceneKind=scene==null?0:scene.kind;float z=scene==null?1:scene.lens;ZoomState zz=camera==null?null:camera.getCameraInfo().getZoomState().getValue();if(zz!=null&&(z<zz.getMinZoomRatio()||z>zz.getMaxZoomRatio()))z=1;
 overlay.lens=String.format(Locale.US,"%.1f×",z);float[] aim=scene==null?null:scene.aim;
 overlay.good=level&&aim!=null&&geometryHint.isEmpty();overlay.setAim(aim,overlay.good);
 overlay.message=!level&&Float.isFinite(roll)?"카메라 수평을 맞춰 주세요":!geometryHint.isEmpty()?geometryHint:aim==null?"뚜렷한 구도 없음 · 삼분할선을 활용하세요":Composition.aimMessage(aim);
 lensTip.setText("추천 "+overlay.lens+" · "+(scene==null?"풍경":scene.name));exposure.setText(highlights>.10f?"밝은 조명 과노출 주의":l<.22f?"저조도 · 야간 PRO / 1배 권장":"노출 양호 · 히스토그램 확인");
 aiState.setText(semanticStatus.startsWith("분할 ·")?"AI 진단 ▸":semanticStatus.startsWith("발열")?"발열 보호 ▸":"보조 분석 ▸");overlay.invalidate();say(overlay.message,false);return;}overlay.detected=box;overlay.imageW=w;overlay.imageH=h;overlay.invalidate();String msg;float recommendation=1;ZoomState zs=camera==null?null:camera.getCameraInfo().getZoomState().getValue();float z=zs==null?1:zs.getZoomRatio();if(box==null){msg=mode==2?"휠을 중앙에 맞춰 주세요":"차량 전체를 화면에 넣어 주세요";recommendation=mode==2?3:1;}else{float fill=box.width();if(mode==2){msg="차량 감지 · 휠 위치는 직접 맞춰 주세요";recommendation=3;}else if(box.left<.035||box.right>.965||box.top<.035||box.bottom>.965){msg="차량이 잘립니다. 조금 뒤로 이동하세요";recommendation=fill>.85?.6f:1;}else if(box.centerX()<.39){msg="카메라를 왼쪽으로 조금 돌리세요";recommendation=z;}else if(box.centerX()>.61){msg="카메라를 오른쪽으로 조금 돌리세요";recommendation=z;}else if(fill<.48){msg="조금 가까이 이동하거나 배율을 높이세요";recommendation=z<1.5?3:5;}else{msg="차량 배치 양호 · 각도와 수평을 확인하세요";recommendation=z>=2.5?3:1;}}
 if(l<.22&&mode!=2)recommendation=1; if(zs!=null&&(recommendation<zs.getMinZoomRatio()||recommendation>zs.getMaxZoomRatio()))recommendation=1;overlay.horizon=null;overlay.lens=String.format(Locale.US,"%.1f×",recommendation);overlay.good=false;
 if(mode==2){overlay.message="휠을 중앙 프레임에 맞추세요 · AR에서 자동 검출";}
 else if(box==null){overlay.message="차량을 추천 프레임 안에 넣어 주세요";}
 else {overlay.thirds=Composition.thirds(box.left,box.top,box.right,box.bottom,true,overlay.thirds);overlay.good=overlay.thirds.safe&&Composition.fitsCurrent(box.left,box.top,box.right,box.bottom)&&box.width()>=.48f;float[] aim=overlay.thirds.aim;msg=!overlay.thirds.safe||!Composition.fitsCurrent(box.left,box.top,box.right,box.bottom)?"차량 잘림 방지 · 조금 뒤로 이동":box.width()<.48f?"가까이 이동하거나 배율 높이기":!Composition.aligned(aim)?Composition.aimMessage(aim):"십자선 정렬 완료 · 실제 각도 확인";overlay.message=msg;}
 if(mode==2||box==null)overlay.thirds=null;overlay.setAim(overlay.thirds==null?null:overlay.thirds.aim,overlay.good);overlay.invalidate();status.setText(msg);lensTip.setText(String.format(Locale.US,"추천 %.1f×  |  %s",recommendation,l<.22?"저조도: 1배 우선":"배율은 거리·프레임 기준"));exposure.setText(l<.14?"매우 어두움 · 삼각대 1/4~1초 / ISO 100~400":l<.32?"저조도 · 손촬영 1/30~1/60초 / ISO 400~1600": "밝기 양호 · 1/125초 이상 / ISO 50~200 권장");say(msg,false);}
 void say(String msg,boolean force){if(!speak||!ready||tts==null)return;long now=SystemClock.elapsedRealtime();if(!force&&(now-lastSpeech<4500||msg.equals(previousSpeech)))return;lastSpeech=now;previousSpeech=msg;tts.speak(msg,TextToSpeech.QUEUE_FLUSH,null,"vanta-"+now);}
 void requestPhoto(){if(binding||busy||countdown||capture==null||changingExposure)return;if(timerSeconds==0){takePhoto();return;}countdown=true;shutter.setEnabled(false);tickTimer(timerSeconds);}
 void tickTimer(int left){if(!countdown||closing)return;if(left<=0){countdown=false;shutter.setText("");shutter.setEnabled(true);takePhoto();return;}shutter.setText(left+"초");mainHandler.postDelayed(()->tickTimer(left-1),1000);}
 void takePhoto(){if(binding||capture==null||busy||changingExposure)return;busy=true;shutter.setEnabled(false);updatePro();final int p=preset;final boolean raw=rawMode,nr=!raw&&nightNR&&(mode==5||proProfile>0||p==4||(measuredLight&&lastLight<.22f));String stamp=String.valueOf(System.currentTimeMillis());File file=new File(getCacheDir(),"capture-"+stamp+(raw?".dng":".jpg"));capture.takePicture(new ImageCapture.OutputFileOptions.Builder(file).build(),io,new ImageCapture.OnImageSavedCallback(){public void onImageSaved(ImageCapture.OutputFileResults output){try{saveOriginal(file,"VANTA_"+stamp+(raw?".dng":"_original.jpg"));if(!raw&&(p!=0||nr))saveGrade(file,p,"VANTA_"+stamp+(nr?"_NR":"")+(p==0?"":"_"+presets[p])+".jpg",nr);finishPhoto(raw?"RAW DNG 저장 완료":nr?"원본 + 야간 노이즈 감소본 저장 완료":p==0?"원본 저장 완료":"원본 + 보정본 저장 완료");}catch(Exception e){finishPhoto("저장/보정 오류 · 갤러리 원본 확인");}finally{file.delete();}}public void onError(ImageCaptureException e){file.delete();finishPhoto("촬영 실패: "+e.getMessage());}});}

 void finishPhoto(String s){runOnUiThread(()->{busy=false;shutter.setEnabled(true);updatePro();Toast.makeText(this,s,Toast.LENGTH_LONG).show();});}
 Uri newPhoto(String name)throws IOException{ContentValues v=new ContentValues();v.put(MediaStore.Images.Media.DISPLAY_NAME,name);v.put(MediaStore.Images.Media.MIME_TYPE,name.endsWith(".dng")?"image/x-adobe-dng":"image/jpeg");v.put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/VANTA Camera");v.put(MediaStore.Images.Media.IS_PENDING,1);Uri uri=getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,v);if(uri==null)throw new IOException("MediaStore insert failed");return uri;}
 void publish(Uri uri){ContentValues v=new ContentValues();v.put(MediaStore.Images.Media.IS_PENDING,0);getContentResolver().update(uri,v,null,null);}
 void saveOriginal(File f,String name)throws IOException{Uri u=newPhoto(name);try{try(InputStream in=new FileInputStream(f);OutputStream out=getContentResolver().openOutputStream(u)){if(out==null)throw new IOException("output");byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);}publish(u);getPreferences(MODE_PRIVATE).edit().putString("lastPhoto",u.toString()).apply();}catch(Exception e){getContentResolver().delete(u,null,null);throw new IOException(e);}}
 void saveGrade(File f,int p,String name,boolean nr)throws IOException{BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeFile(f.getPath(),o);o.inSampleSize=1;while((long)o.outWidth*o.outHeight/o.inSampleSize/o.inSampleSize>20000000)o.inSampleSize*=2;o.inJustDecodeBounds=false;Bitmap src=BitmapFactory.decodeFile(f.getPath(),o);if(src==null)throw new IOException("decode");Bitmap result=null;Uri u=null;try{int orient=new ExifInterface(f.getPath()).getAttributeInt(ExifInterface.TAG_ORIENTATION,1);Matrix rot=new Matrix();switch(orient){case 2:rot.setScale(-1,1);break;case 3:rot.setRotate(180);break;case 4:rot.setScale(1,-1);break;case 5:rot.setRotate(90);rot.postScale(-1,1);break;case 6:rot.setRotate(90);break;case 7:rot.setRotate(-90);rot.postScale(-1,1);break;case 8:rot.setRotate(-90);break;}Bitmap rotated=Bitmap.createBitmap(src,0,0,src.getWidth(),src.getHeight(),rot,true);if(rotated!=src){src.recycle();src=rotated;}if(nr){Bitmap clean=denoise(src);src.recycle();src=clean;}float l=luma(src);float sat=new float[]{1,1.08f,.94f,.82f,.92f}[p];float c=new float[]{1,1.04f,1.10f,1.12f,1.03f}[p];float lift=Math.max(-8,Math.min(24,(.42f-l)*52));float offset=p==0?0:128*(1-c)+lift;float r=p==2?9:p==3?-5:0,b=p==2?-9:p==3?8:0;ColorMatrix cm=new ColorMatrix();cm.setSaturation(sat);cm.postConcat(new ColorMatrix(new float[]{c,0,0,0,offset+r,0,c,0,0,offset,0,0,c,0,offset+b,0,0,0,1,0}));result=Bitmap.createBitmap(src.getWidth(),src.getHeight(),Bitmap.Config.ARGB_8888);Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);paint.setColorFilter(new ColorMatrixColorFilter(cm));new Canvas(result).drawBitmap(src,0,0,paint);u=newPhoto(name);try(OutputStream out=getContentResolver().openOutputStream(u)){if(out==null||!result.compress(Bitmap.CompressFormat.JPEG,95,out))throw new IOException("encode");}publish(u);}catch(Exception e){if(u!=null)getContentResolver().delete(u,null,null);throw new IOException(e);}finally{src.recycle();if(result!=null)result.recycle();}}
 /** Single-frame edge-preserving spatial filter; source remains untouched. */
 static Bitmap denoise(Bitmap src){
  int w=src.getWidth(),h=src.getHeight();Bitmap dst=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
  int[] prev=new int[w],cur=new int[w],next=new int[w],out=new int[w];
  src.getPixels(cur,0,w,0,0,w,1);System.arraycopy(cur,0,prev,0,w);
  for(int y=0;y<h;y++){
   src.getPixels(next,0,w,0,Math.min(h-1,y+1),w,1);
   for(int x=0;x<w;x++){
    int c=cur[x],r=(c>>16)&255,g=(c>>8)&255,b=c&255;
    int light=(r+2*g+b)/4;int threshold=light<90?24:light<170?15:8;
    int sr=r*4,sg=g*4,sb=b*4,n=4;
    for(int k=0;k<4;k++){
     int q=k==0?prev[x]:k==1?next[x]:k==2?cur[Math.max(0,x-1)]:cur[Math.min(w-1,x+1)];
     int rr=(q>>16)&255,gg=(q>>8)&255,bb=q&255;
     int distance=Math.max(Math.abs(r-rr),Math.max(Math.abs(g-gg),Math.abs(b-bb)));
     if(distance<=threshold){int weight=distance<=threshold/2?3:1;sr+=rr*weight;sg+=gg*weight;sb+=bb*weight;n+=weight;}
    }
    out[x]=0xff000000|((sr/n)<<16)|((sg/n)<<8)|(sb/n);
   }
   dst.setPixels(out,0,w,0,y,w,1);int[] old=prev;prev=cur;cur=next;next=old;
  }
  return dst;
 }
 @Override protected void onDestroy(){closing=true;unwatchThermal();if(moreDialog!=null)moreDialog.dismiss();if(tts!=null){tts.stop();tts.shutdown();}analysis.execute(()->{if(detector!=null)detector.close();if(semantic!=null)semantic.close();});analysis.shutdown();io.shutdown();super.onDestroy();}
 class Guide extends View {
  final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);RectF detected;Composition.Horizon horizon;Composition.Scene scene;int imageW=3,imageH=4;
  String message="구도 분석 중",lens="1×",subject="";boolean good;Composition.Thirds thirds;int[] hist;float[] targetAim,shownAim;boolean stable;
  void resetAim(){targetAim=null;shownAim=null;stable=false;stableFrames=0;}
  void setAim(float[] aim,boolean valid){if(aim==null){resetAim();return;}if(targetAim==null||Math.hypot(aim[0]-targetAim[0],aim[1]-targetAim[1])>.20){shownAim=aim.clone();stableFrames=0;}targetAim=aim;if(shownAim==null)shownAim=aim.clone();stableFrames=valid&&Composition.aligned(aim)?Math.min(10,stableFrames+1):0;stable=stableFrames>=3;}
  final int mint=0xff8ce0bc;
  Guide(){super(MainActivity.this);setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);}
  void line(Canvas c,float x,float y,float xx,float yy,int color,float thickness,boolean dashed){p.setColor(color);p.setStrokeWidth(dp(thickness));p.setStyle(Paint.Style.STROKE);p.setPathEffect(dashed?new DashPathEffect(new float[]{dp(7),dp(5)},0):null);c.drawLine(x,y,xx,yy,p);p.setPathEffect(null);}
  void tag(Canvas c,String value,float cx,float top,float minX,float maxX,int color,int sp){
   if(maxX-minX<dp(28))return;p.setTypeface(Typeface.create(Typeface.DEFAULT,Typeface.BOLD));p.setTextSize(dp(sp));float avail=maxX-minX-dp(20);String t=value;
   if(p.measureText(t)>avail){int n=p.breakText(t,true,Math.max(0,avail-p.measureText("…")),null);t=t.substring(0,n)+"…";}
   float tw=p.measureText(t)+dp(16),left=Math.max(minX,Math.min(maxX-tw,cx-tw/2));p.setStyle(Paint.Style.FILL);p.setColor(0xdc101318);c.drawRoundRect(left,top,left+tw,top+dp(27),dp(7),dp(7),p);p.setColor(color);c.drawText(t,left+dp(8),top+dp(18),p);
  }
  void frame(Canvas c,RectF r,int color){p.setColor(color);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2));p.setPathEffect(new DashPathEffect(new float[]{dp(8),dp(5)},0));c.drawRoundRect(r,dp(8),dp(8),p);p.setPathEffect(null);
   float k=Math.min(dp(20),Math.min(r.width(),r.height())/4);for(int i=0;i<2;i++)for(int j=0;j<2;j++){float x=i==0?r.left:r.right,y=j==0?r.top:r.bottom;line(c,x,y,x+(i==0?k:-k),y,color,3,false);line(c,x,y,x,y+(j==0?k:-k),color,3,false);}
  }
  void arrow(Canvas c,float x,float y,float xx,float yy){float dx=xx-x,dy=yy-y,n=(float)Math.hypot(dx,dy);if(n<dp(10))return;float ux=dx/n,uy=dy/n,k=dp(9);line(c,x,y,xx,yy,gold,2.5f,false);line(c,xx,yy,xx-k*ux+k*.6f*uy,yy-k*uy-k*.6f*ux,gold,2.5f,false);line(c,xx,yy,xx-k*ux-k*.6f*uy,yy-k*uy+k*.6f*ux,gold,2.5f,false);}
  void cross(Canvas c,float x,float y,int color,float r,boolean target){
   p.setStyle(Paint.Style.STROKE);p.setColor(0xd9000000);p.setStrokeWidth(dp(5));c.drawCircle(x,y,r*.56f,p);
   p.setColor(color);p.setStrokeWidth(dp(2));c.drawCircle(x,y,r*.56f,p);
   float g=r*.3f;line(c,x-r,y,x-g,y,color,2.5f,false);line(c,x+g,y,x+r,y,color,2.5f,false);line(c,x,y-r,x,y-g,color,2.5f,false);line(c,x,y+g,x,y+r,color,2.5f,false);
   p.setStyle(Paint.Style.FILL);p.setColor(color);c.drawCircle(x,y,dp(target?2.5f:1.5f),p);
  }
  @Override protected void onDraw(Canvas c){super.onDraw(c);if(!guideVisible)return;
   float scale=Math.min(getWidth()/(float)Math.max(1,imageW),getHeight()/(float)Math.max(1,imageH));float w=imageW*scale,h=imageH*scale,x=(getWidth()-w)/2,y=(getHeight()-h)/2;if(w<dp(50)||h<dp(50))return;
   c.save();c.clipRect(x,y,x+w,y+h);
   for(int i=1;i<3;i++){line(c,x+w*i/3,y,x+w*i/3,y+h,0x65ffffff,1,false);line(c,x,y+h*i/3,x+w,y+h*i/3,0x65ffffff,1,false);}
   float cx=x+w*.5f,cy=y+h*.5f;
   float[] aim=targetAim;
   if(aim!=null&&shownAim!=null){float distance=(float)Math.hypot(aim[0]-shownAim[0],aim[1]-shownAim[1]);shownAim=Composition.smooth(shownAim,aim,.30f);if(distance>.001f)postInvalidateOnAnimation();else shownAim=aim.clone();}
   boolean aligned=aim!=null&&Composition.aligned(aim);
   boolean validGood=aligned&&stable&&(mode==4||mode==5?Float.isFinite(roll)&&Math.abs(roll)<=2:good);
   if(mode==6){if(detected!=null){RectF r=new RectF(x+detected.left*w,y+detected.top*h,x+detected.right*w,y+detected.bottom*h);frame(c,r,validGood?mint:0xff70baff);tag(c,"AI · "+subject,r.centerX(),Math.max(y+dp(35),r.top-dp(28)),x+w*.03f,x+w*.97f,0xff70baff,11);}}
   else if(mode>=4){
    if(scene!=null&&scene.kind!=0){int tc=validGood?mint:gold;float tx=x+w*scene.tx,ty=y+h*scene.ty,sx=x+w*scene.x,sy=y+h*scene.y;
     if(scene.kind==1||scene.kind==2){line(c,x+w*.05f,ty,x+w*.95f,ty,tc,2,true);line(c,x+w*.08f,sy,x+w*.92f,sy,0xff70baff,2,false);}
     else if(scene.kind==3){line(c,tx,y,tx,y+h,tc,2,true);line(c,x,ty,x+w,ty,tc,2,true);}
     else if(scene.kind==4){line(c,x+w*.08f,y+h,sx,sy,0xff70baff,2,false);line(c,x+w*.92f,y+h,sx,sy,0xff70baff,2,false);line(c,tx,y,tx,y+h,tc,2,true);}
     else {p.setColor(tc);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2));c.drawCircle(tx,ty,dp(12),p);p.setColor(0xff70baff);c.drawCircle(sx,sy,dp(6),p);}
    }
    if(Float.isFinite(roll)){c.save();c.rotate(roll,x+w*.5f,y+h*.5f);line(c,x+w*.32f,y+h*.5f,x+w*.68f,y+h*.5f,Math.abs(roll)<=2?mint:gold,2,false);c.restore();}
   }else{
    RectF target=mode==2?new RectF(x+w*.22f,y+h*.28f,x+w*.78f,y+h*.72f):thirds!=null&&thirds.safe&&detected!=null?new RectF(x+w*(thirds.x-detected.width()/2),y+h*(thirds.y-detected.height()/2),x+w*(thirds.x+detected.width()/2),y+h*(thirds.y+detected.height()/2)):new RectF(x+w*.08f,y+h*.28f,x+w*.92f,y+h*.84f);
    frame(c,target,validGood?mint:gold);tag(c,mode==2?"휠 추천 영역":"추천 차량 배치",target.centerX(),Math.max(y+dp(34),target.top-dp(28)),x+w*.03f,x+w*.97f,validGood?mint:gold,11);
    if(mode==2){line(c,target.centerX()-dp(12),target.centerY(),target.centerX()+dp(12),target.centerY(),gold,2,false);line(c,target.centerX(),target.centerY()-dp(12),target.centerX(),target.centerY()+dp(12),gold,2,false);}
    if(detected!=null&&mode!=2){RectF r=new RectF(x+detected.left*w,y+detected.top*h,x+detected.right*w,y+detected.bottom*h);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2));p.setColor(validGood?mint:0xff70baff);c.drawRoundRect(r,dp(5),dp(5),p);}
   }
   if(mode==6||mode<4&&mode!=2){
    for(int i=1;i<3;i++)for(int k=1;k<3;k++){p.setStyle(Paint.Style.FILL);p.setColor(0x99ffffff);c.drawCircle(x+w*i/3,y+h*k/3,dp(2),p);}
    if(thirds!=null&&thirds.safe){float tx=x+w*thirds.x,ty=y+h*thirds.y;int tc=validGood?mint:gold;
     p.setColor(tc);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2));c.drawCircle(tx,ty,dp(10),p);
     line(c,x,ty,x+w,ty,0x70e7c48b,1.4f,true);line(c,tx,y,tx,y+h,0x70e7c48b,1.4f,true);
     if(mode==6&&detected!=null){RectF ghost=new RectF(tx-w*detected.width()/2,ty-h*detected.height()/2,tx+w*detected.width()/2,ty+h*detected.height()/2);frame(c,ghost,tc);}
    }
   }
   if(aim!=null){
    float ax=x+w*shownAim[0],ay=y+h*shownAim[1];
    if(!aligned)arrow(c,cx,cy,ax,ay);
    cross(c,ax,ay,validGood?mint:gold,dp(15),true);
   }
   cross(c,cx,cy,validGood?mint:Color.WHITE,dp(23),false);
   String hint=message;
   if((mode==4||mode==5)&&Float.isFinite(roll)&&Math.abs(roll)>2)hint="카메라 수평을 맞춰 주세요";
   else if(mode==2)hint="중앙 십자선에 휠 배치 · 자동 검출은 AR";
   else if(aim==null)hint=mode==6?"인식할 피사체를 화면에 넣으세요":mode>=4?"십자선 기준 · 삼분할 구도를 직접 맞추세요":"차량 전체가 보이도록 조준하세요";
   else if(thirds!=null&&(!thirds.safe||detected!=null&&!Composition.fitsCurrent(detected.left,detected.top,detected.right,detected.bottom)))hint="여백 확보 · 조금 뒤로 이동";
   else if(mode<4&&detected!=null&&detected.width()<.48f)hint="차량에 가까이 이동하거나 배율 높이기";
   else if(!aligned)hint=Composition.aimMessage(aim);
   else if(validGood)hint="십자선 정렬 완료 · 구도 양호";
   else if(!stable&&good)hint="정렬 유지 · 잠시 안정화";else if(mode==4||mode==5)hint="십자선 정렬 · 수평계 확인";
   tag(c,(validGood?"구도 양호":"십자선 GUIDE")+"  ·  "+modes[mode]+"  ·  "+lens,x+w/2,y+dp(5),x+w*.02f,x+w*.98f,validGood?mint:gold,12);
   if((mode==4||mode==5)&&scene!=null)tag(c,scene.name+(scene.kind==0?" · 수동 가이드":" · 촬영 "+Math.round(scene.score)+"점"),x+w/2,Math.max(y+dp(36),y+h-dp(63)),x+w*.02f,x+w*.98f,validGood?mint:gold,11);
   if(thirds!=null&&thirds.safe)tag(c,Composition.targetName(thirds)+" · 정렬 "+Math.round(thirds.score)+"점",x+w/2,Math.max(y+dp(36),y+h-dp(63)),x+w*.02f,x+w*.98f,validGood?mint:gold,11);
   tag(c,hint,x+w/2,Math.max(y+dp(36),y+h-dp(34)),x+w*.02f,x+w*.98f,validGood?mint:Color.WHITE,12);
   if(histVisible&&hist!=null&&h>dp(150)){float hw=Math.min(w*.32f,dp(105)),hh=dp(38),hx=x+w-hw-dp(6),hy=y+dp(37);p.setStyle(Paint.Style.FILL);p.setColor(0xb0101318);c.drawRoundRect(hx,hy,hx+hw,hy+hh,dp(5),dp(5),p);int max=1;for(int n:hist)max=Math.max(max,n);float step=(hw-dp(8))/hist.length;for(int i=0;i<hist.length;i++){p.setColor(i>=30?gold:0xffd5e0e8);float bx=hx+dp(4)+i*step;c.drawRect(bx,hy+hh-dp(4)-(hh-dp(8))*hist[i]/max,bx+Math.max(1,step-1),hy+hh-dp(4),p);}}
   c.restore();
  }
 }
}
