package app.nexus.lab;
import java.util.*;
public class ProgramCheck {
 static void ok(boolean b){if(!b)throw new AssertionError();}
 static void reject(String src,double[] v){
    try{Formula.run(src,v);throw new AssertionError(src);}catch(IllegalArgumentException expected){}
 }
 public static void main(String[] args)throws Exception{
    double[] v={2,0,1,-1,2,7};
    String calc="local a = 0\nfor i = 1, 4 do\nif x > 0 then\na = a + i*x\nelse\na = a - i\nend\nend\nreturn a";
    ok(Arrays.equals(Formula.run(calc,v),new double[]{20,-10}));
    for(String s:new String[]{"while true do\nend","local a = io.open(x)","local a = require(x)","x = 0","local a = os.time()","local a = 1/0","local a = load(x)","local a = socket.connect(x)","local a = debug.getinfo(x)","local a = {}","local a = 0\nfor i = 1, 65 do\nend","local a = 0\nfor i = 1, 64 do\nfor j = 1, 64 do\na = a + j\nend\nend","local a = 1\nif x > 0 then","local a = 1\nelse","local a = 1\nreturn a","for i = 1, 3 do\ni = 0\nend","local a = 0\nfor i = 1, 4 do\nend\na = i","local a = 2\n-- comment","local a = 5\n"+ " ".repeat(1550)})reject(s+"\nreturn x",v);
    reject("local a = 0\nfor i = 1, 32 do\nfor j = 1, 10 do\na = a + 1\nend\nend\nreturn a",new double[384]);
    reject("return a",v);
    ok(Arrays.equals(Formula.run(calc,v),new double[]{20,-10}));
    Forge.Set data=Forge.Set.parse("Motion","-9 0 0 = 1\n-3 0 0 = 0\n0 0 0 = 0\n4 0 0 = 0\n6 0 0 = 1\n8 0 0 = 1\n-7 0 0 = 1");
    Forge.Result r=Forge.custom(data,Formula::run,null);
    ok(r.src.contains("if ")&&r.passed==1);
    for(int i=-100;i<=100;i++)ok(Formula.run(r.src,new double[]{i/10.0,0,0})[0]==(Math.abs(i)>=50?1:0));
    Agent a=new Agent("");a.install(r,-1);
    a=new Agent(a.save());
    if(!a.local("Motion -9 0 0",Formula::run).endsWith("1"))throw new AssertionError();
    Lab.Runner broken=(src,input)->{throw new IllegalArgumentException();};
    for(int i=1;i<=2;i++){a.local("Motion 2 0 0",broken);ok(a.skills.getJSONObject(0).getInt("faults")==i);}
    a.local("Motion 2 0 0",Formula::run);ok(a.skills.getJSONObject(0).getInt("faults")==0);
    for(int i=0;i<3;i++)a.local("Motion 2 0 0",broken);
    a=new Agent(a.save());ok(a.skills.getJSONObject(0).getInt("faults")==3);
    a.local("Motion 2 0 0",(src,input)->{throw new AssertionError();});
    System.out.println("PASS quarantine and restart");
    System.out.println("PASS limited Lua subset, quotas, state isolation, motion classifier 201/201");
 }
}
