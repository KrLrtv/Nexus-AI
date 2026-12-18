package app.nexus.mobile;

import android.app.*;
import android.content.*;
import android.os.*;

import android.text.*;

import android.view.*;
import android.widget.*;
import java.util.*;
import static app.nexus.mobile.Protocol.*;

public final class MainActivity extends Ui {
    private Hub hub;
    private Installer installer;
    private Legacy device;
    private RemotePanel remote;
    
    private LinearLayout holder,bind;
    private EditText pin,api,model;
    private final View[] pages=new View[4];
    private TextView status,start,details,again,forget,serviceNotice,voiceMode,link,check,modeBtn;
    private int page;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final Runnable tick=new Runnable(){public void run(){update();ui.postDelayed(this,800);}};
    private final Map<String,CheckBox> switches=new LinkedHashMap<>();
    @Override public void onCreate(Bundle state){
        super.onCreate(state);hub=Hub.get(this);device=hub.device;
        LinearLayout root=box(false);root.setBackgroundColor(BG);root.setPadding(dp(16),dp(8),dp(16),dp(12));
        LinearLayout bar=box(true);
        boolean isRemote=getIntent().getBooleanExtra("showRemote",false);
        place(bar,action("‹  Назад",MINT,SOFT,this::back),WRAP,WRAP,0,0);
        place(bar,new Space(this),0,1,1,0);
        link=label("",13,MUTED,true);place(bar,link,WRAP,WRAP,0,0);
        add(root,bar,0);
        holder=box(false);place(root,holder,MATCH,0,1,6);
        if(isRemote)remote=new RemotePanel(this,body(2));
        else stick();
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,in)->{
            android.graphics.Insets a=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(a.left+dp(16),a.top+dp(8),a.right+dp(16),a.bottom+dp(12));return in;});
        setContentView(root);
        select(isRemote?2:state!=null&&state.getInt("page",1)==3?3:1);
        update();
    }
    private LinearLayout body(int index){
        ScrollView sv=new ScrollView(this);pages[index]=sv;
        LinearLayout body=box(false);body.setPadding(0,dp(12),0,dp(28));sv.addView(body);return body;
    }
    private void select(int n){
        if(n==3&&pages[3]==null)settings();
        hideIme();page=n;holder.removeAllViews();place(holder,pages[n],MATCH,0,1,0);update();
    }
    private void back(){
        if(installer!=null&&installer.busy()){select(1);toast("Дождись завершения USB.");return;}
        if(page==3)select(1);else finish();
    }
    private void stick(){
        LinearLayout b=body(1);
        add(b,title("Настройки стика"),0);
        installer=new Installer(this,b);
        add(b,label("Подключение по Wi-Fi",18,WHITE,true),18);
        LinearLayout p=panel();add(b,p,16);
        status=label("",18,MINT,true);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);add(p,status,0);
        details=hint("");add(p,details,5);
        start=action("Запустить",this::toggle);add(p,start,12);
        bind=box(false);add(p,bind,8);
        pin=field("","6 цифр с экрана стика",false);pin.setInputType(InputType.TYPE_CLASS_NUMBER);
        pin.setFilters(new InputFilter[]{new InputFilter.LengthFilter(6)});add(bind,pin,6);
        add(bind,action("Подтвердить код",WHITE,SOFT,()->{
            try{
                if(device.confirm(pin.getText().toString())){
                    hideIme();pin.setText("");toast("Стик привязан. Теперь проверь экран.");update();
                }else{pin.setText("");toast("Код не совпал или истёк. Проверь экран стика.");}
            }catch(Exception e){toast(Hub.reason(e));}
        }),7);
        again=action("Получить новый код",LILAC,PANEL,()->{device.openPair();pin.setText("");update();});add(p,again,4);
        check=action("Проверить экран стика",MINT,SOFT,()->{
            if(hub.busy.get()){toast("Дождись ответа.");return;}
            device.publish("READY","Связь работает. Удерживай A, говори и отпусти кнопку.");
            toast("Проверь, появился ли текст на стике.");
        });add(p,check,7);
        serviceNotice=hint("");add(b,serviceNotice,9);
        add(b,hint("Включи точку доступа 2,4 ГГц, запусти сервер и введи код со стика в течение двух минут. Используй защищённую сеть. Голос и ответы передаются без шифрования."),8);
        add(b,label("Голос и экран",18,WHITE,true),20);
        voiceMode=hint("");add(b,voiceMode,6);
        add(b,action("Настроить голос и Gemini",MINT,PANEL,()->select(3)),8);
        option(b,"tts","Озвучивать ответы на стике");
        option(b,"autoscroll","Прокручивать текст на стике");
        forget=action("Отвязать стик",WARN,BG,()->new AlertDialog.Builder(this).setTitle("Отвязать стик?")
            .setMessage("Для подключения понадобится новый код с экрана. Настройки Wi-Fi на стике сохранятся.")
            .setNegativeButton("Отмена",null).setPositiveButton("Отвязать",(d,k)->{
                try{hub.cancel();hub.set("skills",false);device.forget();pin.setText("");update();}catch(Exception e){toast(Hub.reason(e));}
            }).show());add(b,forget,14);
    }
    private void toggle(){
        if(hub.starting)return;
        Intent intent=new Intent(this,GatewayService.class);
        if(hub.running()){stopService(intent);return;}
        try{
            hub.failure="";hub.starting=true;startForegroundService(intent);
            if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=0&&!hub.enabled("asked_notifications")){
                hub.set("asked_notifications",true);requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},50);
            }
        }catch(Exception e){hub.failure=Hub.reason(e);hub.starting=false;}
        update();
    }
    private void option(LinearLayout b,String key,String title){
        CheckBox cb=new CheckBox(this);cb.setText(title);cb.setTextColor(WHITE);cb.setTextSize(15);cb.setMinHeight(dp(48));
        cb.setOnClickListener(v->{hub.set(key,cb.isChecked());update();});switches.put(key,cb);add(b,cb,4);
    }
    private void settings(){
        LinearLayout b=body(3);add(b,title("Голос и Gemini"),0);
        add(b,label("Gemini",18,WHITE,true),17);
        add(b,hint("Ключ для голосовых запросов со стика. Лимит общий с основным приложением."),6);
        api=field("",hub.key.isEmpty()?"Ключ API":"Ключ сохранён",true);add(b,api,10);
        model=field(hub.model,"Модель Gemini",false);add(b,model,8);
        add(b,action("Использовать ключ из NEXUS",()->new AlertDialog.Builder(this)
            .setTitle("Использовать ключ и для шлюза?").setMessage("Для голосового шлюза сохранится отдельная копия ключа. Удалять её нужно здесь. Лимит запросов общий.")
            .setNegativeButton("Отмена",null).setPositiveButton("Использовать",(di,n)->{
                try{
                    String k=app.nexus.lab.Bridge.sharedKey(this);
                    if(k.isEmpty()){toast("Сначала сохрани ключ в основных настройках NEXUS.");return;}
                    hub.configure(k,DEFAULT_MODEL);api.setText("");api.setHint("Ключ сохранён");model.setText(DEFAULT_MODEL);toast("Ключ шлюза сохранён.");update();
                }catch(Exception e){toast("Не удалось открыть ключ.");}
            }).show()),8);
        add(b,action("Сохранить настройки",()->{
            String k=api.getText().toString().trim(),m=model.getText().toString().trim();
            if(k.isEmpty())k=hub.key;if(k.isEmpty()){toast("Введи ключ Gemini.");return;}
            try{
                hub.configure(k,m.isEmpty()?DEFAULT_MODEL:m);api.setText("");api.setHint("Ключ сохранён");
                hideIme();toast("Настройки сохранены.");update();
            }catch(Exception e){toast(Hub.reason(e));}
        }),10);
        add(b,action("Удалить ключ шлюза",WARN,BG,()->new AlertDialog.Builder(this)
            .setTitle("Удалить ключ Gemini?").setNegativeButton("Отмена",null).setPositiveButton("Удалить",(di,i)->{
                try{hub.cancel();hub.configure("",DEFAULT_MODEL);hub.set("cloud_audio",false);api.setText("");api.setHint("Ключ API");model.setText(DEFAULT_MODEL);update();}
                catch(Exception e){toast(Hub.reason(e));}
            }).show()),4);
        add(b,label("Запись с кнопки A",18,WHITE,true),14);
        modeBtn=label("",15,MINT,true);add(b,modeBtn,6);
        add(b,hint("При выборе Gemini запись со стика отправляется в облако для распознавания. При локальном вводе в Gemini передаётся только текст вопроса. В диалог добавляются до пяти последних пар сообщений. История остаётся в оперативной памяти."),8);
        add(b,action("Распознавать через Gemini",MINT,PANEL,()->{
            if(hub.key.isEmpty()){toast("Сначала сохрани ключ Gemini.");return;}
            new AlertDialog.Builder(this).setTitle("Разрешить отправку голоса в Gemini?")
                .setMessage("Каждая завершённая запись с кнопки A будет отправлена в Gemini. Возможны расходы по тарифу API.")
                .setNegativeButton("Отмена",null).setPositiveButton("Разрешить",(di,k)->{hub.set("local_stt",false);hub.set("cloud_audio",true);update();}).show();
        }),10);
        add(b,action("Распознавать на Android",WHITE,PANEL,this::activateLocal),8);
        add(b,action("Отключить голос со стика",MUTED,BG,()->{hub.set("cloud_audio",false);hub.set("local_stt",false);hub.cancel();update();}),5);
        add(b,hint("Локальная обработка зависит от Android 13+, русского речевого пакета и поддержки аудиовхода. Держи NEXUS открытым. Без согласия на облако аудио в Gemini не отправляется."),6);
        option(b,"skills","Доступ к вычислительным навыкам NEXUS");
        option(b,"search","Веб-поиск Gemini для запросов со стика");
        add(b,hint("Поиск зависит от тарифа Google. Для доступа к навыкам начни запрос со слова «Навык»."),6);
        add(b,action("Очистить контекст голоса",MUTED,BG,()->{
            if(hub.busy.get()){toast("Дождись ответа.");return;}
            hub.newChat();toast("Контекст шлюза очищен.");
        }),6);
    }
    private void activateLocal(){
        if(!hub.voice.localAvailable()){toast("Локальный распознаватель Android 13+ недоступен.");return;}
        new AlertDialog.Builder(this).setTitle("Локальное распознавание")
            .setMessage("Android запрашивает доступ к микрофону. Некоторые распознаватели игнорируют поток со стика и слушают микрофон телефона. Проверь короткой фразой.")
            .setNegativeButton("Отмена",null).setPositiveButton("Включить",(d,i)->{
                if(!hub.voice.permission())requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},51);
                else localOn();
            }).show();
    }
    private void localOn(){hub.set("cloud_audio",false);hub.set("local_stt",true);update();}
    @Override public void onRequestPermissionsResult(int code,String[] p,int[] results){
        super.onRequestPermissionsResult(code,p,results);
        if(code==51&&hub.voice.permission())localOn();
        if(code==605&&remote!=null)remote.permission(results);
    }
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
        super.onActivityResult(requestCode,resultCode,data);if(remote!=null)return;
        if(requestCode==801||requestCode==802)installer.document(requestCode,resultCode,data);
    }
    private String mode(){
        return hub.enabled("local_stt")?"Голос · на телефоне":hub.enabled("cloud_audio")?"Голос · Gemini":"Голос со стика выключен";
    }
    private void update(){
        if(isDestroyed()||remote!=null)return;
        boolean running=hub.running(),paired=device.paired(),online=running&&device.online(),challenge=device.hasChallenge();
        String phase=hub.starting?"Запускаю сервер…":!running?"Сервер выключен":device.recording?"Идёт запись":online?"Стик на связи":challenge?"Код на экране стика":paired?"Жду стик":device.waiting()?"Жду подключение":"Привязка приостановлена";
        if(!phase.contentEquals(status.getText()))mark(status,phase,online||challenge?MINT:WHITE);
        link.setText(online?"●   Wi-Fi":running?"●   8765":"3.1");link.setTextColor(running?MINT:MUTED);
        details.setText(!running?"Телефон принимает запросы от стика через точку доступа Wi-Fi.":online?"Wi-Fi  ·  "+device.address:challenge?"Введи код ниже и нажми «Подтвердить код».":paired?"Проверь, что стик вошёл в прежнюю сеть.":device.waiting()?"Как только стик подключится, на нём появится код.":"Включи стик и запроси новый код.");
        start.setText(running?"Остановить сервер":"Запустить сервер");start.setEnabled(!hub.starting);
        bind.setVisibility(running&&challenge?View.VISIBLE:View.GONE);
        again.setVisibility(running&&!paired&&!device.waiting()?View.VISIBLE:View.GONE);
        check.setVisibility(online?View.VISIBLE:View.GONE);forget.setVisibility(paired?View.VISIBLE:View.GONE);
        String warning=hub.failure.isEmpty()?(hub.enabled("tts")?hub.voice.lastTtsError:""):hub.failure;
        mark(serviceNotice,warning,WARN);
        if(modeBtn!=null)modeBtn.setText(mode());voiceMode.setText(mode()+"\nУдерживай A, говори и отпусти. ");
        for(Map.Entry<String,CheckBox> e:switches.entrySet())e.getValue().setChecked(hub.enabled(e.getKey()));
    }
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putInt("page",page);}
    @Override protected void onResume(){super.onResume();hub.voice.foreground=true;hub.listener=this::update;tick.run();}
    @Override protected void onPause(){ui.removeCallbacks(tick);hub.listener=null;hub.voice.foreground=false;super.onPause();}
    @Override protected void onDestroy(){if(installer!=null)installer.close();if(remote!=null)remote.close();ui.removeCallbacksAndMessages(null);super.onDestroy();}
    @Override public void onBackPressed(){back();}
}
