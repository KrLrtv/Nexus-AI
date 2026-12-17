package app.nexus.mobile;

import android.app.*;
import android.content.*;
import android.os.*;
import android.speech.*;
import android.text.*;
import android.text.util.Linkify;
import android.view.*;
import android.widget.*;
import java.util.*;
import static app.nexus.mobile.Protocol.*;

public final class MainActivity extends Ui {
    private Hub hub;
    private Legacy device;
    private RemotePanel remote;
    
    private LinearLayout holder,feed,bind;
    private ScrollView scroll;
    private EditText input,pin,api,model;
    private final View[] pages=new View[4];
    private final TextView[] tabs=new TextView[3];
    private TextView status,start,details,again,forget,serviceNotice,progress,search,keyHint,voiceMode,link,check,modeBtn;
    private int page;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final Runnable tick=new Runnable(){public void run(){update();ui.postDelayed(this,800);}};
    private final Map<String,CheckBox> switches=new LinkedHashMap<>();
    private String[] shown;
    private int amount=-1;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);hub=Hub.get(this);device=hub.device;
        LinearLayout root=box(false);root.setBackgroundColor(BG);root.setPadding(dp(16),dp(8),dp(16),dp(12));
        LinearLayout bar=box(true);
        TextView logo=label("NEXUS",20,WHITE,true);logo.setLetterSpacing(.15f);
        logo.setOnClickListener(v->select(0));place(bar,logo,0,WRAP,1,0);
        link=label("",12,MINT,true);link.setOnClickListener(v->select(1));place(bar,link,WRAP,WRAP,0,0);
        space(bar,8);place(bar,icon("settings","Настройки",()->select(page==3?0:3)),48,48,0,0);
        add(root,bar,0);
        LinearLayout nav=box(true);nav.setBackground(bg(PANEL,19));pad(nav,4,4);
        String[] names={"Чат","Стик","Пульт"};
        for(int i=0;i<names.length;i++){int index=i;tabs[i]=action(names[i],WHITE,PANEL,()->select(index));place(nav,tabs[i],0,WRAP,1,0);}
        add(root,nav,10);holder=box(false);place(root,holder,MATCH,0,1,6);
        chat();stick();settings();remote=new RemotePanel(this,body(2));
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,in)->{
            android.graphics.Insets a=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(a.left+dp(16),a.top+dp(8),a.right+dp(16),a.bottom+dp(12));return in;});
        setContentView(root);select(state==null?(device.paired()?0:1):state.getInt("page",0));update();
    }
    private LinearLayout body(int index){
        ScrollView sv=new ScrollView(this);pages[index]=sv;
        LinearLayout body=box(false);body.setPadding(0,dp(12),0,dp(28));sv.addView(body);return body;
    }
    void select(int n){
        hideIme();page=n;holder.removeAllViews();place(holder,pages[n],MATCH,0,1,0);
        for(int i=0;i<tabs.length;i++){
            tabs[i].setTextColor(i==n?MINT:MUTED);tabs[i].setBackground(bg(i==n?SOFT:PANEL,16));
        }
        if(n==0)bottom();
    }
    private void stick(){
        LinearLayout b=body(1);
        add(b,title("M5StickC Plus2"),0);
        add(b,hint("Для своей защищённой сети. В протоколе 2.0 нет шифрования голоса и ответов. Сервер работает и после возврата в лабораторию."),6);
        add(b,label("NEXUS 2.0    /    Wi-Fi    /    8765",13,MUTED,true),4);
        add(b,action("Вернуться в лабораторию",WHITE,PANEL,this::finish),8);
        add(b,hint("Для прошивки 2.0 с настроенным Wi-Fi. Не запускай сервер 2.0.1 одновременно. Настройки и ключ шлюза отдельные. Лимит Gemini общий."),8);
        option(b,"skills","Разрешить чтение навыков лаборатории");
        add(b,hint("В чате шлюза введи «Навык Метка: Новый День» или «Навык Уровень 1 0 1». Доступны только вычисления. Управление устройствами через навыки закрыто."),5);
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
        add(b,label("Первое подключение",18,WHITE,true),15);
        add(b,hint("1. Включи на телефоне точку доступа 2,4 ГГц с именем и паролем, которые настроены на стике. Включи стик."),8);
        add(b,hint("2. Запусти сервер здесь. Если сервер в Termux ещё работает, сначала останови его."),8);
        add(b,hint("3. Введи код с экрана стика. На это есть две минуты. При следующем запуске код не нужен."),8);
        add(b,hint("Используй свою защищённую точку доступа. Прошивка 2.0 передаёт голос и ответы по локальной сети без шифрования."),8);
        add(b,label("Голос и экран",18,WHITE,true),20);
        voiceMode=hint("");add(b,voiceMode,6);
        add(b,action("Настроить голос и Gemini",MINT,PANEL,()->select(3)),8);
        option(b,"mirror","Показывать на стике ответы из чата");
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
        LinearLayout b=body(3);add(b,title("Настройки"),0);
        add(b,label("Gemini",18,WHITE,true),17);
        add(b,hint("Для диалога и поиска нужен ключ Gemini API. Ключ из Termux автоматически не переносится."),6);
        api=field("",hub.key.isEmpty()?"Ключ API":"Ключ сохранён",true);add(b,api,10);
        model=field(hub.model,"Модель Gemini",false);add(b,model,8);
        add(b,action("Сохранить настройки",()->{
            String k=api.getText().toString().trim(),m=model.getText().toString().trim();
            if(k.isEmpty())k=hub.key;if(k.isEmpty()){toast("Введи ключ Gemini.");return;}
            try{
                hub.configure(k,m.isEmpty()?DEFAULT_MODEL:m);api.setText("");api.setHint("Ключ сохранён");
                hideIme();toast("Настройки сохранены.");update();
            }catch(Exception e){toast(Hub.reason(e));}
        }),10);
        add(b,action("Удалить ключ с телефона",WARN,BG,()->new AlertDialog.Builder(this)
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
        add(b,label("NEXUS    /    Link 1.5",12,MUTED,true),20);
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
        if(code==605)remote.permission(results);
    }
    private void chat(){
        LinearLayout b=box(false);pages[0]=b;
        scroll=new ScrollView(this);scroll.setFillViewport(true);feed=box(false);scroll.addView(feed);
        place(b,scroll,MATCH,0,1,0);
        progress=hint("");add(b,progress,5);
        keyHint=action("Подключить Gemini",this::openKey);add(b,keyHint,6);
        LinearLayout opts=box(true);search=action("",MUTED,BG,()->{
            hub.set("search",!hub.enabled("search"));update();
            if(hub.enabled("search"))toast("Gemini сможет искать в интернете. Действуют условия тарифа API.");
        });
        place(opts,search,WRAP,WRAP,0,0);place(opts,new Space(this),0,1,1,0);
        place(opts,action("Новый чат",MUTED,BG,()->{
            if(hub.busy.get()){toast("Дождись завершения запроса.");return;}
            hub.newChat();input.setText("");update();
        }),WRAP,WRAP,0,0);add(b,opts,2);
        LinearLayout row=box(true);row.setBackground(bg(PANEL,25));pad(row,5,5);
        place(row,icon("mic","Продиктовать вопрос",this::dictate),48,48,0,0);
        input=field("","Сообщение",false);
        input.setSingleLine(false);input.setMaxLines(5);input.setHorizontallyScrolling(false);
        input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(4000)});
        pad(input,8,7);input.setMinHeight(dp(44));input.setBackground(null);
        place(row,input,0,WRAP,1,0);place(row,icon("send","Отправить",this::send),48,48,0,0);add(b,row,2);
        scroll.addOnLayoutChangeListener((v,l,t,r,ht,ol,ot,or,oh)->{if(ht<oh)bottom();});
    }
    private void openKey(){select(3);}
    private void send(){
        String s=input.getText().toString().trim();
        if(s.isEmpty()){dictate();return;}
        if(!hub.chat(s)){toast("Дождись ответа.");return;}
        hideIme();input.setText("");update();
    }
    private void dictate(){
        try{
            startActivityForResult(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true).putExtra(RecognizerIntent.EXTRA_LANGUAGE,"ru-RU"),17);
        }catch(Exception e){toast("Используй диктовку клавиатуры.");}
    }
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==17&&resultCode==RESULT_OK&&data!=null){
            ArrayList<String> r=data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if(r!=null&&!r.isEmpty()){input.setText((input.getText().toString()+" "+r.get(0)).trim());input.setSelection(input.length());}
        }
    }
    private void bottom(){scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));}
    private void renderChat(){
        String[][] chat=hub.messages.toArray(new String[0][]);
        int n=chat.length;String[] newest=n>0?chat[n-1]:null;
        if(n==amount&&newest==shown)return;
        amount=n;shown=newest;feed.removeAllViews();
        if(n==0){
            feed.setGravity(Gravity.CENTER);place(feed,wave(),MATCH,110,0,0);
            add(feed,title("Чем помочь?"),5);
            add(feed,hint("Задай вопрос здесь или удерживай A на подключённом стике."),8);
        }else{
            feed.setGravity(Gravity.TOP);
            for(String[] m:chat){
                boolean own=!"NEXUS".equals(m[0]);
                LinearLayout card=box(false);pad(card,16,13);card.setBackground(bg(own?0xff1a3636:PANEL,19));
                add(card,label(m[0],12,own?MINT:LILAC,true),0);TextView text=label(m[1],16,WHITE,false);
                text.setTextIsSelectable(true);if(!own&&m[1].contains("https://")){Linkify.addLinks(text,Linkify.WEB_URLS);text.setLinkTextColor(MINT);}
                add(card,text,6);
                if(!m[2].isEmpty())add(card,action("Выбрать устройство",MINT,SOFT,()->remote.request(m[2])),7);
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(MATCH,WRAP);
                lp.setMargins(dp(own?28:0),dp(9),dp(own?0:16),0);feed.addView(card,lp);
            }
        }
        bottom();
    }
    private String mode(){
        return hub.enabled("local_stt")?"Голос · на телефоне":hub.enabled("cloud_audio")?"Голос · Gemini":"Голос со стика выключен";
    }
    private void update(){
        if(isDestroyed())return;
        boolean running=hub.running(),paired=device.paired(),online=running&&device.online(),challenge=device.hasChallenge();
        String phase=hub.starting?"Запускаю сервер…":!running?"Сервер выключен":device.recording?"Идёт запись":online?"Стик на связи":challenge?"Код на экране стика":paired?"Жду стик":device.waiting()?"Жду подключение":"Привязка приостановлена";
        if(!phase.contentEquals(status.getText()))mark(status,phase,online||challenge?MINT:WHITE);
        link.setText(online?"●   Wi-Fi":running?"●   8765":"2.0");link.setTextColor(running?MINT:MUTED);
        details.setText(!running?"Телефон принимает запросы от стика через точку доступа Wi-Fi.":online?"Wi-Fi  ·  "+device.address:challenge?"Введи код ниже и нажми «Подтвердить код».":paired?"Проверь, что стик вошёл в прежнюю сеть.":device.waiting()?"Как только стик подключится, на нём появится код.":"Включи стик и запроси новый код.");
        start.setText(running?"Остановить сервер":"Запустить сервер");start.setEnabled(!hub.starting);
        bind.setVisibility(running&&challenge?View.VISIBLE:View.GONE);
        again.setVisibility(running&&!paired&&!device.waiting()?View.VISIBLE:View.GONE);
        check.setVisibility(online?View.VISIBLE:View.GONE);forget.setVisibility(paired?View.VISIBLE:View.GONE);
        String warning=hub.failure.isEmpty()?(hub.enabled("tts")?hub.voice.lastTtsError:""):hub.failure;
        mark(serviceNotice,warning,WARN);
        modeBtn.setText(mode());voiceMode.setText(mode()+"\nУдерживай A, говори и отпусти. Для ответа на стике не нужен открытый чат.");
        for(Map.Entry<String,CheckBox> e:switches.entrySet())e.getValue().setChecked(hub.enabled(e.getKey()));
        mark(progress,hub.progress,MINT);
        search.setText(hub.enabled("search")?"Поиск  ·  вкл":"Поиск  ·  выкл");
        search.setTextColor(hub.enabled("search")?MINT:MUTED);
        keyHint.setVisibility(hub.key.isEmpty()?View.VISIBLE:View.GONE);renderChat();
    }
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putInt("page",page);}
    @Override protected void onResume(){super.onResume();hub.voice.foreground=true;hub.listener=this::update;tick.run();}
    @Override protected void onPause(){ui.removeCallbacks(tick);hub.listener=null;hub.voice.foreground=false;super.onPause();}
    @Override protected void onDestroy(){remote.close();ui.removeCallbacksAndMessages(null);super.onDestroy();}
    @Override public void onBackPressed(){if(page!=0)select(0);else super.onBackPressed();}
}
