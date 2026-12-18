package app.nexus.lab;
import java.util.*;
import org.json.*;
public class InvestigatorCheck {
 static void ok(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args)throws Exception{
    int repaired=0,programs=0;HashSet<String> variants=new HashSet<>(),first=new HashSet<>();
    for(int seed=0;seed<64;seed++){
       Agent a=new Agent();a.experimentSeed=seed;
       for(int round=0;round<3;round++){
          int most=-1,id=-1;
          for(int k=0;k<3;k++)if(Investigator.missing(a,k)){
             Forge.Set train=new VirtualSignals(seed,k).sample(0);
             int n=train.answers.length-train.matches(new double[24]);
             if(n>most){most=n;id=k;}
          }
          Investigator.step(a,Formula::run);
          ok(a.auto&&a.skills.length()==round+1);
          a=new Agent(a.save());
          JSONObject s=a.skills.getJSONObject(round),exp=s.getJSONObject("experiment");
          if(round==0)first.add(s.getString("title"));
          ok(s.getInt("kind")==-4-id&&s.getInt("passed")==96);
          String src=s.getString("src");variants.add(src);programs++;
          if(!src.equals(exp.getString("draft")))repaired++;
          VirtualSignals signal=new VirtualSignals(seed,id);
          HashSet<String> keys=new HashSet<>();
          for(int p=0;p<3;p++){
             Forge.Set set=signal.sample(p);ok(set.matches(Formula.run(src,set.xyz))==set.answers.length);
             for(String row:set.rows().split("\n"))ok(keys.add(row.split("=")[0]));
          }
          String cmd=s.getString("title")+" 1 4 9";
          ok(a.local(cmd,Formula::run).endsWith(" "+signal.reading(1,4,9)));
          ok(ReaderSkill.answer(a,cmd,Formula::run).equals(a.local(cmd,Formula::run)));
       }
       ok(!Investigator.pending(a));
    }
    ok(variants.size()>10&&first.size()>1&&repaired>100);
    VirtualSignals v=new VirtualSignals(99,0);
    Forge.Set train=Investigator.join(v.sample(0),v.sample(1)),check=v.sample(2);
    JSONObject result=Investigator.verify(train,check,"return 0",Formula::run,System.nanoTime());
    ok(result.getInt("initial")<56&&!result.getString("code").equals("return 0"));
    check.answers[0]=1-check.answers[0];
    try{Investigator.verify(train,check,"return 0",Formula::run,System.nanoTime());throw new AssertionError();}catch(Protocol.Problem expected){}
    Agent a=new Agent();a.rig.paused=true;Investigator.step(a,Formula::run);ok(a.skills.length()==0);
    a.rig.paused=false;a.rig.connected=false;Investigator.step(a,Formula::run);ok(a.skills.length()==0);
    a.rig.connected=true;
    Investigator.step(a,(src,xyz)->{double[] y=Formula.run(src,xyz);if(y.length==96)y[0]=1-y[0];return y;});
    ok(!a.auto&&a.skills.length()==0&&a.events.length()>0);
    Agent full=new Agent();int budget=12;
    while(Research.more(full)&&budget-->0)Research.step(full,Formula::run);
    ok(full.skills.length()==9&&!Research.more(full));
    char[] password="test-check-123".toCharArray();
    Agent restored=Snapshot.unpack(Snapshot.pack(full,password),password,Formula::run);
    ok(restored.skills.length()==9&&restored.rig.paused&&!restored.auto);
    JSONObject skill=Research.find(restored,-4);
    ok(skill!=null);
    skill.getJSONObject("experiment").put("tests","changed");
    try{Snapshot.unpack(Snapshot.pack(restored,password),password,Formula::run);throw new AssertionError();}
    catch(IllegalArgumentException expected){}
    JSONObject original=Research.find(full,-4);
    for(String field:new String[]{"reason","draft","suite","outcome","code","draftHash","example"}){
       JSONObject changed=new JSONObject(original.toString());
       changed.getJSONObject("experiment").put(field,"altered");
       try{Investigator.validate(full,changed,0,Formula::run);throw new AssertionError();}
       catch(IllegalArgumentException expected){}
    }
    try{Investigator.guard(System.nanoTime()-31000000000L);throw new AssertionError();}catch(Protocol.Problem expected){}
    VirtualSignals vs=new VirtualSignals(5,1);
    Forge.Set dataset=Investigator.join(vs.sample(0),vs.sample(1));
    int[] calls={0};
    try{Investigator.verify(dataset,vs.sample(2),"return 0",(src,x)->{
       double[] y=Formula.run(src,x);if(++calls[0]==2)y[0]=1;return y;
    },System.nanoTime());throw new AssertionError();}catch(Protocol.Problem expected){ok(calls[0]==2);}
    Forge.Set manual=Forge.Set.parse("test","-3 2 0 = 1\n1 2 0 = 0\n4 3 0 = 0\n7 2 0 = 1\n4 8 0 = 1\n6 4 0 = 0");
    String local=Investigator.binary(manual);ok(local!=null&&manual.matches(Formula.run(local,manual.xyz))==6);
    System.out.println("PASS encrypted replay, tampered suite rejected");
    System.out.println("PASS "+programs+" programs, "+variants.size()+" distinct, "+repaired+" repairs, "+first.size()+" first choices, restart + rejection + auto");
 }
}
