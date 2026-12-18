package app.nexus.mobile;

import android.app.*;
import android.content.*;
import android.hardware.usb.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.concurrent.*;
import java.io.*;
import static app.nexus.mobile.Ui.*;
import static app.nexus.mobile.Protocol.Problem;
import static app.nexus.mobile.Restore.Mode;

final class Installer {
    private final MainActivity a;
    private final UsbManager usb;
    private final int[] checkedSpeed={UsbProbe.NORMAL};
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final String grant;
    private final TextView message,probe,save,backup,verify;
    private char[] password;
    private android.net.Uri target;
    private void clearSecret(){if(password!=null)java.util.Arrays.fill(password,(char)0);password=null;target=null;}
    private final LinearLayout config;
    private final EditText ssid,pass;
    private UsbDevice pending,checked;
    private Runnable resume;
    private boolean closed,busy;
    private final Runnable expire=()->{
        if(resume!=null){resume=null;pending=null;finish("Разрешение USB не получено. Повтори проверку.",WARN);}
    };
    private final BroadcastReceiver receiver=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){
            if(!grant.equals(intent.getAction())||resume==null)return;
            ui.removeCallbacks(expire);
            Runnable run=resume;resume=null;
            UsbDevice d=pending;pending=null;
            if(d!=null&&usb.hasPermission(d))run.run();
            else finish("Android не дал доступ к USB. Подключи стик и повтори.",WARN);
        }
    };
    Installer(MainActivity activity,LinearLayout body){
        a=activity;usb=a.getSystemService(UsbManager.class);
        grant=a.getPackageName()+".USB."+java.util.UUID.randomUUID().toString();
        IntentFilter filter=new IntentFilter(grant);
        if(Build.VERSION.SDK_INT>=33)a.registerReceiver(receiver,filter,Context.RECEIVER_NOT_EXPORTED);
        else a.registerReceiver(receiver,filter);
        LinearLayout card=a.panel();a.add(body,card,12);
        a.add(card,a.label("Чистая установка · 3.1.0",17,WHITE,true),0);
        message=a.hint("Только M5StickC Plus2, 8 МБ. Подключи стик по USB-OTG кабелем данных. Проверка перезапустит его без записи.");a.add(card,message,5);
        message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        probe=a.action("Проверить стик по USB",MINT,SOFT,()->run(null,null,null,null));a.add(card,probe,10);
        backup=a.action("Сохранить копию 8 МБ",()->choose(true));a.add(card,backup,8);
        verify=a.action("Проверить файл копии",()->choose(false));a.add(card,verify,6);
        a.add(card,a.hint("Копия .nxf содержит настройки и пароли стика. Храни её локально. Проверка файла доступна без USB. Запись копии на плату пока отключена."),6);
        config=a.box(false);a.add(card,config,5);config.setVisibility(View.GONE);
        a.add(config,a.hint("Укажи имя и пароль точки доступа телефона 2,4 ГГц. Они передаются на стик по кабелю."),6);
        ssid=a.field("","Имя точки доступа",false);pass=a.field("","Пароль точки доступа",true);
        ssid.setSaveEnabled(false);pass.setSaveEnabled(false);
        ssid.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        a.add(config,ssid,7);a.add(config,pass,7);
        save=a.action("Привязать Bluetooth и сохранить Wi-Fi",()->{
            String name=ssid.getText().toString(),secret=pass.getText().toString();
            try{UsbSetup.validate(name,secret);}catch(Problem e){a.toast(e.getMessage());return;}
            a.hideIme();run(checked,null,name,secret);
        });
        a.add(config,save,8);
    }
    boolean busy(){return busy;}
    private void state(boolean active){
        busy=active;backup.setEnabled(!active);verify.setEnabled(!active);probe.setEnabled(!active);save.setEnabled(!active);
        ssid.setEnabled(!active);pass.setEnabled(!active);probe.setAlpha(active?.55f:1f);
        if(active)a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else a.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    private void finish(String msg,int color){
        if(closed)return;
        clearSecret();state(false);a.mark(message,msg,color);
    }
    private void run(UsbDevice expected,Mode confirmed,String name,String secret){
        if(closed||busy)return;
        if(confirmed!=null){
            BatteryManager battery=a.getSystemService(BatteryManager.class);
            if(!battery.isCharging()&&battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)<=30){a.toast("Заряди телефон выше 30%");return;}
        }
        state(true);
        if(name==null){config.setVisibility(View.GONE);pass.setText("");checked=null;}
        try{
            UsbDevice d=UsbLink.find(usb);
            if(expected!=null&&!expected.equals(d))throw new Problem("Стик сменился. Выполни проверку заново.");
            android.net.Uri file=target;char[] key=password;
            Runnable begin=()->{
                if(file==null)worker.execute(()->work(d,confirmed,name,secret));
                else {target=null;password=null;worker.execute(()->archive(d,file,key));}
            };
            if(usb.hasPermission(d)){begin.run();return;}
            a.mark(message,"Разреши доступ к стику по USB.",MUTED);
            pending=d;resume=begin;
            PendingIntent reply=PendingIntent.getBroadcast(a,0,new Intent(grant).setPackage(a.getPackageName()),
                PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            ui.postDelayed(expire,60000);usb.requestPermission(d,reply);
        }catch(Exception e){
            pending=null;resume=null;ui.removeCallbacks(expire);
            finish(e instanceof Problem?e.getMessage():"Не удалось запросить доступ по USB.",WARN);
        }
    }
    private byte[] asset(String file)throws Exception{
        try(InputStream in=a.getAssets().open(file);ByteArrayOutputStream data=new ByteArrayOutputStream()){
            byte[] buf=new byte[8192];
            for(int n;(n=in.read(buf))!=-1;){if(data.size()+n>0x300000)throw new IOException();data.write(buf,0,n);}
            return data.toByteArray();
        }
    }
    private void work(UsbDevice d,Mode confirmed,String name,String secret){
        try{
            Mode result=UsbLink.run(usb,d,this::asset,
                text->ui.post(()->{if(!closed)a.mark(message,text,MINT);}),confirmed,name,secret,name==null?null:app.nexus.lab.Bridge.radioKey(a),checkedSpeed);
            ui.post(()->{
                if(closed)return;
                checked=d;
                if(name!=null){
                    pass.setText("");config.setVisibility(View.GONE);
                    finish("Настройки Wi-Fi и ключ BLE сохранены. Включи точку доступа, запусти сервер ниже и введи код со стика.",MINT);
                }else if(result==Mode.INSTALLED){
                    finish((confirmed!=null?"Запись 3.1.0 проверена. ":"На стике уже есть 3.1.0. ")+
                        "При первом запуске настрой Wi-Fi.",MINT);
                    config.setVisibility(View.VISIBLE);
                }else ask(d,result);
            });
        }catch(Exception e){
            String reason=e instanceof Problem?e.getMessage():"Не удалось завершить операцию USB. Проверь кабель и повтори.";
            ui.post(()->finish(reason,WARN));
        }
    }
    private void ask(UsbDevice d,Mode mode){
        finish((mode==Mode.CLEAN?"Память пуста.":"Распознана незавершённая установка.")+" USB · "+checkedSpeed[0]+" бод.",MINT);
        if(a.isFinishing()||a.isDestroyed())return;
        new AlertDialog.Builder(a).setTitle("Установить NEXUS 3.1.0?")
          .setMessage("Только для M5StickC Plus2 8 МБ. Экспериментальная сборка. Заряди стик выше 50%. Запись занимает несколько минут. Оставь этот экран открытым и не отключай USB.")
          .setNegativeButton("Отмена",null).setPositiveButton("Установить",(dialog,id)->run(d,mode,null,null)).show();
    }
    private void choose(boolean create){
        if(busy||closed)return;
        EditText first=a.field("","Пароль от 12 символов",true),second=a.field("","Повтори пароль",true);
        first.setSaveEnabled(false);second.setSaveEnabled(false);
        LinearLayout panel=a.box(false);a.add(panel,first,10);if(create)a.add(panel,second,8);
        new AlertDialog.Builder(a).setTitle(create?"Копия памяти стика":"Проверка копии")
          .setMessage(create?"Сохрани пароль отдельно. Чтение по USB займёт около 15 минут. Заряди оба устройства, не сворачивай приложение. Файл появится до конца записи. Дождись подтверждения проверки.":"Открой файл .nxf. Стик не нужен.")
          .setView(panel).setNegativeButton("Отмена",null).setPositiveButton("Выбрать файл",(dialog,id)->{
             String s=first.getText().toString();
             if(s.length()<12||create&&!s.equals(second.getText().toString())){a.toast("Нужны совпадающие пароли от 12 символов.");return;}
             clearSecret();password=s.toCharArray();state(true);
             Intent i=new Intent(create?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType(create?"application/octet-stream":"*/*").putExtra(Intent.EXTRA_LOCAL_ONLY,true);
             if(create)i.putExtra(Intent.EXTRA_TITLE,"NEXUS-"+System.currentTimeMillis()+".nxf");
             try{a.startActivityForResult(i,create?801:802);}catch(Exception e){finish("Не удалось открыть выбор файла.",WARN);}
          }).show();
    }
    void document(int request,int result,Intent data){
        if(closed)return;
        if(password==null||result!=Activity.RESULT_OK||data==null||data.getData()==null){finish("Выбор файла отменён. Повтори при необходимости.",MUTED);return;}
        android.net.Uri uri=data.getData();
        if(!"content".equals(uri.getScheme())){finish("Выбери локальный документ.",WARN);return;}
        if(request==801){target=uri;state(false);run(null,null,null,null);}
        else {char[] key=password;password=null;worker.execute(()->archive(null,uri,key));}
    }
    private void archive(UsbDevice d,android.net.Uri uri,char[] key){
        byte[] raw=null,reopened=null;
        String stage="Подключение USB";
        Restore.Progress log=t->ui.post(()->{if(!closed)a.mark(message,t,MINT);});
        try{
            byte[][] id=new byte[1][];
            if(d!=null){
               stage="Чтение USB";raw=UsbLink.copy(usb,d,this::asset,log,id);
               stage="Сохранение файла";log.show("Шифрую и сохраняю копию…");
               try(OutputStream out=a.getContentResolver().openOutputStream(uri,"wt")){
                 FlashArchive.write(out,key,id[0],raw);
               }
            }
            stage="Проверка файла";log.show("Открываю файл и проверяю все 8 МБ…");
            try(InputStream in=a.getContentResolver().openInputStream(uri)){
                reopened=FlashArchive.read(in,key,id[0]);
            }
            if(raw!=null&&!java.util.Arrays.equals(raw,reopened))throw new Problem("Отличие от оригинала.");
            stage="Симуляция";log.show("Проверяю восстановление на виртуальной плате…");
            String layout=Rehearsal.run(reopened,this::asset);
            String tag=Restore.hex(FlashArchive.hash(reopened)).substring(0,16);
            ui.post(()->finish((d==null?"Файл расшифрован и проверен. ":"Копия сохранена и сверена со стиком. ")+"8 МБ · SHA-256 начинается с "+tag+". Разметка — "+layout+". На симуляторе восстановлены все байты. Физическая память не менялась.",MINT));
        }catch(Exception e){
            String reason=stage+" · "+(e instanceof Problem?e.getMessage():d==null?"Проверь пароль и целостность файла.":"Копия не подтверждена. Не используй этот файл.");
            ui.post(()->finish(reason,WARN));
        }finally{
            java.util.Arrays.fill(key,(char)0);
            if(raw!=null)java.util.Arrays.fill(raw,(byte)0);
            if(reopened!=null)java.util.Arrays.fill(reopened,(byte)0);
        }
    }
    void close(){
        clearSecret();
        closed=true;resume=null;pending=null;ui.removeCallbacksAndMessages(null);worker.shutdown();
        a.unregisterReceiver(receiver);
    }
}
