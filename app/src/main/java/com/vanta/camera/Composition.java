package com.vanta.camera;
/** Geometry-only composition guidance. Horizon is an image edge candidate, not semantic recognition. */
public final class Composition {
 public static final class Car {public final boolean good;public final String message;Car(boolean g,String m){good=g;message=m;}}
 public static Car car(float l,float t,float r,float b){
  float x=(l+r)/2,y=(t+b)/2,w=r-l;
  if(l<.035||r>.965||t<.035||b>.965||w>.88)return new Car(false,"조금 뒤로 이동 · 차량 잘림 방지");
  if(w<.48)return new Car(false,"차량에 가까이 이동하거나 배율 높이기");
  if(x<.42)return new Car(false,"카메라를 왼쪽으로 이동");
  if(x>.58)return new Car(false,"카메라를 오른쪽으로 이동");
  if(y<.46)return new Car(false,"카메라를 위쪽으로 조준");
  if(y>.66)return new Car(false,"카메라를 아래쪽으로 조준");
  return new Car(true,"차량 배치 양호 · 실제 각도는 AR에서 확인");
 }
 public static final class Horizon {public final float y,target;Horizon(float y){this.y=y;target=y<.5f?1f/3:2f/3;}}
 public static Horizon horizon(float[][] grid){
  int h=grid.length;if(h<12)return null;int w=grid[0].length;if(w<12)return null;
  float best=0,second=0;int row=-1;float[] scores=new float[h];
  for(int y=h/5;y<h*4/5;y++){int pos=0,neg=0;float sum=0;
   for(int x=2;x<w-2;x++){float d=(grid[y+1][x]+grid[y][x]-grid[y-1][x]-grid[y-2][x])*.5f;if(d>.095f)pos++;if(d<-.095f)neg++;sum+=Math.min(Math.abs(d),.5f);}
   float consistency=Math.max(pos,neg)/(float)(w-4);if(consistency<.65f)continue;
   float score=consistency*sum/(w-4);scores[y]=score;if(score>best){best=score;row=y;}
  }
  if(row<0||best<.085f)return null;
  for(int y=0;y<h;y++)if(Math.abs(y-row)>3)second=Math.max(second,scores[y]);
  if(second>best*.78f)return null;
  return new Horizon(row/(float)h);
 }
 private static float limit(float v){return Math.max(.08f,Math.min(.92f,v));}
 /** Moving camera aim point, expressed relative to fixed center. Desired car center is 50% x, 56% y. */
 public static float[] carAim(float l,float t,float r,float b){return new float[]{limit((l+r)/2),limit(.5f+(t+b)/2-.56f)};}
 public static float[] horizonAim(Horizon h){return new float[]{.5f,limit(.5f+h.y-h.target)};}
 public static float[] subjectAim(float l,float t,float r,float b){float x=(l+r)/2,y=(t+b)/2;float tx=x<.5f?1f/3:2f/3;float ty=(b-t)>.5f?.5f:1f/3;return new float[]{limit(.5f+x-tx),limit(.5f+y-ty)};}
 public static final class Thirds {
  public final float x,y,score;public final boolean safe,center;public final float[] aim;
  Thirds(float x,float y,float score,boolean safe,boolean center,float cx,float cy){this.x=x;this.y=y;this.score=score;this.safe=safe;this.center=center;aim=new float[]{limit(.5f+cx-x),limit(.5f+cy-y)};}
 }
 /** Select a feasible third intersection. Keep previous target unless improvement is meaningful. */
 public static Thirds thirds(float l,float t,float r,float b,boolean car,Thirds previous){
  float w=r-l,h=b-t,cx=(l+r)/2,cy=(t+b)/2;
  float[] xs={1f/3,2f/3,.5f},ys={1f/3,2f/3,.5f};
  float best=Float.POSITIVE_INFINITY,bx=.5f,by=.5f,oldCost=Float.POSITIVE_INFINITY;
  for(float x:xs)for(float y:ys){
   if(car&&y<.5f)continue;
   float margin=Math.min(Math.min(x-w/2,1-x-w/2),Math.min(y-h/2,1-y-h/2));
   if(margin<.045f)continue;
   float cost=(float)Math.hypot(x-cx,y-cy);
   if(x==.5f)cost+=car?(w>.58f?0f:.09f):.12f;
   if(y==.5f)cost+=car?.09f:.12f;
   if(car&&y==2f/3)cost-=.08f;
   if(margin<.08f)cost+=(.08f-margin)*2;
   if(previous!=null&&Math.abs(x-previous.x)<.001f&&Math.abs(y-previous.y)<.001f)oldCost=cost;
   if(cost<best){best=cost;bx=x;by=y;}
  }
  boolean safe=Float.isFinite(best);
  if(safe&&previous!=null&&oldCost<=best+.10f){bx=previous.x;by=previous.y;}
  float error=(float)Math.hypot(cx-bx,cy-by);
  boolean clipped=l<.025f||t<.025f||r>.975f||b>.975f;
  float score=Math.max(0,100-220*error-(clipped?35:0)-(safe?0:35)-(car&&w<.48f?20:0));
  return new Thirds(bx,by,score,safe,bx==.5f||by==.5f,cx,cy);
 }
 public static boolean fitsCurrent(float l,float t,float r,float b){return l>=.025f&&t>=.025f&&r<=.975f&&b<=.975f;}
 public static String targetName(Thirds a){if(a.x==.5f&&a.y==.5f)return "중앙 안전 구도";if(a.x==.5f)return a.y<.5f?"상단 삼분할선":"하단 삼분할선";if(a.y==.5f)return a.x<.5f?"좌측 삼분할선":"우측 삼분할선";return (a.y<.5f?"상단 ":"하단 ")+(a.x<.5f?"좌측":"우측")+" 교차점";}
 public static final class Scene {
  public final int kind; public final float x,y,tx,ty,confidence,score,lens; public final float[] aim;public final String name;
  Scene(int k,float x,float y,float tx,float ty,float q,float lens,float light,float highlights,float roll){
   kind=k;this.x=x;this.y=y;this.tx=tx;this.ty=ty;confidence=q;this.lens=lens;
   aim=k==0?null:new float[]{limit(.5f+x-tx),limit(.5f+y-ty)};
   name=new String[]{"수동 삼분할","하늘 강조","지면 강조","대칭 구도","리딩라인","여백 강조"}[k];
   float geom=k==0?0:Math.max(0,100-240*(float)Math.hypot(x-tx,y-ty));
   float level=Float.isFinite(roll)?Math.max(0,100-12*Math.abs(roll)):0;
   float exp=Math.max(0,100-200*Math.max(0,highlights-.04f)-100*Math.max(0,.12f-light));
   score=.65f*geom+.20f*level+.15f*exp;
  }
 }
 private static float gray(int c){return (.2126f*((c>>16)&255)+.7152f*((c>>8)&255)+.0722f*(c&255))/255f;}
 /** Low-resolution visual cues, not semantic class labels. Unknown scenes fall back to manual thirds. */
 public static Scene landscape(int[][] rgb,float light,float highlights,float roll,boolean night,int previous){
  int h=rgb.length,w=rgb[0].length;float[][] a=new float[h][w];
  for(int y=0;y<h;y++)for(int x=0;x<w;x++)a[y][x]=gray(rgb[y][x]);
  Horizon line=horizon(a);
  float[] energy=new float[4];float total=0,mx=0,my=0;int blue=0,green=0,topN=0;float topEdges=0,lowEdges=0;
  float leftRight=0,topBottom=0,contrast=0;int pairs=0;
  for(int y=1;y<h-1;y++)for(int x=1;x<w-1;x++){
   float e=Math.abs(a[y][x+1]-a[y][x-1])+Math.abs(a[y+1][x]-a[y-1][x]);float v=Math.max(0,e-.06f);
   total+=v;mx+=v*(x+.5f)/w;my+=v*(y+.5f)/h;energy[(y>=h/2?2:0)+(x>=w/2?1:0)]+=v;
   if(y<h/2){topEdges+=e;topN++;int p=rgb[y][x],rr=(p>>16)&255,gg=(p>>8)&255,bb=p&255;if((bb>rr+12&&bb>=gg-6)||(rr>bb+22&&rr>=gg&&gg>75))blue++;}else lowEdges+=e;
   if(y>=h/2){int p=rgb[y][x],rr=(p>>16)&255,gg=(p>>8)&255,bb=p&255;if(gg>rr+9&&gg>bb+9)green++;}
   leftRight+=Math.abs(a[y][x]-a[y][w-1-x]);topBottom+=Math.abs(a[y][x]-a[h-1-y][x]);contrast+=Math.abs(a[y][x]-light);pairs++;
  }
  float sky=blue/(float)Math.max(1,topN),land=green/(float)Math.max(1,topN);
  float te=topEdges/Math.max(1,topN),be=lowEdges/Math.max(1,topN);
  float lr=leftRight/Math.max(1,pairs),tb=topBottom/Math.max(1,pairs),con=contrast/Math.max(1,pairs);
  float cx=total>0?mx/total:.5f,cy=total>0?my/total:.5f;
  float maxQ=0;for(float e:energy)maxQ=Math.max(maxQ,e/Math.max(.001f,total));
  // Find two converging diagonal edge tracks in the lower half, scanning possible vanishing x.
  float bestRoad=0,vx=.5f;int rows=Math.max(1,h-1-h/2);
  for(int center=2;center<w-2;center+=2){
   float left=0,right=0;int both=0;
   for(int y=h/2;y<h-1;y++){
    float f=(y-h/2)/(float)rows;int xl=Math.round(center+(.08f*w-center)*f),xr=Math.round(center+(.92f*w-center)*f);
    if(xl<1||xr>=w-1||xr-xl<3)continue;
    float el=Math.abs(a[y][xl+1]-a[y][xl-1]),er=Math.abs(a[y][xr+1]-a[y][xr-1]);
    left+=el;right+=er;if(el>.10f&&er>.10f)both++;
   }
   float value=Math.min(left,right)/rows*(both/(float)rows);if(value>bestRoad){bestRoad=value;vx=center/(float)w;}
  }
  float[] q=new float[6];float[] sx={.5f,.5f,.5f,cx,vx,cx},sy={.5f,.5f,.5f,cy,.5f,cy},tx={.5f,.5f,.5f,.5f,.5f,cx<.5f?1f/3:2f/3},ty={.5f,2f/3,1f/3,.5f,.5f,cy<.5f?1f/3:2f/3};
  if(line!=null){sy[1]=sy[2]=line.y;q[1]=.45f+.35f*sky+Math.min(.15f,Math.max(0,be-te));q[2]=.45f+.2f*land+.15f*(1-sky)+Math.min(.10f,Math.max(0,te-be));if(sky>.38f)q[1]+=.15f;else if(sky<.15f)q[2]+=.06f;}
  if(con>.10f&&total>pairs*.025f){float sym=Math.min(lr,tb);q[3]=Math.max(0,.88f-3.5f*sym);if(tb<lr){sx[3]=.5f;sy[3]=line==null?.5f:line.y;}else{sy[3]=.5f;}}
  if(bestRoad>.045f)q[4]=Math.min(.93f,.45f+bestRoad*3.8f);
  if(total>pairs*.015f&&maxQ>.44f)q[5]=Math.min(.89f,.45f+(maxQ-.40f)*1.3f);
  int best=0;float quality=.56f;for(int k=1;k<q.length;k++)if(q[k]>quality){quality=q[k];best=k;}
  if(best!=0&&previous>0&&previous<q.length&&q[previous]>.56f&&q[previous]>=quality-.09f){best=previous;quality=q[best];}
  float lens=night||light<.22f?1f:best==5?(maxQ>.68f?5f:3f):best==1||best==4?.6f:1f;
  return new Scene(best,sx[best],sy[best],tx[best],ty[best],best==0?0:Math.min(1,quality),lens,light,highlights,roll);
 }
 public static float[] smooth(float[] previous,float[] target,float alpha){alpha=Math.max(0,Math.min(1,alpha));return new float[]{previous[0]+alpha*(target[0]-previous[0]),previous[1]+alpha*(target[1]-previous[1])};}
 public static boolean aligned(float[] a){return Math.abs(a[0]-.5f)<=.04f&&Math.abs(a[1]-.5f)<=.045f;}
 public static String aimMessage(float[] a){float dx=a[0]-.5f,dy=a[1]-.5f;if(aligned(a))return "십자선 정렬 완료";
  if(Math.abs(dx)>=Math.abs(dy))return dx<0?"왼쪽으로 조준 · 두 십자선을 맞추세요":"오른쪽으로 조준 · 두 십자선을 맞추세요";
  return dy<0?"위쪽으로 조준 · 두 십자선을 맞추세요":"아래쪽으로 조준 · 두 십자선을 맞추세요";}
 public static String horizonMessage(Horizon h){float diff=h.y-h.target;if(Math.abs(diff)<=.045f)return "수평 경계 후보 · 삼분할 위치 양호";return diff>0?"카메라를 아래로 조준 · 경계선을 위로":"카메라를 위로 조준 · 경계선을 아래로";}
}
