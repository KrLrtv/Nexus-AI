package app.nexus.mobile;

import android.bluetooth.*;
import android.content.Context;
import android.os.SystemClock;
import java.util.concurrent.*;
import static app.nexus.mobile.Protocol.*;

/** API 28+. Consumer Control report 1. No keyboard, pointer or text input. */
final class TvRemote implements AutoCloseable {
    private static final byte[] DESCRIPTOR={
        5,12,9,1,(byte)0xa1,1,(byte)0x85,1,0x15,0,0x26,(byte)255,3,0x19,0,0x2a,(byte)255,3,
        0x75,16,(byte)0x95,1,(byte)0x81,0,(byte)0xc0};
    private final BluetoothAdapter adapter;
    private volatile BluetoothHidDevice hid;
    private volatile boolean registered,closed;
    private final CountDownLatch profile=new CountDownLatch(1),registration=new CountDownLatch(1);
    TvRemote(BluetoothAdapter a){adapter=a;}
    boolean ready(){return registered&&!closed&&hid!=null;}
    void open(Context c)throws Exception{
        BluetoothProfile.ServiceListener listener=new BluetoothProfile.ServiceListener(){
            public void onServiceConnected(int type,BluetoothProfile proxy){
                synchronized(TvRemote.this){
                    if(closed){adapter.closeProfileProxy(type,proxy);return;}
                    hid=(BluetoothHidDevice)proxy;
                }
                profile.countDown();
            }
            public void onServiceDisconnected(int type){registered=false;profile.countDown();registration.countDown();}
        };
        if(!adapter.getProfileProxy(c,listener,BluetoothProfile.HID_DEVICE)||!profile.await(5,TimeUnit.SECONDS)||hid==null)
            throw new Problem("Телефон не предоставил профиль Bluetooth HID Device. Для BLE он не нужен.");
        BluetoothHidDeviceAppSdpSettings sdp=new BluetoothHidDeviceAppSdpSettings("NEXUS","Media remote",
            "NEXUS",BluetoothHidDevice.SUBCLASS2_REMOTE_CONTROL,DESCRIPTOR);
        BluetoothHidDevice.Callback callback=new BluetoothHidDevice.Callback(){
            @Override public void onAppStatusChanged(BluetoothDevice host,boolean ok){registered=ok;registration.countDown();}
            @Override public void onGetReport(BluetoothDevice d,byte type,byte id,int size){
                if(ready()&&id==1&&type==BluetoothHidDevice.REPORT_TYPE_INPUT)
                    try{hid.replyReport(d,type,id,new byte[2]);}catch(Exception ignored){}
            }
        };
        if(!hid.registerApp(sdp,null,null,Runnable::run,callback)||!registration.await(6,TimeUnit.SECONDS)||!ready())
            throw new Problem("NEXUS не смог включить пульт. Оставь приложение открытым и закрой другие Bluetooth-пульты.");
    }
    void send(BluetoothDevice d,String button)throws Exception{
        byte[] report=Remotes.press(button);
        if(!ready()||d.getBondState()!=BluetoothDevice.BOND_BONDED)throw new Problem("Повтори сопряжение в режиме пульта.");
        if(hid.getConnectionState(d)!=BluetoothProfile.STATE_CONNECTED){
            if(hid.getConnectionState(d)!=BluetoothProfile.STATE_CONNECTING&&!hid.connect(d))
                throw new Problem("Устройство не приняло подключение пульта.");
            long deadline=SystemClock.elapsedRealtime()+12000;
            while(ready()&&SystemClock.elapsedRealtime()<deadline&&hid.getConnectionState(d)!=BluetoothProfile.STATE_CONNECTED)
                Thread.sleep(100);
        }
        if(!ready()||hid.getConnectionState(d)!=BluetoothProfile.STATE_CONNECTED)
            throw new Problem("Нет связи с HID-приёмником. Открой «Подключить ТВ» и добавь телефон с телевизора.");
        if(!hid.sendReport(d,1,report))throw new Problem("Android не принял нажатие.");
        try{Thread.sleep(85);}finally{
            if(!hid.sendReport(d,1,new byte[2])){
                hid.disconnect(d);throw new Problem("Не удалось отпустить кнопку. Соединение закрыто.");
            }
        }
    }
    @Override public synchronized void close(){
        if(closed)return;
        closed=true;
        if(hid!=null){
            try{hid.unregisterApp();}catch(Exception ignored){}
            try{adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE,hid);}catch(Exception ignored){}
        }
    }
}
