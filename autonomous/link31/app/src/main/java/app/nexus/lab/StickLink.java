package app.nexus.lab;

import android.bluetooth.*;
import android.bluetooth.le.*;
import android.content.Context;
import android.os.*;
import java.util.*;
import java.util.concurrent.*;
import static app.nexus.lab.Protocol.Problem;

/** One foreground operation, no permanent scanning, no retry of an actuator write. */
@SuppressWarnings("deprecation")
final class StickLink extends BluetoothGattCallback implements AutoCloseable {
    private BluetoothGatt link;
    private static final UUID UP=UUID.randomUUID(), SERVICES=UUID.randomUUID(), DONE=UUID.randomUUID();
    private final BlockingQueue<Event> events=new LinkedBlockingQueue<>(8);
    private static final class Event {
        final UUID kind; final byte[] value; final boolean ok;
        Event(UUID k,int status,byte[] b){kind=k;ok=status==0;value=b==null?null:b.clone();}
    }
    private void post(UUID k,int status,byte[] b){events.offer(new Event(k,status,b));}
    public void onConnectionStateChange(BluetoothGatt g,int status,int state){
        if(state==BluetoothProfile.STATE_DISCONNECTED)post(UP,1,null);
        if(state==BluetoothProfile.STATE_CONNECTED)post(UP,status,null);
    }
    public void onServicesDiscovered(BluetoothGatt g,int status){post(SERVICES,status,null);}
    public void onCharacteristicRead(BluetoothGatt g,BluetoothGattCharacteristic c,int status){post(c.getUuid(),status,c.getValue());}
    public void onCharacteristicRead(BluetoothGatt g,BluetoothGattCharacteristic c,byte[] v,int status){post(c.getUuid(),status,v);}
    public void onCharacteristicWrite(BluetoothGatt g,BluetoothGattCharacteristic c,int status){post(DONE,status,null);}
    byte[] waitFor(UUID kind)throws Exception{
        Event event=events.poll(8,TimeUnit.SECONDS);
        if(event==null||!event.ok||!event.kind.equals(kind))throw new Problem("BLE прерван. Статус неизвестен. Проверь стик, повторной передачи не было.");
        return event.value;
    }
    static BluetoothDevice find(Context ctx)throws Exception{
        BluetoothManager m=ctx.getSystemService(BluetoothManager.class);
        BluetoothAdapter adapter=m==null?null:m.getAdapter();
        BluetoothLeScanner scanner=adapter==null?null:adapter.getBluetoothLeScanner();
        if(scanner==null)throw new Problem("Включи Bluetooth.");
        CompletableFuture<BluetoothDevice> found=new CompletableFuture<>();
        ScanCallback callback=new ScanCallback(){
            public void onScanResult(int type,ScanResult r){found.complete(r.getDevice());}
            public void onScanFailed(int code){found.complete(null);}
        };
        scanner.startScan(Collections.singletonList(new ScanFilter.Builder().setServiceUuid(new ParcelUuid(RadioWire.SERVICE)).build()),
            new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(),callback);
        try{
            BluetoothDevice d=found.get(9,TimeUnit.SECONDS);
            if(d!=null)return d;
        }catch(TimeoutException timeout){}finally{scanner.stopScan(callback);}
        throw new Problem("NEXUS не найден. Проверь питание и настройку Wi-Fi и BLE через USB.");
    }
    private BluetoothGattCharacteristic hello,tx,rx;
    void open(Context ctx)throws Exception{
        link=find(ctx).connectGatt(ctx,false,this,BluetoothDevice.TRANSPORT_LE);
        if(link==null)throw new Problem("Не удалось открыть BLE.");
        waitFor(UP);
        if(!link.discoverServices())throw new Problem("Службы недоступны.");
        waitFor(SERVICES);
        BluetoothGattService svc=link.getService(RadioWire.SERVICE);
        if(svc==null||(hello=svc.getCharacteristic(RadioWire.HELLO))==null||
            (tx=svc.getCharacteristic(RadioWire.TX))==null||(rx=svc.getCharacteristic(RadioWire.RX))==null)
            throw new Problem("Нужна прошивка NEXUS 3.1.");
        link.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH);
    }
    byte[] read(BluetoothGattCharacteristic c)throws Exception{
        if(!link.readCharacteristic(c))throw new Problem("Стик не ответил на запрос BLE.");
        return waitFor(c.getUuid());
    }
    byte[] exchange(String key,byte[] op,long until)throws Exception{
        RadioWire wire=new RadioWire(key,read(hello));
        byte[] frame=wire.send(op);
        if(!Bridge.visible||Thread.currentThread().isInterrupted()||SystemClock.elapsedRealtime()>until)throw new Problem("Время запроса истекло.");
        boolean sent;
        if(Build.VERSION.SDK_INT>=33)sent=link.writeCharacteristic(tx,frame,BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)==0;
        else{tx.setWriteType(BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT);sent=tx.setValue(frame)&&link.writeCharacteristic(tx);}
        if(!sent)throw new Problem("Не удалось передать запрос по BLE.");
        waitFor(DONE);
        return wire.receive(read(rx));
    }
    static int[] status(Context ctx)throws Exception{
        String key=new Vault(ctx).read("radio3");
        if(key.isEmpty())throw new Problem("Сначала выполни привязку USB.");
        try(StickLink radio=new StickLink()){
            radio.open(ctx);
            byte[] b=radio.exchange(key,new byte[]{7,0,0,0,0,0,0,0},SystemClock.elapsedRealtime()+5000);
            return new int[]{(b[1]&255)+256*(b[2]&255),b[3]&255,b[4]&255,((b[5]&255)<<16)|((b[6]&255)<<8)|(b[7]&255)};
        }
    }
    static double[] run(Context ctx,byte[] op,int count,long deadline)throws Exception{
        String key=new Vault(ctx).read("radio3");
        if(key.isEmpty())throw new Problem("Сначала сохрани настройки Wi-Fi и Bluetooth через USB в разделе «Стик».");
        if(op[0]!=1&&count!=1)throw new Problem("Только одна ИК-команда.");
        try(StickLink radio=new StickLink()){
            radio.open(ctx);
            int counter=-1;
            if(op[0]!=1){
                byte[] info=radio.exchange(key,new byte[]{7,0,0,0,0,0,0,0},deadline);
                if(info[4]!=1)throw new Problem("Передатчик не готов.");
                counter=info[3]&255;
            }
            double[] data=new double[count*3];int last=-1,attempts=0;
            for(int i=0;i<count;){
                if(++attempts>count*3+12)throw new Problem("Гироскоп не обновляет данные. Проверь стик.");
                byte[] row=radio.exchange(key,op,deadline);
                if(op[0]!=1){
                    byte[] info=radio.exchange(key,new byte[]{7,0,0,0,0,0,0,0},deadline);
                    if((info[3]&255)!=((counter+1)&255))throw new Problem("Неизвестный результат передачи. Не повторяй автоматически.");
                    return null;
                }
                if(row[0]==4||(row[1]&255)==last){Thread.sleep(100);continue;}
                last=row[1]&255;
                System.arraycopy(RadioWire.sample(row),0,data,3*i++,3);
            }
            return data;
        }catch(SecurityException denied){throw new Problem("Нет разрешения Android на Bluetooth.");}
    }
    public void close(){if(link!=null){try{link.disconnect();}finally{link.close();}}}
}
