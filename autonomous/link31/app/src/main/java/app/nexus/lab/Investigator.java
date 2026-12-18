package app.nexus.lab;

import org.json.*;
import java.util.*;

final class Investigator {
 private static final String[] FEATURES={
    "x","y","z","math.abs(x)","math.abs(y)","math.abs(z)",
    "math.abs(x-y)","math.abs(x-z)","math.abs(y-z)",
    "math.max(math.abs(x),math.abs(y))","math.max(math.abs(x),math.abs(z))",
    "math.max(math.abs(y),math.abs(z))","math.sqrt(x*x+y*y+z*z)"};
 static final class Fit {
    String code,feature;int score=-1,tried;
    double threshold;
 }
 static void guard(long start)throws Exception{
    if(Thread.currentThread().isInterrupted())throw new InterruptedException();
    if(System.nanoTime()-start>30000000000L)throw new Protocol.Problem("Время эксперимента истекло.");
 }
 // Fit a decision stump. Only the finite built-in feature list is evaluated in this process.
 static Fit fit(Forge.Set train,int count,long start)throws Exception{
    Fit best=new Fit();
    for(int k=0;k<count;k++){
       guard(start);
       String f=FEATURES[k];
       double[] values=Formula.run("return "+f,train.xyz),order=values.clone();
       Arrays.sort(order);
       for(int i=1;i<order.length;i++){
          if(order[i]==order[i-1])continue;
          double t=(order[i]+order[i-1])/2;
          int right=0;
          for(int j=0;j<order.length;j++)if((values[j]>=t?1:0)==train.answers[j])right++;
          int score=Math.max(right,order.length-right);best.tried+=2;
          if(score<=best.score)continue;
          int high=right==score?1:0;
          best.threshold=t;best.feature=f;best.score=score;
          best.code="local signal = "+f+"\nlocal output = "+(1-high)+"\nif signal >= "+Forge.num(t)+" then\n  output = "+high+"\nend\nreturn output";
       }
    }
    if(best.code==null)throw new Protocol.Problem("Недостаточно разных показаний.");
    return best;
 }
 static String binary(Forge.Set train)throws Exception{
    int ones=0;
    for(double value:train.answers){if(value==1)ones++;else if(value!=0)return null;}
    if(ones<2||ones>train.answers.length-2)return null;
    Fit f=fit(train,FEATURES.length,System.nanoTime());
    return f.score==train.answers.length?f.code:null;
 }
 static boolean missing(Agent a,int i){
    if(Research.find(a,-4-i)!=null)return false;
    for(int n=0;n<a.skills.length();n++)
       if(VirtualSignals.titles[i].equalsIgnoreCase(a.skills.optJSONObject(n).optString("title")))return false;
    return true;
 }
 static boolean pending(Agent a){
    if(!a.rig.connected||a.skills.length()>=40)return false;
    for(int i=0;i<3;i++)if(missing(a,i))return true;
    return false;
 }
 static Forge.Set join(Forge.Set one,Forge.Set two){
    double[] xyz=Arrays.copyOf(one.xyz,one.xyz.length+two.xyz.length);
    double[] y=Arrays.copyOf(one.answers,one.answers.length+two.answers.length);
    System.arraycopy(two.xyz,0,xyz,one.xyz.length,two.xyz.length);
    System.arraycopy(two.answers,0,y,one.answers.length,two.answers.length);
    return new Forge.Set(one.title,xyz,y);
 }
 static double[] evaluate(Lab.Runner vm,String code,Forge.Set data,long start)throws Exception{
    guard(start);
    double[] result=vm.run(code,data.xyz.clone());
    guard(start);
    if(result==null||result.length!=data.answers.length)throw new Protocol.Problem("Неверная длина результата");
    for(double x:result)Formula.finite(x);
    return result;
 }
 static void step(Agent a,Lab.Runner vm)throws Exception{
    if(!a.auto||a.rig.paused||!pending(a))return;
    long start=System.nanoTime();VirtualSignals chosen=null;
    StringBuilder priorities=new StringBuilder();int largest=-1,mask=0;
    for(int i=0;i<3;i++)if(missing(a,i)){
       mask|=1<<i;
       VirtualSignals signal=new VirtualSignals(a.experimentSeed,i);
       Forge.Set scan=signal.sample(0);
       int errors=scan.answers.length-scan.matches(evaluate(vm,"return 0",scan,start));
       priorities.append(scan.title).append(" · ").append(errors).append("/24\n");
       if(errors>largest){largest=errors;chosen=signal;}
    }
    if(chosen==null)return;
    VirtualSignals v=chosen;
    Forge.Set scan=v.sample(0),train=join(scan,v.sample(1)),check=v.sample(2);
    Fit draft=fit(scan,6,start);
    try{
       JSONObject report=verify(train,check,draft.code,vm,start);
       Forge.Result r=new Forge.Result();r.title=train.title;r.src=report.getString("code");
       r.passed=check.answers.length;r.train=train.answers.length;r.initial=report.getInt("initial");
       r.tried=draft.tried+report.getInt("tried");r.via="Авторазработка · симуляция";
       r.rows=train.rows();r.created=System.currentTimeMillis();
       String reason="Ошибки при прогнозе «всегда 0»\n"+priorities+"Выбран поток с наибольшим числом ошибок.";
       report.put("available",mask).put("reason",reason).put("initiator","NEXUS").put("draft",draft.code).put("tests",check.rows());
       guard(start);
       if(a.rig.paused||!a.auto||!a.rig.connected)return;
       a.install(r,-4-v.channel);
       Research.find(a,-4-v.channel).put("experiment",report);
       a.log(train.title+" · "+r.initial+"/56 → 56/56 · проверка 96/96");
    }catch(InterruptedException e){throw e;}
    catch(Exception e){
       a.auto=false;
       a.log(train.title+" · опыт остановлен. "+(e instanceof Protocol.Problem?e.getMessage():"Исполнитель не дал проверенный результат.")+" Программа не добавлена.");
    }
 }
 static void validate(Agent a,JSONObject s,int channel,Lab.Runner vm)throws Exception{
    long start=System.nanoTime();
    VirtualSignals v=new VirtualSignals(a.experimentSeed,channel);
    Forge.Set scan=v.sample(0),train=join(scan,v.sample(1)),check=v.sample(2);
    Fit draft=fit(scan,6,start);
    JSONObject exp=s.getJSONObject("experiment");
    if(!train.title.equals(s.getString("title"))||!train.rows().equals(s.getString("rows"))||
       !check.rows().equals(exp.getString("tests"))||!draft.code.equals(exp.getString("draft"))||
       !"NEXUS".equals(exp.getString("initiator"))||s.getInt("train")!=56||s.getInt("passed")!=96||
       exp.getString("reason").length()>360)throw new IllegalArgumentException();
    int mask=exp.getInt("available"),winner=-1,max=-1;
    if(mask<1||mask>7)throw new IllegalArgumentException();
    StringBuilder priorities=new StringBuilder();
    for(int i=0;i<3;i++)if((mask&(1<<i))!=0){
        Forge.Set sample=new VirtualSignals(a.experimentSeed,i).sample(0);
        int mistakes=sample.answers.length-sample.matches(new double[24]);
        priorities.append(sample.title).append(" · ").append(mistakes).append("/24\n");
        if(mistakes>max){winner=i;max=mistakes;}
    }
    String reason="Ошибки при прогнозе «всегда 0»\n"+priorities+"Выбран поток с наибольшим числом ошибок.";
    if(winner!=channel||!reason.equals(exp.getString("reason")))throw new IllegalArgumentException();
    JSONObject replay=verify(train,check,draft.code,vm,start);
    for(String key:new String[]{"code","initial","tried","example","suite","draftHash","outcome"})
        if(!replay.get(key).equals(exp.get(key)))throw new IllegalArgumentException();
    if(!replay.getString("code").equals(s.getString("src"))||s.getInt("initial")!=replay.getInt("initial"))
        throw new IllegalArgumentException();
 }
 static JSONObject verify(Forge.Set train,Forge.Set check,String draft,Lab.Runner vm,long start)throws Exception{
    Archive hasher=new Archive();String original=hasher.digest(train.rows()+"\n"+check.rows());
    double[] before=evaluate(vm,draft,train,start);
    int initial=train.matches(before);String code=draft,example="Ошибок на учебных данных нет.";int tried=0;
    if(initial!=train.answers.length){
       double[] repeat=evaluate(vm,draft,train,start);
       if(!Arrays.equals(before,repeat))throw new Protocol.Problem("Сбой не воспроизводится.");
       for(int j=0;j<before.length;j++)if(before[j]!=train.answers[j]){
          example=Forge.num(train.xyz[j*3])+" "+Forge.num(train.xyz[j*3+1])+" "+Forge.num(train.xyz[j*3+2])+
              " → "+Forge.num(before[j])+" вместо "+Forge.num(train.answers[j]);break;
       }
       Fit fixed=fit(train,FEATURES.length,start);tried=fixed.tried;code=fixed.code;
    }
    if(train.matches(evaluate(vm,code,train,start))!=train.answers.length)throw new Protocol.Problem("Повторная проверка не пройдена.");
    double[] output=evaluate(vm,code,check,start);
    if(check.matches(output)!=check.answers.length)throw new Protocol.Problem("Независимая выборка отклонена.");
    if(!original.equals(hasher.digest(train.rows()+"\n"+check.rows())))throw new Protocol.Problem("Изменены проверки.");
    return new JSONObject().put("code",code).put("initial",initial).put("tried",tried).put("example",example)
       .put("suite",original).put("draftHash",hasher.digest(draft)).put("outcome",check.rows().split("\n")[0]+" · получено "+Forge.num(output[0]));
 }
}
