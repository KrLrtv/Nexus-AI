package app.nexus.mobile;

import android.bluetooth.*;
import android.content.Context;
import android.os.Build;
import org.json.*;
import java.util.*;
import java.util.concurrent.*;
import static app.nexus.mobile.Protocol.*;

/** Each connection performs one discovery, then at most one explicit write with response. */
final class Ble extends BluetoothGattCallback implements AutoCloseable {
    private BluetoothGatt link;
    private final CountDownLatch connected=new CountDownLatch(1),services=new CountDownLatch(1),written=new CountDownLatch(1);
    private volatile boolean up,found,ack;
    private volatile BluetoothGattCharacteristic target;
    @Override public void onConnectionStateChange(BluetoothGatt g,int status,int state){
        up=status==0&&state==BluetoothProfile.STATE_CONNECTED;connected.countDown();
        if(!up){services.countDown();written.countDown();}
    }
    @Override public void onServicesDiscovered(BluetoothGatt g,int status){found=status==0;services.countDown();}
    @Override public void onCharacteristicWrite(BluetoothGatt g,BluetoothGattCharacteristic c,int status){
        if(c==target){ack=status==0;written.countDown();}
    }
    @Override public void close(){
        if(link!=null){try{link.disconnect();}finally{link.close();}}
    }
    static String id(BluetoothGattCharacteristic c){return c.getService().getUuid().toString()+"/"+c.getUuid();}
    private Map<String,BluetoothGattCharacteristic> open(Context ctx,BluetoothDevice d)throws Exception{
        if(d.getBondState()!=BluetoothDevice.BOND_BONDED)throw new Problem("Сначала выполни сопряжение в Android.");
        link=d.connectGatt(ctx,false,this,BluetoothDevice.TRANSPORT_LE);
        if(link==null||!connected.await(12,TimeUnit.SECONDS)||!up)throw new Problem("Нет BLE-соединения. Проверь питание и поддержку GATT.");
        if(!link.discoverServices()||!services.await(10,TimeUnit.SECONDS)||!up||!found)throw new Problem("Не получен список служб BLE.");
        Map<String,BluetoothGattCharacteristic> list=new LinkedHashMap<>();
        Set<String> seen=new HashSet<>();
        for(BluetoothGattService s:link.getServices())for(BluetoothGattCharacteristic c:s.getCharacteristics()){
            String name=id(c);
            if(!seen.add(name)){list.remove(name);continue;}
            if((c.getProperties()&BluetoothGattCharacteristic.PROPERTY_WRITE)!=0)list.put(name,c);
        }
        if(list.isEmpty())throw new Problem("Нет однозначных BLE-характеристик с подтверждаемой записью.");
        return list;
    }
    static String[] discover(Context ctx,BluetoothDevice d)throws Exception{
        try(Ble b=new Ble()){return b.open(ctx,d).keySet().toArray(new String[0]);}
    }
    @SuppressWarnings("deprecation") static void send(Context ctx,BluetoothDevice d,JSONObject row)throws Exception{
        byte[] data=Remotes.bytes(row.getString("hex"));
        try(Ble b=new Ble()){
            BluetoothGattCharacteristic c=b.open(ctx,d).get(row.getString("service")+"/"+row.getString("char"));
            b.write(c,data);
        }
    }
    @SuppressWarnings("deprecation") private void write(BluetoothGattCharacteristic c,byte[] data)throws Exception{
            if(c==null)throw new Problem("Устройство больше не предоставляет эту характеристику. Проверь команду.");
            target=c;
            int mode=BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT;
            boolean ok;
            if(Build.VERSION.SDK_INT>=33)ok=link.writeCharacteristic(c,data,mode)==0;
            else{c.setWriteType(mode);ok=c.setValue(data)&&link.writeCharacteristic(c);}
            if(!ok||!written.await(8,TimeUnit.SECONDS)||!ack)
                throw new Problem("Запись не подтверждена. Проверь устройство. Повторной отправки не было.");
    }
}
