package app.nexus.lab;
import org.json.*;
import java.util.*;

final class Research {
 static void step(Agent a,Lab.Runner vm)throws Exception{
   if(a.rig.paused||!a.auto)return;
   JSONObject task=Workshop.next(a);
   if(task!=null){Workshop.learn(a,task,null);return;}
   if(Instruments.pending(a)){Instruments.discover(a,new SensorBench(a.boardId),vm);return;}
   if(a.skills.length()>=40)return;
   if(find(a,-3)==null&&a.rig.connected&&a.rig.ble)develop(a,vm,-3,"Агент · неизвестный профиль BLE");
   else if(find(a,-2)==null)develop(a,vm,-2,"Агент · нет измерения наклона");
   else if(a.learned!=15){
      long seed=System.currentTimeMillis();Forge.Fixture f=Forge.choose(seed,a.learned);
      a.install(Forge.auto(seed,a.learned,vm,null),f.kind);
   }else if(Investigator.pending(a))Investigator.step(a,vm);
 }
 static final String LEVEL="Уровень", LAMP="Светильник";
 static JSONObject find(Agent a,int kind){
   for(int i=0;i<a.skills.length();i++){JSONObject s=a.skills.optJSONObject(i);if(s!=null&&s.optInt("kind")==kind)return s;}
   return null;
 }
 static boolean more(Agent a){return Instruments.pending(a)||Workshop.next(a)!=null||a.skills.length()<40&&(Investigator.pending(a)||a.learned!=15||find(a,-2)==null||(a.rig.connected&&a.rig.ble&&find(a,-3)==null));}
 static int decode(int max,boolean reverse,double raw){
   int r=(int)Math.round(raw);
   if(r<0||r>max)throw new IllegalArgumentException();
   return (int)Math.round((reverse?max-r:r)*100.0/max);
 }
 static double[] angles(int n,int start){
   double[] v=new double[3*n];
   for(int i=0;i<n;i++){
     double rad=Math.toRadians(start+i),turn=i*0.77,g=0.94+(i%7)*0.02;
     v[i*3]=g*Math.sin(rad);v[i*3+1]=g*Math.cos(rad)*Math.sin(turn);v[i*3+2]=g*Math.cos(rad)*Math.cos(turn);
   }
   return v;
 }
 static int score(double[] out,int start,boolean level,int max,boolean reverse){
   int passed=0;
   for(int i=0;i<out.length;i++)try{
     if(level?Math.abs(out[i]-start-i)<0.001:decode(max,reverse,out[i])==start+i)passed++;
   }catch(IllegalArgumentException ex){}
   return passed;
 }
 static void develop(Agent a,Lab.Runner vm,int kind,String by)throws Exception{
   if(a.rig.paused||find(a,kind)!=null)return;
   boolean level=kind==-2;
   int max=a.range;boolean reverse=a.inverted;
   Forge.Result r=new Forge.Result();r.title=level?LEVEL:LAMP;
   r.created=System.currentTimeMillis();r.via=by;r.rows="";
   List<String> options=new ArrayList<>();options.add("return x");
   if(level){
     for(String axis:new String[]{"z","y","x"})for(String base:new String[]{"z","math.sqrt(y*y+z*z)","math.sqrt(x*x+y*y)"})
        options.add("return math.atan("+axis+","+base+")*57.29578");
   }else{
     for(int size:new int[]{100,127,255,1023})for(boolean inv:new boolean[]{false,true})
       options.add("return "+(inv?"(100-x)":"x")+"*"+size+"/100");
   }
   int start=level?-90:0;r.train=level?81:50;
   double[] train=level?angles(r.train,start):series(0,50);
   for(String src:options){
     r.tried++;double[] out=vm.run(src,train);
     int n=score(out,start,level,max,reverse);if(r.tried==1)r.initial=n;
     if(n==r.train){r.src=src;break;}
   }
   if(r.src==null)throw new Protocol.Problem("Нет подходящей программы");
   int count=level?100:51;
   double[] test=level?angles(count,-9):series(50,51);
   r.passed=score(vm.run(r.src,test),start+r.train,level,max,reverse);
   if(r.passed!=count)throw new Protocol.Problem("Проверка отклонена");
   if(level){
     boolean rejected=false;try{vm.run(r.src,new double[3]);}catch(Exception e){rejected=true;}
     if(!rejected)throw new Protocol.Problem("Не обнаружен отказ датчика");
     r.rows="Ось X · эталоны от −90° до +90°. Нулевой вектор отвергнут.";
   }else r.rows="Виртуальная BLE-лампа № 2 · шкала 0…"+max+" · "+(reverse?"обратный":"прямой")+" порядок. Контроль по обратной связи.";
   a.install(r,kind);
   a.log(by+" · "+(level?"Проверил проекции для измерения наклона":"Подобрал кодирование яркости по отклику лампы")+" · вариантов "+r.tried+" · исходно "+r.initial+"/"+r.train);
 }
 static double[] series(int start,int count){double[] v=new double[count*3];for(int i=0;i<count;i++)v[i*3]=start+i;return v;}
 static String invoke(Agent a,int kind,double[] xyz,Lab.Runner vm)throws Exception{
   if(a.rig.paused)return "Выполнение остановлено";
   JSONObject s=find(a,kind);if(s==null)return "Сначала скажи «Научись управлять этой лампой» или «Изучи уровень».";
   if(s.optInt("faults")>=3)return "Навык в карантине. Удали его и проведи исследование заново.";
   if(kind==-3&&(!a.rig.connected||!a.rig.ble))return "Нет связи с лампой";
   if(kind==-3&&(xyz[0]<0||xyz[0]>100||xyz[0]!=Math.rint(xyz[0])))return "Укажи целую яркость от 0 до 100.";
   if(kind==-2&&xyz[0]==0&&xyz[1]==0&&xyz[2]==0)return "Нет показаний датчика";
   try{
     double v=Agent.run(s,xyz,vm);
     if(kind==-2){if(Math.abs(v)>90.001)throw new IllegalArgumentException();s.put("faults",0);return String.format(Locale.ROOT,"Наклон %.2f°",v);}
     int applied=decode(a.range,a.inverted,v);
     if(applied!=xyz[0])throw new IllegalArgumentException();
     a.second=applied;s.put("faults",0);return "Светильник · "+applied+"% · BLE "+Math.round(v);
   }catch(Exception e){int n=s.optInt("faults")+1;s.put("faults",n);a.log("Сбой "+s.optString("title")+" · "+n);return n>=3?"Навык в карантине":"Сбой выполнения · "+n+"/3";}
 }
}
