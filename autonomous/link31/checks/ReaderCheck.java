package app.nexus.lab;
public class ReaderCheck{
 static void check(boolean b){if(!b)throw new AssertionError();}
 static String read(Agent a,String q)throws Exception{return ReaderSkill.answer(a,q,Formula::run);}
 public static void main(String[] args)throws Exception{
    Agent a=new Agent();
    for(String x:new String[]{"Метка: Новый Дом => новый-дом","Метка: Синий Дом => синий-дом","Метка: Ещё Раз => ещё-раз"})a.local(x,Formula::run);
    Research.step(a,Formula::run);Research.develop(a,Formula::run,-2,"test");Research.develop(a,Formula::run,-3,"test");
    a.remember("PIN_PRIVATE");a=new Agent(a.save());String state=a.save();
    check(read(a,"Метка: Зелёный Свет").equals("зелёный-свет"));
    check(read(a,"Уровень 1 0 1").contains("45"));
    check(read(a,"Светильник 75 0 0").contains("недоступно"));
    for(String q:new String[]{"Метка: a => b","заметки","включи ТВ","выключи лампу","Стоп","запомни секрет","лампа 55%","Продолжить","Метка: вывод"}){
       check(!read(a,q).contains("PIN_PRIVATE"));check(state.equals(a.save()));
    }
    a.rig.paused=true;check(read(a,"Метка: Зелёный Свет").contains("остановлено"));
    System.out.println("Read-only bridge passed: 22 assertions");
 }
}
