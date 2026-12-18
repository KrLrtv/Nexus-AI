package app.nexus.lab;
import org.json.*;
import java.util.*;
final class ReaderSkill {
 static String answer(Agent a,String raw,Lab.Runner vm)throws Exception{
    if(a.rig.paused)return "Выполнение навыков остановлено.";
    if(raw.length()>600||raw.contains("=>"))return "Доступно только чтение.";
    String embedded=Developer.call(raw);if(embedded!=null)return embedded;
    String q=raw.trim();int colon=q.indexOf(':');
    if(colon>0){
      JSONObject t=Workshop.get(a,q.substring(0,colon).trim().toLowerCase(Locale.ROOT));
      if(t==null||!t.has("code"))return "Текстовый навык не найден.";
      String code=t.getString("code");
      if(!new Archive().digest(code).equals(t.getString("hash")))return "Ошибка целостности.";
      return Workshop.execute(code,q.substring(colon+1).trim());
    }
    for(int i=0;i<a.skills.length();i++){
       JSONObject s=a.skills.getJSONObject(i);
       String title=s.getString("title");
       if(!q.regionMatches(true,0,title+" ",0,title.length()+1))continue;
       if(s.getInt("kind")==-3)return "Управление через навык недоступно.";
       double[] data=Agent.parse(q.substring(title.length()+1));
       double value=Agent.run(s,data,vm);
       return title+" · "+Forge.num(value)+(s.getInt("kind")==-2?"°":"");
    }
    return "Навык не найден. Проверь название и входные данные.";
 }
}
