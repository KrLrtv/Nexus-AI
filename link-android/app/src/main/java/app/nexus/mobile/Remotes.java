package app.nexus.mobile;

import java.util.*;

import static app.nexus.mobile.Protocol.*;


/** Fixed consumer keys. No generated commands. */
final class Remotes {
    static final Map<String,Integer> keys=new LinkedHashMap<>();
    static final Map<String,String> labels=new LinkedHashMap<>();
    private static void key(String k,int code,String title){keys.put(k,code);labels.put(k,title);}
    static {
        key("power",0x30,"Питание · вкл./выкл.");key("mute",0xe2,"Звук · вкл./выкл.");
        key("louder",0xe9,"Громче");key("quieter",0xea,"Тише");key("play",0xcd,"Пуск / пауза");
        key("next",0xb5,"Следующий трек");key("previous",0xb6,"Предыдущий трек");
        key("channelUp",0x9c,"Канал +");key("channelDown",0x9d,"Канал −");
        key("menu",0x40,"Меню");key("up",0x42,"Вверх");key("down",0x43,"Вниз");
        key("left",0x44,"Влево");key("right",0x45,"Вправо");key("ok",0x41,"Выбрать");
        key("back",0x46,"Назад");
        key("sleep",0x32,"Спящий режим");key("pauseOnly",0xb1,"Пауза");key("playOnly",0xb0,"Воспроизведение");
    }
    static String hex(byte[] b){
        StringBuilder s=new StringBuilder();
        for(byte v:b)s.append(String.format(Locale.ROOT,"%02X",v&255));return s.toString();
    }
    static byte[] bytes(String s)throws Problem{
        s=s.replace(" ","");
        if(!s.matches("(?i)([a-f0-9]{2}){1,20}"))throw new Problem("Укажи от 1 до 20 байт HEX парами цифр.");
        byte[] b=new byte[s.length()/2];
        for(int i=0;i<b.length;i++)b[i]=(byte)Integer.parseInt(s.substring(i*2,i*2+2),16);return b;
    }
    static byte[] press(String key)throws Problem{
        Integer c=keys.get(key);if(c==null)throw new Problem("Кнопка не поддерживается.");
        return new byte[]{(byte)(c&255),(byte)(c>>8)};
    }
    static String local(String phrase){
        String s=phrase.trim().toLowerCase(Locale.ROOT).replaceAll("[.!?]+$","").replace('ё','е').replaceFirst("^(по (блютуз|bluetooth) |пульт )","").replaceFirst(" по (блютуз|bluetooth)$","");
        if(s.matches("(выключи|отключи) (телек|телевизор|тв)"))return "power";
        if(s.matches("включи (телек|телевизор|тв)"))return "power";
        if(s.matches("(сделай )?(по)?громче( на (телевизоре|тв))?"))return "louder";
        if(s.matches("(сделай )?(по)?тише( на (телевизоре|тв))?"))return "quieter";
        if(s.matches("(выключи звук|без звука|убери звук)"))return "mute";
        if(s.matches("включи звук|верни звук"))return "mute";
        if(s.matches("пауза|поставь на паузу"))return "pauseOnly";
        if(s.matches("продолжи воспроизведение"))return "playOnly";
        if(s.matches("следующий канал|канал вперед"))return "channelUp";
        if(s.matches("предыдущий канал|канал назад"))return "channelDown";
        return "";
    }
}
