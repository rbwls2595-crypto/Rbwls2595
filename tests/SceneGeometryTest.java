package com.vanta.camera;
public final class SceneGeometryTest {
 public static void main(String[] args){
  int w=160,h=120;int[] p=new int[w*h];int[][] g=new int[40][40];
  for(int y=0;y<h;y++)for(int x=0;x<w;x++)p[y*w+x]=((x/15)%2)*200;
  for(int[] row:g)java.util.Arrays.fill(row,3);
  SceneGeometry.Evidence e=SceneGeometry.analyze(p,w,h,g);
  if(e.lines<2||Math.abs(e.angle)>2)throw new AssertionError("vertical");
  for(int y=0;y<40;y++)java.util.Arrays.fill(g[y],y<20?3:4);
  if(SceneGeometry.analyze(p,w,h,g).mirrored())throw new AssertionError("repeated vertical stripes");
  for(int y=0;y<h;y++)for(int x=0;x<w;x++){int yy=y<=h/2?y:h-y;p[y*w+x]=(((x/7)+(yy/5)*3+(x/17)*(yy/11))%5)*50;}
  e=SceneGeometry.analyze(p,w,h,g);
  if(!e.mirrored()||Math.abs(e.axis-.5f)>.05f)throw new AssertionError("reflection");
  for(int y=h/2;y<h;y++)for(int x=0;x<w;x++)p[y*w+x]=100;
  if(SceneGeometry.analyze(p,w,h,g).mirrored())throw new AssertionError("flat water");
  for(int[] row:g)java.util.Arrays.fill(row,0);
  if(SceneGeometry.analyze(p,w,h,g).lines!=0)throw new AssertionError("mask");
  System.out.println("SceneGeometryTest: 5 checks passed");
 }
}
