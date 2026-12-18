package app.nexus.lab;
import org.json.*;
public final class WorkshopCheck{
 static void ok(boolean b){if(!b)throw new AssertionError();}
 static String send(Agent a,String q)throws Exception{return a.local(q,Formula::run);}
 public static void main(String[] args)throws Exception{
 Agent a=new Agent();
 for(String name:new String[]{"другое","метка"}){
  if(name.equals("метка"))send(a,"Метка: Мой Дом");
  send(a,name+": Синий Дом => синий-дом");send(a,name+": Умный Стик => умный-стик");send(a,name+": Мой Первый День => мой-первый-день");
 }
 ok(Workshop.next(a).getString("name").equals("метка"));
 Research.step(a,Formula::run);
 a=new Agent(a.save());ok(send(a,"Метка: Новая Идея").equals("новая-идея"));
 JSONObject t=Workshop.get(a,"другое");int[] count={0};
 Workshop.learn(a,t,x->{ok(!x.contains("Первый"));return ++count[0]==1?"shell launch":"lower dash";});
 ok(count[0]==2&&send(a,"Другое: Новый Опыт").equals("новый-опыт"));
 send(a,"Метка: Другой Текст => impossible");
 Research.step(a,Formula::run);ok(Workshop.next(a)==null&&send(a,"Метка: Новая Идея").equals("новая-идея"));
 char[] pass="test-password".toCharArray();
 Agent b=Snapshot.unpack(Snapshot.pack(a,pass),pass,Formula::run);b.rig.paused=false;
 ok(send(b,"Метка: Новая Идея").equals("новая-идея"));
 Workshop.get(b,"метка").put("code","upper");ok(send(b,"Метка: Пример").contains("целостности"));
 try{Workshop.validate(b);throw new AssertionError();}catch(IllegalArgumentException ex){}
 ok(Workshop.execute("unique sort upper","б а а").equals("А Б"));
 System.out.println("Workshop OK: priority, synthesis, repair, holdout, backup, replay, tamper");
 }
}
