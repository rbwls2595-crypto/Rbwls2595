package com.vanta.camera;
import java.util.Arrays;

/** Image-coordinate geometry; scores are evidence, not calibrated probabilities. */
final class SceneGeometry {
 static final class Evidence {
  float angle=Float.NaN, spread=Float.NaN, axis=Float.NaN, reflection=Float.NaN;
  int lines, pairs;
  boolean mirrored(){return pairs>=100 && Float.isFinite(reflection)&&reflection>=.58f;}
 }
 static int group(int[][] g,int x,int y,int w,int h){return g[Math.min(g.length-1,y*g.length/h)][Math.min(g[0].length-1,x*g[0].length/w)];}
 static Evidence analyze(int[] l,int w,int h,int[][] g){
  Evidence e=new Evidence();
  int stride=w+2*h+8, offset=h+4;
  int[][] votes=new int[41][stride], top=new int[41][stride], bottom=new int[41][stride];
  for(int[] a:top)Arrays.fill(a,h);
  double[] slopes=new double[41];for(int i=0;i<41;i++)slopes[i]=Math.tan(Math.toRadians(i-20));
  for(int y=2;y<h-2;y++)for(int x=2;x<w-2;x++){
   if(group(g,x,y,w,h)!=3)continue;
   int dx=l[y*w+x+1]-l[y*w+x-1],dy=l[(y+1)*w+x]-l[(y-1)*w+x];
   if(Math.abs(dx)<24||Math.abs(dy)>Math.abs(dx)*.65)continue;
   for(int a=-20;a<=20;a++){
    double slope=slopes[a+20];
    if(Math.abs(dy+slope*dx)>Math.abs(dx)*.25+5)continue;
    int b=(int)Math.round(x-slope*(y-h/2.0))+offset;
    if(b<0||b>=stride)continue;
    int k=a+20;votes[k][b]++;top[k][b]=Math.min(top[k][b],y);bottom[k][b]=Math.max(bottom[k][b],y);
   }
  }
  int[] angles=new int[8], positions=new int[8];
  for(int i=0;i<8;i++){
   int best=0,ba=0,bb=0;
   for(int a=0;a<41;a++)for(int b=0;b<stride;b++){
    if(bottom[a][b]-top[a][b]<h*.27||votes[a][b]<Math.max(9,h*.15))continue;
    boolean near=false;for(int j=0;j<i;j++)if(Math.abs(positions[j]-b)<Math.max(5,w*.045)){near=true;break;}
    if(!near&&votes[a][b]>best){best=votes[a][b];ba=a;bb=b;}
   }
   if(best==0)break;
   angles[i]=ba-20;positions[i]=bb;e.lines++;
  }
  if(e.lines>=2){Arrays.sort(angles,0,e.lines);e.angle=(angles[(e.lines-1)/2]+angles[e.lines/2])/2f;e.spread=angles[e.lines-1]-angles[0];}
  int[] shore=new int[w];Arrays.fill(shore,-1);int[] rows=new int[w];int n=0;
  for(int x=2;x<w-2;x++){
   for(int y=h/8;y<h*7/8;y++){
    if(group(g,x,y,w,h)==4&&group(g,x,y-2,w,h)!=4&&group(g,x,Math.min(h-1,y+h/12),w,h)==4){shore[x]=y;rows[n++]=y;break;}
   }
  }
  if(n<w*.45)return e;
  Arrays.sort(rows,0,n);int mid=rows[n/2];if(rows[n*3/4]-rows[n/4]>h*.075)return e;
  for(int axis=mid-3;axis<=mid+3;axis++){
   if(axis<h/8||axis>=h*7/8)continue;
   double sa=0,sb=0,saa=0,sbb=0,sab=0,ya=0,yb=0,yaa=0,ybb=0,yab=0;int count=0,cols=0;
   for(int x=2;x<w-2;x+=2){
    if(shore[x]<0||Math.abs(shore[x]-axis)>h*.07)continue;
    int local=0;
    for(int d=3;d<Math.min(axis-1,h-axis-1);d+=2){
     int y1=axis-d,y2=axis+d;
     int above=group(g,x,y1,w,h);
     if(above<0||above==4||group(g,x,y2,w,h)!=4)continue;
     int a=l[y1*w+x+1]-l[y1*w+x-1],b=l[y2*w+x+1]-l[y2*w+x-1];
     int u=l[(y1+1)*w+x]-l[(y1-1)*w+x],v=l[(y2-1)*w+x]-l[(y2+1)*w+x];
     if(Math.max(Math.max(Math.abs(a),Math.abs(b)),Math.max(Math.abs(u),Math.abs(v)))<12)continue;
     sa+=a;sb+=b;saa+=a*a;sbb+=b*b;sab+=a*b;ya+=u;yb+=v;yaa+=u*u;ybb+=v*v;yab+=u*v;count++;local++;
    }if(local>=3)cols++;
   }
   if(count<100||cols<w*.18)continue;
   double va=saa-sa*sa/count,vb=sbb-sb*sb/count;
   if(va/count<30||vb/count<30)continue;
   double vya=yaa-ya*ya/count,vyb=ybb-yb*yb/count;
   if(vya/count<20||vyb/count<20)continue;
   float cx=(float)((sab-sa*sb/count)/Math.sqrt(va*vb)),cy=(float)((yab-ya*yb/count)/Math.sqrt(vya*vyb));
   float corr=Math.min(cx,cy);
   if(!Float.isFinite(e.reflection)||corr>e.reflection){e.reflection=corr;e.axis=axis/(float)(h-1);e.pairs=count;}
  }
  return e;
 }
}
