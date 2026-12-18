package app.nexus.lab;
import org.json.*;
import java.util.*;

public class NightCheck {
 static void ok(boolean b){if(!b)throw new AssertionError();}
 static class Storage implements ResearchRun.Disk {
    String saved;int paid;
    public void reserve(String stage)throws Exception{paid++;}
    public void write(String json,String stage){saved=json;}
 }
 static void run(Agent a,ResearchRun r,Discovery.Cloud model,Storage storage,boolean night)throws Exception{
    Discovery.run(a,Discovery.feeds(a),r.wrap(model,storage,night),Formula::run,r.seed);
 }
 static void scenario(int interrupt)throws Exception{
    Agent a=new Agent();long now=System.currentTimeMillis();Storage s=new Storage();
    s.saved=new ResearchRun("",a.boardId,now).state.toString();
    DiscoveryCheck.Model model=new DiscoveryCheck.Model("repair","imu.window");
    for(int stage=0;stage<4;stage++){
       Agent isolated=new Agent(a.save());
       ResearchRun r=new ResearchRun(s.saved,a.boardId,now+stage*1800000L);
       try{run(isolated,r,model,s,true);ok(stage==3);}
       catch(ResearchRun.Wait pause){ok(stage<3&&isolated.skills.length()==0);}
       ok(s.paid==stage+1&&model.calls==s.paid&&r.replies.length()==stage+1);
       if(stage==interrupt){
          // Simulate process death after the reply was committed but before the world was saved.
          Agent restarted=new Agent(a.save());
          ResearchRun cached=new ResearchRun(s.saved,restarted.boardId,now+8000000);
          run(restarted,cached,model,s,false);
          ok(s.paid==4&&model.calls==4&&restarted.skills.length()==1);
          ok(restarted.local("Опыт Кривизна 4 2 3",Formula::run).endsWith(" 3"));
          return;
       }
       a=isolated;
    }
    ok(a.skills.length()==1);
 }
 public static void main(String[] args)throws Exception{
    for(int seed=0;seed<1000;seed++){
       Forge.Fixture f=new Forge.Fixture(seed%4,seed);
       HashSet<Integer> samples=new HashSet<>();
       Forge.Set training=f.observe(seed,12,samples);
       f.observe(seed^0xad1a6283b178L,64,samples);
       ok(samples.size()==76&&Forge.Set.parse(training.title,training.rows()).answers.length==12);
    }
    for(int i=-1;i<4;i++)scenario(i);
    Agent a=new Agent();long now=System.currentTimeMillis();Storage storage=new Storage();
    DiscoveryCheck.Model m=new DiscoveryCheck.Model("good","imu.window");
    ResearchRun start=new ResearchRun("",a.boardId,now);
    try{run(a,start,(role,policy,input)->{
        if(role.equals("review"))throw new ResearchRun.Wait("lost");
        return m.request(role,policy,input);
    },storage,false);throw new AssertionError();}catch(ResearchRun.Wait expected){}
    ok(storage.paid==2&&a.experience.history.length()==0&&a.skills.length()==0);
    String backup=storage.saved;
    Agent copy=new Agent(a.save());copy.auto=false;
    run(copy,new ResearchRun(backup,a.boardId,now),m,storage,false);
    ok(storage.paid==2);
    copy.auto=true;run(copy,new ResearchRun(backup,copy.boardId,now),m,storage,false);
    ok(storage.paid==4&&m.calls==3&&copy.skills.length()==1);
    try{new ResearchRun(backup,a.boardId+1,now);throw new AssertionError();}catch(Protocol.Problem expected){}
    try{new ResearchRun(backup,a.boardId,now+ResearchRun.LIFE);throw new AssertionError();}catch(Protocol.Problem expected){}
    JSONObject changed=new JSONObject(backup);changed.getJSONArray("replies").getJSONObject(0).put("reply","{}");
    try{run(a,new ResearchRun(changed.toString(),a.boardId,now),m,storage,false);throw new AssertionError();}catch(Protocol.Problem expected){}
    ok(storage.paid==4);
    ok(ResearchRun.allowed(6,0,false)&&!ResearchRun.allowed(7,0,false)&&ResearchRun.allowed(9,3,true));
    ok(!ResearchRun.allowed(10,1,true)&&!ResearchRun.allowed(4,4,true));
    Calendar c=Calendar.getInstance(TimeZone.getTimeZone("Europe/Moscow"));
    c.clear();c.set(2026,Calendar.DECEMBER,31,22,0);long begin=c.getTimeInMillis();
    String log=NightBook.append("[]",begin-1,"before",1,1);
    log=NightBook.append(log,begin,"first",1,0);
    log=NightBook.append(log,begin+7200000,"second",1,0);
    log=NightBook.append(log,begin+36000000-1,"final",0,1);
    log=NightBook.append(log,begin+36000000,"after",1,1);
    c.setTimeInMillis(begin+36000001);
    String report=NightBook.report(log,c);
    ok(report.contains("first")&&report.contains("second")&&report.contains("final")&&!report.contains("before")&&!report.contains("after"));
    ok(report.contains("— 1.")&&report.contains("— 2."));
    a.nightReport=report;ok(a.local("Чему ты научился за ночь?",Formula::run).equals(report));
    ok(a.local("Утренний отчёт",Formula::run).equals(report));ok(!a.local("Чему ты научился?",Formula::run).equals(report));
    c.setTimeInMillis(begin+1800000);ok(!NightBook.report(log,c).contains("second"));
    System.out.println("PASS background replay at 4 boundaries, network retry, pause, budgets, board mismatch, expiry, tamper, overnight report and chat");
 }
}
