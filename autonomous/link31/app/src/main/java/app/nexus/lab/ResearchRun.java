package app.nexus.lab;

import org.json.*;
import java.util.*;
import static app.nexus.lab.Protocol.Problem;

/** Persist only model replies and request fingerprints, never prompts, keys or action permissions. */
final class ResearchRun {
 static final String[] ROLES={"plan","review","write","repair"};
 static final String[] LABELS={"выбор цели","эталон","программа","исправление"};
 static final long LIFE=3*86400000L;
 final JSONObject state;
 final JSONArray replies;
 final long seed;
 final String id;
 int cursor,fresh;
 static class Wait extends InterruptedException {
    Wait(String msg){super(msg);}
 }
 interface Disk {
    void reserve(String stage)throws Exception;
    void write(String json,String stage)throws Exception;
 }
 ResearchRun(String json,long board,long now)throws Exception{
    if(json.isEmpty()){
       state=new JSONObject().put("id",UUID.randomUUID().toString()).put("started",now)
          .put("board",Long.toString(board)).put("seed",Long.toString(new java.security.SecureRandom().nextLong()))
          .put("replies",new JSONArray());
    }else{
       state=new JSONObject(json);
       if(!Long.toString(board).equals(state.getString("board"))||now-state.getLong("started")>=LIFE)
           throw new Problem("Стенд сменился или опыт старше трёх суток.");
    }
    id=state.getString("id");seed=Long.parseLong(state.getString("seed"));replies=state.getJSONArray("replies");
    if(replies.length()>4)throw new Problem("Повреждены этапы опыта.");
 }
 static String status(String json){
    try{
       int n=new JSONObject(json).getJSONArray("replies").length();
       return n==0?"Цель ещё не получена":"Сохранено этапов — "+n+". Последний этап — "+LABELS[n-1]+".";
    }catch(Exception e){return "Нужна повторная проверка опыта.";}
 }
 Discovery.Cloud wrap(Discovery.Cloud net,Disk disk,boolean background){
    return (role,policy,input)->{
       int i=cursor++;
       if(i>=4||!role.equals(ROLES[i]))throw new Problem("Изменился порядок этапов.");
       // Reuse a selected goal across a changed ranking. Discovery validates current availability anew.
       String hash=new Archive().digest(role+"\n"+policy+"\n"+(i==0?"":input));
       if(i<replies.length()){
          JSONObject saved=replies.getJSONObject(i);
          String reply=saved.getString("reply");
          if(!hash.equals(saved.getString("request"))||
             !new Archive().digest(hash+reply).equals(saved.getString("digest")))throw new Problem("Этап несовместим или повреждён.");
          return reply;
       }
       if(background&&fresh>0)throw new Wait("Следующий этап · "+LABELS[i]);
       disk.reserve(LABELS[i]);fresh++;
       String reply=net.request(role,policy,input);
       if(reply==null||reply.length()>8192)throw new Problem("Ответ превышает лимит.");
       replies.put(new JSONObject().put("request",hash).put("reply",reply).put("digest",new Archive().digest(hash+reply)));
       disk.write(state.toString(),LABELS[i]);
       return reply;
    };
 }
 static boolean allowed(int used,int research,boolean resume){
    return used>=0&&research>=0&&used<10&&research<4&&(resume||used<=6&&research==0);
 }
}
