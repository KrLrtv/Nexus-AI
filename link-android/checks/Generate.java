package app.nexus.lab;
import java.nio.file.*;
import org.json.*;
public final class Generate {
 public static void main(String[] args)throws Exception{
    Agent a=new Agent();
    for(String row:new String[]{
     "инициалы: анна волкова => АВ","инициалы: Иван Петров => ИП","инициалы: лилия елена макарова => ЛЕМ",
     "цифры: +7 (555) 00-01 => 75550001","цифры: AB-084 => 084","цифры: дом 5 корпус 9 => 59",
     "метка: Первый День => первый-день","метка: Мой Дом => мой-дом","метка: Код И Стик => код-и-стик"
    })a.local(row,Formula::run);
    while(Workshop.next(a)!=null)Research.step(a,Formula::run);
    JSONArray rules=Developer.candidates(a);if(rules.length()!=3)throw new AssertionError();
    if(args.length==2){
       Path p=Paths.get(args[1]);if(Files.size(p)>8192)throw new IllegalArgumentException();
       JSONArray extra=new JSONArray(Files.readString(p));
       for(int i=0;i<extra.length();i++)rules.put(extra.getJSONObject(i));
    }
    Files.writeString(Paths.get(args[0]),Developer.source(rules));
    System.out.println("Generated "+rules.length()+" rules");
 }
}
