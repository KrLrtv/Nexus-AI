package app.nexus.mobile;

import android.app.*;
import android.bluetooth.*;
import android.content.*;
import android.os.*;
import android.provider.Settings;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;
import static app.nexus.mobile.Ui.*;
import static app.nexus.mobile.Protocol.*;

final class RemotePanel {
    private final MainActivity a;
    private final ExecutorService work=Executors.newSingleThreadExecutor();
    private final TextView state;
    private volatile TvRemote tv;
    private Runnable pending;
    private boolean running;
    RemotePanel(MainActivity activity,LinearLayout b){
        a=activity;a.add(b,a.title("Bluetooth-пульт"),0);
        state=a.hint("Телефон передаёт команды технике напрямую. Стик 2.0 остаётся на Wi-Fi.");
        a.add(b,state,7);
        a.add(b,a.label("Телевизор и медиаплеер",18,WHITE,true),18);
        a.add(b,a.hint("Открой добавление пульта на ТВ. Включи режим пульта здесь и выбери телефон на телевизоре. Приёмник должен поддерживать Bluetooth HID."),8);
        a.add(b,a.action("Подключить ТВ",()->allow(true,this::advertise)),10);
        a.add(b,a.action("Выбрать кнопку",MINT,PANEL,()->{
            String[] keys=Remotes.labels.keySet().toArray(new String[0]);
            new AlertDialog.Builder(a).setTitle("Команда пульта").setItems(Remotes.labels.values().toArray(new String[0]),
                (di,i)->request(keys[i])).setNegativeButton("Отмена",null).show();
        }),8);
        a.add(b,a.action("Выключить режим пульта",MUTED,BG,()->{
            if(running)return;shutdownHid();a.mark(state,"Режим пульта выключен.",MUTED);
        }),6);
        a.add(b,a.label("Другие устройства BLE",18,WHITE,true),16);
        a.add(b,a.hint("Для ручного управления нужны UUID характеристики и точные байты команды из инструкции к устройству."),7);
        a.add(b,a.action("Сопряжение в Android",MINT,PANEL,this::settings),9);
        a.add(b,a.action("Открыть службы BLE",WHITE,PANEL,()->choose(this::ble)),8);
    }
    private void settings(){
        try{a.startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));}
        catch(Exception e){a.toast("Открой настройки Bluetooth телефона.");}
    }
    private BluetoothAdapter adapter()throws Problem{
        BluetoothManager m=a.getSystemService(BluetoothManager.class);BluetoothAdapter bt=m==null?null:m.getAdapter();
        if(bt==null||!bt.isEnabled())throw new Problem("Включи Bluetooth телефона.");return bt;
    }
    private void allow(boolean advertise,Runnable r){
        if(Build.VERSION.SDK_INT>=31){
            List<String> list=new ArrayList<>();
            for(String p:advertise?new String[]{android.Manifest.permission.BLUETOOTH_CONNECT,android.Manifest.permission.BLUETOOTH_ADVERTISE}:
                new String[]{android.Manifest.permission.BLUETOOTH_CONNECT})if(a.checkSelfPermission(p)!=0)list.add(p);
            if(!list.isEmpty()){pending=r;a.requestPermissions(list.toArray(new String[0]),605);return;}
        }
        try{adapter();r.run();}catch(Exception e){a.toast(Hub.reason(e));}
    }
    void permission(int[] results){
        Runnable r=pending;pending=null;
        if(results.length==0)return;
        for(int p:results)if(p!=0){a.toast("Разреши доступ к устройствам поблизости.");return;}
        if(r!=null)allow(false,r);
    }
    private String name(BluetoothDevice d){
        String n=d.getName()==null?"Bluetooth":d.getName();
        return n.replaceAll("[\\p{Cntrl}\\p{Cf}]","")+"  ·  "+d.getAddress();
    }
    interface Selection {void select(BluetoothDevice d)throws Exception;}
    void request(String key){choose(d->confirm(d,key,null));}
    private void choose(Selection then){
        allow(false,()->{
            try{
                List<BluetoothDevice> list=new ArrayList<>(adapter().getBondedDevices());
                AlertDialog.Builder dlg=new AlertDialog.Builder(a).setTitle("Выбери устройство");
                if(list.isEmpty())dlg.setMessage("Сначала выполни сопряжение в Android.");
                else{
                    String[] titles=new String[list.size()];for(int i=0;i<titles.length;i++)titles[i]=name(list.get(i));
                    dlg.setItems(titles,(d,i)->{try{then.select(list.get(i));}catch(Exception e){a.toast(Hub.reason(e));}});
                }
                dlg.setNeutralButton("Настройки",(d,i)->settings()).setNegativeButton("Закрыть",null).show();
            }catch(Exception e){a.toast(Hub.reason(e));}
        });
    }
    interface Task {Runnable execute()throws Exception;}
    private void job(String title,Task task){
        if(running){a.toast("Дождись завершения передачи.");return;}
        running=true;a.mark(state,title,MINT);a.toast(title);
        work.execute(()->{
            try{
                Runnable r=task.execute();
                a.runOnUiThread(()->{
                    if(a.isFinishing()||a.isDestroyed())return;running=false;
                    a.mark(state,"Готово",MINT);
                    try{r.run();}catch(Exception e){a.toast(Hub.reason(e));}
                });
            }catch(Exception e){a.runOnUiThread(()->{if(!a.isDestroyed()){running=false;a.mark(state,Hub.reason(e),WARN);a.toast(Hub.reason(e));}});}
        });
    }
    private TvRemote television()throws Exception{
        if(Build.VERSION.SDK_INT<28)throw new Problem("Для HID-пульта нужен Android 9 или новее.");
        if(tv==null||!tv.ready()){
            shutdownHid();TvRemote remote=new TvRemote(adapter());tv=remote;
            try{remote.open(a.getApplicationContext());if(a.isDestroyed())throw new Problem("Пульт закрыт.");}
            catch(Exception e){remote.close();throw e;}
        }
        return tv;
    }
    private void advertise(){
        job("Включаю пульт…",()->{
            television();
            return ()->{a.startActivity(new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
                .putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION,120));a.mark(state,"Добавь телефон на ТВ в течение двух минут.",MINT);};
        });
    }
    private void ble(BluetoothDevice d){
        job("Читаю службы BLE…",()->{
            String[] pairs=Ble.discover(a,d),titles=new String[pairs.length];
            for(int i=0;i<pairs.length;i++)titles[i]=pairs[i].replace("/","\n");
            return ()->new AlertDialog.Builder(a).setTitle("Служба и характеристика").setItems(titles,(di,i)->{
                String[] ids=pairs[i].split("/");EditText input=a.field("","HEX из инструкции",false);
                new AlertDialog.Builder(a).setTitle("Данные команды").setView(input)
                    .setMessage("Используй только известные команды своей модели. От 1 до 20 байт.")
                    .setNegativeButton("Отмена",null).setPositiveButton("Проверить",(dlg,k)->{
                        try{confirm(d,null,new JSONObject().put("service",ids[0]).put("char",ids[1])
                            .put("hex",Remotes.hex(Remotes.bytes(input.getText().toString()))));}
                        catch(Exception e){a.toast(Hub.reason(e));}
                    }).show();
            }).setNegativeButton("Закрыть",null).show();
        });
    }
    private void confirm(BluetoothDevice d,String key,JSONObject params){
        String msg=name(d)+"\n\n"+(params==null?Remotes.labels.get(key):params.optString("service")+"\n"+params.optString("char")+"\n"+params.optString("hex"));
        if("power".equals(key))msg+="\nЕсли телевизор уже выключен, он может включиться.";
        new AlertDialog.Builder(a).setTitle("Отправить один раз?").setMessage(msg)
            .setNegativeButton("Отмена",null).setPositiveButton("Отправить",(di,k)->job("Отправляю…",()->{
                if(params!=null)Ble.send(a,d,params);else television().send(d,key);
                return ()->{String result="Команда передана. Проверь результат на устройстве.";a.toast(result);a.mark(state,result,MINT);};
            })).show();
    }
    private void shutdownHid(){if(Build.VERSION.SDK_INT>=28&&tv!=null){tv.close();tv=null;}}
    void close(){work.shutdownNow();shutdownHid();}
}
