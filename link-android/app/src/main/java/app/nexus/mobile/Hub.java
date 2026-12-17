package app.nexus.mobile;

import android.content.*;
import app.nexus.lab.Bridge;
import android.os.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.json.*;
import static app.nexus.mobile.Protocol.*;

/** Process-local chat. Only connection settings and explicit preferences are persisted. */
final class Hub implements Legacy.Host {
    private static Hub instance;
    static synchronized Hub get(Context c){if(instance==null)instance=new Hub(c.getApplicationContext());return instance;}
    final Context app;
    final Vault vault;
    final Legacy device;
    final PhoneVoice voice;
    final SharedPreferences preferences;
    volatile Gateway gateway;
    volatile String failure="",progress="",key="",model=DEFAULT_MODEL;
    volatile boolean starting;
    final AtomicBoolean busy=new AtomicBoolean();
    private final AtomicInteger generation=new AtomicInteger();
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler ui=new Handler(Looper.getMainLooper());
    volatile Runnable listener;
    final List<String[]> messages=new CopyOnWriteArrayList<>();
    private final ArrayList<String[]> context=new ArrayList<>();
    private volatile long dialogUntil;
    private volatile boolean single;
    private Hub(Context c){
        app=c;vault=new Vault(c);voice=new PhoneVoice(c);
        preferences=c.getSharedPreferences("gateway-v2",Context.MODE_PRIVATE);
        String fp="";
        try{
            String ai=vault.read("ai");
            if(!ai.isEmpty()){JSONObject cfg=new JSONObject(ai);key=cfg.getString("key");model=cfg.getString("model");}
            fp=vault.read("gateway-pair-v2");
        }catch(Exception e){failure="Не удалось прочитать старые настройки. Проверь ключ в приложении.";}
        device=new Legacy(fp,this);
    }
    void configure(String k,String m)throws Exception{
        if(!k.isEmpty())Protocol.model(k,m);
        vault.save("ai",k.isEmpty()?"":new JSONObject().put("key",k).put("model",m).toString());
        key=k;model=m;
    }
    boolean running(){Gateway g=gateway;return g!=null&&g.running();}
    void changed(){ui.post(()->{Runnable r=listener;if(r!=null)r.run();});}
    boolean enabled(String name){return preferences.getBoolean(name,name.equals("autoscroll")||name.equals("mirror"));}
    void set(String name,boolean v){if(name.equals("skills")&&!v)cancel();preferences.edit().putBoolean(name,v).apply();changed();}
    @Override public void paired(String fp)throws Exception{vault.save("gateway-pair-v2",fp);changed();}
    @Override public JSONObject options()throws Exception{
        return new JSONObject().put("tts",enabled("tts")).put("local_stt",enabled("local_stt"))
            .put("streaming",enabled("streaming")).put("autoscroll",enabled("autoscroll"));
    }
    @Override public boolean option(String key,boolean v){
        if(key.equals("local_stt")&&v&&(!voice.localAvailable()||!voice.permission()))return false;
        if(key.equals("local_stt")&&!v&&!enabled("cloud_audio"))return false;
        set(key,v);return true;
    }
    @Override public byte[] speech(String answer){byte[] data=voice.speak(answer);changed();return data;}
    @Override public void event(String name){
        if(name.equals("stop"))cancel();
        if(name.equals("session_start")){single=false;dialogUntil=SystemClock.elapsedRealtime()+90000;clearContext();}
        if(name.equals("session_stop")){single=true;dialogUntil=0;clearContext();}
        if(name.equals("mode")){single=!single;clearContext();device.publish("READY",single?"Одиночный вопрос":"Диалог включён");}
    }
    private void clearContext(){synchronized(context){context.clear();}}
    void newChat(){
        cancel();messages.clear();clearContext();
        device.publish("READY","Новый диалог");changed();
    }
    void cancel(){
        generation.incrementAndGet();progress="";
        if(busy.get())device.publish("STOPPED","Запрос отменён.");changed();
    }
    @Override public boolean accept(byte[] pcm,int session){return start("",pcm,session);}
    boolean chat(String text){return start(text,null,-1);}
    private void line(String who,String value,String button){
        messages.add(new String[]{who,value,button});while(messages.size()>36&&!messages.isEmpty())messages.remove(0);changed();
    }
    private void stage(String msg,boolean mirror){
        progress=msg;if(mirror)device.publish("THINKING",msg);changed();
    }
    private String common(String s){
        String p=s.trim().toLowerCase(Locale.ROOT).replaceAll("[?!.]+$","");
        if(p.matches("который час|сколько времени|время|время сейчас"))return new java.text.SimpleDateFormat("HH:mm",Locale.ROOT).format(new Date());
        if(p.matches("какое сегодня число|какая сегодня дата|сегодняшняя дата"))return new java.text.SimpleDateFormat("d MMMM yyyy",new Locale("ru")).format(new Date());
        if(p.matches("заряд телефона|сколько заряда на телефоне|уровень заряда телефона")){
            int n=app.getSystemService(BatteryManager.class).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
            return n<0||n>100?"Телефон не сообщил заряд.":"Заряд телефона "+n+"%.";
        }
        return null;
    }
    private boolean start(String query,byte[] pcm,int session){
        if(!busy.compareAndSet(false,true))return false;
        final boolean fromDevice=pcm!=null;
        final boolean mirror=fromDevice||running()&&device.paired()&&enabled("mirror");
        final int request=generation.incrementAndGet();
        final boolean search=enabled("search");
        final String api=key,m=model;
        if(!fromDevice)line("ВЫ",query,"");
        stage(fromDevice?"Распознаю речь…":"Готовлю ответ…",mirror);
        worker.execute(()->{
            try{
                if(!current(request,session))return;
                String text=query,spokenReply=null;
                if(fromDevice&&dialogUntil>0&&SystemClock.elapsedRealtime()>dialogUntil){single=true;dialogUntil=0;clearContext();}
                JSONArray history=new JSONArray();
                synchronized(context){
                    if(!single||!fromDevice)for(String[] turn:context){
                        history.put(Network.message("user",turn[0]));history.put(Network.message("model",turn[1]));
                    }
                }
                if(fromDevice){
                    if(enabled("local_stt"))text=voice.local(pcm);
                    else{
                        if(!enabled("cloud_audio"))throw new Problem("Выбери распознавание голоса в настройках NEXUS на телефоне.");
                        if(api.isEmpty())throw new Problem("Укажи ключ Gemini на телефоне.");
                        if(!Bridge.reserve(app))throw new Problem("Лимит Gemini или пауза.");
                        if(search||enabled("skills"))text=Network.transcribe(api,m,wav(pcm));
                        else{
                            String[] result=Network.spoken(api,m,history,wav(pcm));text=result[0];spokenReply=result[1];
                        }
                    }
                    if(!current(request,session))return;
                    line("СТИК  ·  A",text,"");
                }
                if(text.trim().toLowerCase(Locale.ROOT).startsWith("навык ")){
                    boolean allowed=enabled("skills");
                    String local=allowed?Bridge.answer(app,text.trim().substring(6)):"Разреши чтение навыков в разделе «Стик» шлюза.";
                    if(!current(request,session)||allowed&&!enabled("skills"))return;
                    line("NEXUS",local,"");if(mirror)device.publish("ANSWER",local);return;
                }
                String button=Remotes.local(text);
                String answer=common(text);
                if(!button.isEmpty())answer="Пульт · "+Remotes.labels.get(button)+". Подтверди устройство и отправку на телефоне.";
                if(answer==null){
                    if(api.isEmpty())throw new Problem("Подключи Gemini в настройках на телефоне.");
                    stage(search?"Ищу в интернете…":"Готовлю ответ…",mirror);
                    if((spokenReply==null||spokenReply.isEmpty())&&!Bridge.reserve(app))throw new Problem("Лимит Gemini или пауза.");
                    answer=spokenReply!=null&&!spokenReply.isEmpty()?spokenReply:Network.ask(api,m,history,text,null,search);
                    if(!current(request,session))return;
                    synchronized(context){
                        if(!single||!fromDevice)context.add(new String[]{text,answer.substring(0,Math.min(3500,answer.length()))});
                        if(context.size()>5)context.remove(0);
                    }
                }
                if(!current(request,session))return;
                line("NEXUS",answer,button);if(mirror)device.publish("ANSWER",answer);
            }catch(Exception e){
                if(!current(request,session))return;
                String msg=reason(e);if(msg.contains("Лимит")&&!msg.contains("или пауза"))Bridge.pause(app);line("NEXUS",msg,"");if(mirror)device.publish("ERROR",msg);
            }finally{
                if(pcm!=null)Arrays.fill(pcm,(byte)0);
                progress="";busy.set(false);changed();
            }
        });
        return true;
    }
    private boolean current(int request,int session){
        return generation.get()==request&&(session==-1||device.epoch()==session);
    }
    static String reason(Exception e){
        if(e instanceof Problem)return e.getMessage();
        if(e instanceof SecurityException)return "Android не разрешил действие. Проверь разрешения приложения.";
        if(e instanceof JSONException)return "Получен неполный ответ. Попробуй ещё раз.";
        return "Не удалось выполнить запрос ("+e.getClass().getSimpleName()+").";
    }
}
