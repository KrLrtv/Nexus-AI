package app.nexus.lab;

import org.json.*;
import java.util.*;
import static app.nexus.lab.Protocol.Problem;

final class Experience {
 static final long DAY=86400000L, WAIT=7*DAY;
 static final int LIMIT=80;
 final JSONArray history;
 Experience(){history=new JSONArray();}
 Experience(JSONArray saved)throws Exception{
    history=saved==null?new JSONArray():saved;
    if(history.length()>LIMIT)throw new Problem("Слишком длинная история исследований.");
    for(int i=0;i<history.length();i++){
       JSONObject e=history.getJSONObject(i);
       if(e.length()!=6||e.getLong("time")<0||e.getLong("time")>System.currentTimeMillis()+DAY||
          !e.getString("key").matches("[a-zA-Z0-9+/]{43}=")||
          !e.getString("source").matches("[A-Za-z0-9_.-]{1,60}")||
          !e.getString("stage").matches("review|write|repair|test|compare|installed")||
          e.getString("goal").length()>240||e.getInt("calls")<1||e.getInt("calls")>4)
            throw new Problem("Недопустимая запись исследования.");
    }
    trim(System.currentTimeMillis());
 }
 void trim(long now){
    for(int i=history.length()-1;i>=0;i--)if(now-history.optJSONObject(i).optLong("time")>=90*DAY)history.remove(i);
    while(history.length()>LIMIT)history.remove(0);
 }
 static String key(JSONObject plan)throws Exception{
    String spec=Discovery.norm(plan.getString("spec")).replace('ё','е').replaceAll("[.!?…]+$","");
    return new Archive().digest(plan.getString("feed")+"\n"+Capabilities.output(plan).id+"\n"+spec);
 }
 static class Attempt {
    JSONObject plan;String stage="plan";int calls;boolean awaiting;
    Discovery.Cloud observe(Discovery.Cloud c){
       return (role,policy,input)->{
          stage=role;calls++;awaiting=true;
          String reply=c.request(role,policy,input);
          awaiting=false;return reply;
       };
    }
 }
 boolean blocked(JSONObject plan,long now)throws Exception{
    String id=key(plan);
    for(int i=history.length()-1;i>=0;i--){
       JSONObject e=history.getJSONObject(i);
       if(id.equals(e.getString("key")))return !"installed".equals(e.getString("stage"))&&now-e.getLong("time")<WAIT;
    }
    return false;
 }
 void finish(Attempt trace,long now)throws Exception{
    if(trace.plan==null||trace.awaiting||"plan".equals(trace.stage))return;
    history.put(new JSONObject().put("time",now).put("key",key(trace.plan))
       .put("source",trace.plan.getString("feed")).put("goal",trace.plan.getString("goal"))
       .put("calls",trace.calls).put("stage",trace.stage));
    trim(now);
 }
 static String reason(String stage){
    switch(stage){
      case "review":return "Эталон отклонён";
      case "write":return "Программа отклонена";
      case "repair":return "Исправление не прошло проверку";
      case "test":return "Не пройдены контрольные примеры";
      case "compare":return "Проверка на повтор не пройдена";
      case "installed":return "Навык сохранён";
      default:return "Нет результата";
    }
 }
 static int count(JSONObject s,String field){return Math.max(0,Math.min(1000000,s.optInt(field)));}
 static void use(JSONObject s,boolean ok)throws Exception{
    if(s.optInt("kind")!=-7)return;
    String field=ok?"uses":"errors";
    s.put(field,Math.min(1000000,count(s,field)+1));
 }
 static String rating(JSONObject s){
    int vote=s.optInt("vote");return vote==1?"полезно":vote==-1?"не пригодилось":"без оценки";
 }
 static String stats(JSONObject s){
    return "Успешных применений — "+count(s,"uses")+", ошибок — "+count(s,"errors")+" · "+rating(s);
 }
 static void vote(JSONObject s,int value)throws Exception{
    if(s.optInt("kind")!=-7||Math.abs((long)value)>1)throw new Problem("Недопустимая оценка.");
    s.put("vote",s.optInt("vote")==value?0:value);
 }
 void remove(JSONObject skill)throws Exception{
    if(!skill.has("discovery"))return;
    String id=key(skill.getJSONObject("discovery").getJSONObject("plan"));
    for(int i=history.length()-1;i>=0;i--)if(id.equals(history.getJSONObject(i).getString("key")))history.remove(i);
 }
 void clear(Agent a){
    while(history.length()>0)history.remove(0);
    for(int i=0;i<a.skills.length();i++){
       JSONObject s=a.skills.optJSONObject(i);if(s==null)continue;
       for(String f:new String[]{"uses","errors","vote"})s.remove(f);
    }
 }
 // Re-evaluate the budget after midnight, even when the activity stays open.
 static long wakeDelay(Calendar clock,boolean claimed,int used,long pauseUntil){
    long now=clock.getTimeInMillis(),due=Math.max(now,pauseUntil);
    if(claimed||used>6){
       Calendar tomorrow=(Calendar)clock.clone();
       tomorrow.add(Calendar.DAY_OF_MONTH,1);tomorrow.set(Calendar.HOUR_OF_DAY,0);
       tomorrow.set(Calendar.MINUTE,0);tomorrow.set(Calendar.SECOND,0);tomorrow.set(Calendar.MILLISECOND,0);
       due=Math.max(due,tomorrow.getTimeInMillis());
    }
    return Math.max(5000,Math.min(3600000,due-now+1000));
 }
 static class Rank {
    final Discovery.Feed feed;
    int skills,uses,errors,votes,failed,score;
    Rank(Discovery.Feed f){feed=f;}
    String line(){
       return feed.id()+" · навыков "+skills+", применений "+uses+", сбоев "+errors+", отклонено за неделю "+failed+", сумма оценок "+votes;
    }
 }
 List<Rank> order(Agent a,Discovery.Feed[] ports,long now){
    List<Rank> ranks=new ArrayList<>();
    for(Discovery.Feed f:ports){
       Rank r=new Rank(f);
       for(int i=0;i<a.skills.length();i++){
          JSONObject s=a.skills.optJSONObject(i);
          if(s==null||s.optInt("kind")!=-7||!s.has("discovery"))continue;
          JSONObject proof=s.optJSONObject("discovery");if(proof==null||!Long.toString(a.boardId).equals(proof.optString("board")))continue;
          JSONObject plan=proof.optJSONObject("plan");if(plan==null||!f.id().equals(plan.optString("feed")))continue;
          r.skills++;r.uses+=count(s,"uses");r.errors+=count(s,"errors");
          r.votes+=Integer.signum(s.optInt("vote"));
       }
       for(int i=0;i<history.length();i++){
          JSONObject e=history.optJSONObject(i);
          if(f.id().equals(e.optString("source"))&&!"installed".equals(e.optString("stage"))&&now-e.optLong("time")<WAIT)r.failed++;
       }
       r.score=(r.skills==0?4:0)+Math.min(6,r.uses)-Math.min(6,r.errors)+5*r.votes-4*r.failed-r.skills;
       ranks.add(r);
    }
    Collections.sort(ranks,(l,r)->Integer.compare(r.score,l.score));return ranks;
 }
 String summary(Agent a){
    long now=System.currentTimeMillis();trim(now);
    StringBuilder s=new StringBuilder();
    for(Rank r:order(a,Discovery.feeds(a),now))s.append(r.line()).append("\n\n");
    if(s.length()==0)s.append("Нет доступных источников.\n\n");
    s.append("Выше — источники, которые ещё не изучены или принесли пользу. Сбои и отрицательные оценки снижают приоритет. При равенстве сохраняется порядок стенда. Цель выбирает Gemini.");
    return s.toString();
 }
 JSONArray recent(long now)throws Exception{
    JSONArray list=new JSONArray();
    for(int i=history.length()-1;i>=0&&list.length()<5;i--){
       JSONObject e=history.getJSONObject(i);
       if(now-e.getLong("time")<WAIT&&!"installed".equals(e.getString("stage")))
         list.put(new JSONObject().put("goal",e.getString("goal")).put("stage",e.getString("stage")).put("source",e.getString("source")));
    }
    return list;
 }
 String log(long now){
    trim(now);StringBuilder b=new StringBuilder();
    java.text.SimpleDateFormat fmt=new java.text.SimpleDateFormat("dd.MM HH:mm",Locale.ROOT);
    for(int i=history.length()-1;i>=0;i--){
       JSONObject e=history.optJSONObject(i);String stage=e.optString("stage");
       long when=e.optLong("time");b.append(fmt.format(new Date(when))).append(" · ").append(e.optString("source")).append("\n")
         .append(e.optString("goal")).append("\n").append(reason(stage)).append(" · запросов ").append(e.optInt("calls"));
       if(!"installed".equals(stage)&&when+WAIT>now)b.append("\nПауза до ").append(fmt.format(new Date(when+WAIT)));
       b.append("\n\n");
    }
    return b.length()==0?"Пока нет завершённых опытов.":b.toString().trim();
 }
}
