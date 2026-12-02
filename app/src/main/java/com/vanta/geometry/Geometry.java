package com.vanta.geometry;

/** Geometry in ARCore metres; x/z horizontal and y up. */
public final class Geometry {
 public static double[] ground(double[] origin,double[] dir,double y) {
  if (dir[1]>=-0.025) return null;
  double t=(y-origin[1])/dir[1];
  if(t<=0 || t>25) return null;
  return new double[]{origin[0]+t*dir[0],y,origin[2]+t*dir[2]};
 }
 public static double distance(double[] a,double[] b) {return Math.hypot(a[0]-b[0],a[2]-b[2]);}
 /** Bearing from nearest longitudinal end, 0=end-on, 90=side-on. */
 public static double angle(double[] a,double[] b,double[] camera,double trackWidth) {
  double l=distance(a,b); if(l<0.1) return Double.NaN;
  double ux=(b[0]-a[0])/l, uz=(b[2]-a[2])/l;
  double mx=(a[0]+b[0])/2, mz=(a[2]+b[2])/2;
  double nx=-uz,nz=ux;
  double side=(camera[0]-mx)*nx+(camera[2]-mz)*nz;
  double sign=side>=0?1:-1;
  mx-=sign*nx*trackWidth/2; mz-=sign*nz*trackWidth/2;
  double vx=camera[0]-mx,vz=camera[2]-mz;
  return Math.toDegrees(Math.atan2(Math.abs(vx*nx+vz*nz), Math.abs(vx*ux+vz*uz)));
 }
 public static boolean ready(double angle,double height,double target) {return Math.abs(angle-45)<=5 && Math.abs(height-target)<=0.08;}
}
