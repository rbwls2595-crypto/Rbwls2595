package com.vanta.camera;
/** Bounded, statistics-driven scene adaptation; not a neural classifier. */
final class AdaptiveVideo {
 static final class Values {
  final float bright,noise,highlight,detail,warm,saturation,motion;
  final String scene;
  Values(float b,float n,float h,float d,float w,float s,float m,String label){bright=b;noise=n;highlight=h;detail=d;warm=w;saturation=s;motion=m;scene=label;}
 }
 static float clamp(float x,float lo,float hi){return Math.max(lo,Math.min(hi,x));}
 static float mix(float a,float b,float t){return a+(b-a)*t;}
 static Values defaults(){return new Values(.65f,.45f,.70f,.25f,0,1,0,"분석 대기");}
 static Values target(float mean,float dark,float hot,float cast,float motion){
  float night=clamp((.52f-mean)/.42f,0,1);
  float b=clamp(.10f+.68f*night+.09f*dark-.18f*hot,.08f,.85f);
  float n=clamp(.14f+.52f*night+.08f*dark,.12f,.75f);
  float h=clamp(.58f+hot*1.7f+dark*.14f,.58f,.94f);
  float d=clamp(.34f-.15f*night+.04f*(1-motion),.18f,.38f);
  float warm=clamp(-cast*.22f,-.045f,.045f);
  float sat=clamp(1.03f-.14f*night,.88f,1.03f);
  String label=mean>.53f?"밝은 장면":dark>.65f&&hot<.035f?"매우 어두운 장면":hot>.065f?"강한 조명 / 역광":mean<.27f?"저조도 장면":"혼합 조명";
  return new Values(b,n,h,d,warm,sat,clamp(motion,0,1),label);
 }
 static Values smooth(Values old,Values target,float seconds){
  float t=1-(float)Math.exp(-clamp(seconds,0,.8f)/.65f);
  return new Values(mix(old.bright,target.bright,t),mix(old.noise,target.noise,t),mix(old.highlight,target.highlight,t),mix(old.detail,target.detail,t),mix(old.warm,target.warm,t),mix(old.saturation,target.saturation,t),mix(old.motion,target.motion,Math.min(1,t*2)),target.scene);
 }
 static int budget(int current,float fps,int thermal,int goodWindows){
  if(thermal>=3)return 3;
  int floor=thermal>=2?1:0;
  if(fps>0&&fps<25)return Math.max(2,Math.min(3,current+1));
  if(fps>0&&fps<28.5f)return Math.min(3,Math.max(floor,current+1));
  if(fps>=29.5f&&goodWindows>=10)return Math.max(floor,current-1);
  if(current<floor)return floor;
  return current;
 }
}
