package app.nexus.lab;
import org.json.*;
import static app.nexus.lab.Capabilities.*;
public class CapabilitiesCheck{
 static int denied;
 interface Work{void run()throws Exception;}
 static void ok(boolean b){if(!b)throw new AssertionError();}
 static void reject(Work w)throws Exception{
    try{w.run();throw new AssertionError("Action accepted");}catch(Protocol.Problem expected){denied++;}
 }
 static Agent learn(String output)throws Exception{
    Agent a=new Agent();String state=a.rig.save();
    Discovery.run(a,Discovery.feeds(a),(role,policy,input)->{
        if(role.equals("plan")){
            ok(input.contains("ble.lamp.status")&&input.contains("ir.power"));
            return new JSONObject().put("name","Порог").put("feed","ble.lamp.status").put("goal","Проверить порог яркости")
             .put("spec","Положительный результат, когда x больше 25").put("unit","Условная").put("output",output).toString();
        }
        JSONObject j=new JSONObject().put("code","local b = 0\nif x > 25 then\nb = 1\nend\nreturn b");
        if(role.equals("review")){
            JSONArray c=new JSONArray();for(int i=0;i<6;i++)c.put(new JSONArray().put(i*10).put(60).put(1).put(i>=3?1:0));
            j.put("cases",c);
        }
        return j.toString();
    },Formula::run,22);
    ok(state.equals(a.rig.save())&&a.skills.length()==1);
    return a;
 }
 static Proposal preview(Gate g,Agent a)throws Exception{return g.preview(a,a.skills.getJSONObject(0),Formula::run,1000);}
 public static void main(String[] args)throws Exception{
    Gate g=new Gate();Agent tv=learn("ir.power");
    String before=tv.rig.save();
    tv.local("Опыт Порог",Formula::run);ok(tv.rig.save().equals(before));
    Proposal p=preview(g,tv);ok(p.value==0&&before.equals(tv.rig.save()));
    ok(g.accept(tv,p,2000,true).contains("потеряно"));
    ok(!tv.rig.known&&tv.rig.commands==1&&!catalog(tv).toString().contains("ir.power"));
    reject(()->g.accept(tv,p,2500,false));reject(()->preview(g,tv));
    ok(tv.rig.commands==1);
    Agent led=learn("ble.brightness");led.rig.lamp=true;
    Proposal next=preview(g,led);ok(next.value==1);
    g.accept(led,next,3300,false);ok(led.rig.brightness==1);
    Proposal quick=g.preview(led,led.skills.getJSONObject(0),Formula::run,3350);
    reject(()->g.accept(led,quick,3400,false));ok(led.rig.brightness==1);
    Agent a=learn("display.number");Gate h=new Gate();
    Proposal screen=preview(h,a);h.accept(a,screen,1500,false);ok(a.rig.display.equals("0"));
    char[] password="test-pass-123".toCharArray();
    Agent restored=Snapshot.unpack(Snapshot.pack(a,password),password,Formula::run);ok(restored.rig.paused);
    restored.skills.getJSONObject(0).getJSONObject("discovery").getJSONObject("plan").put("output","ir.power");
    reject(()->Snapshot.unpack(Snapshot.pack(restored,password),password,Formula::run));
    Agent clean=new Agent(a.save());Gate newGate=new Gate();Proposal stale=preview(newGate,clean);
    reject(()->new Gate().accept(clean,stale,2500,false));
    Agent changed=new Agent(a.save());
    changed.skills.getJSONObject(0).getJSONObject("discovery").getJSONObject("plan").put("output","ir.power");
    reject(()->preview(new Gate(),changed));
    for(int i=0;i<12;i++){
       Agent b=new Agent(a.save());Gate gate=new Gate();Proposal q=preview(gate,b);
       switch(i){
       case 0:b.rig.paused=true;break;
       case 1:b.rig.connected=false;break;
       case 2:b.boardId++;break;
       case 3:b.skills.getJSONObject(0).put("src","return 2");break;
       case 4:b.skills.getJSONObject(0).put("faults",3);break;
       case 5:gate.revoke();break;
       case 6:b.skills.getJSONObject(0).getJSONObject("discovery").getJSONObject("plan").put("output","ir.power");break;
       case 7:b.rig.ble=false;break;
       case 8:b.skills.remove(0);break;
       case 9:preview(gate,b);break;
       case 10:break;
       case 11:break;
       }
       String prior=b.rig.save();int k=i;
       reject(()->gate.accept(k==11?new Agent(b.save()):b,q,k==10?31000:2000,false));ok(b.rig.save().equals(prior));
    }
    reject(()->learn("ir.sendRaw"));
    reject(()->Output.POWER.checked(.99));reject(()->Output.LIGHT.checked(-.1));reject(()->Output.SCREEN.checked(Double.NaN));
    Agent x=learn("display.number");x.rig.ble=false;
    ok(Discovery.feeds(x).length==2&&!catalog(x).toString().contains("ble.brightness"));
    reject(()->preview(g,x));x.rig.paused=true;ok(catalog(x).length()==0&&Discovery.feeds(x).length==0);
    System.out.println("PASS typed simulation, display, BLE, IR, lost acknowledgement, "+denied+" denied actions");
 }
}
