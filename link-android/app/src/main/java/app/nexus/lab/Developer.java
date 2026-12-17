package app.nexus.lab;
import java.util.*;
import org.json.*;
final class Developer{
 static String call(String text){
    String q=text.trim();
    for(String[] r:Builtins.rules){
        String prefix="модуль "+r[0]+" ";
        if(q.regionMatches(true,0,prefix,0,prefix.length())){
            String value=Workshop.execute(r[1],q.substring(prefix.length()).trim());
            return value.isEmpty()?"Пустой результат":value;
        }
    }
    return null;
 }
 static JSONObject propose(JSONObject t)throws Exception{
    String name=t.getString("name"),code=t.getString("code");
    JSONArray rows=t.getJSONArray("examples");
    if(!name.matches("[а-яёa-z]{2,30}")||rows.length()<3||rows.length()!=t.optInt("tested")||
       !new Archive().digest(code).equals(t.getString("hash"))||!Workshop.fits(code,rows,rows.length()))
       throw new Protocol.Problem("Нужно одно слово в названии и проверка всех примеров.");
    return new JSONObject().put("name",name).put("code",code);
 }
 static String source(JSONArray proposals)throws Exception{
    if(proposals.length()<1||proposals.length()>24)throw new IllegalArgumentException();
    TreeMap<String,String> safe=new TreeMap<>();
    for(int i=0;i<proposals.length();i++){
       JSONObject j=proposals.getJSONObject(i);
       String name=j.getString("name"),code=j.getString("code");
       if(j.length()!=2||!name.matches("[а-яёa-z]{2,30}")||safe.put(name,code)!=null)throw new IllegalArgumentException();
       Workshop.execute(code,"Проверка 123");
    }
    StringBuilder s=new StringBuilder("package app.nexus.lab;\nfinal class Builtins {\n static final String[][] rules={\n");
    for(Map.Entry<String,String> e:safe.entrySet())
        s.append("  {\"").append(e.getKey()).append("\",\"").append(e.getValue()).append("\"},\n");
    return s.append(" };\n}\n").toString();
 }
 static JSONArray candidates(Agent a)throws Exception{
    JSONArray result=new JSONArray();
    for(int i=0;i<a.tasks.length();i++){
       JSONObject t=a.tasks.getJSONObject(i);
       boolean reserved=false;
       for(String[] r:Builtins.rules)if(r[0].equals(t.optString("name")))reserved=true;
       if(!reserved&&t.has("code"))try{result.put(propose(t));}catch(Protocol.Problem ignore){}
    }
    return result;
 }
}
