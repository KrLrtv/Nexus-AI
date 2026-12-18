package app.nexus.mobile;

import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import static java.nio.charset.StandardCharsets.UTF_8;
import static app.nexus.mobile.Protocol.Problem;

final class UsbSetup {
    static void validate(String ssid,String pass)throws Problem{
        int n=ssid.getBytes(UTF_8).length,m=pass.getBytes(UTF_8).length;
        if(n<1||n>32||ssid.indexOf(0)>=0)throw new Problem("Имя точки доступа должно занимать от 1 до 32 байт.");
        if(m<8||m>63||pass.indexOf(0)>=0)throw new Problem("Пароль должен занимать от 8 до 63 байт.");
    }
    static void send(EspRom.Serial port,String ssid,String pass,String radio)throws Exception{
        if(radio==null||!radio.matches("[a-f0-9]{32}"))throw new Problem("Нет ключа Bluetooth.");
        validate(ssid,pass);
        byte[] buf=new byte[512];ByteArrayOutputStream line=new ByteArrayOutputStream();
        boolean sent=false;long end=System.nanoTime()+22000000000L,ask=0;
        while(System.nanoTime()<end){
            if(!sent&&System.nanoTime()>=ask){
                port.sendBytes("\nN2?\n".getBytes(UTF_8));ask=System.nanoTime()+1000000000L;
            }
            int n=port.receive(buf,200);
            if(n<=0)port.pause(10);
            for(int i=0;i<n;i++){
                if(buf[i]=='\r')continue;
                if(buf[i]!='\n'){if(line.size()<256)line.write(buf[i]);continue;}
                String r=new String(line.toByteArray(),UTF_8);line.reset();
                if(!sent&&r.equals("N2 READY PLUS2 3.1.0")){
                    String data=new JSONObject().put("ssid",ssid).put("pass",pass).put("ble",radio).toString();
                    port.sendBytes(("N2SET "+data+"\n").getBytes(UTF_8));sent=true;
                    end=System.nanoTime()+6000000000L;
                    break;
                }
                if(sent&&r.equals("N2 SAVED"))return;
                if(sent&&r.equals("N2 ERROR"))throw new Problem("Стик не сохранил параметры точки доступа.");
            }
        }
        throw new Problem(sent?"Стик не подтвердил сохранение. Проверь экран.":"Стик не ответил как NEXUS 3.1.0. Настройки не отправлены.");
    }
}
