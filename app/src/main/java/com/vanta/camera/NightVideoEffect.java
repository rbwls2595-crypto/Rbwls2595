package com.vanta.camera;

import android.content.Context;
import android.opengl.GLES20;
import androidx.media3.common.VideoFrameProcessingException;
import androidx.media3.common.util.GlProgram;
import androidx.media3.common.util.GlUtil;
import androidx.media3.common.util.Size;
import androidx.media3.effect.BaseGlShaderProgram;
import androidx.media3.effect.GlEffect;

/** SDR spatial and motion-gated two-frame temporal filtering. No neural model. */
@androidx.media3.common.util.UnstableApi
final class NightVideoEffect implements GlEffect {
 volatile boolean enabled=true;
 volatile float bright=.20f, noise=.12f, highlights=.65f, detail=.25f;
 volatile float thermalScale=1f;
 volatile boolean temporal=false, auto=true;
 volatile int budget=2, thermalStatus=0,profile=2,forecastFloor=0,iso=0;
 volatile AdaptiveVideo.Values current=AdaptiveVideo.defaults();
 volatile float liveFps=0, submitMs=0;
 volatile String renderer="unknown";
 @Override public BaseGlShaderProgram toGlShaderProgram(Context context, boolean useHdr) throws VideoFrameProcessingException {
  if(useHdr)throw new VideoFrameProcessingException("Night video requires SDR");
  return new Program(this);
 }
 static final class Program extends BaseGlShaderProgram {
  final NightVideoEffect settings;
  final GlProgram gl, copy;
  float dx,dy;
  static final int SW=32,SH=18;
  int sampleTex,sampleFbo,goodWindows; long nextSample=0, lastAutoTick=0;
  final java.nio.ByteBuffer pixels=java.nio.ByteBuffer.allocateDirect(SW*SH*4);
  final float[] prior=new float[SW*SH]; boolean priorValid=false, sampleFailed=false;
  AdaptiveVideo.Values target=AdaptiveVideo.defaults(), applied=AdaptiveVideo.defaults();
  int historyTex, historyFbo, hw, hh;
  long lastPts=Long.MIN_VALUE, windowStart=0; int frames=0;
  double submissionSum=0;
  static final float[] QUAD={-1,-1,0,1,1,-1,0,1,-1,1,0,1,1,1,0,1};
  static final String VERT="attribute vec4 aPosition; varying vec2 uv; void main(){gl_Position=aPosition;uv=aPosition.xy*0.5+0.5;}";
  static final String FRAG="precision highp float; varying vec2 uv; uniform sampler2D tex; uniform vec2 stepXY; uniform vec4 controls; uniform float active; uniform sampler2D history; uniform float historyMix; uniform vec2 colorTune; uniform float lowCost;"+
    "float lum(vec3 c){return dot(c,vec3(0.2126,0.7152,0.0722));}"+
    "void main(){vec4 src=texture2D(tex,uv); if(active<0.5){gl_FragColor=src;return;} vec3 c=src.rgb; float y=lum(c);"+
    "vec3 avg=c; if(lowCost<0.5){vec3 a=texture2D(tex,uv+vec2(stepXY.x,0.0)).rgb;vec3 b=texture2D(tex,uv-vec2(stepXY.x,0.0)).rgb;"+
    "vec3 d=texture2D(tex,uv+vec2(0.0,stepXY.y)).rgb;vec3 e=texture2D(tex,uv-vec2(0.0,stepXY.y)).rgb;"+
    "float wa=exp(-length(a-c)*12.0),wb=exp(-length(b-c)*12.0),wd=exp(-length(d-c)*12.0),we=exp(-length(e-c)*12.0);"+
    "avg=(c*2.0+a*wa+b*wb+d*wd+e*we)/(2.0+wa+wb+wd+we);}else if(lowCost<1.5){vec3 a=texture2D(tex,uv+vec2(stepXY.x,0.0)).rgb;vec3 b=texture2D(tex,uv-vec2(stepXY.x,0.0)).rgb;float wa=1.0-smoothstep(0.02,0.12,abs(lum(a)-y));float wb=1.0-smoothstep(0.02,0.12,abs(lum(b)-y));avg=(c*2.0+a*wa+b*wb)/(2.0+wa+wb);}"+
    "float dark=1.0-smoothstep(0.15,0.65,y);float yn=lum(avg);float nr=controls.y*(0.25+0.75*dark);float edge=1.0-smoothstep(0.025,0.10,abs(y-yn));vec3 clean=vec3(mix(y,yn,nr*edge)) + mix(c-vec3(y),avg-vec3(yn),min(0.65,nr*1.65)*edge);"+
    "if(historyMix>0.0){vec3 old=texture2D(history,uv).rgb;float delta=length(old-avg);float edge=length(c-avg);float keep=(1.0-smoothstep(0.035,0.115,delta))*(1.0-smoothstep(0.04,0.16,edge));clean=mix(clean,old,historyMix*keep*(0.35+0.65*dark));}"+
    "clean+=clamp(c-avg,vec3(-0.035),vec3(0.035))*controls.w*(1.0-0.75*dark);"+
    "float l=lum(clean);float lift=controls.x*0.28*l*(1.0-l)*(1.0-l);"+
    "float protect=1.0-controls.z*smoothstep(0.42,0.94,max(max(clean.r,clean.g),clean.b));"+
    "vec3 outc=clean*(1.0+lift*protect/max(l,0.035));float white=max(max(outc.r,outc.g),outc.b);outc*=1.0-controls.z*0.10*smoothstep(0.76,1.0,white);outc*=vec3(1.0+colorTune.x,1.0,1.0-colorTune.x);outc=mix(vec3(lum(outc)),outc,colorTune.y);float ol=lum(outc);float contrast=ol+(ol-0.38)*0.10*smoothstep(0.025,0.16,ol)*(1.0-smoothstep(0.60,0.92,ol));outc*=clamp(contrast/max(ol,0.001),0.88,1.10);outc=clamp(outc,0.0,1.0);gl_FragColor=vec4(outc,src.a);}";
  Program(NightVideoEffect settings)throws VideoFrameProcessingException{
   super(false,1);this.settings=settings;
   try{gl=new GlProgram(VERT,FRAG);gl.setBufferAttribute("aPosition",QUAD,4);copy=new GlProgram(VERT,"precision mediump float; varying vec2 uv; uniform sampler2D tex; void main(){gl_FragColor=texture2D(tex,uv);}");copy.setBufferAttribute("aPosition",QUAD,4);settings.renderer=String.valueOf(GLES20.glGetString(GLES20.GL_RENDERER));}catch(GlUtil.GlException e){throw new VideoFrameProcessingException(e);}
  }
  @Override public Size configure(int w,int h)throws VideoFrameProcessingException{
   disposeHistory(); disposeSample(); priorValid=false; sampleFailed=false; nextSample=0; lastAutoTick=0; dx=1f/w;dy=1f/h;hw=Math.max(1,w/2);hh=Math.max(1,h/2);
   int[] previous=new int[1], ids=new int[1]; GLES20.glGetIntegerv(GLES20.GL_FRAMEBUFFER_BINDING,previous,0);
   try{
    GLES20.glGenTextures(1,ids,0);historyTex=ids[0];GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,historyTex);
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MIN_FILTER,GLES20.GL_LINEAR);
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MAG_FILTER,GLES20.GL_LINEAR);
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_WRAP_S,GLES20.GL_CLAMP_TO_EDGE);
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_WRAP_T,GLES20.GL_CLAMP_TO_EDGE);
    GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D,0,GLES20.GL_RGBA,hw,hh,0,GLES20.GL_RGBA,GLES20.GL_UNSIGNED_BYTE,null);
    GLES20.glGenFramebuffers(1,ids,0);historyFbo=ids[0];GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER,historyFbo);
    GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER,GLES20.GL_COLOR_ATTACHMENT0,GLES20.GL_TEXTURE_2D,historyTex,0);
    if(GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)!=GLES20.GL_FRAMEBUFFER_COMPLETE)disposeHistory();
    GlUtil.checkGlError();
   }catch(GlUtil.GlException e){disposeHistory();android.util.Log.w("VantaNight","Temporal buffer unavailable; spatial only",e);}
   finally{GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER,previous[0]);}
   return new Size(w,h);
  }
  void disposeSample(){if(sampleFbo!=0)GLES20.glDeleteFramebuffers(1,new int[]{sampleFbo},0);if(sampleTex!=0)GLES20.glDeleteTextures(1,new int[]{sampleTex},0);sampleFbo=0;sampleTex=0;}
  void analyze(int input)throws GlUtil.GlException{
   int[] fbo=new int[1], vp=new int[4], ids=new int[1];GLES20.glGetIntegerv(GLES20.GL_FRAMEBUFFER_BINDING,fbo,0);GLES20.glGetIntegerv(GLES20.GL_VIEWPORT,vp,0);
   try{
    if(sampleFbo==0){
     GLES20.glGenTextures(1,ids,0);sampleTex=ids[0];GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,sampleTex);
     GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MIN_FILTER,GLES20.GL_LINEAR);GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MAG_FILTER,GLES20.GL_LINEAR);
     GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_WRAP_S,GLES20.GL_CLAMP_TO_EDGE);GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_WRAP_T,GLES20.GL_CLAMP_TO_EDGE);
     GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D,0,GLES20.GL_RGBA,SW,SH,0,GLES20.GL_RGBA,GLES20.GL_UNSIGNED_BYTE,null);
     GLES20.glGenFramebuffers(1,ids,0);sampleFbo=ids[0];GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER,sampleFbo);GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER,GLES20.GL_COLOR_ATTACHMENT0,GLES20.GL_TEXTURE_2D,sampleTex,0);
     if(GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)!=GLES20.GL_FRAMEBUFFER_COMPLETE){sampleFailed=true;disposeSample();return;}
    }
    GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER,sampleFbo);GLES20.glViewport(0,0,SW,SH);copy.use();copy.setSamplerTexIdUniform("tex",input,0);copy.bindAttributesAndUniforms();GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP,0,4);
    pixels.clear();GLES20.glReadPixels(0,0,SW,SH,GLES20.GL_RGBA,GLES20.GL_UNSIGNED_BYTE,pixels);GlUtil.checkGlError();
    float mean=0,dark=0,hot=0,cast=0,weight=0,motion=0;
    for(int i=0;i<SW*SH;i++){float r=(pixels.get(i*4)&255)/255f,g=(pixels.get(i*4+1)&255)/255f,b=(pixels.get(i*4+2)&255)/255f;float y=.2126f*r+.7152f*g+.0722f*b;mean+=y;if(y<.18f)dark++;if(Math.max(r,Math.max(g,b))>.85f)hot++;if(y>.15f&&y<.8f&&Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b))<.35f){cast+=r-b;weight++;}if(priorValid)motion+=Math.abs(y-prior[i]);prior[i]=y;}
    float n=SW*SH;target=AdaptiveVideo.target(mean/n,dark/n,hot/n,weight>0?cast/weight:0,priorValid?AdaptiveVideo.clamp(motion/n*5,0,1):0);priorValid=true;
   }finally{GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER,fbo[0]);GLES20.glViewport(vp[0],vp[1],vp[2],vp[3]);}
  }
  void disposeHistory(){if(historyFbo!=0)GLES20.glDeleteFramebuffers(1,new int[]{historyFbo},0);if(historyTex!=0)GLES20.glDeleteTextures(1,new int[]{historyTex},0);historyFbo=0;historyTex=0;lastPts=Long.MIN_VALUE;}
  @Override public void flush(){lastPts=Long.MIN_VALUE;priorValid=false;nextSample=0;lastAutoTick=0;super.flush();}
  void saveHistory(int inputTexId)throws GlUtil.GlException{
   int[] fbo=new int[1], viewport=new int[4];GLES20.glGetIntegerv(GLES20.GL_FRAMEBUFFER_BINDING,fbo,0);GLES20.glGetIntegerv(GLES20.GL_VIEWPORT,viewport,0);
   try{GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER,historyFbo);GLES20.glViewport(0,0,hw,hh);
    copy.use();copy.setSamplerTexIdUniform("tex",inputTexId,0);copy.bindAttributesAndUniforms();GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP,0,4);GlUtil.checkGlError();
   }finally{GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER,fbo[0]);GLES20.glViewport(viewport[0],viewport[1],viewport[2],viewport[3]);}
  }
  @Override public void drawFrame(int inputTexId,long presentationTimeUs)throws VideoFrameProcessingException{
   long now=System.nanoTime();int budget=Math.max(Math.max(settings.budget,settings.profile),Math.max(settings.forecastFloor,settings.thermalStatus>=3?3:settings.thermalStatus>=2?2:0));boolean thermalBypass=settings.thermalStatus>=3;
   if(!thermalBypass&&settings.auto&&settings.enabled&&!sampleFailed&&now>=nextSample){
    nextSample=now+(settings.profile==2?(budget>=3?5000000000L:2500000000L):budget==0?550000000L:budget==1?1000000000L:budget==2?2000000000L:4000000000L);
    try{analyze(inputTexId);}catch(GlUtil.GlException e){sampleFailed=true;disposeSample();android.util.Log.w("VantaNight","Auto analysis unavailable",e);}
   }
   float dt=lastAutoTick==0?.033f:(now-lastAutoTick)/1e9f;lastAutoTick=now;
   AdaptiveVideo.Values manual=new AdaptiveVideo.Values(settings.bright,settings.noise,settings.highlights,settings.detail,0,1,0,"수동");
   if(!thermalBypass&&settings.auto&&!sampleFailed){applied=AdaptiveVideo.smooth(applied,target,dt);}else{applied=manual;}
   AdaptiveVideo.Values v=applied;settings.current=v;
   boolean useHistory=settings.profile==0&&!thermalBypass&&settings.enabled&&settings.temporal&&settings.thermalScale>=.9f&&budget==0&&historyFbo!=0;
   boolean valid=useHistory&&lastPts!=Long.MIN_VALUE&&presentationTimeUs>lastPts&&presentationTimeUs-lastPts<100000;
   try{gl.use();gl.setSamplerTexIdUniform("tex",inputTexId,0);gl.setSamplerTexIdUniform("history",valid?historyTex:inputTexId,1);gl.setFloatUniform("historyMix",valid?Math.min(.15f,v.noise*.45f)*(1f-.75f*v.motion):0);gl.setFloatsUniform("stepXY",new float[]{dx,dy});float t=Math.min(settings.thermalScale,budget==0?1f:budget==1?.8f:budget==2?.55f:0f);gl.setFloatsUniform("controls",new float[]{v.bright,AdaptiveVideo.isoNoise(v.noise,settings.auto?settings.iso:0,settings.profile)*t,v.highlight,v.detail*t});gl.setFloatsUniform("colorTune",new float[]{v.warm,v.saturation});gl.setFloatUniform("lowCost",budget>=3?2:budget==2?1:0);gl.setFloatUniform("active",settings.enabled&&!thermalBypass?1:0);gl.bindAttributesAndUniforms();GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP,0,4);GlUtil.checkGlError();if(useHistory){try{saveHistory(inputTexId);lastPts=presentationTimeUs;}catch(GlUtil.GlException e){disposeHistory();android.util.Log.w("VantaNight","Temporal pass disabled",e);}}else lastPts=Long.MIN_VALUE;
    long end=System.nanoTime();if(windowStart==0)windowStart=now;frames++;submissionSum+=(end-now)/1e6;if(end-windowStart>=1000000000L){settings.liveFps=(float)(frames*1e9/(end-windowStart));settings.submitMs=(float)(submissionSum/frames);goodWindows=settings.liveFps>=29.5f&&settings.thermalStatus<2?goodWindows+1:0;int oldBudget=settings.budget;settings.budget=Math.max(settings.profile,AdaptiveVideo.budget(oldBudget,settings.liveFps,settings.thermalStatus,goodWindows));if(oldBudget!=settings.budget)goodWindows=0;windowStart=end;frames=0;submissionSum=0;}
   }catch(GlUtil.GlException e){throw new VideoFrameProcessingException(e,presentationTimeUs);}
  }
  @Override public void release()throws VideoFrameProcessingException{try{super.release();}finally{try{disposeHistory();disposeSample();try{gl.delete();}finally{copy.delete();}}catch(GlUtil.GlException e){throw new VideoFrameProcessingException(e);}}}
 }
}
