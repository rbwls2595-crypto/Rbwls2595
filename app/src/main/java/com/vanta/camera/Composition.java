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
 public static float[] smooth(float[] previous,float[] target,float alpha){alpha=Math.max(0,Math.min(1,alpha));return new float[]{previous[0]+alpha*(target[0]-previous[0]),previous[1]+alpha*(target[1]-previous[1])};}
 public static boolean aligned(float[] a){return Math.abs(a[0]-.5f)<=.04f&&Math.abs(a[1]-.5f)<=.045f;}
 public static String aimMessage(float[] a){float dx=a[0]-.5f,dy=a[1]-.5f;if(aligned(a))return "십자선 정렬 완료";
  if(Math.abs(dx)>=Math.abs(dy))return dx<0?"왼쪽으로 조준 · 두 십자선을 맞추세요":"오른쪽으로 조준 · 두 십자선을 맞추세요";
  return dy<0?"위쪽으로 조준 · 두 십자선을 맞추세요":"아래쪽으로 조준 · 두 십자선을 맞추세요";}
 public static String horizonMessage(Horizon h){float diff=h.y-h.target;if(Math.abs(diff)<=.045f)return "수평 경계 후보 · 삼분할 위치 양호";return diff>0?"카메라를 아래로 조준 · 경계선을 위로":"카메라를 위로 조준 · 경계선을 아래로";}
}
