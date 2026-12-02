package com.vanta.camera;
public final class AdaptiveVideoTest {
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 public static void main(String[] args){
  AdaptiveVideo.Values dark=AdaptiveVideo.target(.08f,.9f,.01f,.2f,.1f),day=AdaptiveVideo.target(.7f,.01f,.01f,0,0),lights=AdaptiveVideo.target(.25f,.5f,.2f,0,.5f);
  check(dark.bright>day.bright&&dark.noise>day.noise);check(lights.highlight>day.highlight);check(dark.warm<0);
  AdaptiveVideo.Values step=AdaptiveVideo.smooth(day,dark,.033f);check(step.bright>day.bright&&step.bright<dark.bright);check(step.motion<dark.motion);
  check(AdaptiveVideo.budget(0,25,0,0)==1);check(AdaptiveVideo.budget(0,19,0,0)==2);check(AdaptiveVideo.budget(0,30,2,0)==2);check(AdaptiveVideo.budget(2,30,0,19)==2);check(AdaptiveVideo.budget(2,30,0,20)==1);check(dark.bright<=.29f&&dark.noise<=.17f);check(lights.bright<dark.bright);check(AdaptiveVideo.budget(1,28,0,0)==2);check(AdaptiveVideo.budget(2,28,0,0)==3);check(AdaptiveVideo.budget(3,28,0,0)==3);check(AdaptiveVideo.budget(0,30,3,0)==3);
  check(AdaptiveVideo.forecastFloor(0,Float.NaN)==0);check(AdaptiveVideo.forecastFloor(1,Float.NaN)==1);check(AdaptiveVideo.forecastFloor(0,.72f)==2);check(AdaptiveVideo.forecastFloor(0,.91f)==3);check(AdaptiveVideo.forecastFloor(3,.2f)==3);
  check(AdaptiveVideo.isoNoise(.12f,2400,2)==.10f);check(AdaptiveVideo.isoNoise(.12f,2400,1)>.12f);check(AdaptiveVideo.isoNoise(.25f,0,1)==.25f);
  System.out.println("AdaptiveVideoTest PASS");
 }
}
