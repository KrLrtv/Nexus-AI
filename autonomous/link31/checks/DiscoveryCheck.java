package app.nexus.lab;
import java.util.*;
import org.json.*;

public class DiscoveryCheck {
 static void ok(boolean b){if(!b)throw new AssertionError();}
 static class Model implements Discovery.Cloud {
    int calls;
    String mode,id;
    Model(String m,String f){mode=m;id=f;}
    public String request(String role,String policy,String input)throws Exception{
       ++calls;
       ok(calls<=4&&!input.contains("PRIVATE")&&!policy.contains("PRIVATE"));
       if(role.equals("plan")){
          ok(calls==1&&input.contains(id)&&!policy.contains("Кривизна"));
          if(mode.equals("skip"))return "{\"skip\":true}";
          if(mode.equals("depth"))return "[[[[[[{}]]]]]]";
          JSONObject plan=new JSONObject().put("name","Кривизна").put("feed",mode.equals("device")?"raw.usb":id)
            .put("goal","Проверить изменение разности").put("spec","Вычесть удвоенный центр из суммы краёв.").put("unit","отсчёты");
          if(mode.equals("action"))plan.put("permission","tv");
          return plan.toString();
       }
       if(role.equals("review")){
          ok(calls==2&&!input.contains("code"));
          JSONArray data=new JSONArray();
          for(int i=0;i<6;i++)data.put(new JSONArray().put(i).put(i*i).put(i-2).put(2*i-2-2*i*i+(mode.equals("badtest")?1:0)));
          return new JSONObject().put("code",mode.equals("flat")?"return 0":"return x+z-2*y").put("cases",data).toString();
       }
       if(role.equals("write")){
          ok(calls==3&&!input.contains("cases")&&!input.contains("return x"));
          return new JSONObject().put("code",mode.equals("unsafe")?"return io.open(x)":mode.equals("cheat")?"return x+z-2*y+(y-x*x)":mode.equals("good")?"return x-y+z-y":"return z").toString();
       }
       ok(role.equals("repair")&&calls==4&&input.contains("failure")&&!input.contains("signature"));
       return new JSONObject().put("code",mode.equals("unfixed")?"return y":"local a = x-y\nreturn a+z-y").toString();
    }
 }
 static class NewPort implements Discovery.Feed {
    public String id(){return "unknown."+UUID.nameUUIDFromBytes(new byte[]{1,2,3});}
    public String description(){return "Independent synthetic signal.";}
    public double[] sample(int n){return new double[]{n%43,n%7,3-n%37};}
 }
 public static void main(String[] args)throws Exception{
    for(String failure:new String[]{"device","action","skip","depth","unsafe","badtest","flat","cheat","unfixed"}){
       Agent a=new Agent();Model cloud=new Model(failure,"imu.window");
       try{Discovery.run(a,Discovery.feeds(a),cloud,Formula::run,1);throw new AssertionError(failure);}
       catch(Exception expected){ok(a.skills.length()==0);}
    }
    Agent a=new Agent();a.remember("PRIVATE");a.answer("PRIVATE","PRIVATE");
    Model m=new Model("repair","imu.window");
    Discovery.run(a,Discovery.feeds(a),m,Formula::run,123);
    ok(m.calls==4&&a.skills.length()==1&&a.skills.getJSONObject(0).getInt("passed")==96);
    a=new Agent(a.save());
    ok(a.local("Опыт Кривизна 4 2 3",Formula::run).endsWith(" 3"));
    ok(a.local("Опыт Кривизна",Formula::run).contains("симуляция"));
    ok(ReaderSkill.answer(a,"Опыт Кривизна 4 2 3",Formula::run).endsWith(" 3"));
    Model duplicate=new Model("good","imu.window");
    try{Discovery.run(a,Discovery.feeds(a),duplicate,Formula::run,1);throw new AssertionError();}
    catch(Protocol.Problem expected){ok(duplicate.calls==1&&a.skills.length()==1);}
    a.rig.connected=false;
    char[] password="test-pass-123".toCharArray();
    Agent b=Snapshot.unpack(Snapshot.pack(a,password),password,Formula::run);
    ok(b.skills.length()==1&&b.rig.paused&&!b.auto);
    b.rig.connected=true;b.rig.paused=false;b.boardId++;
    ok(b.local("Опыт Кривизна",Formula::run).contains("сменился"));
    JSONObject proof=b.skills.getJSONObject(0).getJSONObject("discovery");
    JSONObject plan=proof.getJSONObject("plan");String old=plan.getString("goal");
    plan.put("goal","Changed");
    try{Snapshot.unpack(Snapshot.pack(b,password),password,Formula::run);throw new AssertionError();}
    catch(Protocol.Problem expected){}
    plan.put("goal",old);
    proof.put("signature","bad");
    try{Snapshot.unpack(Snapshot.pack(b,password),password,Formula::run);throw new AssertionError();}
    catch(Protocol.Problem expected){}
    Agent c=new Agent();NewPort feed=new NewPort();Model other=new Model("good",feed.id());
    Discovery.run(c,new Discovery.Feed[]{feed},other,Formula::run,99);
    ok(other.calls==3&&c.skills.length()==1);
    Agent d=new Agent();
    d.auto=false;Discovery.run(d,Discovery.feeds(d),other,Formula::run,1);
    d.auto=true;d.rig.paused=true;Discovery.run(d,Discovery.feeds(d),other,Formula::run,1);
    d.rig.paused=false;d.rig.connected=false;Discovery.run(d,Discovery.feeds(d),other,Formula::run,1);
    ok(other.calls==3&&d.skills.length()==0);
    for(int stage=1;stage<=4;stage++){
       Agent interrupted=new Agent();int stop=stage;Model model=new Model("repair","imu.window");
       try{Discovery.run(interrupted,Discovery.feeds(interrupted),(role,policy,input)->{
            String reply=model.request(role,policy,input);
            if(model.calls==stop)interrupted.auto=false;return reply;
       },Formula::run,42);throw new AssertionError();}catch(InterruptedException expected){}
       ok(model.calls==stop&&interrupted.skills.length()==0);
    }
    System.out.println("PASS cancellation at each of 4 cloud calls, altered goal rejected");
    System.out.println("PASS dynamic goal + unseen feed, independent context, 96 holdouts, repair, offline replay, 9 rejection paths, pause and tampered backup");
 }
}
