package com.vanta.camera;

import android.content.Context;
import android.opengl.GLES20;
import androidx.media3.common.VideoFrameProcessingException;
import androidx.media3.common.util.GlProgram;
import androidx.media3.common.util.GlUtil;
import androidx.media3.common.util.Size;
import androidx.media3.effect.BaseGlShaderProgram;
import androidx.media3.effect.GlEffect;

/** SDR spatial processing; no temporal history or AI model. */
@androidx.media3.common.util.UnstableApi
final class NightVideoEffect implements GlEffect {
 volatile boolean enabled=true;
 volatile float bright=.65f, noise=.45f, highlights=.70f, detail=.25f;
 volatile float thermalScale=1f;
 @Override public BaseGlShaderProgram toGlShaderProgram(Context context, boolean useHdr) throws VideoFrameProcessingException {
  if(useHdr)throw new VideoFrameProcessingException("Night video requires SDR");
  return new Program(this);
 }
 static final class Program extends BaseGlShaderProgram {
  final NightVideoEffect settings;
  final GlProgram gl;
  float dx,dy;
  static final String VERT="attribute vec4 aPosition; varying vec2 uv; void main(){gl_Position=aPosition;uv=aPosition.xy*0.5+0.5;}";
  static final String FRAG="precision highp float; varying vec2 uv; uniform sampler2D tex; uniform vec2 stepXY; uniform vec4 controls; uniform float active;"+
    "float lum(vec3 c){return dot(c,vec3(0.2126,0.7152,0.0722));}"+
    "void main(){vec4 src=texture2D(tex,uv); if(active<0.5){gl_FragColor=src;return;} vec3 c=src.rgb; float y=lum(c);"+
    "vec3 a=texture2D(tex,uv+vec2(stepXY.x,0.0)).rgb;vec3 b=texture2D(tex,uv-vec2(stepXY.x,0.0)).rgb;"+
    "vec3 d=texture2D(tex,uv+vec2(0.0,stepXY.y)).rgb;vec3 e=texture2D(tex,uv-vec2(0.0,stepXY.y)).rgb;"+
    "float wa=exp(-length(a-c)*12.0),wb=exp(-length(b-c)*12.0),wd=exp(-length(d-c)*12.0),we=exp(-length(e-c)*12.0);"+
    "vec3 avg=(c*2.0+a*wa+b*wb+d*wd+e*we)/(2.0+wa+wb+wd+we);"+
    "float dark=1.0-smoothstep(0.15,0.65,y);vec3 clean=mix(c,avg,controls.y*(0.25+0.75*dark));"+
    "clean+=clamp(c-avg,vec3(-0.035),vec3(0.035))*controls.w*(1.0-0.75*dark);"+
    "float l=lum(clean);float lift=controls.x*0.48*sqrt(max(l,0.0))*(1.0-l)*(1.0-l);"+
    "float protect=1.0-controls.z*smoothstep(0.42,0.94,max(max(clean.r,clean.g),clean.b));"+
    "vec3 outc=clean*(1.0+lift*protect/max(l,0.035));outc=clamp(outc,0.0,1.0);gl_FragColor=vec4(outc,src.a);}";
  Program(NightVideoEffect settings)throws VideoFrameProcessingException{
   super(false,1);this.settings=settings;
   try{gl=new GlProgram(VERT,FRAG);gl.setBufferAttribute("aPosition",new float[]{-1,-1,0,1,1,-1,0,1,-1,1,0,1,1,1,0,1},4);}catch(GlUtil.GlException e){throw new VideoFrameProcessingException(e);}
  }
  @Override public Size configure(int w,int h){dx=1f/w;dy=1f/h;return new Size(w,h);}
  @Override public void drawFrame(int inputTexId,long presentationTimeUs)throws VideoFrameProcessingException{
   try{gl.use();gl.setSamplerTexIdUniform("tex",inputTexId,0);gl.setFloatsUniform("stepXY",new float[]{dx,dy});float t=settings.thermalScale;gl.setFloatsUniform("controls",new float[]{settings.bright,settings.noise*t,settings.highlights,settings.detail*t});gl.setFloatUniform("active",settings.enabled?1:0);gl.bindAttributesAndUniforms();GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP,0,4);GlUtil.checkGlError();}catch(GlUtil.GlException e){throw new VideoFrameProcessingException(e,presentationTimeUs);}
  }
  @Override public void release()throws VideoFrameProcessingException{try{super.release();}finally{try{gl.delete();}catch(GlUtil.GlException e){throw new VideoFrameProcessingException(e);}}}
 }
}
