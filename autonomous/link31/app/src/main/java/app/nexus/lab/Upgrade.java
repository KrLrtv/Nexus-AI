package app.nexus.lab;

import org.json.*;
import java.util.*;
import static app.nexus.lab.Protocol.Problem;

/** The public build accepts declarative data only. No prompts, addresses, learned examples or paths. */
final class Upgrade {
    static int[] profile(JSONArray a)throws Exception{
        if(a.length()!=7)throw new Problem("Нужны семь параметров протокола.");
        int[] p=new int[7];
        int[] min={8,1600,800,250,250,550,0},max={32,9600,5000,800,900,2300,1};
        for(int i=0;i<7;i++){
            if(!(a.get(i) instanceof Integer))throw new Problem("Параметры должны быть целыми.");
            p[i]=a.getInt(i);
            if(p[i]<min[i]||p[i]>max[i])throw new Problem("Длительности вне разрешённого диапазона.");
        }
        if(p[0]%8!=0||p[5]-p[4]<250||p[1]+p[2]+(p[3]+p[5])*p[0]+p[3]+p[4]>105000)
            throw new Problem("Неверная длина посылки или временные интервалы.");
        return p;
    }
    static String tag(int[] p)throws Exception{
        String tag=Packages.sha(Arrays.toString(p).getBytes("US-ASCII")).substring(0,6);
        if("000000".equals(tag))throw new Problem("Зарезервированный идентификатор.");
        return tag;
    }
    static String header(JSONArray a)throws Exception{
        int[] p=profile(a);String h=tag(p);
        String values=Arrays.toString(p).replace("[","{").replace("]","}");
        return "#pragma once\nstatic constexpr uint16_t profile[]="+values+";\nstatic constexpr uint8_t profileTag[]={0x"+
            h.substring(0,2)+",0x"+h.substring(2,4)+",0x"+h.substring(4)+"};\n";
    }
    static JSONObject request(Agent a,JSONArray timing)throws Exception{
        JSONObject proposal=ReleasePlan.inspect(a);
        JSONArray all=ReleasePlan.base();
        if(proposal!=null){
            JSONArray add=proposal.getJSONArray("add");
            for(int i=0;i<add.length();i++)all.put(add.getJSONObject(i));
        }
        if(timing.length()>0)profile(timing);
        if(proposal==null&&timing.length()==0)throw new Problem("Нужен проверенный новый текстовый навык или профиль ИК.");
        JSONObject job=new JSONObject().put("format",31).put("rules",all).put("pulse",timing);
        job.put("digest",digest(job));validate(job);return job;
    }
    static String digest(JSONObject job)throws Exception{
        JSONArray p=job.getJSONArray("pulse");
        return Packages.sha((Developer.source(job.getJSONArray("rules"))+"\n"+(p.length()>0?header(p):"default")).getBytes("UTF-8"));
    }
    static void validate(JSONObject job)throws Exception{
        if(job.length()!=4||!Integer.valueOf(31).equals(job.get("format"))||!digest(job).equals(job.getString("digest")))throw new Problem("Изменён план сборки.");
        JSONArray rules=job.getJSONArray("rules");
        Map<String,String> found=new HashMap<>();
        for(int i=0;i<rules.length();i++){
            JSONObject row=rules.getJSONObject(i);
            if(!(row.get("name") instanceof String)||!(row.get("code") instanceof String))throw new Problem("Неверный тип модуля.");
            found.put(row.getString("name"),row.getString("code"));
        }
        for(String[] r:Builtins.rules)if(!r[1].equals(found.get(r[0])))throw new Problem("Изменение базовой команды запрещено.");
    }
    static JSONObject vote(JSONObject history,String label,String code,int vote,long now)throws Exception{
        if(vote<0||vote>2)throw new Problem("Ошибка оценки.");
        String key=new Archive().digest(label+"\n"+code);
        JSONObject row=history.optJSONObject(key);
        if(row==null){if(history.length()>=64)history.remove(history.keys().next());row=new JSONObject();history.put(key,row);}
        String field=new String[]{"unknown","ok","miss"}[vote];
        return row.put(field,row.optInt(field)+1).put("failed",vote==2?1+row.optInt("failed"):vote==1?0:row.optInt("failed")).put("time",now);
    }
    static JSONObject history(JSONObject all,String name,String code){
        try{return all.getJSONObject(new Archive().digest(name+"\n"+code));}catch(Exception e){return new JSONObject();}
    }
}
