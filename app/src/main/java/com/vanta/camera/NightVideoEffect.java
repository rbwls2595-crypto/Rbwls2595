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
 volatile float bright=.65f, noise=.45f, highlights=.70f, detail=.25f;
 volatile float thermalScale=1f;
 volatile boolean temporal=true;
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
  int historyTex, historyFbo, hw, hh;
  long lastPts=Long.MIN_VALUE, windowStart=0; int frames=0;
  double submissionSum=0;
  static final float[] QUAD={-1,-1,0,1,1,-1,0,1,-1,1,0,1,1,1,0,1};
  static final String VERT="attribute vec4 aPosition; varying vec2 uv; void main(){gl_Position=aPosition;uv=aPosition.xy*0.5+0.5;}";
  static final String FRAG="precision highp float; varying vec2 uv; uniform sampler2D tex; uniform vec2 stepXY; uniform vec4 controls; uniform float active; uniform sampler2D history; uniform float historyMix;"+
    "float lum(vec3 c){return dot(c,vec3(0.2126,0.7152,0.0722));}"+
    "void main(){vec4 src=texture2D(tex,uv); if(active<0.5){gl_FragColor=src;return;} vec3 c=src.rgb; float y=lum(c);"+
    "vec3 a=texture2D(tex,uv+vec2(stepXY.x,0.0)).rgb;vec3 b=texture2D(tex,uv-vec2(stepXY.x,0.0)).rgb;"+
    "vec3 d=texture2D(tex,uv+vec2(0.0,stepXY.y)).rgb;vec3 e=texture2D(tex,uv-vec2(0.0,stepXY.y)).rgb;"+
    "float wa=exp(-length(a-c)*12.0),wb=exp(-length(b-c)*12.0),wd=exp(-length(d-c)*12.0),we=exp(-length(e-c)*12.0);"+
    "vec3 avg=(c*2.0+a*wa+b*wb+d*wd+e*we)/(2.0+wa+wb+wd+we);"+
    "float dark=1.0-smoothstep(0.15,0.65,y);vec3 clean=mix(c,avg,controls.y*(0.25+0.75*dark));"+
    "vec3 old=texture2D(history,uv).rgb;float delta=length(old-avg);float edge=length(c-avg);float keep=(1.0-smoothstep(0.035,0.115,delta))*(1.0-smoothstep(0.04,0.16,edge));clean=mix(clean,old,historyMix*keep*(0.35+0.65*dark));"+
    "clean+=clamp(c-avg,vec3(-0.035),vec3(0.035))*controls.w*(1.0-0.75*dark);"+
    "float l=lum(clean);float lift=controls.x*0.48*sqrt(max(l,0.0))*(1.0-l)*(1.0-l);"+
    "float protect=1.0-controls.z*smoothstep(0.42,0.94,max(max(clean.r,clean.g),clean.b));"+
    "vec3 outc=clean*(1.0+lift*protect/max(l,0.035));outc=clamp(outc,0.0,1.0);gl_FragColor=vec4(outc,src.a);}";
  Program(NightVideoEffect settings)throws VideoFrameProcessingException{
   super(false,1);this.settings=settings;
   try{gl=new GlProgram(VERT,FRAG);gl.setBufferAttribute("aPosition",QUAD,4);copy=new GlProgram(VERT,"precision mediump float; varying vec2 uv; uniform sampler2D tex; void main(){gl_FragColor=texture2D(tex,uv);}");copy.setBufferAttribute("aPosition",QUAD,4);settings.renderer=String.valueOf(GLES20.glGetString(GLES20.GL_RENDERER));}catch(GlUtil.GlException e){throw new VideoFrameProcessingException(e);}
  }
  @Override public Size configure(int w,int h)throws VideoFrameProcessingException{
   disposeHistory(); dx=1f/w;dy=1f/h;hw=Math.max(1,w/2);hh=Math.max(1,h/2);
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
  void disposeHistory(){if(historyFbo!=0)GLES20.glDeleteFramebuffers(1,new int[]{historyFbo},0);if(historyTex!=0)GLES20.glDeleteTextures(1,new int[]{historyTex},0);historyFbo=0;historyTex=0;lastPts=Long.MIN_VALUE;}
  @Override public void flush(){lastPts=Long.MIN_VALUE;super.flush();}
  void saveHistory(int inputTexId)throws GlUtil.GlException{
   int[] fbo=new int[1], viewport=new int[4];GLES20.glGetIntegerv(GLES20.GL_FRAMEBUFFER_BINDING,fbo,0);GLES20.glGetIntegerv(GLES20.GL_VIEWPORT,viewport,0);
   try{GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER,historyFbo);GLES20.glViewport(0,0,hw,hh);
    copy.use();copy.setSamplerTexIdUniform("tex",inputTexId,0);copy.bindAttributesAndUniforms();GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP,0,4);GlUtil.checkGlError();
   }finally{GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER,fbo[0]);GLES20.glViewport(viewport[0],viewport[1],viewport[2],viewport[3]);}
  }
  @Override public void drawFrame(int inputTexId,long presentationTimeUs)throws VideoFrameProcessingException{
   long now=System.nanoTime();boolean useHistory=settings.enabled&&settings.temporal&&settings.thermalScale>=.9f&&historyFbo!=0;
   boolean valid=useHistory&&lastPts!=Long.MIN_VALUE&&presentationTimeUs>lastPts&&presentationTimeUs-lastPts<100000;
   try{gl.use();gl.setSamplerTexIdUniform("tex",inputTexId,0);gl.setSamplerTexIdUniform("history",valid?historyTex:inputTexId,1);gl.setFloatUniform("historyMix",valid?Math.min(.42f,settings.noise*.75f):0);gl.setFloatsUniform("stepXY",new float[]{dx,dy});float t=settings.thermalScale;gl.setFloatsUniform("controls",new float[]{settings.bright,settings.noise*t,settings.highlights,settings.detail*t});gl.setFloatUniform("active",settings.enabled?1:0);gl.bindAttributesAndUniforms();GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP,0,4);GlUtil.checkGlError();if(useHistory){try{saveHistory(inputTexId);lastPts=presentationTimeUs;}catch(GlUtil.GlException e){disposeHistory();android.util.Log.w("VantaNight","Temporal pass disabled",e);}}else lastPts=Long.MIN_VALUE;
    long end=System.nanoTime();if(windowStart==0)windowStart=now;frames++;submissionSum+=(end-now)/1e6;if(end-windowStart>=1000000000L){settings.liveFps=(float)(frames*1e9/(end-windowStart));settings.submitMs=(float)(submissionSum/frames);windowStart=end;frames=0;submissionSum=0;}
   }catch(GlUtil.GlException e){throw new VideoFrameProcessingException(e,presentationTimeUs);}
  }
  @Override public void release()throws VideoFrameProcessingException{try{super.release();}finally{try{disposeHistory();try{gl.delete();}finally{copy.delete();}}catch(GlUtil.GlException e){throw new VideoFrameProcessingException(e);}}}
 }
}
