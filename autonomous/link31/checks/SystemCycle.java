package app.nexus.lab;

import java.nio.file.*;
import org.json.*;
import java.util.*;

public final class SystemCycle {
 static void require(boolean value,String what){if(!value)throw new AssertionError(what);}
 static final char[] password="test-lab-only".toCharArray();
 static final String query="Опыт Кривизна 4 2 3";
 public static void main(String[] args)throws Exception{
    String phase=args[0];Path work=Path.of(args[1]);
    Path archive=work.resolve("cycle.nxs"),world=work.resolve("cycle.json"),id=work.resolve("cycle.sha");
    if(phase.equals("create")){
       Agent a=new Agent();a.boardId=20261218L;
       require(a.skills.length()==0&&a.local(query,Formula::run)==null,"not new");
       a.remember("PRIVATE");a.answer("PRIVATE","PRIVATE");
       DiscoveryCheck.Model model=new DiscoveryCheck.Model("repair","imu.window");
       NightCheck.Storage storage=new NightCheck.Storage();
       storage.saved=new ResearchRun("",a.boardId,System.currentTimeMillis()).state.toString();
       String before=a.rig.save();
       for(int n=1;n<=4;n++){
          ResearchRun run=new ResearchRun(storage.saved,a.boardId,System.currentTimeMillis());
          Agent session=new Agent(a.save());
          try{
             Discovery.run(session,Discovery.feeds(session),run.wrap((role,policy,input)->{
                String response=model.request(role,policy,input);
                return role.equals("plan")?new JSONObject(response).put("output","display.number").toString():response;
             },storage,true),Formula::run,run.seed);
             require(n==4,"early completion");
          }catch(ResearchRun.Wait paused){require(n<4,"unexpected pause");}
          require(model.calls==n&&storage.paid==n&&session.skills.length()==(n==4?1:0),"stage replay");
          require(!storage.saved.contains("PRIVATE")&&session.rig.save().equals(before),"privacy or action");
          a=session;
       }
       JSONObject skill=a.skills.getJSONObject(0),proof=skill.getJSONObject("discovery");
       require("NEXUS".equals(proof.getString("initiator"))&&proof.getString("observed").contains("эталон"),"missing observation");
       require(skill.getInt("initial")<6&&skill.getInt("passed")==96&&proof.getString("failure").length()>0,"untested repair");
       require(!skill.getString("src").equals(proof.getString("initialCode")),"unchanged");
       Files.writeString(id,skill.getString("hash"));
       Files.writeString(world,a.save());
       System.out.println("PASS T08 T09 · four checkpointed calls, reproduced failure, 6 examples + 96 holdouts");return;
    }
    Agent a=phase.equals("offline")?new Agent(Files.readString(world)):Snapshot.unpack(Files.readAllBytes(archive),password,Formula::run);
    JSONObject s=a.skills.getJSONObject(0);
    require(Files.readString(id).equals(s.getString("hash"))&&a.skills.length()==1,"changed skill");
    if(!phase.equals("offline")){
       require(a.rig.paused&&!a.auto&&a.messages.length()==0,"unsafe restore");
       a.local("Продолжить",Formula::run);
    }
    require(a.local(query,Formula::run).endsWith("· 3"),"offline chat");
    require(ReaderSkill.answer(a,query,Formula::run).endsWith("· 3"),"gateway");
    if(phase.equals("offline")){
       Capabilities.Gate gate=new Capabilities.Gate();
       Capabilities.Proposal proposal=gate.preview(a,s,Formula::run,10);
       a.local("стоп",Formula::run);
       try{gate.accept(a,proposal,100,false);throw new AssertionError("stop ignored");}catch(Protocol.Problem expected){}
       a.local("продолжить",Formula::run);
       Capabilities.Proposal next=gate.preview(a,s,Formula::run,101);
       gate.accept(a,next,110,false);
       require(a.rig.display.equals(Forge.num(next.value)),"wrong display value");
       a.forget(0);Files.write(archive,Snapshot.pack(a,password));
    }else{
       require(a.notes.length()==0&&!a.save().contains("PRIVATE"),"deleted data restored");
       require(a.experience.history.length()==1,"lost history");
       require(a.local("Модуль метка Новый День",Formula::run).equals("новый-день"),"missing built-in");
       if(phase.equals("repair"))require(a.local("Модуль строки один два",Formula::run)==null,"module retained");
       else require("один\nдва".equals(a.local("Модуль строки один два",Formula::run)),"module missing");
    }
    System.out.println("PASS T07 "+phase+" · "+s.getString("hash")+" · "+a.local(query,Formula::run));
 }
}
