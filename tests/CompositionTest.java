import com.vanta.camera.Composition;
public class CompositionTest {
 static void ok(boolean v){if(!v)throw new AssertionError();}
 public static void main(String[] args){ok(Composition.car(.15f,.32f,.85f,.79f).good);ok(!Composition.car(.01f,.2f,.9f,.7f).good);ok(!Composition.car(.25f,.4f,.5f,.6f).good);
 float[][] flat=new float[48][48],edge=new float[48][48],stripes=new float[48][48];
 for(int y=0;y<48;y++)for(int x=0;x<48;x++){flat[y][x]=.5f;edge[y][x]=y<16?.8f:.2f;stripes[y][x]=y<16||y>=32?.8f:.2f;}
 ok(Composition.horizon(flat)==null);var h=Composition.horizon(edge);ok(h!=null&&Math.abs(h.y-1f/3)<.05f);ok(Composition.horizon(stripes)==null);ok(Composition.aligned(Composition.carAim(.15f,.3f,.85f,.82f)));ok(Composition.carAim(.1f,.3f,.5f,.82f)[0]<.5f);ok(Composition.aimMessage(Composition.carAim(.1f,.3f,.5f,.82f)).startsWith("왼쪽"));ok(Composition.aligned(Composition.horizonAim(h)));ok(Composition.aligned(Composition.subjectAim(.23f,.23f,.43f,.43f)));ok(Math.abs(Composition.smooth(new float[]{0,0},new float[]{1,1},.3f)[0]-.3f)<.001f);System.out.println("Composition, subject and crosshair tests passed");
 }
}
