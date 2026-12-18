package app.nexus.lab;
import java.util.*;
import org.json.*;
public class SensorCheck {
 static void ok(boolean b){if(!b)throw new AssertionError();}
 static class Broken implements Instruments.Port{
    final SensorBench bench;final int fault;
    Broken(long seed,int mode){bench=new SensorBench(seed);fault=mode;}
    public int version(){return fault==1?2:1;}
    public long id(){return bench.id();}
    public Instruments.Frame sample(int seq,double[] pose){
       Instruments.Frame r=bench.sample(seq,pose);
       if(fault==2&&seq==49)return null;
       if(fault==3)r.raw[0]=0;
       if(fault==4)r.raw[0]=Double.NaN;
       if(fault==5&&seq==8)r.raw[1]+=500;
       if(fault==6&&seq==50)return new Instruments.Frame(id()+1,r.ms,r.raw);
       if(fault==7&&seq==6)return new Instruments.Frame(id(),100,r.raw);
       if(fault==8)r.raw[1]=r.raw[2];
       if(fault==9&&seq>48)r.raw[1]=32767;
       if(fault==10&&seq>48)r.raw[0]+=1000;
       return r;
    }
 }
 public static void main(String[] args)throws Exception{
    Set<String> layouts=new HashSet<>();double worst=0;
    for(int i=0;i<512;i++){
       Agent a=new Agent();a.boardId=i;
       Research.step(a,Formula::run);ok(a.profile!=null&&!a.probeFailed);
       Instruments.Model m=Instruments.measure(new Instruments.Session(new SensorBench(i)));
       layouts.add(Arrays.toString(m.axis)+Arrays.toString(Arrays.stream(m.gain).map(Integer::signum).toArray()));
       worst=Math.max(worst,a.profile.getDouble("error"));
       a=new Agent(a.save());String answer=a.local("Стенд наклон -23,5",Formula::run);
       double angle=Double.parseDouble(answer.substring(answer.lastIndexOf(' ')+1,answer.length()-1));
       ok(Math.abs(angle+23.5)<.1);
    }
    ok(layouts.size()==48);
    Agent a=new Agent();a.boardId=78;Research.step(a,Formula::run);
    String prior=a.profile.toString();
    for(int fault=1;fault<=10;fault++){
       a.probeFailed=false;Instruments.discover(a,new Broken(a.boardId,fault),Formula::run);
       ok(a.probeFailed&&a.profile.toString().equals(prior)&&!Instruments.pending(a));
    }
    Instruments.discover(a,new SensorBench(a.boardId),Formula::run);
    ok(!a.probeFailed);
    try{Instruments.read(a,new SensorBench(999),new double[]{1,0,0},Formula::run);throw new AssertionError();}catch(Protocol.Problem expected){}
    try{Instruments.read(a,new SensorBench(78),new double[3],Formula::run);throw new AssertionError();}catch(Protocol.Problem expected){}
    a.rig.connected=false;ok(!a.local("Стенд наклон 0",Formula::run).contains("°"));
    a.rig.connected=true;a.rig.paused=true;ok(!a.local("Стенд наклон 0",Formula::run).contains("°"));
    a.rig.paused=false;a.profile.put("code","return 0");
    try{Instruments.validate(a,Formula::run);throw new AssertionError();}catch(Protocol.Problem expected){}
    System.out.println("PASS "+layouts.size()+" orientations, 512 sensors, 92672 angles, 10 faults, max error="+worst);
 }
}
