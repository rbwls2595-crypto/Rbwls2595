package com.vanta.camera;
import android.Manifest;
import android.content.ContentValues;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.provider.MediaStore;
import android.util.Range;
import android.view.*;
import android.widget.*;
import androidx.activity.ComponentActivity;
import androidx.camera.core.*;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.camera.video.*;
import androidx.camera.media3.effect.Media3Effect;
import androidx.media3.common.Effect;
import com.google.common.util.concurrent.ListenableFuture;
import java.util.*;

@androidx.media3.common.util.UnstableApi
public class NightVideoActivity extends ComponentActivity {
 final NightVideoEffect settings=new NightVideoEffect();
 final Handler handler=new Handler(Looper.getMainLooper());
 PreviewView preview; TextView info,timer; Button record,toggle,quality,back,adjust;
 ProcessCameraProvider provider; androidx.camera.core.Camera camera; VideoCapture<Recorder> capture; Preview previewCase; Media3Effect effect; Recording recording;
 boolean closing,binding,stopping,effectFailed; int generation; Quality requested=Quality.UHD; String actual=""; long started; boolean wantAudio=true;
 final Runnable thermalCheck=new Runnable(){public void run(){if(closing)return;PowerManager p=(PowerManager)getSystemService(POWER_SERVICE);int t=p==null?0:p.getCurrentThermalStatus();settings.thermalScale=t>=PowerManager.THERMAL_STATUS_MODERATE?.55f:1f;if(t>=PowerManager.THERMAL_STATUS_SEVERE&&recording!=null&&!stopping){stopRecording();Toast.makeText(NightVideoActivity.this,"발열 보호 · 녹화 종료",Toast.LENGTH_LONG).show();}if(recording!=null)timer.setText(String.format(Locale.US,"%02d:%02d · 열 %d",(SystemClock.elapsedRealtime()-started)/60000,((SystemClock.elapsedRealtime()-started)/1000)%60,t));handler.postDelayed(this,1000);}};
 int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
 GradientDrawable shape(int c,int radius){GradientDrawable d=new GradientDrawable();d.setColor(c);d.setCornerRadius(dp(radius));return d;}
 Button button(String title,Runnable action){Button b=new Button(this);b.setText(title);b.setTextColor(Color.WHITE);b.setAllCaps(false);b.setTextSize(13);b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(6),0,dp(6),0);b.setBackground(shape(0xff282a2e,22));b.setOnClickListener(v->action.run());return b;}
 TextView text(String title,int size){TextView v=new TextView(this);v.setText(title);v.setTextColor(Color.WHITE);v.setTextSize(size);v.setGravity(Gravity.CENTER);return v;}
 void cell(LinearLayout r,View v){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(44),1);p.setMargins(dp(3),0,dp(3),0);r.addView(v,p);}
 LinearLayout row(){LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER);return r;}
 @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().setStatusBarColor(Color.BLACK);getWindow().setNavigationBarColor(Color.BLACK);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setBackgroundColor(Color.BLACK);root.setOnApplyWindowInsetsListener((v,insets)->{android.graphics.Insets x=insets.getInsets(WindowInsets.Type.systemBars());v.setPadding(x.left,x.top,x.right,x.bottom);return insets;});
  LinearLayout top=row();back=button("사진",()->{if(recording==null)finish();});cell(top,back);quality=button("4K · 30",this::qualityDialog);cell(top,quality);toggle=button("보정 ON",()->{settings.enabled=!settings.enabled;toggle.setText(settings.enabled?"보정 ON":"보정 OFF");});cell(top,toggle);root.addView(top);
  preview=new PreviewView(this);preview.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);preview.setScaleType(PreviewView.ScaleType.FIT_CENTER);root.addView(preview,new LinearLayout.LayoutParams(-1,0,1));preview.setOnTouchListener((v,e)->{if(e.getAction()==MotionEvent.ACTION_UP&&camera!=null){camera.getCameraControl().startFocusAndMetering(new FocusMeteringAction.Builder(preview.getMeteringPointFactory().createPoint(e.getX(),e.getY())).build());v.performClick();}return true;});
  info=text("NIGHT DRIVE · 카메라 준비 중",12);root.addView(info,new LinearLayout.LayoutParams(-1,dp(36)));timer=text("",13);root.addView(timer,new LinearLayout.LayoutParams(-1,dp(24)));
  LinearLayout zoom=row();for(float z:new float[]{.6f,1f,3f,5f}){final float n=z;cell(zoom,button(String.format(Locale.US,"%.1f×",n),()->{if(camera!=null){ZoomState s=camera.getCameraInfo().getZoomState().getValue();if(s!=null&&n>=s.getMinZoomRatio()&&n<=s.getMaxZoomRatio())camera.getCameraControl().setZoomRatio(n);else Toast.makeText(this,"현재 영상 모드 미지원 배율",Toast.LENGTH_SHORT).show();}}));}root.addView(zoom);
  LinearLayout bottom=row();adjust=button("보정 설정",this::settingsDialog);bottom.addView(adjust,new LinearLayout.LayoutParams(dp(100),dp(48)));record=button("●",this::recordPressed);record.setTextSize(30);record.setBackground(shape(0xffd63242,100));LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(dp(72),dp(72));rp.setMargins(dp(16),dp(8),dp(16),dp(8));bottom.addView(record,rp);Button audio=button("음성 ON",()->{if(recording!=null)return;wantAudio=!wantAudio;((Button)bottom.getChildAt(2)).setText(wantAudio?"음성 ON":"음성 OFF");});bottom.addView(audio,new LinearLayout.LayoutParams(dp(88),dp(48)));root.addView(bottom);record.setEnabled(false);setContentView(root);
  if(checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)startCamera();else requestPermissions(new String[]{Manifest.permission.CAMERA},10);handler.post(thermalCheck);
 }
 @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==10){if(g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED)startCamera();else info.setText("카메라 권한 필요");}else if(r==11){if(g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED)beginRecording(true);else{wantAudio=false;beginRecording(false);}}}
 void qualityDialog(){if(binding||recording!=null)return;new android.app.AlertDialog.Builder(this).setTitle("영상 해상도 · 30fps 요청").setSingleChoiceItems(new String[]{"4K UHD","FHD 1080p","HD 720p"},requested==Quality.UHD?0:requested==Quality.FHD?1:2,(d,i)->{requested=i==0?Quality.UHD:i==1?Quality.FHD:Quality.HD;d.dismiss();startCamera();}).setNegativeButton("닫기",null).show();}
 interface Change {void set(float v);}
 void slider(LinearLayout l,String title,float initial,Change fn){TextView label=text(title+" "+Math.round(initial*100)+"%",14);l.addView(label);SeekBar s=new SeekBar(this);s.setMax(100);s.setProgress(Math.round(initial*100));s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar bar,int value,boolean user){fn.set(value/100f);label.setText(title+" "+value+"%");}public void onStartTrackingTouch(SeekBar bar){}public void onStopTrackingTouch(SeekBar bar){}});l.addView(s);}
 void settingsDialog(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setPadding(dp(20),dp(12),dp(20),dp(12));slider(l,"밝기",settings.bright,v->settings.bright=v);slider(l,"노이즈 감소",settings.noise,v->settings.noise=v);slider(l,"하이라이트 보호",settings.highlights,v->settings.highlights=v);slider(l,"디테일 강화",settings.detail,v->settings.detail=v);new android.app.AlertDialog.Builder(this).setTitle("실시간 야간 보정").setView(l).setPositiveButton("닫기",null).show();}
 void startCamera(){if(closing||recording!=null)return;binding=true;record.setEnabled(false);effectFailed=false;int id=++generation;ListenableFuture<ProcessCameraProvider> f=ProcessCameraProvider.getInstance(this);f.addListener(()->{if(closing||id!=generation)return;try{provider=f.get();bind(id);}catch(Exception e){binding=false;info.setText("영상 초기화 실패 · "+e.getClass().getSimpleName());}},getMainExecutor());}
 void bind(int id){releaseOwnCamera();capture=null;camera=null;
  CameraInfo ci=provider.getCameraInfo(CameraSelector.DEFAULT_BACK_CAMERA);List<Quality> supported=Recorder.getVideoCapabilities(ci).getSupportedQualities(DynamicRange.SDR);ArrayList<Quality> candidates=new ArrayList<>();for(Quality q:new Quality[]{requested,Quality.FHD,Quality.HD})if(supported.contains(q)&&!candidates.contains(q))candidates.add(q);
  for(Quality q:candidates){try{Recorder rec=new Recorder.Builder().setQualitySelector(QualitySelector.from(q)).build();VideoCapture<Recorder> vc=new VideoCapture.Builder<>(rec).setDynamicRange(DynamicRange.SDR).setTargetFrameRate(new Range<>(30,30)).setTargetRotation(getWindowManager().getDefaultDisplay().getRotation()).build();Preview p=new Preview.Builder().build();previewCase=p;p.setSurfaceProvider(preview.getSurfaceProvider());
    effect=new Media3Effect(this,CameraEffect.PREVIEW|CameraEffect.VIDEO_CAPTURE,getMainExecutor(),error->{if(closing||id!=generation)return;effectFailed=true;record.setEnabled(false);info.setText("GPU 보정 오류 · 영상 모드 재진입 필요");if(recording!=null)stopRecording();android.util.Log.e("VantaNight","effect",error);});effect.setEffects(Collections.<Effect>singletonList(settings));
    UseCaseGroup g=new UseCaseGroup.Builder().addUseCase(p).addUseCase(vc).addEffect(effect).build();capture=vc;camera=provider.bindToLifecycle(this,CameraSelector.DEFAULT_BACK_CAMERA,g);actual=q==Quality.UHD?"4K":q==Quality.FHD?"FHD":"HD";quality.setText(actual+" · 30");info.setText("NIGHT DRIVE · "+actual+" / 30fps 요청 · SDR");binding=false;record.setEnabled(!effectFailed);return;
   }catch(Exception e){releaseOwnCamera();capture=null;android.util.Log.w("VantaNight","bind fallback",e);}}
  binding=false;info.setText("지원되는 보정 영상 조합 없음 · 사진 모드 이용");}
 void releaseOwnCamera(){if(provider!=null){if(previewCase!=null)provider.unbind(previewCase);if(capture!=null)provider.unbind(capture);}previewCase=null;if(effect!=null){effect.close();effect=null;}}
 @Override public void onConfigurationChanged(android.content.res.Configuration config){super.onConfigurationChanged(config);if(recording==null&&capture!=null){int rotation=getWindowManager().getDefaultDisplay().getRotation();capture.setTargetRotation(rotation);if(previewCase!=null)previewCase.setTargetRotation(rotation);}}
 void recordPressed(){if(recording!=null){stopRecording();return;}if(binding||effectFailed||capture==null)return;PowerManager pm=(PowerManager)getSystemService(POWER_SERVICE);if(pm!=null&&pm.getCurrentThermalStatus()>=PowerManager.THERMAL_STATUS_SEVERE){Toast.makeText(this,"기기를 식힌 후 촬영하세요",Toast.LENGTH_LONG).show();return;}if(wantAudio&&checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},11);return;}beginRecording(wantAudio);}
 @android.annotation.SuppressLint("MissingPermission")
 void beginRecording(boolean audio){if(closing||capture==null||recording!=null||binding||effectFailed)return;try{ContentValues v=new ContentValues();v.put(MediaStore.Video.Media.DISPLAY_NAME,"VANTA_NIGHT_"+System.currentTimeMillis()+".mp4");v.put(MediaStore.Video.Media.MIME_TYPE,"video/mp4");v.put(MediaStore.Video.Media.RELATIVE_PATH,"Movies/VANTA Camera");MediaStoreOutputOptions o=new MediaStoreOutputOptions.Builder(getContentResolver(),MediaStore.Video.Media.EXTERNAL_CONTENT_URI).setContentValues(v).build();PendingRecording p=capture.getOutput().prepareRecording(this,o);if(audio&&checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)p=p.withAudioEnabled();started=SystemClock.elapsedRealtime();stopping=false;recording=p.start(getMainExecutor(),e->{if(e instanceof VideoRecordEvent.Start){record.setText("■");quality.setEnabled(false);back.setEnabled(false);}else if(e instanceof VideoRecordEvent.Finalize){VideoRecordEvent.Finalize fin=(VideoRecordEvent.Finalize)e;recording=null;stopping=false;if(closing)return;record.setText("●");record.setEnabled(!effectFailed);quality.setEnabled(true);back.setEnabled(true);timer.setText("");Toast.makeText(this,fin.hasError()?"녹화 종료 오류 "+fin.getError()+" · 갤러리 확인":"영상 저장 완료 · Movies/VANTA Camera",Toast.LENGTH_LONG).show();}});}catch(Exception e){info.setText("녹화 시작 실패 · "+e.getClass().getSimpleName());}}
 void stopRecording(){if(recording!=null&&!stopping){stopping=true;recording.stop();record.setEnabled(false);}}
 @Override public void onBackPressed(){if(recording!=null){stopRecording();return;}super.onBackPressed();}
 @Override protected void onStop(){if(recording!=null)stopRecording();super.onStop();}
 @Override protected void onDestroy(){closing=true;generation++;handler.removeCallbacksAndMessages(null);if(recording!=null)recording.close();releaseOwnCamera();super.onDestroy();}
}
