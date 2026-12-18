package app.nexus.lab;

import org.json.*;
import java.util.Locale;
import static app.nexus.lab.Protocol.Problem;

final class Instruments {
 interface Port {
    long id();
    int version();
    Frame sample(int sequence,double[] pose)throws Exception;
 }
 static final class Frame {
    final long id,ms;final double[] raw;
    Frame(long serial,long stamp,double[] values){id=serial;ms=stamp;raw=values;}
 }
 static final class Session {
    final Port port;final long serial,start=System.nanoTime();
    int seq;
    Session(Port p)throws Problem{
       port=p;serial=p.id();
       if(p.version()!=1)throw new Problem("Неизвестный формат показаний.");
    }
    double[] read(double[] pose)throws Exception{
       Investigator.guard(start);
       Frame f=port.sample(++seq,pose.clone());
       if(f==null||f.raw==null||f.raw.length!=3||f.id!=serial||port.id()!=serial||port.version()!=1||f.ms!=20L*seq)
           throw new Problem("Нет свежей выборки с исходного датчика.");
       for(double v:f.raw)if(!Double.isFinite(v)||Math.abs(v)>=32767||v!=Math.rint(v))throw new Problem("Недопустимый отсчёт.");
       return f.raw.clone();
    }
 }
 static final class Model {
    final int[] axis=new int[3],bias=new int[3],gain=new int[3];
    JSONArray parameters(){
       JSONArray p=new JSONArray();
       for(int i=0;i<3;i++)p.put(axis[i]).put(bias[i]).put(gain[i]);
       return p;
    }
    static Model restore(JSONArray p)throws Exception{
       Model m=new Model();int used=0;
       if(p.length()!=9)throw new Problem("Неверная калибровка.");
       for(int i=0;i<3;i++){
          int axis=m.axis[i]=p.getInt(3*i);
          int bias=m.bias[i]=p.getInt(3*i+1);
          int gain=m.gain[i]=p.getInt(3*i+2);
          if(axis<0||axis>2||(used&(1<<axis))!=0||bias< -32766||bias>32766||
              Math.abs((long)gain)<1000||Math.abs((long)gain)>16000)throw new Problem("Повреждён профиль.");
          used|=1<<axis;
       }
       return m;
    }
    String source(){
       StringBuilder s=new StringBuilder();
       for(int i=0;i<3;i++)s.append("local ").append("abc".charAt(i)).append(" = (")
         .append("xyz".charAt(axis[i])).append(" - (").append(bias[i]).append(")) / (").append(gain[i]).append(")\n");
       return s+"return math.atan(a,math.sqrt(b*b+c*c))*57.29578";
    }
    String summary(){
       StringBuilder text=new StringBuilder();
       for(int i=0;i<3;i++)text.append("XYZ".charAt(i)).append(" ← канал ").append(axis[i]+1)
          .append(" · ноль ").append(bias[i]).append(" · отсчётов/g ").append(gain[i]).append("\n");
       return text.toString();
    }
    void check(double[] raw)throws Problem{
       double mag=0;
       for(int i=0;i<3;i++){
          double g=(raw[axis[i]]-bias[i])/gain[i];mag+=g*g;
       }
       if(!Double.isFinite(mag)||mag<.95*.95||mag>1.05*1.05)throw new Problem("Ускорение вне допуска для статического измерения.");
    }
 }
 static Model measure(Session s)throws Exception{
    double[][] mean=new double[6][3];
    for(int face=0;face<6;face++){
       double[] pose=new double[3];pose[face/2]=face%2==0?1:-1;
       double[] first=null;
       for(int n=0;n<8;n++){
          double[] raw=s.read(pose);
          if(n==0)first=raw;
          for(int i=0;i<3;i++){
             if(Math.abs(raw[i]-first[i])>4)throw new Problem("Датчик нестабилен.");
             mean[face][i]+=raw[i]/8;
          }
       }
    }
    Model m=new Model();int used=0;
    for(int i=0;i<3;i++){
       int best=-1;
       for(int j=0;j<3;j++){
          double diff=(mean[i*2][j]-mean[i*2+1][j])/2;
          if(Math.abs(diff)<=3)continue;
          if(best!=-1||(used&(1<<j))!=0||Math.abs(diff)<1000||Math.abs(diff)>16000)
             throw new Problem("Не удалось однозначно определить оси.");
          best=j;m.gain[i]=(int)Math.round(diff);
          m.bias[i]=(int)Math.round((mean[i*2][j]+mean[i*2+1][j])/2);
       }
       if(best<0)throw new Problem("Ось не отвечает.");
       for(int face=0;face<6;face++)if(face/2!=i&&Math.abs(mean[face][best]-m.bias[i])>3)throw new Problem("Смещение нестабильно.");
       m.axis[i]=best;used|=1<<best;
    }
    return m;
 }
 static double[] pose(double angle,double turn){
    double t=Math.toRadians(angle),c=Math.cos(t);
    return new double[]{Math.sin(t),c*Math.sin(turn),c*Math.cos(turn)};
 }
 static JSONObject learn(Port port,Lab.Runner vm)throws Exception{
    Session s=new Session(port);Model m=measure(s);String code=m.source();
    double worst=0;
    for(int base=-90;base<=90;base+=96){
       int n=Math.min(96,91-base);double[] data=new double[n*3];
       for(int i=0;i<n;i++){
          double[] raw=s.read(pose(base+i,(base+i)*.37+.63));m.check(raw);
          System.arraycopy(raw,0,data,3*i,3);
       }
       double[] answer=vm.run(code,data);
       if(answer==null||answer.length!=n)throw new Problem("Неполная проверка углов.");
       for(int i=0;i<n;i++){
          double error=Math.abs(answer[i]-(base+i));
          if(!Double.isFinite(error)||error>.1)throw new Problem("Ошибка контрольного угла выше 0,1°.");
          worst=Math.max(worst,error);
       }
    }
    Investigator.guard(s.start);
    if(port.id()!=s.serial)throw new Problem("Датчик изменился.");
    return new JSONObject().put("id",Long.toString(s.serial)).put("code",code)
      .put("params",m.parameters()).put("hash",new Archive().digest(code)).put("calibration",m.summary()).put("error",worst);
 }
 static boolean pending(Agent a){return a.rig.connected&&a.profile==null&&!a.probeFailed;}
 static void discover(Agent a,Port port,Lab.Runner vm)throws Exception{
    if(a.rig.paused||!a.rig.connected)return;
    try{
       JSONObject candidate=learn(port,vm);
       if(a.rig.paused||!a.rig.connected||port.id()!=a.boardId||Thread.currentThread().isInterrupted())return;
       a.profile=candidate;a.probeFailed=false;
       a.log("Виртуальный акселерометр · определены оси, смещения и масштаб · 181/181");
    }catch(InterruptedException e){throw e;}
    catch(Exception e){a.probeFailed=true;a.log("Калибровка отклонена · "+(e instanceof Problem?e.getMessage():"сбой проверки"));}
 }
 static void validate(Agent a,Lab.Runner vm)throws Exception{
    if(a.profile==null)return;
    JSONObject replay=learn(new SensorBench(a.boardId),vm);
    for(String k:new String[]{"id","code","hash","calibration"})
       if(!replay.getString(k).equals(a.profile.getString(k)))throw new Problem("Копия профиля не соответствует стенду.");
    if(!Model.restore(a.profile.getJSONArray("params")).source().equals(replay.getString("code")))throw new Problem("Профиль изменён.");
    a.profile=replay;
 }
 static String read(Agent a,Port port,double[] pose,Lab.Runner vm)throws Exception{
    if(a.rig.paused||!a.rig.connected||a.profile==null||a.probeFailed)throw new Problem("Нужны связь и проверенный профиль.");
    JSONObject profile=a.profile;
    if(port.id()!=a.boardId||!Long.toString(port.id()).equals(profile.getString("id")))throw new Problem("Другой датчик. Нужна калибровка.");
    Model m=Model.restore(profile.getJSONArray("params"));
    String code=m.source();
    if(!code.equals(profile.getString("code"))||!new Archive().digest(code).equals(profile.getString("hash")))throw new Problem("Ошибка целостности профиля.");
    Session session=new Session(port);
    double[] raw=new double[24],first=null;
    for(int n=0;n<8;n++){
       double[] row=session.read(pose);m.check(row);
       if(n==0)first=row;
       for(int j=0;j<3;j++)if(Math.abs(row[j]-first[j])>5)throw new Problem("Дождись покоя датчика.");
       System.arraycopy(row,0,raw,n*3,3);
    }
    double[] angles=vm.run(code,raw);double sum=0;
    if(angles==null||angles.length!=8)throw new Problem("Неполный ответ.");
    for(double x:angles){if(!Double.isFinite(x)||Math.abs(x)>90.1)throw new Problem("Ошибка угла.");sum+=x;}
    if(port.id()!=a.boardId||a.rig.paused||!a.rig.connected)throw new Problem("Измерение отменено.");
    return String.format(Locale.ROOT,"Симуляция · наклон %.2f°",sum/8);
 }
 static String command(Agent a,String q,Lab.Runner vm)throws Exception{
    if(!q.startsWith("стенд наклон "))return null;
    double angle;
    try{angle=Double.parseDouble(q.substring("стенд наклон ".length()).trim().replace(',','.'));}
    catch(NumberFormatException e){return "Укажи угол от −90 до 90°.";}
    if(!Double.isFinite(angle)||Math.abs(angle)>90)return "Укажи угол от −90 до 90°.";
    try{return read(a,new SensorBench(a.boardId),pose(angle,.72),vm);}
    catch(Problem e){return e.getMessage();}
 }
}
