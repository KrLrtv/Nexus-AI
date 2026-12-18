package app.nexus.lab;
import java.security.*;
import java.util.*;
import java.security.spec.*;
import java.nio.charset.StandardCharsets;

final class Bench{
 String pin,peer;long until;int tries;boolean paired,active;long started;int frame;String message;
 String issue(String serial,long now){
    peer=serial;pin=String.format(Locale.ROOT,"%06d",new SecureRandom().nextInt(1000000));
    until=now+120000;tries=0;paired=false;active=false;message=null;return pin;
 }
 boolean pair(String serial,String code,long now){
    if(pin==null||now>=until||tries>=3||now<until-120000)return false;
    tries++;
    if(!peer.equals(serial)||!pin.equals(code))return false;
    paired=true;pin=null;return true;
 }
 boolean begin(long now){
    if(!paired||active)return false;
    active=true;frame=0;message="";started=now;return true;
 }
 boolean chunk(int seq,String text,long now){
    if(!active||seq!=frame||now<started||now-started>120000||text.length()+message.length()>1200){
       active=false;message=null;return false;
    }
    message+=text;frame++;return true;
 }
 String release(long now){
    String out=active&&now>=started&&now-started<=120000?message.trim():"";
    active=false;message=null;return out;
 }
 static boolean verify(int version,String manifest,String signed,int current)throws Exception{
    if(version<=current||version>32||!manifest.equals(manifest(version)))return false;
    PublicKey pk=KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(Fixtures.PUB)));
    Signature s=Signature.getInstance("SHA256withECDSA");s.initVerify(pk);s.update(manifest.getBytes(StandardCharsets.UTF_8));
    return s.verify(Base64.getDecoder().decode(signed));
 }
 static String manifest(int n){return "NEXUS-SIM|PLUS2|1|"+n+"|virtual-image-"+n;}
 static String update(Rig r,int fault)throws Exception{
    int n=r.release+1;if(n<2||n>32)return "Новых тестовых пакетов нет";
    String sig=Fixtures.SIGNED[fault==1?(n-1)%31:n-2];
    if(!verify(n,manifest(n),sig,r.release))return "Подпись отклонена до записи";
    return r.ota(fault);
 }
 static String check(Lab.Runner vm)throws Exception{
    StringBuilder s=new StringBuilder();Bench b=new Bench();String p=b.issue("A",1);
    Rig.test(!b.pair("B",p,2)&&!b.pair("A","-",2)&&!b.pair("A",p,120001),s,"Чужой стик, ошибка кода и срок действия");
    p=b.issue("A",1);Rig.test(b.pair("A",p,2)&&!b.pair("A",p,3),s,"Однократная привязка");
    Rig.test(b.begin(0)&&b.chunk(0,"Ста",1)&&b.chunk(1,"тус",2)&&b.release(3).equals("Статус")&&b.release(4).isEmpty(),s,"Один запрос на отпускание A");
    Rig.test(b.begin(0)&&!b.chunk(1,"текст",2)&&b.release(3).isEmpty()&&b.begin(0)&&b.release(1).isEmpty()&&b.begin(0)&&b.chunk(0,"команда",2)&&b.release(120001).isEmpty(),s,"Обрыв, тишина и превышение 120 секунд");
    Agent a=new Agent();a.range=255;a.inverted=true;
    for(int i=0;i<3;i++)Research.step(a,vm);
    a=new Agent(a.save());
    Rig.test(a.local("Светильник 37%",vm).contains("BLE")&&a.second==37,s,"Разработка и повторный запуск после загрузки");
    Rig.test(a.profile!=null&&a.local("Стенд наклон 45",vm).contains("°")&&a.local("Уровень 1 0 1",vm).contains("45.00")&&a.local("Уровень 0 0 0",vm).contains("Нет"),s,"Наклон 45° и отказ датчика");
    for(String invalid:new String[]{"while true do end","return os.execute(1)","return io.open(x)","return math.sqrt(-1)"}){
       boolean denied=false;try{vm.run(invalid,new double[3]);}catch(Exception e){denied=true;}
       if(!denied)throw new IllegalStateException();
    }
    Rig.test(vm.run("return x",new double[]{3,0,0})[0]==3,s,"Отказ опасных программ и повторный запуск");
    Rig r=new Rig();
    Rig.test(update(r,1).contains("отклонена")&&r.release==1&&!verify(2,manifest(2).replace("PLUS2","OTHER"),Fixtures.SIGNED[0],1)&&!verify(2,manifest(2),Fixtures.SIGNED[0],2),s,"Подмена подписи, платы и повтор версии");
    update(r,3);Rig.test(r.rollbacks==1&&r.release==1&&r.slot==0,s,"Отмена пробной загрузки");
    update(r,0);Rig.test(r.slot==1&&r.release==2,s,"Проверка ECDSA и переход на B");
    return s.toString()+Rig.selftest();
 }
}
