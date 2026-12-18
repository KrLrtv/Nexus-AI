package app.nexus.lab;
public class BenchCheck {
 public static void main(String[] args)throws Exception{
  String report=Bench.check(Formula::run);
  if(report.split("\n").length!=20)throw new Error();
  Rig r=new Rig();
  for(int n=2;n<=32;n++){
   Bench.update(r,1);if(r.release!=n-1)throw new Error();
   Bench.update(r,2);if(r.release!=n-1)throw new Error();
   Bench.update(r,0);if(r.release!=n)throw new Error();
  }
  System.out.println("20 diagnostic cases and 31 signed virtual releases OK");
 }
}
