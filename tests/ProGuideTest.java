import com.vanta.camera.ProGuide;
public class ProGuideTest {
 static void ok(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args){
  var hand=ProGuide.recommend(1,.10f,0);var bright=ProGuide.recommend(1,.1f,.2f);var tripod=ProGuide.recommend(2,.1f,0);var trail=ProGuide.recommend(3,.3f,0);var star=ProGuide.recommend(4,.05f,0);
  ok(hand.iso==1600&&hand.ns==33333333L);ok(bright.iso==400&&bright.ns<hand.ns);ok(tripod.iso<hand.iso&&tripod.ns>hand.ns);ok(trail.ns>tripod.ns);ok(star.ns==8000000000L);ok(ProGuide.shutter(33333333L).equals("1/30초"));System.out.println("PRO recommendation tests passed");
 }
}
