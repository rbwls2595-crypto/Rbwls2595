package com.vanta.camera;
import android.content.Context;
import android.net.Uri;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;
final class VideoDiagnostics {
 static String analyze(Context context,Uri uri,int peak,String gpu,long elapsed){
  MediaExtractor ex=new MediaExtractor();
  try{
   ex.setDataSource(context,uri,null);
   int track=-1;MediaFormat f=null;
   for(int i=0;i<ex.getTrackCount();i++){MediaFormat candidate=ex.getTrackFormat(i);String mime=candidate.getString(MediaFormat.KEY_MIME);if(mime!=null&&mime.startsWith("video/")){track=i;f=candidate;break;}}
   if(track<0)return "영상 트랙 없음";
   ex.selectTrack(track);ArrayList<Long> pts=new ArrayList<>();
   while(ex.getSampleTime()>=0){pts.add(ex.getSampleTime());if(!ex.advance())break;}
   Collections.sort(pts);int n=pts.size(), gaps=0,onTime=0;long maxGap=0;
   for(int i=1;i<n;i++){long dt=pts.get(i)-pts.get(i-1);if(dt>50000)gaps++;if(dt>=30000&&dt<=37000)onTime++;maxGap=Math.max(maxGap,dt);}
   double span=n>1?(pts.get(n-1)-pts.get(0))/1e6:0;double fps=span>0?(n-1)/span:0;
   return String.format(Locale.US,"영상 코덱 %s\n저장 해상도 %d × %d\n영상 평균 %.2f FPS\n30FPS 대비 %.1f%% (평균 비율)\n30fps 간격 준수율 %.1f%% (30~37ms)\n프레임 %d · 50ms 초과 간격 %d\n최대 간격 %.1f ms\n영상 %.1f초 / 녹화 경과 %.1f초\n최고 열 상태 %d (Android severity, °C 아님)\nGPU: %s",f.getString(MediaFormat.KEY_MIME),f.getInteger(MediaFormat.KEY_WIDTH),f.getInteger(MediaFormat.KEY_HEIGHT),fps,100*fps/30,n>1?100.0*onTime/(n-1):0,n,gaps,maxGap/1000.0,span,elapsed/1000.0,peak,gpu);
  }catch(Exception e){return "저장 영상 검증 실패: "+e.getClass().getSimpleName();}finally{ex.release();}
 }
}
