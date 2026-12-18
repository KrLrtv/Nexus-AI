package app.nexus.lab;

import org.json.*;
import java.util.*;

public class ExperienceCheck {
 static void ok(boolean b){if(!b)throw new AssertionError();}
 static Experience.Attempt entry(String goal,String feed,String stage)throws Exception{
    Experience.Attempt e=new Experience.Attempt();e.plan=new JSONObject().put("goal",goal).put("feed",feed).put("spec",goal);
    e.stage=stage;e.calls=3;return e;
 }
 static String first(Agent a){
    return a.experience.order(a,Discovery.feeds(a),System.currentTimeMillis()).get(0).feed.id();
 }
 public static void main(String[] args)throws Exception{
    Calendar midnight=Calendar.getInstance(TimeZone.getTimeZone("Europe/Moscow"));
    midnight.clear();midnight.set(2026,Calendar.DECEMBER,31,23,59,40);
    long dateMs=midnight.getTimeInMillis();
    ok(Experience.wakeDelay(midnight,true,4,0)==21000);
    ok(Experience.wakeDelay(midnight,false,7,0)==21000);
    ok(Experience.wakeDelay(midnight,false,6,0)==5000);
    ok(Experience.wakeDelay(midnight,true,8,dateMs+60000)==61000);
    ok(midnight.getTimeInMillis()==dateMs);
    midnight.add(Calendar.SECOND,20);
    ok(Experience.wakeDelay(midnight,false,0,0)==5000);
    ok(Experience.wakeDelay(midnight,true,0,0)==3600000);
    System.out.println("PASS midnight, calendar year transition, budget and pause deadlines");
    long now=System.currentTimeMillis();
    Agent base=new Agent();
    JSONObject old=new JSONObject(base.save());old.remove("experience");
    ok(new Agent(old.toString()).experience.history.length()==0);
    ok(first(base).equals("imu.raw"));
    base.remember("PRIVATE");base.answer("PRIVATE","PRIVATE");
    DiscoveryCheck.Model bad=new DiscoveryCheck.Model("unfixed","imu.raw");
    try{Discovery.run(base,Discovery.feeds(base),bad,Formula::run,1);throw new AssertionError();}catch(Protocol.Problem expected){}
    Agent a=new Agent(base.save());
    ok(a.skills.length()==0&&a.experience.history.length()==1&&!first(a).equals("imu.raw"));
    JSONObject e=a.experience.history.getJSONObject(0);
    ok(e.getString("stage").equals("repair")&&e.getInt("calls")==4);
    long date=e.getLong("time");
    DiscoveryCheck.Model retry=new DiscoveryCheck.Model("good","imu.raw");
    try{
       Discovery.run(a,Discovery.feeds(a),(role,policy,input)->{
          ok(role.equals("plan")&&!input.contains("PRIVATE")&&!input.contains("vote")&&!input.contains("uses"));
          JSONObject request=new JSONObject(input);
          ok(request.getJSONArray("avoid").length()==1);
          ok(request.getJSONArray("sources").getJSONObject(0).getString("id").equals("imu.window"));
          JSONObject plan=new JSONObject(retry.request(role,policy,input)).put("name","Переименован");
          plan.put("spec","  "+plan.getString("spec").toUpperCase(Locale.ROOT)+"  ");
          ok(a.experience.blocked(plan,date+7*Experience.DAY-1));
          ok(!a.experience.blocked(plan,date+7*Experience.DAY));
          return plan.toString();
       },Formula::run,3);
       throw new AssertionError();
    }catch(Protocol.Problem ex){ok(ex.getMessage().contains("недавно"));}
    ok(retry.calls==1&&a.experience.history.length()==1);
    Agent offline=new Agent();
    try{
       Discovery.run(offline,Discovery.feeds(offline),(role,policy,input)->{
          if(role.equals("plan"))return new DiscoveryCheck.Model("good","imu.raw").request(role,policy,input);
          throw new Protocol.Problem("transport");
       },Formula::run,5);
       throw new AssertionError();
    }catch(Protocol.Problem expected){ok(offline.experience.history.length()==0);}
    Agent led=CapabilitiesCheck.learn("ble.brightness");
    JSONObject s=led.skills.getJSONObject(0);
    ok(Experience.count(s,"uses")==0&&led.experience.history.length()==1);
    Capabilities.Gate gate=new Capabilities.Gate();
    Capabilities.Proposal proposal=CapabilitiesCheck.preview(gate,led);
    ok(Experience.count(s,"uses")==0);
    gate.accept(led,proposal,2000,false);ok(Experience.count(s,"uses")==1);
    led.local("Опыт Порог 30 20 1",Formula::run);ok(Experience.count(s,"uses")==2);
    led.local("Опыт Порог 30 20 1",(src,v)->{throw new IllegalArgumentException();});
    ok(Experience.count(s,"errors")==1);
    Experience.vote(s,1);ok(first(led).equals("ble.lamp.status"));
    Experience.vote(s,-1);ok(!first(led).equals("ble.lamp.status"));
    Experience.vote(s,-1);ok(s.getInt("vote")==0);
    Experience.vote(s,1);
    char[] password="test-pass-123".toCharArray();
    Agent copy=Snapshot.unpack(Snapshot.pack(led,password),password,Formula::run);copy.rig.paused=false;
    ok(first(copy).equals("ble.lamp.status")&&Experience.count(copy.skills.getJSONObject(0),"uses")==2);
    copy.remove(0);ok(copy.experience.history.length()==0);
    led.experience.clear(led);
    ok(led.experience.history.length()==0&&led.skills.length()==1&&!s.has("vote")&&!s.has("uses"));
    Experience z=new Experience();
    for(int i=0;i<100;i++)z.finish(entry("goal"+i,"imu.raw","test"),now);
    ok(z.history.length()==80&&z.recent(now).length()==5);
    z.trim(now+90*Experience.DAY);ok(z.history.length()==0);
    System.out.println("PASS research memory, ranking, privacy, user votes, retention, archive, cooldown, offline, single-use approvals");
 }
}
