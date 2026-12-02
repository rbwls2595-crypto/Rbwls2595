package com.vanta.camera;
import android.content.Context;
import android.opengl.GLES20;
import androidx.media3.common.VideoFrameProcessingException;
import androidx.media3.common.util.GlProgram;
import androidx.media3.common.util.GlUtil;
import androidx.media3.common.util.Size;
import androidx.media3.effect.BaseGlShaderProgram;
import androidx.media3.effect.GlEffect;
@androidx.media3.common.util.UnstableApi
final class PostCleanEffect implements GlEffect {
 final float strength;
 PostCleanEffect(float s){strength=Math.max(0,Math.min(1,s));}
 @Override public BaseGlShaderProgram toGlShaderProgram(Context context,boolean hdr)throws VideoFrameProcessingException{if(hdr)throw new VideoFrameProcessingException("SDR only");return new Program(strength);}
 static final class Program extends BaseGlShaderProgram {
  final GlProgram gl; final float strength;float dx,dy;
  static final String V="attribute vec4 aPosition; varying vec2 uv; void main(){gl_Position=aPosition;uv=aPosition.xy*.5+.5;}";
  static final String F="precision highp float; varying vec2 uv; uniform sampler2D tex; uniform vec2 stepXY; uniform float strength; float lum(vec3 c){return dot(c,vec3(.2126,.7152,.0722));} void main(){vec4 src=texture2D(tex,uv);vec3 c=src.rgb;float y=lum(c);vec3 sum=c*3.0;float weights=3.0;for(int j=-1;j<=1;j++){for(int i=-1;i<=1;i++){if(i!=0||j!=0){vec3 v=texture2D(tex,clamp(uv+vec2(float(i),float(j))*stepXY,0.0,1.0)).rgb;float d=abs(lum(v)-y);float w=1.0-smoothstep(.025,.14,d);sum+=v*w;weights+=w;}}}vec3 avg=sum/weights;float ay=lum(avg);float dark=1.0-smoothstep(.15,.70,y);float edge=1.0-smoothstep(.025,.10,abs(y-ay));float yl=mix(y,ay,strength*.60*dark*edge);vec3 chroma=mix(c-vec3(y),avg-vec3(ay),strength*.80*dark*edge);float detail=clamp(y-ay,-.025,.025)*.12*(1.0-dark*.8);gl_FragColor=vec4(clamp(vec3(yl+detail)+chroma,0.0,1.0),src.a);}";
  Program(float s)throws VideoFrameProcessingException{super(false,1);strength=s;try{gl=new GlProgram(V,F);gl.setBufferAttribute("aPosition",new float[]{-1,-1,0,1,1,-1,0,1,-1,1,0,1,1,1,0,1},4);}catch(GlUtil.GlException e){throw new VideoFrameProcessingException(e);}}
  @Override public Size configure(int w,int h){dx=1f/w;dy=1f/h;return new Size(w,h);}
  @Override public void drawFrame(int texture,long pts)throws VideoFrameProcessingException{try{gl.use();gl.setSamplerTexIdUniform("tex",texture,0);gl.setFloatsUniform("stepXY",new float[]{dx,dy});gl.setFloatUniform("strength",strength);gl.bindAttributesAndUniforms();GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP,0,4);GlUtil.checkGlError();}catch(GlUtil.GlException e){throw new VideoFrameProcessingException(e,pts);}}
  @Override public void release()throws VideoFrameProcessingException{try{super.release();}finally{try{gl.delete();}catch(GlUtil.GlException e){throw new VideoFrameProcessingException(e);}}}
 }
}
