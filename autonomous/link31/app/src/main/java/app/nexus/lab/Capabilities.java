package app.nexus.lab;

import org.json.*;
import java.util.*;
import static app.nexus.lab.Protocol.Problem;

// Only the simulator is reachable here. A proposal conveys no authority.
final class Capabilities {
 enum Output {
    READ("result","Числовой результат","число"),
    SCREEN("display.number","Экран стика","число от −1000000 до 1000000"),
    LIGHT("ble.brightness","BLE · лампа № 1","процент от 0 до 100, округляется до ближайшего целого"),
    POWER("ir.power","ИК · телевизор","желаемое состояние, строго 0 или 1");
    final String id,title,domain;
    Output(String id,String title,String domain){this.id=id;this.title=title;this.domain=domain;}
    boolean available(Rig r){
       return r.connected&&!r.paused&&(this!=LIGHT||r.ble)&&(this!=POWER||r.known);
    }
    double checked(double value)throws Problem{
       if(!Double.isFinite(value)||Math.abs(value)>1e12||
          this==SCREEN&&Math.abs(value)>1000000||
          this==LIGHT&&(value<0||value>100)||
          this==POWER&&(value!=0&&value!=1))throw new Problem("Значение вне разрешённого диапазона.");
       return this==LIGHT?Math.round(value):value;
    }
    String describe(double v){
       if(this==POWER)return title+" · "+(v==1?"включить":"выключить");
       return title+" · "+Forge.num(v)+(this==LIGHT?"%":"");
    }
 }
 static Output output(JSONObject plan)throws Exception{
    if(!plan.has("output"))return Output.READ;
    String key=Discovery.field(plan,"output",32);
    for(Output o:Output.values())if(o.id.equals(key))return o;
    throw new Problem("Неизвестная операция.");
 }
 static JSONArray catalog(Agent a)throws Exception{
    JSONArray list=new JSONArray();
    for(Output o:Output.values())if(o.available(a.rig))
      list.put(new JSONObject().put("id",o.id).put("target",o.title).put("range",o.domain));
    return list;
 }
 static void check(JSONObject plan,double[] results)throws Exception{
    Output out=output(plan);for(double value:results)out.checked(value);
 }
 static Discovery.Feed lamp(){
    return new Discovery.Feed(){
       public String id(){return "ble.lamp.status";}
       public String description(){return "Виртуальная лампа № 1. x — текущая яркость 0…100, y — сохранённый уровень 1…100, z — включена 1 или выключена 0. Примеры синтетические.";}
       public double[] sample(int n){
          int level=1+Math.floorMod(n*37,100);
          return new double[]{n%3==0?0:level,level,n%3==0?0:1};
       }
    };
 }
 static double[] current(Agent a,JSONObject plan,long tick)throws Exception{
    if(!a.rig.connected||a.rig.paused)throw new Problem("Стенд недоступен.");
    Discovery.Feed feed=Discovery.select(Discovery.feeds(a),plan.getString("feed"));
    if(feed.id().equals("ble.lamp.status")){
       if(!a.rig.ble||a.rig.brightness<1||a.rig.brightness>100)throw new Problem("Нет показаний лампы.");
       return new double[]{a.rig.lamp?a.rig.brightness:0,a.rig.brightness,a.rig.lamp?1:0};
    }
    return Discovery.samples(feed,5+(int)Math.floorMod(tick,40L),1);
 }
 static final class Proposal {
    final Agent owner;final JSONObject skill;
    final Output output;final double value;
    final String board,identity,state,summary;final long created;
    private Proposal(Agent a,JSONObject s,Output o,double v,String snapshot,long now)throws Exception{
       owner=a;skill=s;output=o;value=v;created=now;
       board=Long.toString(a.boardId);identity=s.toString();state=snapshot;
       summary=o.describe(v);
    }
 }
 static Output authorize(Agent a,JSONObject s)throws Exception{
    if(s==null||s.optInt("kind")!=-7||s.optInt("faults")>=3||a.rig.paused||!a.rig.connected)
       throw new Problem("Навык или стенд недоступен.");
    boolean installed=false;
    for(int i=0;i<a.skills.length();i++)if(a.skills.optJSONObject(i)==s)installed=true;
    if(!installed)throw new Problem("Навык удалён.");
    JSONObject proof=s.getJSONObject("discovery"),plan=proof.getJSONObject("plan");
    Discovery.schema(plan,Discovery.feeds(a));
    String code=s.getString("src");
    if(!Long.toString(a.boardId).equals(proof.getString("board"))||
       !new Archive().digest(code).equals(s.getString("hash"))||
       !Discovery.record(proof,code,Discovery.examples(proof.getJSONObject("review").getJSONArray("cases"))).equals(proof.getString("record")))
       throw new Problem("Сменился датчик или программа. Нужна повторная проверка.");
    Output o=output(plan);
    if(o==Output.READ||!o.available(a.rig))throw new Problem("Нет допуска к действию. Проверь связь и состояние устройства.");
    return o;
 }
 static final class Gate {
    private Proposal active;
    private long epoch,last;
    private boolean sent;
    synchronized void revoke(){epoch++;active=null;}
    private String version(JSONObject s)throws Exception{JSONObject copy=new JSONObject(s.toString());copy.remove("faults");return copy.toString();}
    Proposal preview(Agent a,JSONObject s,Lab.Runner vm,long now)throws Exception{
       long token;
       synchronized(this){revoke();token=epoch;}
       Output o=authorize(a,s);String state=a.rig.save(),before=version(s);
       long board=a.boardId;
       JSONObject proof=s.getJSONObject("discovery");
       double[] input=current(a,proof.getJSONObject("plan"),now/1000);
       double v=o.checked(Agent.run(s,input,vm,false));
       double ref=Discovery.eval(vm,proof.getJSONObject("review").getString("code"),input)[0];
       if(!Discovery.same(v,o.checked(ref)))throw new Problem("Эталон не подтвердил действие.");
       synchronized(this){
          if(epoch!=token||Thread.currentThread().isInterrupted()||board!=a.boardId||!state.equals(a.rig.save())||
             authorize(a,s)!=o||!before.equals(version(s)))throw new Problem("Обнови предварительный просмотр.");
          return active=new Proposal(a,s,o,v,state,now);
       }
    }
    synchronized String accept(Agent a,Proposal p,long now,boolean lost)throws Exception{
       if(p==null||active!=p)throw new Problem("Подтверждение уже недействительно.");
       revoke();
       if(a!=p.owner||!p.board.equals(Long.toString(a.boardId))||now<p.created||now-p.created>=30000||
          !p.state.equals(a.rig.save())||!p.identity.equals(p.skill.toString())||authorize(a,p.skill)!=p.output)
          throw new Problem("Предложение устарело. Повтори проверку.");
       if(sent&&now-last<1000)throw new Problem("Слишком частые действия.");
       double v=p.output.checked(p.value);String result;
       switch(p.output){
          case SCREEN:result=Forge.num(v);a.rig.display=result;break;
          case LIGHT:result=a.rig.light((int)v);break;
          case POWER:result=a.rig.tv(v==1,++a.nextId,lost);break;
          default:throw new Problem("Неизвестный выход.");
       }
       sent=true;last=now;
       Experience.use(p.skill,p.output!=Output.POWER||a.rig.known);
       a.log("Симуляция · "+p.summary+" · "+result);
       return result;
    }
 }
}
