import com.vanta.geometry.Geometry;
public class GeometryTest {
 static void near(double a,double b){if(Math.abs(a-b)>1e-6||!Double.isFinite(a))throw new AssertionError(a+" != "+b);}
 public static void main(String[] args){double[] a={-1.3,0,0},b={1.3,0,0};near(Geometry.angle(a,b,new double[]{4,.5,3.25},1.5),45);near(Geometry.angle(a,b,new double[]{-4,.5,3.25},1.5),45);near(Geometry.angle(a,b,new double[]{0,.5,3.25},1.5),90);near(Geometry.angle(a,b,new double[]{4,.5,-3.25},1.5),45);near(Geometry.distance(a,b),2.6);double[] q=Geometry.ground(new double[]{0,1,0},new double[]{1,-.5,2},0);near(q[0],2);near(q[2],4);if(Geometry.ground(new double[]{0,1,0},new double[]{0,1,0},0)!=null)throw new AssertionError();if(!Geometry.ready(49,.5,.45)||Geometry.ready(51,.5,.45))throw new AssertionError();System.out.println("Geometry tests passed");}
}
