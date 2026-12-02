package com.vanta.camera;
import java.util.Locale;
/** Initial photographic recommendations based on preview luminance, not a calibrated light meter. */
public final class ProGuide {
 public static final class Setting {
  public final int iso,wb;public final long ns;public final String focus,note;
  Setting(int iso,long ns,int wb,String focus,String note){this.iso=iso;this.ns=ns;this.wb=wb;this.focus=focus;this.note=note;}
  public String description(){return "PRO 추천 ISO "+iso+" · "+shutter(ns)+" · WB "+wb+"K\n"+focus+" · "+note;}
 }
 public static String shutter(long ns){return ns>=1000000000L?String.format(Locale.US,"%.1f초",ns/1e9):"1/"+Math.max(1,Math.round(1e9/ns))+"초";}
 public static Setting recommend(int profile,float l,float high){
  if(!Float.isFinite(l))l=.3f; l=Math.max(0,Math.min(1,l)); if(!Float.isFinite(high))high=0;
  boolean bright=high>.10||l>.42f, dark=l<.16f&&!bright;
  switch(profile){
   case 2: return new Setting(dark?200:100,bright?125000000L:dark?1000000000L:500000000L,4000,"AF 먼 곳 / MF ∞ 확인","삼각대 · 2초 타이머 권장");
   case 3: return new Setting(100,bright?500000000L:dark?4000000000L:2000000000L,4000,"MF 먼 곳","삼각대 · 움직이는 빛");
   case 4: return new Setting(bright?400:dark?1600:800,bright?2000000000L:dark?8000000000L:4000000000L,3800,"MF ∞ 근처 별 확대 확인","삼각대 · 광공해 주의");
   default: return new Setting(bright?400:dark?1600:800,bright?16666667L:33333333L,4200,"AF / 피사체 터치","손촬영 · 움직이는 피사체는 1/125초 이상 권장");
  }
 }
}
