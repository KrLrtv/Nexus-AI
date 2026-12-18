package app.nexus.lab;

import org.json.*;
import java.util.*;

final class ReleasePlan {
 static JSONArray base()throws Exception{
    JSONArray list=new JSONArray();
    for(String[] r:Builtins.rules)list.put(new JSONObject().put("name",r[0]).put("code",r[1]));
    return list;
 }
 static String hash(String source)throws Exception{return new Archive().digest(source);}
 static String current()throws Exception{return Developer.source(base());}
 static String merge(JSONArray extra)throws Exception{
    JSONArray all=base();
    if(extra.length()==0||all.length()+extra.length()>24)throw new IllegalArgumentException();
    for(int i=0;i<extra.length();i++){
       JSONObject item=extra.getJSONObject(i);
       if(!(item.get("name") instanceof String)||!(item.get("code") instanceof String))throw new IllegalArgumentException();
       all.put(item);
    }
    return Developer.source(all);
 }
 static JSONObject inspect(Agent a)throws Exception{
    JSONArray candidates=Developer.candidates(a),approved=new JSONArray();
    Set<String> seen=new HashSet<>();
    for(String[] r:Builtins.rules)seen.add(r[1]);
    for(int i=0;i<candidates.length()&&approved.length()+Builtins.rules.length<24;i++){
       JSONObject item=candidates.getJSONObject(i);
       if(seen.add(item.getString("code")))approved.put(item);
    }
    if(approved.length()==0)return null;
    return new JSONObject().put("format",1).put("base",hash(current()))
      .put("result",hash(merge(approved))).put("add",approved);
 }
 static String apply(JSONObject plan)throws Exception{
    if(plan.length()!=4||!Integer.valueOf(1).equals(plan.get("format"))||!hash(current()).equals(plan.getString("base")))
       throw new IllegalArgumentException("Invalid proposal or stale base");
    JSONArray items=plan.getJSONArray("add");
    String result=merge(items);
    if(!hash(result).equals(plan.getString("result")))throw new IllegalArgumentException("Source mismatch");
    return result;
 }
 static String summary(JSONObject plan)throws Exception{
    JSONArray list=plan.getJSONArray("add");
    StringBuilder s=new StringBuilder("Сохраняются все прежние модули · "+Builtins.rules.length+"\nДобавляется · "+list.length()+"\n");
    for(int i=0;i<list.length();i++){
       JSONObject item=list.getJSONObject(i);
       s.append("\n+ ").append(item.getString("name")).append(" → ").append(item.getString("code"));
    }
    return s+"\n\nSHA-256 · Base64\n"+hash(apply(plan));
 }
 static String status(Agent a){
    try{
       JSONObject p=inspect(a);
       if(p==null)return "Нет новых проверенных текстовых модулей";
       return "Подготовлено модулей — "+p.getJSONArray("add").length()+". Посмотреть изменения";
    }catch(Exception e){return "Предложение не прошло проверку";}
 }
}
