package app.nexus.lab;
import org.json.*;
public class DeveloperCheck{
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args)throws Exception{
    Agent a=new Agent();
    for(String[] pair:new String[][]{
      {"Инициалы александр сергеевич пушкин","АСП"},{"МЕТКА ОДИН   Два","один-два"},{"Цифры A-09 + 8","098"},
      {"Инициалы Элла","Э"},{"Цифры пример","Пустой результат"},{"Метка НОВЫЙ мир 7","новый-мир-7"}}){
       String actual=a.local("модуль "+pair[0],Formula::run);
       if(!actual.equals(pair[1]))throw new AssertionError("Expected "+pair[1]+" got "+actual);
       check(ReaderSkill.answer(a,"модуль "+pair[0],Formula::run).equals(pair[1]));
    }
    for(String[] r:Builtins.rules)if(r[0].equals("список")){
       check(a.local("Модуль список сыр вода масло вода",Formula::run).equals("вода масло сыр"));
       check(ReaderSkill.answer(a,"Модуль список дуб бук дуб",Formula::run).equals("бук дуб"));
       System.out.println("Imported proposal: chat + gateway OK");
    }
    a.rig.paused=true;check(!ReaderSkill.answer(a,"модуль инициалы Иван Петров",Formula::run).equals("ИП"));
    for(String bad:new String[]{"exec","read file","lower();","lower\nupper","upper upper upper upper upper upper","../source"}){
      try{Developer.source(new JSONArray().put(new JSONObject().put("name","пример").put("code",bad)));throw new AssertionError();}
      catch(IllegalArgumentException expected){}
    }
    System.out.println("Generated Android skills: 12 independent outputs, pause and 6 forbidden proposals OK");
 }
}
