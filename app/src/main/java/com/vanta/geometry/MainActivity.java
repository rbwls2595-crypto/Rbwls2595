package com.vanta.geometry;
import android.Manifest;
import android.app.Activity;
import android.os.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.opengl.*;
import android.provider.MediaStore;
import android.speech.tts.TextToSpeech;
import android.view.*;
import android.widget.*;
import android.media.Image;
import com.google.ar.core.*;
import com.google.ar.core.exceptions.*;
import org.opencv.android.OpenCVLoader;
import java.util.*;
import java.io.*;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

public class MainActivity extends Activity implements GLSurfaceView.Renderer {
 GLSurfaceView surface; Overlay overlay; TextView status; Session session; Anchor floor; Background bg=new Background();
 volatile boolean running,cv,voice=true,ttsReady; boolean askedInstall; int width,height; long lastAnalysis,lastVoice;
 volatile float[] tap; volatile double wheelbase=2.65,track=1.56,target=.45; volatile String mode="45도"; volatile int frontSide=0;
 TextToSpeech tts; String lastSpeech=""; final Handler ui=new Handler(Looper.getMainLooper());
 @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);cv=OpenCVLoader.initLocal();
  int initial=getIntent().getIntExtra("mode",0);if(initial==2){mode="휠 강조";target=.35;}else if(initial==3){mode="로우앵글";target=.25;}
  FrameLayout root=new FrameLayout(this);root.setOnApplyWindowInsetsListener((v,insets)->{if(Build.VERSION.SDK_INT>=30){android.graphics.Insets i=insets.getInsets(WindowInsets.Type.systemBars());v.setPadding(i.left,i.top,i.right,i.bottom);}return insets;});surface=new GLSurfaceView(this);surface.setEGLContextClientVersion(2);surface.setPreserveEGLContextOnPause(true);surface.setRenderer(this);surface.setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);root.addView(surface,new FrameLayout.LayoutParams(-1,-1));
  overlay=new Overlay(this);root.addView(overlay,new FrameLayout.LayoutParams(-1,-1));overlay.setOnTouchListener((v,e)->{if(e.getAction()==MotionEvent.ACTION_UP){tap=new float[]{e.getX(),e.getY()};return true;}return true;});
  LinearLayout top=new LinearLayout(this);top.setOrientation(1);top.setPadding(22,36,22,20);top.setBackgroundColor(0xD0141920);TextView title=new TextView(this);title.setText("VANTA  /  GEOMETRY LAB");title.setTextColor(0xffc0f4e7);title.setTextSize(19);top.addView(title);status=new TextView(this);status.setTextColor(-1);status.setTextSize(16);status.setText("AR 지면 추적 준비 중");top.addView(status);root.addView(top,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP));
  LinearLayout bottom=new LinearLayout(this);bottom.setOrientation(1);bottom.setPadding(10,10,10,20);bottom.setBackgroundColor(0xd0141920);LinearLayout row=new LinearLayout(this);button(row,"45도",()->{mode="45도";target=.45;});button(row,"휠 강조",()->{mode="휠 강조";target=.35;});button(row,"로우앵글",()->{mode="로우앵글";target=.25;});bottom.addView(row);LinearLayout row2=new LinearLayout(this);button(row2,"차량 설정",this::settings);button(row2,"음성",()->{voice=!voice;Toast.makeText(this,voice?"음성 켜짐":"음성 꺼짐",0).show();});button(row2,"촬영",this::capture);bottom.addView(row2);LinearLayout row3=new LinearLayout(this);button(row3,"앞바퀴: 왼쪽/오른쪽",()->new android.app.AlertDialog.Builder(this).setTitle("화면에서 앞바퀴 위치 (선택)").setItems(new String[]{"미지정","왼쪽","오른쪽"},(d,i)->{frontSide=i;}).show());button(row3,"기본 카메라",this::finish);bottom.addView(row3);root.addView(bottom,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));setContentView(root);
  tts=new TextToSpeech(this,s->{if(s==TextToSpeech.SUCCESS&&tts!=null){int r=tts.setLanguage(Locale.KOREAN);ttsReady=r>=TextToSpeech.LANG_AVAILABLE;}});
 }
 void button(LinearLayout r,String name,Runnable action){Button b=new Button(this);b.setText(name);b.setAllCaps(false);b.setOnClickListener(v->action.run());r.addView(b,new LinearLayout.LayoutParams(0,-2,1));}
 void settings(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);EditText wb=new EditText(this),tw=new EditText(this);wb.setInputType(8194);tw.setInputType(8194);wb.setHint("휠베이스 m");tw.setHint("윤거 m");wb.setText(String.valueOf(wheelbase));tw.setText(String.valueOf(track));l.addView(wb);l.addView(tw);new android.app.AlertDialog.Builder(this).setTitle("차량 치수 (미터)").setView(l).setNegativeButton("취소",null).setPositiveButton("적용",(d,i)->{try{double w=Double.parseDouble(wb.getText().toString()),t=Double.parseDouble(tw.getText().toString());if(w<1.7||w>4.5||t<1||t>2.5)throw new Exception();wheelbase=w;track=t;}catch(Exception e){Toast.makeText(this,"치수를 확인하세요",0).show();}}).show();}
 @Override protected void onResume(){super.onResume();if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.CAMERA},42);return;}startSession();}
 @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==42&&g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED)startSession();else status.setText("카메라 권한 필요");}
 void startSession(){if(running)return;try{if(session==null){if(ArCoreApk.getInstance().requestInstall(this,!askedInstall)==ArCoreApk.InstallStatus.INSTALL_REQUESTED){askedInstall=true;return;}session=new Session(this);Config cfg=new Config(session);cfg.setPlaneFindingMode(Config.PlaneFindingMode.HORIZONTAL);cfg.setFocusMode(Config.FocusMode.AUTO);session.configure(cfg);}session.resume();running=true;surface.onResume();}catch(Exception e){status.setText("ARCore 시작 실패: "+e.getClass().getSimpleName());}}
 @Override protected void onPause(){running=false;surface.onPause();if(session!=null)session.pause();if(tts!=null)tts.stop();super.onPause();}
 @Override protected void onDestroy(){if(floor!=null)floor.detach();if(session!=null)session.close();if(tts!=null)tts.shutdown();super.onDestroy();}
 @Override public void onSurfaceCreated(GL10 gl,EGLConfig cfg){bg.init();}
 @Override public void onSurfaceChanged(GL10 gl,int w,int h){width=w;height=h;GLES20.glViewport(0,0,w,h);}
 @Override public void onDrawFrame(GL10 gl){GLES20.glClearColor(.04f,.04f,.05f,1);GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);if(!running||session==null||width==0)return;try{
  session.setCameraTextureName(bg.texture);session.setDisplayGeometry(getWindowManager().getDefaultDisplay().getRotation(),width,height);Frame f=session.update();bg.draw(f);com.google.ar.core.Camera cam=f.getCamera();
  if(cam.getTrackingState()!=TrackingState.TRACKING){if(SystemClock.elapsedRealtime()-lastAnalysis>300){lastAnalysis=SystemClock.elapsedRealtime();publish("추적 중 · 폰을 천천히 움직이세요",Collections.emptyList(),false,"");}return;}
  float[] touch=tap;if(touch!=null){tap=null;for(HitResult hit:f.hitTest(touch[0],touch[1])){Trackable tr=hit.getTrackable();if(tr instanceof Plane){Plane p=(Plane)tr;if(p.getType()==Plane.Type.HORIZONTAL_UPWARD_FACING&&p.isPoseInPolygon(hit.getHitPose())&&cam.getPose().ty()-hit.getHitPose().ty()>0.08f){if(floor!=null)floor.detach();floor=hit.createAnchor();break;}}}}
  long now=SystemClock.elapsedRealtime();if(now-lastAnalysis<250)return;lastAnalysis=now;
  if(floor==null||floor.getTrackingState()!=TrackingState.TRACKING){publish("차량 옆 실제 지면을 화면에서 터치하세요",Collections.emptyList(),false,"지면을 터치하세요");return;}
  double floorY=floor.getPose().ty();Pose pose=cam.getPose();double h=pose.ty()-floorY; if(h<0||h>3){publish("지면 설정 오류 · 다시 터치",Collections.emptyList(),false,"");return;}
  if(!cv){publish(String.format(Locale.KOREA,"높이 %.0f cm · OpenCV 로드 실패",h*100),Collections.emptyList(),false,"");return;}
  try(Image img=f.acquireCameraImage()){List<WheelDetector.Wheel> wheels=WheelDetector.detect(img);analyze(f,cam,wheels,floorY,h);}catch(NotYetAvailableException e){publish(String.format(Locale.KOREA,"높이 %.0f cm · 영상 대기",h*100),Collections.emptyList(),false,"");}
 }catch(Exception e){if(SystemClock.elapsedRealtime()-lastAnalysis>500){lastAnalysis=SystemClock.elapsedRealtime();publish("측정 일시 중지: "+e.getClass().getSimpleName(),Collections.emptyList(),false,"");}}}
 double[] point(Pose pose,CameraIntrinsics k,WheelDetector.Wheel w,double y){float[] fl=k.getFocalLength(),c=k.getPrincipalPoint();float[] ray=pose.rotateVector(new float[]{(float)((w.bx-c[0])/fl[0]),(float)(-(w.by-c[1])/fl[1]),-1});return Geometry.ground(new double[]{pose.tx(),pose.ty(),pose.tz()},new double[]{ray[0],ray[1],ray[2]},y);}
 float[] view(Frame f,double x,double y){float[] out=new float[2];f.transformCoordinates2d(Coordinates2d.IMAGE_PIXELS,new float[]{(float)x,(float)y},Coordinates2d.VIEW,out);return out;}
 RectF rect(Frame f,WheelDetector.Wheel w){float[] a=view(f,w.x-w.w/2,w.y-w.h/2),b=view(f,w.x+w.w/2,w.y+w.h/2);return new RectF(Math.min(a[0],b[0]),Math.min(a[1],b[1]),Math.max(a[0],b[0]),Math.max(a[1],b[1]));}
 void analyze(Frame f,com.google.ar.core.Camera cam,List<WheelDetector.Wheel> ws,double ground,double h){Pose p=cam.getPose();CameraIntrinsics k=cam.getImageIntrinsics();double[][] xyz=new double[ws.size()][];for(int i=0;i<ws.size();i++)xyz[i]=point(p,k,ws.get(i),ground);
  int a=-1,b=-1;double best=-1;for(int i=0;i<ws.size();i++)for(int j=i+1;j<ws.size();j++){if(xyz[i]==null||xyz[j]==null)continue;double len=Geometry.distance(xyz[i],xyz[j]),err=Math.abs(len-wheelbase)/wheelbase;if(err>.18)continue;WheelDetector.Wheel w1=ws.get(i),w2=ws.get(j);if(Math.hypot(w1.x-w2.x,w1.y-w2.y)<.8*Math.max(w1.h,w2.h))continue;double s=w1.score+w2.score-3*err;if(s>best){best=s;a=i;b=j;}}
  List<RectF> boxes=new ArrayList<>();String heightLabel=String.format(Locale.KOREA,"높이 %.0f cm / 목표 %.0f cm",h*100,target*100);String heightGuide=Math.abs(h-target)<=.08?"높이 적정":h>target?"카메라를 낮추세요":"카메라를 높이세요";
  if(mode.equals("휠 강조")&&!ws.isEmpty()){WheelDetector.Wheel w=ws.stream().max(Comparator.comparingDouble(q->q.w*q.h*q.score)).get();RectF r=rect(f,w);boxes.add(r);boolean centered=Math.abs(r.centerX()-width/2f)<width*.15&&Math.abs(r.centerY()-height/2f)<height*.18;boolean size=r.width()>width*.23&&r.height()>height*.15;boolean ok=centered&&size&&Math.abs(h-target)<=.08;String msg=!centered?"휠을 화면 중앙으로":!size?"휠에 가까이 이동":heightGuide;publish(mode+" · "+heightLabel+"\n휠 후보 강조 · "+msg,boxes,ok,ok?"휠 구도 조건 충족":msg);return;}
  if(a<0){for(WheelDetector.Wheel w:ws)boxes.add(rect(f,w));publish(mode+" · "+heightLabel+"\n휠 후보 "+ws.size()+"개 · 두 바퀴가 보이도록 이동",boxes,false,heightGuide);return;}
  boxes.add(rect(f,ws.get(a)));boxes.add(rect(f,ws.get(b)));double angle=Geometry.angle(xyz[a],xyz[b],new double[]{p.tx(),p.ty(),p.tz()},track);String end="전후 미지정";if(frontSide!=0){RectF ra=boxes.get(0),rb=boxes.get(1);boolean aLeft=ra.centerX()<rb.centerX();int fi=(frontSide==1)==aLeft?a:b,ri=fi==a?b:a;double[] fp=xyz[fi],rp=xyz[ri];double dot=(p.tx()-(fp[0]+rp[0])/2)*(fp[0]-rp[0])+(p.tz()-(fp[2]+rp[2])/2)*(fp[2]-rp[2]);end=dot>=0?"전면 (지정 기준)":"후면 (지정 기준)";}String angleGuide=Math.abs(angle-45)<=5?"45도 범위":""+(angle<45?"차량 측면 방향으로 이동":"차량 끝 방향으로 이동");boolean ready=mode.equals("45도")?Geometry.ready(angle,h,target):Math.abs(h-target)<=.08;
  publish(String.format(Locale.KOREA,"%s · %s\n각도 추정 %.1f° · %s\n%s / %s",mode,heightLabel,angle,end,angleGuide,heightGuide),boxes,ready,ready?"구도 조건 충족":!mode.equals("45도")||Math.abs(angle-45)<=5?heightGuide:angleGuide);
 }
 void publish(String s,List<RectF> boxes,boolean ready,String speech){ui.post(()->{status.setText(s);overlay.boxes=boxes;overlay.ready=ready;overlay.invalidate();long now=SystemClock.elapsedRealtime();if(voice&&ttsReady&&!speech.isEmpty()&&now-lastVoice>3500&&!speech.equals(lastSpeech)){lastVoice=now;lastSpeech=speech;tts.speak(speech,TextToSpeech.QUEUE_FLUSH,null,"guide");}});}
 void capture(){if(!running||surface.getWidth()==0)return;Bitmap bitmap=Bitmap.createBitmap(surface.getWidth(),surface.getHeight(),Bitmap.Config.ARGB_8888);PixelCopy.request(surface,bitmap,result->{if(result!=PixelCopy.SUCCESS){bitmap.recycle();Toast.makeText(this,"촬영 실패",0).show();return;}new Thread(()->{android.net.Uri uri=null;try{ContentValues v=new ContentValues();v.put(MediaStore.Images.Media.DISPLAY_NAME,"VANTA_"+System.currentTimeMillis()+".jpg");v.put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg");v.put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/VANTA");v.put(MediaStore.Images.Media.IS_PENDING,1);uri=getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,v);try(OutputStream out=getContentResolver().openOutputStream(uri)){if(!bitmap.compress(Bitmap.CompressFormat.JPEG,95,out))throw new IOException();}v.clear();v.put(MediaStore.Images.Media.IS_PENDING,0);getContentResolver().update(uri,v,null,null);ui.post(()->Toast.makeText(this,"미리보기 사진 저장 완료",0).show());}catch(Exception e){if(uri!=null)getContentResolver().delete(uri,null,null);ui.post(()->Toast.makeText(this,"저장 실패",0).show());}finally{bitmap.recycle();}}).start();},ui);}
 class Overlay extends View{List<RectF> boxes=Collections.emptyList();boolean ready;Paint paint=new Paint(3);Overlay(Context c){super(c);setLayerType(View.LAYER_TYPE_SOFTWARE,null);}protected void onDraw(Canvas c){super.onDraw(c);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2);paint.setColor(0x44ffffff);for(int i=1;i<=2;i++){c.drawLine(getWidth()*i/3f,0,getWidth()*i/3f,getHeight(),paint);c.drawLine(0,getHeight()*i/3f,getWidth(),getHeight()*i/3f,paint);}paint.setStrokeWidth(4);paint.setColor(ready?0xff52f0ae:0xffffcb70);for(RectF r:boxes)c.drawRoundRect(r,10,10,paint);}}
}
