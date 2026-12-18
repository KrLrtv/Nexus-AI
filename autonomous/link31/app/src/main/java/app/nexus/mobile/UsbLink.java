package app.nexus.mobile;

import android.hardware.usb.*;
import android.os.SystemClock;
import org.json.*;
import java.io.*;
import java.util.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import static app.nexus.mobile.Protocol.*;

final class UsbLink implements EspRom.Serial {
    static Restore.Mode run(UsbManager usb,UsbDevice d,Restore.Assets assets,Restore.Progress log,
                            Restore.Mode confirmed,String ssid,String pass,String radio,int[] checkedSpeed)throws Exception{
        if(ssid==null&&confirmed==null){
            checkedSpeed[0]=UsbProbe.NORMAL;
            try{
                return UsbProbe.check(speed->{
                    checkedSpeed[0]=speed;
                    if(speed==UsbProbe.SLOW)log.show("Нет ответа. Повтор проверки на 57 600 бод без записи…");
                    return session(usb,d,assets,log,null,null,null,null,speed);
                });
            }catch(UsbProbe.Timeout e){throw UsbProbe.report(e,false,checkedSpeed[0]);}
        }
        // Never retry installation, backup, pairing or settings changes.
        int speed=ssid!=null||checkedSpeed[0]!=UsbProbe.SLOW?UsbProbe.NORMAL:UsbProbe.SLOW;
        return session(usb,d,assets,log,confirmed,ssid,pass,radio,speed);
    }
    private static Restore.Mode session(UsbManager usb,UsbDevice d,Restore.Assets assets,Restore.Progress log,
                            Restore.Mode confirmed,String ssid,String pass,String radio,int speed)throws Exception{
        if(!find(usb).equals(d)||!usb.hasPermission(d))throw new Problem("Стик отключён. Повтори проверку USB.");
        UsbDeviceConnection conn=usb.openDevice(d);
        if(conn==null)throw new Problem("Не удалось открыть стик. Проверь разрешение USB.");
        try{
            UsbLink link=new UsbLink(conn);link.open(d,speed);
            if(ssid!=null){
                log.show("Жду ответа NEXUS 3.1.0…");
                UsbSetup.send(link,ssid,pass,radio);
                return Restore.Mode.INSTALLED;
            }
            log.show("Подключаюсь к ESP32…");
            EspRom rom=new EspRom(link);
            Restore plan=new Restore(rom,assets,log);
            try{
                rom.start();
                if(confirmed==null)return plan.check();
                plan.install(confirmed);
                return Restore.Mode.INSTALLED;
            }catch(Exception e){
                if(e instanceof UsbProbe.Timeout){
                    if(confirmed==null&&!plan.started)throw (UsbProbe.Timeout)e;
                    throw UsbProbe.report(e,plan.started,speed);
                }
                if(!plan.started&&e instanceof Problem)throw e;
                throw UsbProbe.report(e,plan.started,speed);
            }finally{
                try{rom.reset();}catch(Exception ignored){log.show("Перезапусти стик вручную.");}
            }
        }finally{conn.close();}
    }
    static byte[] copy(UsbManager usb,UsbDevice d,Restore.Assets files,Restore.Progress log,byte[][] identity)throws Exception{
        if(!find(usb).equals(d)||!usb.hasPermission(d))throw new Problem("Стик отключён.");
        UsbDeviceConnection conn=usb.openDevice(d);
        if(conn==null)throw new Problem("Не удалось открыть стик.");
        try{
            UsbLink link=new UsbLink(conn);link.open(d,UsbProbe.NORMAL);
            EspRom rom=new EspRom(link);
            try{
                log.show("Проверяю ESP32 и режим защиты…");rom.start();
                identity[0]=rom.identity();
                return rom.backup(files.read("read.bin"),log);
            }catch(UsbProbe.Timeout e){throw UsbProbe.report(e,false,UsbProbe.NORMAL);
            }finally{try{rom.reset();}catch(Exception ignored){log.show("Перезапусти стик вручную.");}}
        }finally{conn.close();}
    }
    static UsbDevice find(UsbManager manager)throws Problem{
        if(manager==null)throw new Problem("На телефоне нет USB Host.");
        UsbDevice found=null;
        for(UsbDevice d:manager.getDeviceList().values()){
            if(d.getVendorId()!=0x1a86||d.getProductId()!=0x55d4)continue;
            if(found!=null)throw new Problem("Оставь подключённым только один M5Stick.");
            found=d;
        }
        if(found==null)throw new Problem("CH9102 не найден. Проверь OTG и кабель передачи данных.");
        return found;
    }
    private final UsbDeviceConnection conn;
    private UsbEndpoint in,out;
    private UsbInterface data,control;
    private final byte[] buffer=new byte[512];

    private UsbLink(UsbDeviceConnection c){conn=c;}
    private void open(UsbDevice d,int speed)throws Problem{
        for(int i=0;i<d.getInterfaceCount();i++){
            UsbInterface face=d.getInterface(i);
            if(face.getInterfaceClass()==UsbConstants.USB_CLASS_COMM)control=face;
            UsbEndpoint a=null,b=null;
            for(int j=0;j<face.getEndpointCount();j++){
                UsbEndpoint e=face.getEndpoint(j);
                if(e.getType()!=UsbConstants.USB_ENDPOINT_XFER_BULK)continue;
                if(e.getDirection()==UsbConstants.USB_DIR_IN)a=e;else b=e;
            }
            if(a!=null&&b!=null){data=face;in=a;out=b;}
        }
        if(data==null||!conn.claimInterface(data,true))throw new Problem("Не удалось открыть USB. Закрой другие программы, работающие со стиком.");
        if(control!=null && control!=data && !conn.claimInterface(control,true))throw new Problem("Интерфейс управления USB занят.");
        int n=control==null?0:control.getId();
        // CH9102, ROM autobaud, 8N1. Only the dedicated installer can reset the board.
        byte[] coding={(byte)speed,(byte)(speed>>8),(byte)(speed>>16),0,0,0,8};
        if(conn.controlTransfer(0x21,0x20,0,n,coding,7,1500)!=7||
           conn.controlTransfer(0x21,0x22,0,n,null,0,1500)<0)
            throw new Problem("Не удалось настроить CH9102. Попробуй переподключить кабель.");
    }
    public void pins(int bits)throws Exception{
        if(conn.controlTransfer(0x21,0x22,bits,control==null?0:control.getId(),null,0,1500)<0)
            throw new Problem("CH9102 не принял переключение режима. Проверь OTG.");
    }
    public int receive(byte[] dst,int timeout){return conn.bulkTransfer(in,dst,Math.min(dst.length,in.getMaxPacketSize()),timeout);}
    public void pause(int ms){SystemClock.sleep(ms);}
    public void sendBytes(byte[] bytes)throws Problem{
        for(int pos=0;pos<bytes.length;){
            int wrote=conn.bulkTransfer(out,bytes,pos,bytes.length-pos,1200);
            if(wrote<=0)throw new Problem("Стик не принял команду по USB.");
            pos+=wrote;
        }
    }
}
