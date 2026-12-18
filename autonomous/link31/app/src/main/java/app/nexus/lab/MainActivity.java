package app.nexus.lab;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import java.security.*;
import org.json.*;

public final class MainActivity extends Activity {
    private final Capabilities.Gate actions=new Capabilities.Gate();
    int bg,card,ink,muted,accent,onAccent,soft,tint,page=0,current=0,mask=0;
    LinearLayout root,body,nav;
    ScrollView scroll;
    final ExecutorService queue=Executors.newSingleThreadExecutor();
    SharedPreferences store;
    boolean bound,ready,closed,busy,expanded,verified;
    volatile int epoch=0;
    final Lab.Report[] records=new Lab.Report[4];
    int[] order=new int[4];
    double[] readings;
    double[] signal;
    String problem="";
    long runSeed;
    IBinder remote;
    final Controls controls=new Controls(this);
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        if(code==Controls.REQUEST)controls.granted(results);
    }
    final Handler handler=new Handler(Looper.getMainLooper());
    final ServiceConnection link=new ServiceConnection(){
        public void onServiceConnected(ComponentName n,IBinder b){remote=b;ready=true;start(false);}
        public void onServiceDisconnected(ComponentName n){ready=false;remote=null;fail("Исполнитель отключён. Результаты сохранены.");}
        public void onBindingDied(ComponentName n){ready=false;fail("Нужно перезапустить лабораторию.");}
        public void onNullBinding(ComponentName n){ready=false;fail("Не удалось открыть изолированный процесс.");}
    };
    void fail(String msg){if(closed)return;epoch++;busy=false;problem=msg;render();}
    int dp(int d){return Math.round(d*getResources().getDisplayMetrics().density);}
    int color(String family,int grade,int fallback){
        if(Build.VERSION.SDK_INT>=31){
            int id=getResources().getIdentifier("system_"+family+"_"+grade,"color","android");
            if(id!=0)return getColor(id);
        }
        return fallback;
    }
    void palette(){
        boolean d=(getResources().getConfiguration().uiMode&48)==32;
        bg=color("neutral1",d?900:50,d?0xff111514:0xfff3f6f4);
        card=color("neutral2",d?800:0,d?0xff222b29:0xffffffff);
        ink=color("neutral1",d?50:900,d?0xffeef4f1:0xff15201d);
        muted=color("neutral2",d?200:600,d?0xffc1cfca:0xff53615d);
        accent=color("accent1",d?200:600,d?0xff94d6c1:0xff176c58);
        onAccent=color("accent1",d?800:0,d?0xff00382d:0xffffffff);
        soft=color("accent1",d?700:100,d?0xff18503e:0xffb7efd9);
        tint=color("accent1",d?100:900,d?0xffceffea:0xff053e33);
        getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);
        if(!d)getWindow().getDecorView().setSystemUiVisibility(8192|16);
    }
    LinearLayout box(boolean row){LinearLayout l=new LinearLayout(this);l.setOrientation(row?0:1);if(row)l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    GradientDrawable fill(int c,int r){GradientDrawable g=new GradientDrawable();g.setColor(c);g.setCornerRadius(dp(r));return g;}
    void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
    void add(LinearLayout l,View v,int top){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(top);l.addView(v,lp);}
    void flex(LinearLayout l,View v){l.addView(v,new LinearLayout.LayoutParams(0,-2,1));}
    TextView text(String s,int size,int c,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(c);
        t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",0));t.setLineSpacing(0,1.08f);return t;
    }
    TextView btn(String label,boolean primary,Runnable action){
        TextView v=text(label,15,primary?onAccent:tint,true);v.setBackground(fill(primary?accent:soft,26));
        v.setGravity(Gravity.CENTER);v.setMinHeight(dp(52));pad(v,12,10);v.setOnClickListener(x->action.run());return v;
    }
    LinearLayout panel(int color){LinearLayout l=box(false);l.setBackground(fill(color,25));pad(l,19,17);add(body,l,12);return l;}
    void heading(String s){add(body,text(s,31,ink,true),3);}
    void sub(String s){add(body,text(s,14,muted,false),8);}
    void caption(String s){add(body,text(s,14,accent,true),21);}
    void item(String title,String detail,Runnable action){
        LinearLayout l=box(true);l.setBackground(fill(card,18));pad(l,16,14);
        LinearLayout left=box(false);flex(l,left);add(left,text(title,16,ink,true),0);add(left,text(detail,13,muted,false),4);
        if(action!=null){TextView a=text("›",24,accent,false);pad(a,7,0);l.addView(a);l.setOnClickListener(v->action.run());}
        add(body,l,6);
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);palette();store=getSharedPreferences("lab",MODE_PRIVATE);
        root=box(false);root.setBackgroundColor(bg);
        root.setFocusableInTouchMode(true);root.requestFocus();
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,in)->{
            android.graphics.Insets a=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(a.left,a.top,a.right,a.bottom);return in;});
        LinearLayout top=box(true);pad(top,20,11);
        flex(top,text("NEXUS 3.1",22,ink,true));
        TextView badge=text("Симуляция",12,tint,true);badge.setBackground(fill(soft,20));pad(badge,13,7);top.addView(badge);badge.setOnClickListener(v->go(4));TextView opts=text("⚙",25,ink,false);pad(opts,12,3);opts.setContentDescription("Настройки");opts.setOnClickListener(v->{if(!busy)settings();});top.addView(opts);
        add(root,top,0);
        scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);
        try{agent=new Agent(store.getString("world",""));}catch(Exception e){agent=new Agent();agent.auto=false;agent.log("Не удалось прочитать состояние");}
        body=box(false);pad(body,18,8);body.setPadding(dp(18),dp(6),dp(18),dp(26));scroll.addView(body);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));nav=box(true);pad(nav,10,9);add(root,nav,0);
        setContentView(root);render();
        try{bound=bindService(new Intent(this,Sandbox.class).putExtra("owner",android.os.Process.myUid()),link,BIND_AUTO_CREATE);}catch(Exception e){bound=false;}
        if(!bound)fail("Android не запустил изолированный процесс.");
        handler.postDelayed(()->{if(!ready&&!closed)fail("Нет ответа от изолированного процесса.");},12000);
    }
    @Override protected void onDestroy(){if(tts!=null)tts.shutdown();closed=true;epoch++;handler.removeCallbacksAndMessages(null);if(bound)unbindService(link);queue.shutdownNow();super.onDestroy();}
    private final Archive archive=new Archive();
    void start(boolean fresh){
        if(!ready||busy||closed)return;
        final int id=++epoch;busy=true;problem="";render();
        final IBinder b=remote;
        queue.execute(()->{
            try{
                Lab.Runner runner=(s,v)->Sandbox.evaluate(b,s,v);
                String saved=fresh?"":store.getString("bundle","");
                Lab.Report[] next=new Lab.Report[4];int[] rank=new int[4];long seed;
                boolean reuse=!saved.isEmpty();
                if(reuse){
                    JSONObject data=archive.open(saved,store.getString("hash",""));seed=data.getLong("seed");
                    for(int i=0;i<4;i++){
                        Lab.Report r=archive.decode(data.getJSONArray("records").getJSONObject(i));
                        if(r.type<0||r.type>3||next[r.type]!=null)throw new Exception();
                        Lab.Sample[] test=Lab.data(r.type,r.seed^0x5678231a8da4L,Lab.COUNT);
                        r.passed=Lab.score(test,runner.run(r.src,Lab.inputs(test)));
                        if(r.passed!=Lab.COUNT)throw new Exception();
                        next[r.type]=r;rank[i]=r.type;
                    }
                }else{
                    seed=System.currentTimeMillis();int used=0;JSONArray list=new JSONArray();
                    for(int i=0;i<4;i++){
                        int t=Lab.choose(used,seed);rank[i]=t;used|=1<<t;
                        next[t]=Lab.develop(t,seed,runner);list.put(archive.encode(next[t]));
                    }
                    String bundle=new JSONObject().put("seed",seed).put("records",list).toString();
                    if(!store.edit().putString("bundle",bundle).putString("hash",archive.digest(bundle)).commit())throw new Exception();
                }
                final long batch=seed;
                handler.post(()->{if(closed||epoch!=id)return;
                    System.arraycopy(next,0,records,0,4);order=rank;runSeed=batch;verified=reuse;mask=15;busy=false;
                    for(int i=0;i<4;i++)agent.basic[i]=next[i].src;
                    if(agent.rig.results.isEmpty()){agent.rig.results=Rig.selftest();agent.log("Стенд · 10 сценариев выполнены");save();}
                    store.edit().putBoolean("launching",false).apply();
                    go(0);schedule();
                });
            }catch(Exception e){handler.post(()->{if(epoch==id)fail("Проверка не завершена. Непроверенные программы не активированы.");});}
        });
    }
    void showSkill(int t){
        if(busy||!ready||mask!=15||blocked())return;
        current=t;page=5;expanded=false;signal=null;readings=null;measure();scroll.scrollTo(0,0);
    }
    void measure(){
        if(busy||!ready||mask!=15||blocked())return;
        busy=true;int id=++epoch;int t=current;String s=records[t].src;IBinder b=remote;
        queue.execute(()->{
            try{
                Lab.Sample[] frames=Lab.data(t,System.nanoTime(),32);
                double[] out=Sandbox.evaluate(b,s,Lab.inputs(frames));
                if(Lab.score(frames,out)!=frames.length)throw new Exception();
                handler.post(()->{if(closed||epoch!=id)return;signal=out;readings=frames[31].xyz;busy=false;render();});
            }catch(Exception e){handler.post(()->{if(epoch==id)fail("Ошибка контрольного замера. Выполнение остановлено.");});}
        });
    }
    String num(double n){return String.format(Locale.forLanguageTag("ru"),"%.2f",n);}
    View graph(final double[] values){
        View view=new View(this){
            final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c){
                float w=getWidth(),h=getHeight();p.setStrokeCap(Paint.Cap.ROUND);
                double min=0,max=.1;for(double v:values){min=Math.min(v,min);max=Math.max(v,max);}
                float z=(float)(h-10-(h-20)*(0-min)/(max-min));
                p.setColor(tint);p.setAlpha(70);p.setStrokeWidth(2);c.drawLine(0,z,w,z,p);
                p.setStrokeWidth(w/49);
                for(int i=0;i<values.length;i++){
                    float y=(float)(h-10-(h-20)*(values[i]-min)/(max-min));float x=w*(i+.5f)/values.length;
                    p.setColor(tint);p.setAlpha(i==values.length-1?255:105);c.drawLine(x,z,x,y,p);
                }
            }
        };
        view.setMinimumHeight(dp(86));view.setContentDescription("32 виртуальных измерения");return view;
    }
    void runPage(){
        Lab.Report r=records[current];
        heading(Lab.names[current]);sub(Lab.goals[current]);
        LinearLayout l=panel(soft);
        add(l,text(current==0?"Акселерометр  ·  3 оси":"Акселерометр  ·  3 отсчёта",14,tint,true),0);
        if(signal!=null){
            add(l,text(num(signal[31])+" "+Lab.units[current],44,tint,true),7);
            add(l,graph(signal),7);
            add(l,text("x  "+num(readings[0])+"     y  "+num(readings[1])+"     z  "+num(readings[2]),13,tint,true),9);
        }
        add(body,btn("Новый замер",true,this::measure),14);
        item("Проверено  ·  "+r.passed+" из "+Lab.COUNT,"Первый вариант  "+r.first+"/12    ·    Подобрано формул  "+r.attempts,()->go(1));
        item(expanded?"Скрыть код":"Показать код",verified?"Загружен из памяти и проверен":"Синтезирован на телефоне",()->{expanded=!expanded;render();if(expanded)scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));});
        if(expanded){
            LinearLayout c=panel(card);TextView v=text(r.src,15,ink,false);v.setTypeface(Typeface.MONOSPACE);v.setTextIsSelectable(true);add(c,v,0);
            add(c,text("Числовое подмножество Lua. Формула исполняется в отдельном процессе.",13,muted,false),9);
        }
    }

    Agent agent;
    android.speech.tts.TextToSpeech tts;
    boolean canSpeak,visible,editing;
    String stage="Подключаю изолированную среду";
    int detail;
    EditText prompt;
    String draft="";
    static final String[] tabs={"Чат","Эволюция","Навыки","Память","Стик"};
    void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_SHORT).show();}
    boolean blocked(){if(agent.rig.paused){toast("Стенд остановлен. Продолжить можно во вкладке «Стик».");return true;}return false;}
    void save(){
        try{Bridge.persist(store,agent);}
        catch(Exception e){toast("Не удалось сохранить состояние");}
    }
    void tell(String t){agent.log(t);save();}
    void speech(String s){
        if(!store.getBoolean("speak",false))return;
        if(tts==null){
            tts=new android.speech.tts.TextToSpeech(this,status->handler.post(()->{
                if(closed||tts==null)return;
                canSpeak=status==0&&tts.setLanguage(Locale.forLanguageTag("ru-RU"))>=0;
                if(canSpeak)speech(s);else toast("Русский голос недоступен");
            }));
        }else if(canSpeak)tts.speak(s.substring(0,Math.min(450,s.length())),0,null,"answer");
    }
    int generation=Night.generation;
    @Override protected void onResume(){
        super.onResume();visible=true;Bridge.visible=true;Night.foreground=true;
        if(generation!=Night.generation&&!busy){
            generation=Night.generation;
            try{Agent restored=new Agent(store.getString("world",""));System.arraycopy(agent.basic,0,restored.basic,0,4);agent=restored;render();}catch(Exception e){toast("Не удалось прочитать фоновую задачу");}
        }
        schedule();
    }
    @Override protected void onPause(){actions.revoke();visible=false;Bridge.visible=false;handler.removeCallbacks(loop);super.onPause();}
    @Override protected void onStop(){Night.foreground=busy;super.onStop();}
    @Override public void onBackPressed(){if(busy){if(mask==15)cancel();return;}if(page>=5)go(2);else if(page>0)go(0);else super.onBackPressed();}
    void go(int n){
        if(busy)return;
        if(prompt!=null){draft=prompt.getText().toString();prompt=null;}
        page=n;render();scroll.scrollTo(0,0);
        if(n==0&&agent.messages.length()>0)bottom();
    }
    void bottom(){scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));}
    void dialog(String title,String s){
        TextView t=text(s,15,ink,false);t.setTextIsSelectable(true);pad(t,21,17);t.setBackgroundColor(bg);
        ScrollView sv=new ScrollView(this);sv.addView(t);
        new AlertDialog.Builder(this).setTitle(title).setView(sv).setPositiveButton("Закрыть",null).show();
    }
    void confirm(String title,String msg,Runnable action){
        new AlertDialog.Builder(this).setTitle(title).setMessage(msg).setNegativeButton("Отмена",null)
           .setPositiveButton("Подтвердить",(d,k)->{if(!busy)action.run();}).show();
    }
    EditText field(String hint,String value){
        EditText e=new EditText(this);e.setHint(hint);e.setHintTextColor(muted);e.setTextColor(ink);
        e.setTextSize(15);e.setSingleLine(true);e.setBackground(fill(card,17));pad(e,15,14);
        e.setText(value);e.setSaveEnabled(false);e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(1200)});
        return e;
    }
    void pair(String a,Runnable ra,String b,Runnable rb){
        LinearLayout l=box(true);flex(l,btn(a,false,ra));l.addView(new Space(this),dp(8),1);flex(l,btn(b,false,rb));add(body,l,10);
    }
    void code(String value){LinearLayout l=panel(card);TextView t=text(value,14,ink,false);t.setTypeface(Typeface.MONOSPACE);t.setTextIsSelectable(true);add(l,t,0);}
    interface Job {Runnable perform(Lab.Runner runner)throws Exception;}
    Future<?> pending;
    void job(String name,Job j){
        if(busy||!ready||closed)return;
        scroll.scrollTo(0,0);
        int id=++epoch;stage=name;busy=true;render();IBinder b=remote;
        pending=queue.submit(()->{
            try{
                Runnable done=j.perform((src,x)->Sandbox.evaluate(b,src,x));
                handler.post(()->{if(closed||id!=epoch)return;busy=false;done.run();save();render();if(page==0)bottom();schedule();});
            }catch(Exception e){
                String msg=e instanceof Protocol.Problem?e.getMessage():e instanceof IllegalArgumentException?"Проверь числа и допустимый диапазон.":"Не удалось выполнить операцию. Данные не активированы.";
                handler.post(()->{if(closed||id!=epoch)return;busy=false;agent.log("Остановлено · "+msg);save();render();dialog(name,msg);schedule();});
            }
        });
    }
    void cancel(){
        actions.revoke();
        if(pending!=null)pending.cancel(true);epoch++;busy=false;agent.auto=false;agent.rig.paused=true;
        if(tts!=null)tts.stop();tell("Прервано владельцем");go(4);
    }
    final Runnable loop=()->{
        if(!visible||closed||!agent.auto||agent.rig.paused)return;
        if(!Bridge.more(store,agent,false)){schedule();return;}
        if(!busy&&!editing&&mask==15&&ready&&page<=1&&(prompt==null||prompt.length()==0)&&draft.isEmpty())step();
        else schedule();
    };
    void step(){
        try{
            Agent copy=new Agent(agent.save());System.arraycopy(agent.basic,0,copy.basic,0,4);
            job(store.getBoolean("autoMotion",false)&&!Bridge.pending(store)&&Workshop.next(copy)==null?"Получаю данные BLE и проверяю навык":"Проверяю новый навык",vm->{try{Bridge.advance(this,store,copy,vm,false);}catch(InterruptedException stopped){copy.log("Облачный опыт прерван.");}catch(Exception e){copy.auto=false;copy.log("Остановлено · ошибка контрольной проверки");}
                return ()->{agent=copy;};});
        }catch(Exception e){toast("Ошибка сохранения");}
    }
    void schedule(){
        handler.removeCallbacks(loop);
        if(!visible&&!busy)Night.foreground=false;
        if(visible&&!closed&&agent!=null){
            long delay=Bridge.nextCheck(store,agent);
            if(delay>0)handler.postDelayed(loop,delay);
        }
        if(!closed)try{Night.plan(this,agent!=null&&agent.auto&&!agent.rig.paused&&store.getBoolean("night",false));}catch(Exception e){toast("Планировщик Android недоступен");}
    }
    void research(boolean gemini,boolean manual){
        if(blocked())return;
        int seen=agent.learned;long seed=System.currentTimeMillis();
        Forge.Fixture f=Forge.choose(seed,seen);
        if(f==null){toast("Все четыре датчика исследованы");return;}
        job("Исследую · "+f.title,vm->{
            Forge.Result r=Forge.auto(seed,seen,vm,gemini?this::generate:null);
            return ()->install(r,f.kind,manual);
        });
    }
    void install(Forge.Result r,int kind,boolean manual){
        try{
            agent.install(r,kind);
            if(manual){detail=agent.skills.length()-1;page=6;scroll.scrollTo(0,0);}
        }catch(Exception e){toast(e.getMessage());agent.auto=false;}
    }
    String day(){return new java.text.SimpleDateFormat("yyyyMMdd",Locale.ROOT).format(new Date());}
    int usage(){return day().equals(store.getString("day",""))?store.getInt("used",0):0;}
    String key()throws Exception{
        if(!store.getBoolean("online",false))throw new Protocol.Problem("Gemini отключён. Открой настройки.");
        String key=new Vault(this).read("api");
        if(key.isEmpty())throw new Protocol.Problem("Ключ отсутствует");
        if(!Bridge.reserve(this))throw new Protocol.Problem("Лимит запросов исчерпан или действует пауза.");
        return key;
    }
    String generate(String text)throws Exception{
        try{return Network.generate(key(),Protocol.DEFAULT_MODEL,new JSONArray(),text,null,false,false,Forge.instruction);}
        catch(Protocol.Problem ex){limit(ex);throw ex;}
    }
    void limit(Protocol.Problem x){if(x.getMessage().contains("Лимит"))store.edit().putLong("pause",System.currentTimeMillis()+3600000).apply();}
    void settings(){
        editing=true;
        LinearLayout l=box(false);l.setBackgroundColor(bg);pad(l,20,16);
        boolean online=store.getBoolean("online",false);
        add(l,text("Gemini · "+usage()+" из 10 обращений сегодня",16,ink,true),0);
        add(l,text("По умолчанию всё работает локально. Для облака используй проект Free Tier без биллинга. 10 запросов — лимит приложения. Тариф аккаунта оно не проверяет.",14,muted,false),8);
        EditText e=field(online?"Ключ сохранён · оставить пустым":"Ключ Gemini API","");
        e.setInputType(129);e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        add(l,e,12);
        add(l,text("По запросу Gemini получает вопрос или учебные примеры. Для авторазработки отдельно разрешается отправка выбранных показаний, прошлых целей и этапов отказа. Оценки и счётчики применений хранятся на телефоне. Заметки остаются на телефоне.",14,muted,false),10);
        CheckBox speak=new CheckBox(this);speak.setText("Озвучивать ответы через Android");speak.setTextColor(ink);speak.setChecked(store.getBoolean("speak",false));add(l,speak,8);
        ScrollView sv=new ScrollView(this);sv.addView(l);
        AlertDialog d=new AlertDialog.Builder(this).setTitle("Настройки").setView(sv).setPositiveButton("Сохранить",null)
        .setNegativeButton("Закрыть",null).setNeutralButton(online?"Удалить ключ":null,(x,k)->{
            try{new Vault(this).save("api","");Bridge.discard(store,false);store.edit().putBoolean("online",false).putBoolean("discovery",false).putBoolean("nightCloud",false).apply();go(page);}catch(Exception ex){toast("Ошибка хранилища");}
        }).create();
        d.setOnDismissListener(x->{editing=false;schedule();});d.show();
        d.getButton(-1).setOnClickListener(v->{
            try{
                String secret=e.getText().toString().trim();
                if(!secret.isEmpty()){Protocol.model(secret,Protocol.DEFAULT_MODEL);new Vault(this).save("api",secret);Bridge.discard(store,false);}
                store.edit().putBoolean("online",online||!secret.isEmpty()).putBoolean("speak",speak.isChecked()).apply();
                d.dismiss();go(page);
            }catch(Exception ex){toast("Проверь формат ключа и доступность Android Keystore");}
        });
    }
    void voice(){
        if(agent.rig.paused){toast("Сначала возобнови работу стенда");return;}
        Intent i=new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,"free_form");
        i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE,"ru-RU");
        i.putExtra(android.speech.RecognizerIntent.EXTRA_PREFER_OFFLINE,true);
        try{startActivityForResult(i,15);}catch(Exception e){dialog("Голос","Распознавание Android недоступно. Введи команду текстом.");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(controls.updates.result(request,result,data))return;
        if(request==84){
            String export=proposal;proposal=null;
            if(result==RESULT_OK&&data!=null&&data.getData()!=null&&export!=null){
                android.net.Uri uri=data.getData();
                queue.submit(()->{
                    try(java.io.OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                        out.write(export.getBytes(java.nio.charset.StandardCharsets.UTF_8));out.flush();
                    }catch(Exception e){handler.post(()->toast("Не удалось сохранить предложение"));return;}
                    handler.post(()->toast("Предложение сохранено"));
                });
            }else if(result==RESULT_OK)toast("Повтори экспорт после перезапуска");
            return;
        }
        if((request==71||request==72)&&result==RESULT_OK&&data!=null&&data.getData()!=null){
            backup(data.getData(),request==71);return;
        }
        if(request==15&&result==RESULT_OK&&data!=null){
            ArrayList<String> words=data.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);
            if(words!=null&&!words.isEmpty()&&ready&&!busy){go(0);ask(words.get(0),false);}
        }
    }
    void ask(String raw,boolean cloud){
        String q=raw.trim();if(q.isEmpty()){toast("Введи вопрос");return;}
        if(q.equalsIgnoreCase("стоп")&&!cloud)stopService(new Intent(this,app.nexus.mobile.GatewayService.class));
        if(q.length()>1200||q.startsWith("AIza")){toast("Проверь ввод. Ключи вводятся в настройках.");return;}
        if(!cloud&&controls.chat(q))return;
        draft="";prompt=null;
        if(cloud&&blocked())return;
        final String snapshot;
        try{snapshot=agent.save();}catch(Exception ex){return;}
        job(cloud?"Запрос к Gemini":"Выполняю локально",vm->{
            Agent copy=new Agent(snapshot);System.arraycopy(agent.basic,0,copy.basic,0,4);
            String answer;
            if(cloud){
                try{answer=Network.ask(key(),Protocol.DEFAULT_MODEL,new JSONArray(),q,null,false);}
                catch(Protocol.Problem e){limit(e);throw e;}
            }else{
                copy.nightReport=Bridge.report(store);answer=copy.local(q,vm);
                if(answer==null)answer="Локальная команда не найдена. Напиши «Помощь», добавь навык или отправь вопрос через кнопку Gemini.";
            }
            String response=answer.length()>4000?answer.substring(0,4000):answer;
            copy.answer(q,response);
            return ()->{agent=copy;speech(response);};
        });
    }
    void home(){
        int n=agent.messages.length();
        if(n==0){
            heading("Чем помочь?");
            sub("Экспериментальная сборка · M5StickC Plus2");
            item("Первая установка на стик","USB-OTG · проверка, резервная копия и прошивка",()->startActivity(new Intent(this,app.nexus.mobile.MainActivity.class)));
            item("Стик и пульт","Bluetooth · гироскоп · ИК · обновления",()->go(4));
            item("Самостоятельное обучение",store.getBoolean("online",false)?"Выбери источник и разреши опыты в «Эволюции»":"Настрой Gemini и включи опыты в «Эволюции»",()->{if(store.getBoolean("online",false))go(1);else settings();});
            sub("Виртуальный M5StickC Plus2");
            LinearLayout l=panel(soft);
            add(l,text(agent.rig.paused?"Пауза":!Bridge.more(store,agent,false)?"Нет активных опытов":agent.auto?"Изучаю стенд":"Стенд готов",22,tint,true),1);
            add(l,text((4+agent.skills.length())+" навыков   ·   "+Integer.bitCount(agent.learned)+" из 4 калибровок",14,tint,false),7);
            LinearLayout wave=box(true);wave.setGravity(Gravity.CENTER);pad(wave,0,13);
            for(int i=0;i<19;i++){View bar=new View(this);bar.setBackground(fill(accent,6));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(6),dp((int)(7+Math.abs(Math.cos(i*.81))*Math.sin(i*Math.PI/18)*49)));lp.setMargins(dp(2),0,dp(2),0);wave.addView(bar,lp);}
            add(l,wave,4);l.setOnClickListener(v->go(1));
            caption("Попробуй команду");
            item("Выключи телевизор","ИК · виртуальный пульт",()->ask("Выключи телевизор",false));
            item("Чему ты научился?","Открыть отчёт в чате",()->ask("Чему ты научился?",false));
        }else{
            for(int i=0;i<n;i++){
                JSONArray pair=agent.messages.optJSONArray(i);
                TextView q=text(pair.optString(0),15,tint,false);
                q.setBackground(fill(soft,20));pad(q,15,12);q.setTextIsSelectable(true);q.setGravity(Gravity.END);add(body,q,14);
                TextView resp=text(pair.optString(1),15,ink,false);resp.setTextIsSelectable(true);pad(resp,6,6);add(body,resp,6);
            }
        }
        prompt=field("Команда или вопрос",draft);prompt.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEND);
        prompt.setOnEditorActionListener((v,id,e)->{if(id==4){ask(v.getText().toString(),false);return true;}return false;});add(body,prompt,18);
        pair("Голос",this::voice,"Отправить",()->ask(prompt.getText().toString(),false));
        if(store.getBoolean("online",false))add(body,btn("Спросить Gemini",true,()->ask(prompt.getText().toString(),true)),8);
        sub("Локальные команды · «Помощь». Голосовой ввод использует системную службу Android.");
        if(n>0)add(body,btn("Очистить чат",false,()->confirm("Очистить чат?","Навыки и заметки сохранятся.",()->{agent.messages=new JSONArray();agent.rig.display="Стик готов";save();go(0);})),12);
    }

    void taskList(boolean readyOnly){
        caption(readyOnly?"Текстовые программы":"Задачи из чата");
        item("Как научить новой команде","Три примера → проверка → запуск без сети",()->dialog("Пример для чата","Отправь по одному сообщению.\n\nМетка: Синий Дом => синий-дом\nМетка: Умный Стик => умный-стик\nМетка: Мой Первый День => мой-первый-день\n\nПри включённом авторазвитии дождись проверки в чате. Затем напиши «Метка: Новая Идея».\n\nНазвание и примеры сохраняются отдельно от истории. Не вводи пароли и личные данные."));
        for(int i=0;i<agent.tasks.length();i++){
          int index=i;JSONObject t=agent.tasks.optJSONObject(i);if(t==null||readyOnly&&!t.has("code"))continue;
          String name=t.optString("name");int count=t.optJSONArray("examples").length();
          item(name,t.has("code")?"Доступен · "+t.optString("code"):count<3?"Примеров "+count+" из 3":t.optBoolean("attempted")?t.optString("status"):"Ожидает проверки",()->{
            String info="Запросов до обучения · "+t.optInt("hits")+"\nПримеров · "+count+"\nПопыток · "+t.optInt("tries")+"\n"+t.optString("status")+"\n"+t.optString("code")+"\n"+t.optString("hash")+"\n\n"+t.optJSONArray("examples").toString();
            AlertDialog.Builder d=new AlertDialog.Builder(this).setTitle(name).setMessage(info).setNegativeButton("Закрыть",null)
              .setNeutralButton("Удалить",(v,k)->confirm("Удалить задачу?","Программа и примеры удалятся. История чата остаётся.",()->{agent.tasks.remove(index);save();render();schedule();}));
            if(count>=3&&!agent.rig.paused)d.setPositiveButton(store.getBoolean("online",false)?"Gemini":"Проверить",(v,k)->{
                if(store.getBoolean("online",false))confirm("Отправить примеры?","До двух запросов. Последний пример остаётся на телефоне.",()->trainText(index,true));
                else trainText(index,false);
            });
            d.show();
          });
        }
    }
    void trainText(int index,boolean cloud){
        if(blocked())return;
        try{
          Agent copy=new Agent(agent.save());System.arraycopy(agent.basic,0,copy.basic,0,4);
          job("Проверяю текстовую программу",vm->{
            Workshop.learn(copy,copy.tasks.getJSONObject(index),cloud?data->{
              try{return Network.generate(key(),Protocol.DEFAULT_MODEL,new JSONArray(),data,null,false,false,Workshop.policy);}
              catch(Protocol.Problem ex){limit(ex);throw ex;}
            }:null);
            return ()->{agent=copy;toast(copy.tasks.optJSONObject(index).optString("status"));};
          });
        }catch(Exception e){toast("Не удалось открыть задачу");}
    }
    String proposal;
    void prepareBuild(){
        if(blocked())return;
        try{
            JSONObject plan=ReleasePlan.inspect(agent);
            if(plan==null){dialog("Нет новых модулей","Нужен проверенный текстовый навык с уникальным набором операций. Встроенные модули сохраняются.");return;}
            confirm("Сохранить предложение?",ReleasePlan.summary(plan)+"\n\nФайл содержит названия, операции и хеши. Примеры, чат и ключи остаются на телефоне. Для установки понадобится сборка и подтверждение.",()->{
                proposal=plan.toString();
                try{startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"proposal.json"),84);}
                catch(Exception e){proposal=null;toast("Нет приложения для выбора файла");}
            });
        }catch(Exception e){toast("Проверка отклонена");}
    }
    void rate(JSONObject s,int value){
        if(busy)return;
        try{Experience.vote(s,value);save();render();}catch(Exception e){toast("Оценка не сохранена");}
    }
    void evolution(){
        heading("Эволюция");
        boolean enabled=store.getBoolean("discovery",false);
        item("Утренний отчёт","Фоновая работа с 22:00 до 08:00 по времени телефона",()->dialog("Итоги ночи",Bridge.report(store)));
        if(Bridge.pending(store)){
            String progress=ResearchRun.status(store.getString(Bridge.RUN,""));
            item("Незавершённый опыт",progress+" Нажми для управления.",()->confirm("Отменить опыт?", "Сохранённые ответы будут удалены. Расход запросов сохранится.",()->{
                Bridge.discard(store,false);tell("Владелец отменил опыт");render();schedule();
            }));
        }
        caption("Самостоятельный разработчик");
        controls.evolution();
        if(store.getString("motion","").isEmpty()&&!store.getBoolean("autoMotion",false))item("Следующее исследование","Почему агент отдаёт предпочтение этим источникам",()->dialog("Приоритеты источников",agent.experience.summary(agent)));
        item("История исследований","Результаты, причины отказа и сроки повторов",()->dialog("Опыты",agent.experience.log(System.currentTimeMillis())));
        sub("Gemini выбирает задачу по выбранному источнику. Код и эталон создаются в разных запросах. До 4 запросов в день из общего лимита 10. Незавершённый опыт хранится до трёх суток.");
        item(enabled?"Самостоятельный выбор цели · включён":"Разрешить выбор цели с Gemini",
          enabled?"Нажми для отключения":"Выбранный источник · без управления техникой",()->{
            if(enabled){Bridge.discard(store,false);store.edit().putBoolean("discovery",false).putBoolean("nightCloud",false).apply();render();schedule();return;}
            if(!store.getBoolean("online",false)){toast("Сначала сохрани ключ Gemini в настройках");return;}
            confirm("Включить самостоятельные опыты?","Gemini получит описание и примеры выбранных сигналов, прошлые цели агента, этапы отказа и при исправлении его код. Не более четырёх запросов в сутки на опыты. Работа в фоне включается отдельно.",()->{
               store.edit().putBoolean("discovery",true).apply();agent.auto=true;tell("Разрешены облачные опыты");render();schedule();
            });
          });
        if(enabled)sub(!agent.auto||agent.rig.paused?"Авторазвитие на паузе":!agent.rig.connected?"Нет связи с виртуальным стендом":Bridge.pending(store)?(Bridge.ready(store,agent,false)?"Продолжу с сохранённого этапа":"Опыт сохранён. Ожидаю повтора или обновления лимита."):Bridge.today().equals(store.getString("experimentDate",""))?"Сегодня опыт уже запускался. Результат смотри в журнале.":Bridge.ready(store,agent,false)?"Ожидаю запуска опыта":"Проверь ключ, место в каталоге и доступный лимит.");
        for(int i=0;i<agent.skills.length();i++){
            final int index=i;
            JSONObject skill=agent.skills.optJSONObject(i);
            if(skill!=null&&skill.has("discovery"))item(skill.optString("title"),skill.optInt("faults")>=3?"Карантин":"Цель, проверка и запуск",()->{detail=index;go(6);});
        }
        controls.tools.developer();
        item("Экспорт модуля",ReleasePlan.status(agent),this::prepareBuild);
        item("Встроенные модули · "+Builtins.rules.length,"Программы этой сборки и их код",()->{
            StringBuilder sb=new StringBuilder("В чате — «Модуль инициалы Иван Петров». Через шлюз добавь слово «Навык» в начале.\n");
            for(String[] r:Builtins.rules)sb.append("\n").append(r[0]).append("  ·  ").append(r[1]);
            dialog("Встроенные модули",sb.toString());
        });
        taskList(false);
        boolean night=store.getBoolean("night",false);
        item("Фон на зарядке · "+(night?"включён":"выключен"),"На зарядке выполняются локальные задачи. С разрешением Gemini — до одного нового запроса за фоновый запуск.",()->{
          store.edit().putBoolean("night",!night).apply();schedule();render();});
        if(enabled&&night){
            boolean nc=store.getBoolean("nightCloud",false);
            item("Gemini на зарядке · "+(nc?"разрешён":"отключён"),"Тот же суточный лимит, что и при открытом приложении",()->{
                if(nc){store.edit().putBoolean("nightCloud",false).apply();render();schedule();}
                else confirm("Разрешить фоновые обращения к Gemini?","Во время зарядки приложение сможет отправлять примеры выбранных показаний, цели агента и этапы отказа, даже когда экран выключен.",()->{store.edit().putBoolean("nightCloud",true).apply();render();schedule();});
            });
        }
        caption("Заданные упражнения · симуляция");
        sub("Светильник BLE · "+(Research.find(agent,-3)==null?"не изучен":"изучен")+"    Уровень · "+(Research.find(agent,-2)==null?"не изучен":"изучен"));
        LinearLayout l=panel(soft);
        int n=Integer.bitCount(agent.learned);
        add(l,text(n+" из 4",32,tint,true),0);
        add(l,text("Виртуальные датчики откалиброваны",15,tint,false),3);
        add(l,text("Выбор по наибольшей ошибке. По 12 обучающих и 64 контрольных замера на датчик.",14,tint,false),13);
        sub("Базовые навыки · 160 проверок. "+(verified?"Повторный запуск из памяти.":"Формулы рассчитаны на телефоне."));
        if(!agent.rig.paused){
            if(n<4){
                add(body,btn("Исследовать следующий датчик",true,()->research(false,true)),12);
                if(store.getBoolean("online",false))add(body,btn("Разработать с Gemini",false,()->confirm("Отправить примеры?","До трёх обращений к Gemini. Если формула не подойдёт, запустится локальный подбор.",()->research(true,true))),9);
            }
            add(body,btn(agent.auto?"Остановить авторазвитие":"Включить авторазвитие",false,()->{agent.auto=!agent.auto;tell(agent.auto?"Авторазвитие включено":"Авторазвитие на паузе");render();schedule();}),9);
        }
        sub("Дневной запуск на экранах чата и эволюции. Фоновый запуск на зарядке зависит от планировщика Android.");
        caption("Журнал");
        for(int i=agent.events.length()-1;i>=Math.max(0,agent.events.length()-20);i--){
            String e=agent.events.optString(i);
            item(e.substring(Math.min(15,e.length())),e.substring(0,Math.min(12,e.length())),null);
        }
        add(body,btn("Повторить базовые испытания",false,()->{if(!blocked())start(true);}),14);
    }
    void skills(){
        heading("Навыки");sub("Выполняются на телефоне без интернета.");
        taskList(true);
        add(body,btn("Обучить по примерам",true,()->{if(!blocked())go(7);}),14);
        caption("Сцены");
        sub(agent.auto?"Повтори в чате пару команд дважды, например «Выключи ТВ» и «Лампа 35%». Я проверю сочетание на стенде и сохраню его.":"Включи авторазвитие, чтобы запоминать пары команд.");
        for(int i=agent.scenes.length()-1;i>=0;i--){
            final int index=i,id=agent.scenes.optInt(i);
            item("Сцена "+id,agent.scene(id),()->new AlertDialog.Builder(this).setTitle("Сцена "+id)
                .setMessage(agent.scene(id)+"\n\nIR → TV "+(id>101?"ON":"OFF")+"\nBLE → LIGHT "+((id-1)%101)+"%")
                .setPositiveButton("Запустить",(d,k)->{if(!busy){String reply=agent.play(id);deviceAction(reply);toast(reply);}})
                .setNeutralButton("Удалить",(d,k)->{if(!busy){agent.scenes.remove(index);for(int j=agent.seen.length()-1;j>=0;j--)if(agent.seen.optInt(j)==id)agent.seen.remove(j);tell("Сцена удалена");render();}})
                .setNegativeButton("Назад",null).show());
        }
        caption("Полученные программы");
        if(agent.skills.length()==0)sub("В разделе «Эволюция» можно запустить исследование датчиков.");
        for(int i=agent.skills.length()-1;i>=0;i--){
            final int k=i;JSONObject s=agent.skills.optJSONObject(i);
            item(s.optString("title"),s.optString("via")+" · "+s.optInt("passed")+" контр.",()->{detail=k;go(6);});
        }
        caption("Базовые программы");for(int t:order)item(Lab.names[t],Lab.goals[t],()->showSkill(t));
    }
    void examples(){
        heading("Новый навык");sub("Дай название и от 3 до 32 примеров. В каждой строке три входа и результат. Последняя строка останется для независимой проверки.");
        EditText name=field("Название","Площадь"),rows=field("x y z = результат","2 3 0 = 6\n5 6 0 = 30\n7 2 0 = 14\n4 5 0 = 20");
        rows.setSingleLine(false);rows.setMinLines(5);rows.setGravity(Gravity.TOP);rows.setTypeface(Typeface.MONOSPACE);
        add(body,name,14);add(body,rows,10);
        add(body,btn("Пример с условием · движение",false,()->{
            name.setText("Движение");rows.setText("-9 0 0 = 1\n-3 0 0 = 0\n0 0 0 = 0\n4 0 0 = 0\n6 0 0 = 1\n8 0 0 = 1\n-7 0 0 = 1");
        }),8);
        add(body,btn("Подобрать на телефоне",true,()->createSkill(name,rows,false)),12);
        if(store.getBoolean("online",false))add(body,btn("Написать с Gemini",false,()->confirm("Отправить примеры?","Название и учебные строки будут отправлены модели. До трёх запросов, затем локальный подбор.",()->createSkill(name,rows,true))),10);
        sub("В примере движения 1 означает движение, 0 — покой. Первое число задаёт сигнал. Это учебные данные без подключения датчика. Проверка на одном отложенном примере не гарантирует точность вне выборки.");
    }
    void createSkill(EditText name,EditText rows,boolean useModel){
        if(blocked())return;
        try{
            Forge.Set s=Forge.Set.parse(name.getText().toString(),rows.getText().toString());
            for(String old:Lab.names)if(s.title.equalsIgnoreCase(old))throw new Protocol.Problem("Название занято");
            job("Обучаю по примерам",vm->{
                Forge.Result r=Forge.custom(s,vm,useModel?this::generate:null);
                return ()->install(r,-1,true);
            });
        }catch(Exception e){toast(e instanceof Protocol.Problem?e.getMessage():"Проверь формат чисел");}
    }
    void proposeAction(JSONObject skill){
        if(busy||blocked())return;
        Agent owner=agent;
        job("Сверяю действие с эталоном",vm->{
            Capabilities.Proposal proposal=actions.preview(owner,skill,vm,android.os.SystemClock.elapsedRealtime());
            return ()->{
                if(!visible||owner!=agent){actions.revoke();return;}
                new AlertDialog.Builder(this).setTitle("Виртуальный стенд")
                  .setMessage(proposal.summary+"\n\nОдно действие. Подтверждение действует 30 секунд. Реальные устройства не затрагиваются.")
                  .setNegativeButton("Отмена",(dialog,id)->actions.revoke())
                  .setOnCancelListener(dialog->actions.revoke())
                  .setPositiveButton("Выполнить один раз",(dialog,id)->{
                     if(!visible||busy){actions.revoke();return;}
                     try{
                        String outcome=actions.accept(agent,proposal,android.os.SystemClock.elapsedRealtime(),false);
                        save();render();dialog("Результат симуляции",outcome);
                     }catch(Exception e){toast(e instanceof Protocol.Problem?e.getMessage():"Повтори проверку");}
                  }).show();
            };
        });
    }
    void details(){
        JSONObject s=agent.skills.optJSONObject(detail);if(s==null){go(2);return;}
        heading(s.optString("title"));
        sub(s.optString("via")+" · "+s.optInt("cloud")+" запросов Gemini");
        LinearLayout c=panel(soft);
        add(c,text(s.optInt("faults")>=3?"Карантин":"Проверка пройдена",20,tint,true),0);
        JSONObject proof=s.optJSONObject("discovery");
        if(proof!=null){
            JSONObject goal=proof.optJSONObject("plan");
            sub(goal.optString("goal"));
            if(proof.has("observed"))sub("Инициатор · "+proof.optString("initiator")+"\nКонтрольный пример · "+proof.optString("observed"));
            sub(Experience.stats(s));
            pair(s.optInt("vote")==1?"✓ Полезно":"Полезно",()->rate(s,1),s.optInt("vote")==-1?"✓ Не пригодилось":"Не пригодилось",()->rate(s,-1));
            sub("Повторное нажатие снимает оценку. Предпросмотры и самопроверки не учитываются.");
            try{
                Capabilities.Output output=Capabilities.output(goal);
                sub("Выход · "+output.title+" · "+output.domain);
                if(output!=Capabilities.Output.READ){
                    add(body,btn("Предпросмотр действия",true,()->proposeAction(s)),10);
                    sub("Запуск из чата только вычисляет значение. Для изменения стенда подтверди действие здесь.");
                }
            }catch(Exception e){sub("Выход недоступен");}
            item("Что проверял агент",goal.optString("feed")+" · "+goal.optString("unit"),()->dialog("Условия и проверка",goal.optString("spec")+"\n\nЭталон от той же модели в отдельном запросе\n"+proof.optJSONObject("review").optString("code")+"\n\nИсправление\n"+(proof.optString("failure").isEmpty()?"Не понадобилось":proof.optString("failure"))+"\n\nКонтроль · 64 наблюдения и 32 числовых пробы."));
            if(s.optJSONObject("discovery")!=null&&s.optJSONObject("discovery").has("motion"))item("Измерить через Bluetooth","Применить навык к свежим показаниям стика",()->controls.capture(s,false));else add(body,btn("Получить показание со стенда",true,()->{if(!blocked()){go(0);ask(s.optString("title"),false);}}),10);
        }
        JSONObject exp=s.optJSONObject("experiment");
        if(exp!=null){
            sub("Учебный сигнал. Введи три числа в чате, например «"+s.optString("title")+" 3 4 1». Ответ 1 означает, что условие выполнено.");
            item("Почему выбран этот сигнал","Решение агента и контрольный пример",()->dialog("Ход опыта",exp.optString("reason")+"\n\nПервый вариант\n"+exp.optString("draft")+"\n\nПроверка ошибки\n"+exp.optString("example")+"\n\nКонтрольный пример\n"+exp.optString("outcome")));
            item("Независимые проверки","96 строк и хеш набора",()->dialog("Контроль",exp.optString("tests")+"\nSHA-256 · "+exp.optString("suite")));
        }
        if(s.optInt("kind")==-2)sub("Команда в чате — «Уровень 1 0 1». Три оси ускорения дают угол наклона в градусах.");
        if(s.optInt("kind")==-3)sub("Команда в чате — «Светильник 35%». Формула ниже переводит проценты в код BLE.");
        add(c,text("До исправления  "+s.optInt("initial")+"/"+s.optInt("train")+"\nПосле  "+s.optInt("train")+"/"+s.optInt("train")+"\nКонтроль  "+s.optInt("passed")+"/"+s.optInt("passed"),15,tint,false),9);
        EditText row=field("x y z","3 4 1");add(body,row,14);
        
        add(body,btn("Выполнить без сети",true,()->{
            if(blocked())return;
            try{
                double[] v=Agent.parse(row.getText().toString());
                job("Выполняю формулу",vm->{
                    double y=Agent.run(s,v,vm);return ()->{agent.rig.display=s.optString("title")+" · "+Forge.num(y);dialog("Результат",agent.rig.display+"\n\nДля входа "+Arrays.toString(v));};
                });
            }catch(Exception ex){toast("Укажи три числа через пробел");}
        }),7);
        caption("Исходный код · числовое подмножество Lua");code(s.optString("src"));
        item("Наблюдения","Обучающие данные и версия",()->dialog("Примеры",s.optString("rows")+"\nSHA-256 · Base64\n"+s.optString("hash")));
        add(body,btn("Удалить навык",false,()->confirm("Удалить навык?","При удалении калибровки авторазвитие приостановится.",()->{
            try{agent.remove(detail);save();go(2);}catch(Exception e){toast("Ошибка удаления");}
        })),13);
    }
    void pick(boolean export){
       Intent i=new Intent(export?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT);
       i.addCategory(Intent.CATEGORY_OPENABLE);i.setType(export?"application/octet-stream":"*/*");
       if(export)i.putExtra(Intent.EXTRA_TITLE,"NEXUS.nxs");
       try{startActivityForResult(i,export?71:72);}catch(Exception e){toast("Файловый менеджер недоступен");}
    }
    void backup(android.net.Uri uri,boolean export){
       EditText pass=field("Пароль от 10 до 128 символов","");pass.setInputType(129);pass.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
       pass.setTextColor(Color.BLACK);pass.setHintTextColor(Color.DKGRAY);
       new AlertDialog.Builder(this).setTitle(export?"Зашифровать копию":"Заменить память из копии?")
        .setMessage(export?"Сохраняются навыки, журнал, заметки и состояние стенда. Сохрани пароль отдельно.":"Текущая память и чат будут заменены после проверки. Ключ Gemini сохранится.")
        .setView(pass).setNegativeButton("Отмена",null).setPositiveButton(export?"Сохранить":"Заменить",(d,k)->{
          char[] pw=pass.getText().toString().toCharArray();pass.setText("");
          if(pw.length<10||pw.length>128){toast("Нужен пароль от 10 до 128 символов");return;}
          job("Проверяю копию",vm->{
            try{
              if(export){
                byte[] buf=Snapshot.pack(agent,pw);
                try(java.io.OutputStream out=getContentResolver().openOutputStream(uri,"wt")){out.write(buf);}
                return ()->toast("Копия сохранена");
              }
              java.io.ByteArrayOutputStream buf=new java.io.ByteArrayOutputStream();
              try(java.io.InputStream in=getContentResolver().openInputStream(uri)){
                byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(n==0||buf.size()+n>Snapshot.LIMIT)throw new java.io.IOException();buf.write(b,0,n);}
              }
              Agent fresh=Snapshot.unpack(buf.toByteArray(),pw,vm);System.arraycopy(agent.basic,0,fresh.basic,0,4);
              return ()->{Bridge.discard(store,true);agent=fresh;draft="";page=3;toast("Копия восстановлена. Стенд на паузе.");};
            }catch(Exception e){throw new Protocol.Problem(export?"Не удалось записать копию":"Проверь пароль и файл. Память не заменена.");}
            finally{Arrays.fill(pw,(char)0);}
          });
        }).show();
    }
    void memory(){
        heading("Память");
        item("Очистить опыт агента","Последние 80 опытов за 90 дней, оценки и статистика запусков",()->confirm("Очистить опыт?","Будут удалены фоновые отчёты и незавершённый опыт. Снимутся паузы на повтор исследований. Навыки, их описания и общий журнал останутся. Суточный лимит сохранится.",()->{
            Bridge.discard(store,true);agent.experience.clear(agent);save();render();schedule();
        }));
        item("Снимок и восстановление","Безопасный запуск · управление памятью",()->{
            if(busy)return;
            stopService(new Intent(this,app.nexus.mobile.GatewayService.class));
            agent.auto=false;save();Night.plan(this,false);
            startActivity(new Intent(this,Start.class).putExtra("safe",true));finish();
        });
        sub("Локальная память приложения. Заметки не отправляются в Gemini.");
        pair("Создать копию",()->pick(true),"Восстановить",()->pick(false));
        sub("Файл .nxs защищён паролем. Чат и ключ Gemini исключены.");
        EditText note=field("Новая заметка","");add(body,note,15);
        add(body,btn("Запомнить",true,()->{String t=note.getText().toString().trim();if(!t.isEmpty()){agent.remember(t);save();go(3);}}),8);
        caption("Заметки · "+agent.notes.length());
        if(agent.notes.length()==0)sub("Можно также сказать «Запомни купить бумагу».");
        for(int i=agent.notes.length()-1;i>=0;i--){int k=i;item(agent.notes.optString(i),"Удалить запись",()->confirm("Удалить заметку?","Также удалятся реплики с её точным текстом. Ранее созданные копии останутся.",()->{try{agent.forget(k);save();go(3);}catch(Exception e){toast("Ошибка удаления");}}));}
        caption("Опыт");item("Проверенные формулы","4 базовые · "+agent.skills.length()+" новых",()->go(2));
        item("Журнал стенда",agent.events.length()+" событий",()->go(1));
        item("Сбросить симуляцию","Удалить чат, заметки и созданные навыки",()->confirm("Начать заново?","Данные симуляции будут удалены. Ключ и лимит Gemini сохранятся.",()->{
            Bridge.discard(store,true);agent=new Agent();store.edit().remove("world").remove("bundle").remove("hash").apply();mask=0;page=0;draft="";start(true);
        }));
    }
    final Bench virtual=new Bench();
    void simulateUpdate(int fault){
        try{deviceAction(Bench.update(agent.rig,fault));}catch(Exception e){toast("Проверка отклонена");}
    }
    void pairTest(){
        String pin=virtual.issue("PLUS2",SystemClock.elapsedRealtime());
        EditText code=field("6 цифр","");code.setTextColor(Color.BLACK);code.setInputType(2);
        new AlertDialog.Builder(this).setTitle("Виртуальный стик · "+pin).setMessage("Тест привязки. Код действует две минуты.").setView(code)
        .setPositiveButton("Проверить",(d,k)->deviceAction(virtual.pair("PLUS2",code.getText().toString(),SystemClock.elapsedRealtime())?"Тестовая привязка выполнена":"Код неверный или истёк. Запроси новый."))
        .setNegativeButton("Отмена",null).show();
    }
    void deviceAction(String msg){agent.rig.display=msg;tell(msg);render();}
    void calibrateBench(){
        if(busy||blocked())return;
        if(!agent.rig.connected){toast("Включи связь на виртуальном стенде");return;}
        try{
            Agent copy=new Agent(agent.save());System.arraycopy(agent.basic,0,copy.basic,0,4);
            job("Определяю оси акселерометра",vm->{
                Instruments.discover(copy,new SensorBench(copy.boardId),vm);
                return ()->{agent=copy;if(copy.probeFailed)toast("Проверка отклонена. Подробности в журнале.");};
            });
        }catch(Exception e){toast("Не удалось открыть стенд");}
    }
    boolean expandSimulator;
    void device(){
        Rig r=agent.rig;
        heading("Стик");
        add(body,btn("Остановить шлюз Wi-Fi",false,()->{boolean stopped=stopService(new Intent(this,app.nexus.mobile.GatewayService.class));toast(stopped?"Останавливаю шлюз":"Шлюз уже выключен");}),8);
        item("Настройки стика","M5StickC Plus2 · установка по USB, Wi-Fi и голос",()->startActivity(new Intent(this,app.nexus.mobile.MainActivity.class)));
        item("Пульт для техники","Bluetooth телефона · кнопки ТВ и службы BLE",()->startActivity(new Intent(this,app.nexus.mobile.MainActivity.class).putExtra("showRemote",true)));
        controls.stick();
        item(expandSimulator?"Скрыть симулятор":"Виртуальный стенд","Тестовые кнопки и обновления без связи с оборудованием",()->{expandSimulator=!expandSimulator;render();});
        if(!expandSimulator&&!agent.rig.paused&&agent.rig.connected)return;
        caption("Виртуальный стенд");
        item("Возможности агента","Доступные источники и действия",()->{
            StringBuilder t=new StringBuilder("Входы\n");
            for(Discovery.Feed f:Discovery.feeds(agent))t.append(f.description()).append("\n");
            t.append("\nВыходы\n");
            for(Capabilities.Output o:Capabilities.Output.values())if(o.available(agent.rig))t.append(o.title).append(" · ").append(o.domain).append("\n");
            if(agent.rig.paused||!agent.rig.connected)t.append("Стенд отключён.");
            else if(!agent.rig.known)t.append("Состояние ТВ неизвестно. ИК заблокирован.");
            dialog("Симуляция",t.toString());
        });
        JSONObject profile=agent.profile;
        if(profile==null||agent.probeFailed){
            item("Изучить акселерометр",agent.probeFailed?"Проверка отклонена. Повторить калибровку":"Шесть положений · три неизвестные оси",this::calibrateBench);
        }else{
            item("Акселерометр · 181 из 181",String.format(java.util.Locale.ROOT,"Симуляция · наибольшая ошибка %.3f° · показать код",profile.optDouble("error")),()->dialog("Калибровка на стенде",profile.optString("calibration")+"\n"+profile.optString("code")+"\n\nВ чате можно проверить угол от −90 до 90°. Например, «Стенд наклон 23,5»."));
            pair("Проверить −30°",()->{go(0);ask("Стенд наклон -30",false);},"Проверить 45°",()->{go(0);ask("Стенд наклон 45",false);});
            item("Сменить виртуальный датчик","Изменить подключение осей и повторить опыт",()->{
                if(busy||blocked())return;
                agent.boardId=new java.util.Random().nextLong();agent.profile=null;agent.probeFailed=false;
                agent.log("Виртуальный датчик заменён");save();render();schedule();
            });
        }
        item("Самопроверка · 20 сценариев","Выполнить в отдельной копии стенда",()->job("Проверяю протокол и навыки",vm->{
            String report=Bench.check(vm);
            return ()->{agent.log("Диагностика · 20 из 20");dialog("20 из 20 · симуляция",report);};
        }));
        item("Светильник № 2 · "+agent.second+"%",Research.find(agent,-3)==null?"Изучить профиль BLE":"Установить 35% через навык",()->{if(!blocked()){go(0);ask(Research.find(agent,-3)==null?"Научись управлять этой лампой":"Светильник 35%",false);}});
        item("Электронный уровень",Research.find(agent,-2)==null?"Исследовать наклон":"Контрольный наклон 45°",()->{if(!blocked()){go(0);ask(Research.find(agent,-2)==null?"Изучи уровень":"Уровень 1 0 1",false);}});
        LinearLayout l=panel(soft);
        add(l,text("M5StickC Plus2    /    "+(r.connected?"Wi-Fi":"Нет сети"),14,tint,true),0);
        add(l,text(r.display,20,tint,true),16);
        add(l,text("Слот "+(r.slot==0?"A":"B")+"   ·   Сборка "+r.release+"   ·   Откаты "+r.rollbacks,13,tint,false),18);
        add(body,btn(r.paused?"Продолжить":"Остановить выполнение",true,()->{r.paused=!r.paused;agent.auto=false;if(tts!=null)tts.stop();deviceAction(r.paused?"Остановка владельцем":"Стенд готов");}),12);
        if(!r.paused){
            caption("Пульт · только симуляция");
            item("Тест привязки",virtual.paired?"Код принят · повторить":"Показать одноразовый код",this::pairTest);
            if(virtual.paired&&r.connected){
                EditText phrase=field("Текст вместо звука","Статус");add(body,phrase,8);
                TextView hold=btn("Удерживай A",true,()->{});
                hold.setOnTouchListener((v,e)->{
                  long now=SystemClock.elapsedRealtime();
                  switch(e.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:virtual.begin(now);hold.setText("Запись · отпусти A");break;
                    case MotionEvent.ACTION_UP:
                      hold.setText("Удерживай A");virtual.chunk(0,phrase.getText().toString(),now);
                      String msg=virtual.release(now);if(!msg.isEmpty()&&r.connected&&!r.paused){go(0);ask(msg,false);}else toast("Команда отменена");break;
                    case MotionEvent.ACTION_CANCEL:virtual.release(now);hold.setText("Удерживай A");break;
                  }return true;
                });
                add(body,hold,8);sub("Имитация голосовой кнопки по тексту. Микрофон не включается.");
            }
            item("Телевизор · "+(!r.known?"неизвестно":r.power?"включён":"выключен"),"ИК-команд отправлено · "+r.commands,()->deviceAction(r.tv(!r.power,++agent.nextId,false)));
            if(r.known)add(body,btn("Потерять ответ после ИК",false,()->deviceAction(r.tv(!r.power,++agent.nextId,true))),7);
            else add(body,btn("Проверить состояние ТВ",false,()->{r.known=true;deviceAction(r.power?"ТВ включён":"ТВ выключен");}),7);
            item("Лампа · "+(r.lamp?r.brightness+"%":"выключена"),"Bluetooth · коснись, чтобы переключить",()->deviceAction(r.light(r.lamp?0:r.brightness)));
            pair(r.connected?"Отключить Wi-Fi":"Включить Wi-Fi",()->{r.connected=!r.connected;deviceAction(r.connected?"Wi-Fi включён":"Связь потеряна");},r.ble?"Отключить BLE":"Включить BLE",()->{r.ble=!r.ble;deviceAction(r.ble?"BLE подключён":"BLE отключён");});
            caption("Обновление · модель A/B");
            pair("Обновить",()->simulateUpdate(0),"Сбой запуска",()->simulateUpdate(3));
            pair("Обрыв связи",()->simulateUpdate(2),"Чужая подпись",()->simulateUpdate(1));
        }
        item("Самопроверка стенда","Показать 10 сценариев",()->dialog("Проверки симулятора",r.results));
        sub("Проверяется подпись тестового манифеста ECDSA. Физических радиокоманд и записи прошивки нет.");
    }
    void render(){
        if(closed)return;
        if(prompt!=null){draft=prompt.getText().toString();prompt=null;}
        body.removeAllViews();nav.removeAllViews();
        if(!problem.isEmpty()){
            heading("Пауза");sub(problem);
            add(body,btn("Повторить проверку",true,()->{if(ready)start(true);else recreate();}),18);return;
        }
        if(mask==0||busy){
            heading("NEXUS");sub(mask==0?"Проверяю виртуальные датчики…":stage);
            add(body,new ProgressBar(this),40);
            if(mask==15)add(body,btn("Остановить",false,this::cancel),15);
            return;
        }
        switch(page){
            case 0:home();break;case 1:evolution();break;case 2:skills();break;case 3:memory();break;
            case 4:device();break;case 5:runPage();break;case 6:details();break;case 7:examples();break;
        }
        int index=page>=5?2:page;
        for(int i=0;i<5;i++){
            int n=i;LinearLayout cell=box(false);cell.setGravity(Gravity.CENTER);
            TextView ic=text(new String[]{"●","↗","▦","≡","▯"}[i],20,i==index?tint:muted,true);
            ic.setGravity(Gravity.CENTER);if(i==index)ic.setBackground(fill(soft,20));cell.addView(ic,dp(48),dp(31));
            TextView tx=text(tabs[i],11,i==index?ink:muted,i==index);tx.setGravity(Gravity.CENTER);
            tx.setMaxLines(1);tx.setAutoSizeTextTypeUniformWithConfiguration(8,11,1,2);add(cell,tx,4);
            cell.setMinimumHeight(dp(53));cell.setOnClickListener(v->go(n));flex(nav,cell);
        }
    }
}
