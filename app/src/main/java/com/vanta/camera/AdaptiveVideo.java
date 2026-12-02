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
 static Values defaults(){return new Values(.20f,.12f,.65f,.25f,0,1,0,"분석 대기");}
 static Values target(float mean,float dark,float hot,float cast,float motion){
  float night=clamp((.52f-mean)/.42f,0,1);
  float b=clamp(.04f+.22f*night+.025f*dark-.10f*hot,.02f,.29f);
  float n=clamp(.04f+.10f*night+.025f*dark,.04f,.17f);
  float h=clamp(.50f+hot*1.4f+dark*.08f,.50f,.85f);
  float d=clamp(.25f-.035f*night+.025f*(1-motion),.20f,.28f);
  float warm=clamp(-cast*.10f,-.025f,.025f);
  float sat=clamp(1.03f-.06f*night,.97f,1.03f);
  String label=mean>.53f?"밝은 장면":dark>.65f&&hot<.035f?"매우 어두운 장면":hot>.065f?"강한 조명 / 역광":mean<.27f?"저조도 장면":"혼합 조명";
  return new Values(b,n,h,d,warm,sat,clamp(motion,0,1),label);
 }
 static Values smooth(Values old,Values target,float seconds){
  float t=1-(float)Math.exp(-clamp(seconds,0,.8f)/.65f);
  return new Values(mix(old.bright,target.bright,t),mix(old.noise,target.noise,t),mix(old.highlight,target.highlight,t),mix(old.detail,target.detail,t),mix(old.warm,target.warm,t),mix(old.saturation,target.saturation,t),mix(old.motion,target.motion,Math.min(1,t*2)),target.scene);
 }
 static float isoNoise(float base,int iso,int profile){float boost=iso>0?clamp((iso-400)/2000f,0,1)*.07f:0;return clamp(base+boost,0,profile==2?.10f:.32f);}
 static int forecastFloor(int status,float forecast){if(status>=3)return 3;if(status>=2)return 2;if(Float.isNaN(forecast))return status>=1?1:0;if(forecast>=.9f)return 3;if(forecast>=.7f)return 2;if(forecast>=.5f||status>=1)return 1;return 0;}
 static int budget(int current,float fps,int thermal,int goodWindows){
  if(thermal>=3)return 3;
  int floor=thermal>=2?2:0;
  if(fps>0&&fps<25)return Math.max(2,Math.min(3,current+1));
  if(fps>0&&fps<29.0f)return Math.min(3,Math.max(floor,current+1));
  if(fps>=29.5f&&goodWindows>=20)return Math.max(floor,current-1);
  if(current<floor)return floor;
  return current;
 }
}
