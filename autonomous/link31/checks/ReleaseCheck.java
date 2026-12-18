package app.nexus.lab;
import org.json.*;
import java.nio.file.*;
public class ReleaseCheck {
 static void ok(boolean b){if(!b)throw new AssertionError();}
 static void reject(JSONObject p)throws Exception{
    try{ReleasePlan.apply(p);throw new AssertionError();}catch(IllegalArgumentException|JSONException expected){}
 }
 static Agent learn()throws Exception{
    Agent a=new Agent();
    a.remember("PRIVATE_MARKER");
    for(String row:new String[]{"перечень: рубин гранат рубин => гранат рубин","перечень: шар куб куб => куб шар","перечень: озеро вода => вода озеро",
      "строки: первый второй => первый\nвторой","строки: зелёный красный синий => зелёный\nкрасный\nсиний","строки: облако дождь => облако\nдождь"})
       a.local(row,Formula::run);
    while(Workshop.next(a)!=null)Workshop.learn(a,Workshop.next(a),null);
    return a;
 }
 public static void main(String[] args)throws Exception{
    Agent a=learn();
    JSONObject p=ReleasePlan.inspect(a);
    if(args.length==2&&args[0].equals("prepare")){
       ok(p!=null&&p.getJSONArray("add").length()==1&&!p.toString().contains("PRIVATE_MARKER")&&!p.toString().contains("руб"));
       String before=ReleasePlan.current(),after=ReleasePlan.apply(p);
       ok(!before.equals(after)&&after.contains("строки"));
       reject(new JSONObject(p.toString()).put("base","old"));
       reject(new JSONObject(p.toString()).put("result","bad"));
       reject(new JSONObject(p.toString()).put("path","Start.java"));
       for(String code:new String[]{"eval","lines;","../../path","upper lower upper lower trim sort"}){
          JSONObject bad=new JSONObject(p.toString());bad.getJSONArray("add").getJSONObject(0).put("code",code);reject(bad);
       }
       JSONObject overwrite=new JSONObject(p.toString());overwrite.getJSONArray("add").getJSONObject(0).put("name","метка");reject(overwrite);
       Files.writeString(Path.of(args[1]),p.toString());
       System.out.println("PASS source plan, duplicate suppression, stale baseline, 8 refusal cases and privacy");return;
    }
    boolean candidate=args[0].equals("candidate");
    if(candidate){
        ok(p==null);
        for(String row:new String[]{"дуб клён липа","1 2 3","north south","тест 42"}){
           String expected=row.replace(" ","\n"),q="Модуль строки "+row;
           ok(expected.equals(a.local(q,Formula::run))&&expected.equals(ReaderSkill.answer(a,q,Formula::run)));
        }
        Files.writeString(Path.of(args[1]),a.save());
    }else{
        Agent old=new Agent(Files.readString(Path.of(args[1])));
        ok(p!=null&&"PRIVATE_MARKER".equals(old.notes.getString(0)));
        ok(old.local("строки: один два",Formula::run).equals("один\nдва"));
        ok(old.local("Модуль строки один два",Formula::run)==null);
        ok(ReaderSkill.answer(old,"Модуль метка Новый День",Formula::run).equals("новый-день"));
    }
    System.out.println("PASS "+args[0]+" chat and gateway, preserved state");
 }
}
