package com.vanta.camera;

import android.content.Context;
import android.graphics.Bitmap;
import ai.onnxruntime.*;
import ai.onnxruntime.providers.NNAPIFlags;
import java.io.*;
import java.nio.*;
import java.util.*;

/** MaskFormer R50, COCO-Stuff 171 classes. Semantic mask is fused from
 * softmax query classification times sigmoid mask probabilities, not RGB rules. */
final class SemanticLandscape implements AutoCloseable {
 static final int SIZE=320, GRID=40, CLASSES=171;
 final OrtEnvironment env=OrtEnvironment.getEnvironment();
 OrtSession session;
 final File model;
 String engine="CPU", provider="측정 전"; final Context context; int profRuns; boolean profiling; long runMs;
 static final class Result {
  final Composition.Scene scene; final String summary, hint;
  Result(Composition.Scene s,String t,String h){scene=s;summary=t;hint=h;}
 }
 SemanticLandscape(Context context)throws Exception{
  this.context=context; model=new File(context.getFilesDir(),"maskformer-coco-b82afeae.onnx");
  if(!model.exists()){
   File tmp=new File(model.getPath()+".part");
   try(InputStream in=context.getAssets().open("landscape.onnx");OutputStream out=new FileOutputStream(tmp)){
    byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);
   }
   if(!tmp.renameTo(model))throw new IOException("model copy");
  }
  try{open(true);}catch(Exception|LinkageError e){open(false);}
 }
 void open(boolean accelerated)throws OrtException{
  try(OrtSession.SessionOptions o=new OrtSession.SessionOptions()){
   o.setIntraOpNumThreads(4);
   if(accelerated)o.addNnapi(java.util.EnumSet.of(NNAPIFlags.CPU_DISABLED));
   o.enableProfiling(new File(context.getCacheDir(),"vanta-ort-"+System.nanoTime()).getAbsolutePath());
   session=env.createSession(model.getAbsolutePath(),o);
   engine=accelerated?"NNAPI 요청":"CPU"; provider="측정 중"; profRuns=0; profiling=true;
  }
 }
 void finishProfile(){
  if(!profiling||session==null)return;profiling=false;File f=null;
  try{f=new File(session.endProfiling());if(f.length()>20_000_000)throw new IOException("profile too large");
   org.json.JSONArray a=new org.json.JSONArray(new String(java.nio.file.Files.readAllBytes(f.toPath()),java.nio.charset.StandardCharsets.UTF_8));
   int nn=0,cpu=0;for(int i=0;i<a.length();i++){org.json.JSONObject obj=a.optJSONObject(i);if(obj==null)continue;org.json.JSONObject args=obj.optJSONObject("args");if(args==null)continue;String p=args.optString("provider");if(p.equals("NnapiExecutionProvider"))nn++;else if(p.equals("CPUExecutionProvider"))cpu++;}
   provider="NNAPI 노드 이벤트 "+nn+" / CPU "+cpu;
   android.util.Log.i("VantaAI",provider);
  }catch(Exception e){provider="실행 공급자 미확인";}finally{if(f!=null)f.delete();}
 }
 @Override public void close(){if(session!=null){finishProfile();try{session.close();}catch(Exception ignored){}session=null;}}
 Result infer(Bitmap image,float light,float highlights,float roll,boolean night)throws Exception{
  try{return run(image,light,highlights,roll,night);}
  catch(Exception e){if(!engine.equals("CPU")){close();open(false);return run(image,light,highlights,roll,night);}throw e;}
 }
 Result run(Bitmap image,float light,float highlights,float roll,boolean night)throws Exception{
  Bitmap small=Bitmap.createScaledBitmap(image,SIZE,SIZE,true);
  int n=SIZE*SIZE;int[] pixels=new int[n];small.getPixels(pixels,0,SIZE,0,0,SIZE,SIZE);
  if(small!=image)small.recycle();
  FloatBuffer input=FloatBuffer.allocate(3*n);
  float[] mean={.485f,.456f,.406f},std={.229f,.224f,.225f};
  for(int k=0;k<3;k++)for(int p:pixels)input.put((((p>>(16-8*k))&255)/255f-mean[k])/std[k]);
  input.rewind();
  Map<String,OnnxTensor> tensors=new HashMap<>();
  try{
   for(Map.Entry<String,NodeInfo> node:session.getInputInfo().entrySet()){
    String name=node.getKey();
    if(name.equals("pixel_values"))tensors.put(name,OnnxTensor.createTensor(env,input,new long[]{1,3,SIZE,SIZE}));
    else if(name.equals("pixel_mask")){
     TensorInfo info=(TensorInfo)node.getValue().getInfo();
     if(info.type==OnnxJavaType.INT64){long[] m=new long[n];Arrays.fill(m,1L);tensors.put(name,OnnxTensor.createTensor(env,LongBuffer.wrap(m),new long[]{1,SIZE,SIZE}));}
     else if(info.type==OnnxJavaType.INT32){int[] m=new int[n];Arrays.fill(m,1);tensors.put(name,OnnxTensor.createTensor(env,IntBuffer.wrap(m),new long[]{1,SIZE,SIZE}));}
     else if(info.type==OnnxJavaType.BOOL){boolean[][][] m=new boolean[1][SIZE][SIZE];for(boolean[] row:m[0])Arrays.fill(row,true);tensors.put(name,OnnxTensor.createTensor(env,m));}
     else throw new IOException("unexpected mask type "+info.type);
    }else throw new IOException("unexpected model input "+name);
   }
   long t=android.os.SystemClock.elapsedRealtimeNanos();
   try(OrtSession.Result result=session.run(tensors)){
    runMs=(android.os.SystemClock.elapsedRealtimeNanos()-t)/1000000;
    if(profiling&&++profRuns>=5)finishProfile();
    float[][] cls=null;float[][][] masks=null;
    for(int i=0;i<result.size();i++){
     Object v=result.get(i).getValue();
     if(v instanceof float[][][]){float[][][] a=(float[][][])v;if(a.length==1&&a[0].length>0&&a[0][0].length==CLASSES+1)cls=a[0];}
     else if(v instanceof float[][][][]){float[][][][] a=(float[][][][])v;if(a.length==1)masks=a[0];}
    }
    if(cls==null||masks==null||cls.length!=masks.length)throw new IOException("MaskFormer output shape");
    return guide(fuse(cls,masks),light,highlights,roll,night,image);
   }
  }finally{for(OnnxTensor t:tensors.values())t.close();}
 }
 static int[][] fuse(float[][] cls,float[][][] masks){
  int q=cls.length,h=masks[0].length,w=masks[0][0].length;
  float[][] prob=new float[q][CLASSES];
  for(int i=0;i<q;i++){
   float max=-Float.MAX_VALUE;for(float z:cls[i])max=Math.max(max,z);
   double sum=0;for(float z:cls[i])sum+=Math.exp(z-max);
   for(int c=0;c<CLASSES;c++)prob[i][c]=(float)(Math.exp(cls[i][c]-max)/sum);
  }
  int[][] labels=new int[GRID][GRID];float[] score=new float[CLASSES];
  for(int y=0;y<GRID;y++)for(int x=0;x<GRID;x++){
   Arrays.fill(score,0);
   int sy=Math.min(h-1,(int)((y+.5)*h/GRID)),sx=Math.min(w-1,(int)((x+.5)*w/GRID));
   for(int i=0;i<q;i++){float v=(float)(1/(1+Math.exp(-masks[i][sy][sx])));if(v<.001f)continue;
    for(int c=0;c<CLASSES;c++)score[c]+=v*prob[i][c];}
   int best=0;for(int c=1;c<CLASSES;c++)if(score[c]>score[best])best=c;
   // MaskFormer semantic scores are unnormalized; conservative minimum, not a probability.
   labels[y][x]=score[best]>=.20f?best:-1;
  }
  return labels;
 }
 // Distinct sky, cloud, mountain, building and water groups. Unknown is never relabeled.
 static int group(int c){
  switch(c){case 145:return 0;case 94:return 1;case 115:case 123:return 2;
   case 84:case 116:case 139:case 146:return 3;
   case 136:case 143:case 166:return 4;
   case 85:case 112:case 117:case 130:case 157:return 5;
   case 137:return 6;default:return -1;}
 }
 Result guide(int[][] labels,float light,float hi,float roll,boolean night,Bitmap image){
  int h=labels.length,w=labels[0].length,n=h*w;
  int[] count=new int[7];float[] xs=new float[7],ys=new float[7];
  ArrayList<Float> skyline=new ArrayList<>(),waterline=new ArrayList<>();
  for(int x=0;x<w;x++){int skyBottom=-1,waterTop=-1;
   for(int y=0;y<h;y++){
    int g=group(labels[y][x]);if(g<0)continue;
    count[g]++;xs[g]+=(x+.5f)/w;ys[g]+=(y+.5f)/h;
    if((g==0||g==1)&&y<h*.9)skyBottom=y;
    if(g==4&&waterTop<0)waterTop=y;
   }
   if(skyBottom>=h*.10&&skyBottom<h*.85&&skyBottom+1<h){
    int below=group(labels[skyBottom+1][x]);if(below>=2)skyline.add((skyBottom+1f)/h);}
   if(waterTop>h*.1&&waterTop<h*.85)waterline.add(waterTop/(float)h);
  }
  for(int i=0;i<7;i++)if(count[i]>0){xs[i]/=count[i];ys[i]/=count[i];}
  int[][] groups=new int[h][w];for(int yy=0;yy<h;yy++)for(int xx=0;xx<w;xx++)groups[yy][xx]=group(labels[yy][xx]);
  float scale=200f/Math.max(image.getWidth(),image.getHeight());int gw=Math.max(2,Math.round(image.getWidth()*scale)),gh=Math.max(2,Math.round(image.getHeight()*scale));
  Bitmap geo=Bitmap.createScaledBitmap(image,gw,gh,true);int[] gray=new int[gw*gh];geo.getPixels(gray,0,gw,0,0,gw,gh);if(geo!=image)geo.recycle();
  for(int i=0;i<gray.length;i++){int p=gray[i];gray[i]=((p>>16&255)*77+(p>>8&255)*150+(p&255)*29)>>8;}
  SceneGeometry.Evidence ev=SceneGeometry.analyze(gray,gw,gh,groups);
  String[] names={"하늘","구름","산","건물","수면","식생","도로"};
  StringBuilder status=new StringBuilder("분할 · "+engine+"\n");
  for(int i=0;i<5;i++){if(i>0)status.append(" ");status.append(names[i]).append(Math.round(100f*count[i]/n)).append("%");}
  float lens=night||light<.22f?1f:.6f;
  Composition.Scene scene=null;
  if(count[4]>n*.12&&ev.mirrored()){
   float y=ev.axis;scene=new Composition.Scene(3,.5f,y,.5f,.5f,.8f,1f,light,hi,roll);
  }else if(count[3]>n*.20){
   scene=new Composition.Scene(5,xs[3],ys[3],xs[3]<.5f?1f/3:2f/3,1f/3,.65f,1f,light,hi,roll);
  }else if(count[1]>n*.12&&count[0]+count[1]>n*.25){
   float x=xs[1],y=ys[1];scene=new Composition.Scene(5,x,y,x<.5f?1f/3:2f/3,1f/3,.8f,lens,light,hi,roll);
  }else if(skyline.size()>=w*.35){
   float y=median(skyline);boolean emphasize=count[0]+count[1]>n*.35;
   scene=new Composition.Scene(emphasize?1:2,.5f,y,.5f,emphasize?2f/3:1f/3,.8f,lens,light,hi,roll);
  }else if(count[2]>n*.12){
   float x=xs[2],y=ys[2];scene=new Composition.Scene(5,x,y,x<.5f?1f/3:2f/3,1f/3,.75f,1f,light,hi,roll);
  }else if(count[6]>n*.12){
   scene=new Composition.Scene(4,xs[6],ys[6],.5f,2f/3,.7f,lens,light,hi,roll);
  }else if(count[5]>n*.15){
   float x=xs[5],y=ys[5];scene=new Composition.Scene(5,x,y,x<.5f?1f/3:2f/3,y<.5f?1f/3:2f/3,.7f,1f,light,hi,roll);
  }
  if(count[3]>n*.08)status.append(ev.lines>=2?String.format(Locale.US,"\n건물 직선 %d · 기울기 %+.1f° · 편차 %.1f°",ev.lines,ev.angle,ev.spread):"\n건물 수직선 근거 부족");
  if(count[4]>n*.08)status.append(ev.mirrored()?String.format(Locale.US,"\n반영 상관 %.2f · 축 %.0f%%",ev.reflection,ev.axis*100):"\n수면 반영 미확인");
  status.append("\n").append(provider).append(" · 모델 ").append(runMs).append("ms");
  if(scene==null)status.append("\n구도는 색상/경계 보조");
  String hint="";
  if(count[3]>n*.15&&ev.lines>=2){
   if(ev.spread>=8)hint="건물 원근 수렴 · 카메라를 덜 위로 기울이세요";
   else if(Math.abs(ev.angle)>2)hint=String.format(Locale.US,"건물 수직선 %+.1f° · 좌우 기울기 조정",ev.angle);
  }
  return new Result(scene,status.toString(),hint);
 }
 static float median(ArrayList<Float> a){Collections.sort(a);return a.get(a.size()/2);}
}
