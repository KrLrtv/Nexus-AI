package app.nexus.lab;
import java.util.*;
import org.json.*;

final class Rig {
    boolean power=true,connected=true,lamp=false,known=true,ble=true,paused=false;
    int brightness=60,release=1,slot=0,commands=0,rollbacks=0;
    String display="Стик готов",last="";
    String results="";
    long lastCmd=-1;
    Rig(){}
    Rig(String s)throws Exception{
        if(s.isEmpty())return;
        JSONObject o=new JSONObject(s);
        power=o.getBoolean("tv");connected=o.getBoolean("wifi");lamp=o.getBoolean("lamp");known=o.getBoolean("known");
        ble=o.getBoolean("ble");paused=o.getBoolean("paused");brightness=o.getInt("brightness");
        release=o.getInt("release");slot=o.getInt("slot");commands=o.getInt("commands");rollbacks=o.getInt("rollbacks");
        display=o.getString("display");last=o.getString("last");lastCmd=o.getLong("id");results=o.optString("results");
    }
    String save()throws Exception{
        return new JSONObject().put("tv",power).put("wifi",connected).put("lamp",lamp).put("known",known).put("ble",ble)
            .put("paused",paused).put("brightness",brightness).put("release",release).put("slot",slot)
            .put("commands",commands).put("rollbacks",rollbacks).put("display",display).put("last",last)
            .put("id",lastCmd).put("results",results).toString();
    }
    String tv(boolean desired,long id,boolean lost){
        if(paused)return "Остановлено владельцем";
        if(!connected)return "Стик отключён. Повтор не запланирован.";
        if(lastCmd==id)return last;
        if(!known)return "Состояние ТВ неизвестно. Переключение заблокировано.";
        lastCmd=id;
        if(power==desired)return last=power?"Телевизор уже включён":"Телевизор уже выключен";
        commands++;power=desired;
        if(lost){known=false;return last="ИК отправлен. Подтверждение потеряно.";}
        return last=power?"Телевизор включён":"Телевизор выключен";
    }
    String light(int percent){
        if(paused||!connected||!ble)return "Нет доступа к лампе";
        if(percent<0||percent>100)return "Яркость от 0 до 100%";
        lamp=percent>0;if(lamp)brightness=percent;return lamp?"Лампа · "+brightness+"%":"Лампа выключена";
    }
    String ota(int fault){
        if(paused||!connected)return "Нет связи";
        if(fault==1)return "Подпись отклонена до записи";
        int target=1-slot,old=slot;
        if(fault==2)return "Связь потеряна до активации";
        slot=target;
        if(fault==3){slot=old;rollbacks++;return "Самодиагностика не пройдена. Возврат на "+(old==0?"A":"B");}
        release++;return "Пробный запуск успешен · слот "+(slot==0?"A":"B");
    }
    static String selftest(){
        Rig r=new Rig();StringBuilder s=new StringBuilder();
        r.tv(false,1,true);r.tv(false,1,false);r.tv(true,2,false);
        test(r.commands==1&&!r.known,s,"Потеря ответа ИК без повтора");
        r.known=true;r.tv(false,3,false);test(r.commands==1,s,"ТВ уже выключен");
        r.ble=false;r.light(88);test(!r.lamp,s,"Запрет BLE без сопряжения");
        r.ble=true;r.light(77);test(r.lamp&&r.brightness==77,s,"Яркость лампы");
        r.connected=false;r.tv(true,4,false);test(!r.power,s,"Отключение Wi-Fi");
        r.connected=true;r.ota(1);test(r.release==1&&r.slot==0,s,"Отказ при неверной подписи");
        r.ota(2);test(r.slot==0&&r.release==1,s,"Обрыв до активации");
        r.ota(3);test(r.slot==0&&r.rollbacks==1,s,"Возврат после сбоя загрузки");
        r.ota(0);test(r.slot==1&&r.release==2,s,"Переход A → B");
        r.paused=true;r.light(0);r.ota(0);test(r.lamp&&r.release==2,s,"Аварийная остановка");
        return s.toString().trim();
    }
    static void test(boolean b,StringBuilder s,String msg){if(!b)throw new IllegalStateException(msg);s.append("✓  ").append(msg).append("\n");}
}
