package app.nexus.lab;

import java.util.*;
import org.json.*;
import java.text.SimpleDateFormat;

final class NightBook {
 static String append(String raw,long now,String text,int calls,int skills)throws Exception{
    JSONArray list=new JSONArray(raw);
    list.put(new JSONObject().put("time",now).put("text",text).put("calls",calls).put("skills",skills));
    while(list.length()>96||list.length()>0&&now-list.getJSONObject(0).getLong("time")>=7*86400000L)list.remove(0);
    return list.toString();
 }
 static String report(String raw,Calendar current){
    try{
       Calendar start=(Calendar)current.clone();
       if(start.get(Calendar.HOUR_OF_DAY)<22)start.add(Calendar.DAY_OF_MONTH,-1);
       start.set(Calendar.HOUR_OF_DAY,22);start.set(Calendar.MINUTE,0);start.set(Calendar.SECOND,0);start.set(Calendar.MILLISECOND,0);
       Calendar end=(Calendar)start.clone();end.add(Calendar.DAY_OF_MONTH,1);end.set(Calendar.HOUR_OF_DAY,8);
       SimpleDateFormat fmt=new SimpleDateFormat("dd.MM HH:mm",Locale.ROOT);fmt.setTimeZone(current.getTimeZone());
       String title="Фон · "+fmt.format(start.getTime())+" — "+fmt.format(end.getTime());
       int calls=0,skills=0;StringBuilder rows=new StringBuilder();JSONArray list=new JSONArray(raw);
       for(int i=0;i<list.length();i++){
          JSONObject e=list.getJSONObject(i);long t=e.getLong("time");
          if(t<start.getTimeInMillis()||t>=end.getTimeInMillis()||t>current.getTimeInMillis())continue;
          calls+=e.getInt("calls");skills+=e.getInt("skills");
          rows.append("\n").append(fmt.format(new Date(t))).append(" · ").append(e.getString("text"));
       }
       return title+(rows.length()==0?"\nФоновых событий за этот период нет.":"\nСохранено навыков — "+skills+". Запросов в счёт лимита — "+calls+".\n"+rows);
    }catch(Exception ex){return "Журнал фоновых задач недоступен.";}
 }
}
