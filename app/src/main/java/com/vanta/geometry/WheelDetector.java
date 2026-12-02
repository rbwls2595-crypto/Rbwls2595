package com.vanta.geometry;
import android.media.Image;
import org.opencv.core.*;
import org.opencv.imgproc.Imgproc;
import java.util.*;
import java.nio.ByteBuffer;

/** Classical CV tire/rim candidate detector, not a trained semantic wheel model. */
public final class WheelDetector {
 public static class Wheel {
  public double x,y,w,h,bx,by,score;
  Wheel(RotatedRect e,double s,double scale){
   x=e.center.x*scale;y=e.center.y*scale;score=s;
   double a=e.size.width/2,b=e.size.height/2,t=Math.toRadians(e.angle),c=Math.cos(t),n=Math.sin(t);
   double vy=Math.sqrt(a*a*n*n+b*b*c*c),vx=Math.sqrt(a*a*c*c+b*b*n*n);
   w=2*vx*scale;h=2*vy*scale;by=y+vy*scale;bx=x+(a*a-b*b)*n*c/Math.max(vy,1)*scale;
  }
 }
 public static List<Wheel> detect(Image image){
  int width=image.getWidth(),height=image.getHeight();
  Image.Plane p=image.getPlanes()[0]; ByteBuffer buf=p.getBuffer(); int base=buf.position();
  byte[] pixels=new byte[width*height];int stride=p.getRowStride(),step=p.getPixelStride();
  for(int y=0;y<height;y++)for(int x=0;x<width;x++) pixels[y*width+x]=buf.get(base+y*stride+x*step);
  Mat full=new Mat(height,width,CvType.CV_8UC1),gray=new Mat(),edges=new Mat(),hier=new Mat();
  List<MatOfPoint> contours=new ArrayList<>(); List<Wheel> raw=new ArrayList<>();
  double scale=Math.max(1,width/640.0);
  try{
   full.put(0,0,pixels);Imgproc.resize(full,gray,new Size(Math.round(width/scale),Math.round(height/scale)));
   Imgproc.GaussianBlur(gray,gray,new Size(5,5),1.2); Imgproc.Canny(gray,edges,35,100);
   Imgproc.findContours(edges,contours,hier,Imgproc.RETR_LIST,Imgproc.CHAIN_APPROX_NONE);
   List<RotatedRect> ellipses=new ArrayList<>();List<Double> quality=new ArrayList<>();
   for(MatOfPoint contour:contours){
    if(contour.total()<24)continue;
    MatOfPoint2f points=new MatOfPoint2f(contour.toArray());
    try{
     RotatedRect e=Imgproc.fitEllipse(points);double a=Math.max(e.size.width,e.size.height),b=Math.min(e.size.width,e.size.height);
     if(a<22 || a>gray.rows()*0.65 || b/a<0.30 || e.center.x<0 || e.center.y<0 || e.center.x>=gray.cols() || e.center.y>=gray.rows())continue;
     double fill=Math.abs(Imgproc.contourArea(contour))/(Math.PI*a*b/4);
     if(fill<0.60 || fill>1.25)continue;
     ellipses.add(e);quality.add(Math.min(fill,1));
    }finally{points.release();}
   }
   for(int i=0;i<ellipses.size();i++){
    RotatedRect outer=ellipses.get(i);double od=Math.sqrt(outer.size.area());double best=0;
    for(int j=0;j<ellipses.size();j++){
     if(i==j)continue;RotatedRect inner=ellipses.get(j);double ratio=Math.sqrt(inner.size.area())/od;
     if(ratio<0.48 || ratio>0.86 || Math.hypot(inner.center.x-outer.center.x,inner.center.y-outer.center.y)>0.13*od)continue;
     double r1=Math.min(outer.size.width,outer.size.height)/Math.max(outer.size.width,outer.size.height);
     double r2=Math.min(inner.size.width,inner.size.height)/Math.max(inner.size.width,inner.size.height);
     if(Math.abs(r1-r2)>0.25)continue;
     best=Math.max(best,quality.get(j));
    }
    if(best>0)raw.add(new Wheel(outer,0.5*best+0.5*quality.get(i),scale));
   }
   raw.sort((a,b)->Double.compare(b.score,a.score));List<Wheel> result=new ArrayList<>();
   for(Wheel a:raw){boolean overlap=false;for(Wheel b:result)if(Math.hypot(a.x-b.x,a.y-b.y)<0.45*Math.max(a.h,b.h))overlap=true;if(!overlap)result.add(a);if(result.size()>=16)break;}
   return result;
  }finally{for(Mat m:contours)m.release();full.release();gray.release();edges.release();hier.release();}
 }
}
