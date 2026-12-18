package app.nexus.lab;

import android.app.AlertDialog;
import android.content.*;
import android.os.*;
import android.widget.*;
import java.util.*;
import org.json.*;
import static app.nexus.lab.Protocol.Problem;

final class Controls {
    final MainActivity a;
    final Updates updates;
    final Lab31 tools;
    Runnable afterPermission;
    Controls(MainActivity a){this.a=a;updates=new Updates(a);tools=new Lab31(a);}
    static final int REQUEST=736;
    void allow(Runnable action){
        if(a.blocked()||a.busy)return;
        String[] permissions=Build.VERSION.SDK_INT>=31?
            new String[]{"android.permission.BLUETOOTH_SCAN","android.permission.BLUETOOTH_CONNECT"}:
            new String[]{"android.permission.ACCESS_FINE_LOCATION"};
        for(String p:permissions)if(a.checkSelfPermission(p)!=0){
            afterPermission=action;a.requestPermissions(permissions,REQUEST);return;
        }
        action.run();
    }
    void granted(int[] result){
        Runnable action=afterPermission;afterPermission=null;
        if(result.length==0)return;
        for(int code:result)if(code!=0){a.toast("Без разрешения Android стик недоступен.");return;}
        if(action!=null)allow(action);
    }
    void stick(){
        a.caption("Bluetooth · реальный стик");
        a.sub("После привязки через USB включи Bluetooth. Для замеров и ИК сеть Wi-Fi не нужна. На Android до 12 включи геолокацию.");
        a.item("Проверить связь","Получить угловые скорости по трём осям",()->capture(null,false));
        a.item("Записать движение","Плавно поворачивай стик во время записи 73 замеров.",()->capture(null,true));
        for(int i=0;i<a.agent.skills.length();i++){
            JSONObject s=a.agent.skills.optJSONObject(i),proof=s==null?null:s.optJSONObject("discovery");
            if(proof!=null&&proof.has("motion"))a.item(s.optString("title"),"Запуск на новых данных BLE без Gemini",()->capture(s,false));
        }
        tools.panel(this);
        a.caption("Инфракрасный пульт");
        a.item("Найти код по модели","Gemini и веб-поиск · без отправки сигнала",this::lookup);
        a.item("Ввести команду","NEC, Samsung32 или JVC · отправка только с подтверждением",()->edit("",""));
        JSONObject keys=keys();
        for(Iterator<String> it=keys.keys();it.hasNext();){
            String name=it.next(),code=keys.optString(name);
            a.item(name,"ИК · "+code+tools.stats(name,code),()->new AlertDialog.Builder(a).setTitle(name).setItems(
                new String[]{"Отправить один раз","Изменить","Удалить"},(d,i)->{
                    if(i==0)fire(name,code);
                    if(i==1)edit(name,code);
                    if(i==2){keys.remove(name);save(keys);}
                }).show());
        }
        a.sub("В чате набери «ИК» и название сохранённой команды. Обычная команда «Выключи телевизор» в лаборатории относится к симуляции.");
        updates.menu();
    }
    void capture(JSONObject skill,boolean record){
        if(record&&Bridge.pending(a.store)){a.toast("Заверши или отмени текущий опыт в «Эволюции».");return;}
        allow(()->a.job(record?"Поверни стик · собираю 73 показания":"Подключаюсь к NEXUS по BLE",vm->{
            boolean win=skill!=null&&skill.getJSONObject("discovery").getJSONObject("plan").getString("feed").equals("plus2.motion");
            double[] data=StickLink.run(a,RadioWire.readGyro(),record?Motion.COUNT:win?3:1,SystemClock.elapsedRealtime()+(record?90000:25000));
            if(record){
                String encoded=Motion.encode(data);
                return ()->a.confirm("Исследовать запись?","Gemini сможет получить по пять примеров двух представлений движения. Полная запись хранится в приложении и в копиях обученных навыков. Для разработки включи выбор цели в «Эволюции».",()->{
                    if(Bridge.pending(a.store)){a.toast("Есть незавершённый опыт.");return;}
                    a.store.edit().putBoolean("autoMotion",false).remove(Bridge.RETRY).putString("motion",encoded).putLong("recordTime",System.currentTimeMillis()).apply();
                    a.tell("Источник обучения · M5StickC Plus2 · 73 замера");a.go(1);a.schedule();
                });
            }
            double[] row=Motion.project(data,win,0);
            String value=Arrays.toString(row)+" °/с";
            if(skill!=null){
                Discovery.validate(a.agent,skill,vm);
                value+="\n"+skill.getString("title")+" · "+Forge.num(Agent.run(skill,row,vm))+" "+
                    skill.getJSONObject("discovery").getJSONObject("plan").getString("unit");
            }
            String result=value;
            return ()->a.dialog("M5StickC Plus2 · BLE",result);
        }));
    }
    void evolution(){
        boolean hw=!a.store.getString("motion","").isEmpty();
        boolean collect=a.store.getBoolean("autoMotion",false);
        a.item("Замеры перед опытом · "+(collect?"включены":"выключены"),
            "С открытым приложением · один набор с гироскопа перед новым исследованием",()->{
            if(Bridge.pending(a.store)){a.toast("Сначала заверши или отмени опыт.");return;}
            if(collect){a.store.edit().putBoolean("autoMotion",false).remove(Bridge.RETRY).apply();a.render();a.schedule();return;}
            allow(()->a.confirm("Разрешить замеры через BLE?",
                "Перед новым опытом NEXUS прочитает 73 показания гироскопа подключённого стика. Gemini получит до десяти примеров. Запись останется на телефоне и в резервных копиях навыков. Без связи новый опыт отложится. Фон сможет продолжать только уже начатые опыты.",()->{
                    a.store.edit().putBoolean("autoMotion",true).remove(Bridge.RETRY).apply();a.render();a.schedule();
                }));
        });
        if(hw)a.item("Источник · запись M5StickC Plus2","73 замера · "+new java.text.SimpleDateFormat("dd.MM HH:mm",Locale.ROOT).format(new Date(a.store.getLong("recordTime",0)))+" · убрать из следующих опытов",()->
            a.confirm("Вернуться к виртуальным данным?","Незавершённый опыт отменится. Навыки со своими контрольными данными сохранятся.",()->{
                Bridge.discard(a.store,false);a.store.edit().remove("motion").remove("autoMotion").remove("recordTime").apply();a.render();a.schedule();
            }));
        else if(!collect)a.item("Источник · симуляция","Для обучения на показаниях гироскопа выбери «Записать движение» в разделе «Стик».",()->a.go(4));
        else a.sub("Ожидаю новую запись гироскопа. Симуляция отключена для самостоятельных опытов.");
        boolean docs=a.store.getBoolean("docs3",false);
        a.item("Читать документацию · "+(docs?"включено":"выключено"),"Справка M5Stack перед выбором цели. Кэш на семь дней.",()->{
            if(docs){a.store.edit().putBoolean("docs3",false).remove("ref3").remove("docRetry").apply();a.render();}
            else a.confirm("Разрешить чтение справки?","При исследовании NEXUS сможет запросить публичный справочник M5Stack на GitHub или docs.m5stack.com и передать фрагмент Gemini, в том числе в разрешённом фоновом режиме. Ссылки из ответа не открываются.",()->{a.store.edit().putBoolean("docs3",true).apply();a.render();});
        });
        String ref=a.store.getString("ref3","");
        if(!ref.isEmpty())a.item("Последний источник","Дата, адрес, контрольная сумма и выдержка",()->{
            try{JSONObject j=new JSONObject(ref);a.dialog("Источник",j.getString("url")+"\n"+new Date(j.getLong("time"))+"\nSHA-256 · "+j.getString("revision")+"\n"+j.getString("use")+"\n\n"+j.getString("extract"));}catch(Exception e){a.toast("Источник недоступен.");}
        });
    }
    JSONObject keys(){try{return new JSONObject(a.store.getString("ir3","{}"));}catch(Exception e){return new JSONObject();}}
    void save(JSONObject j){a.store.edit().putString("ir3",j.toString()).apply();a.render();}
    boolean chat(String text){
        if(!text.toLowerCase(Locale.ROOT).startsWith("ик "))return false;
        String wanted=text.substring(3).trim();JSONObject k=keys();
        for(Iterator<String> it=k.keys();it.hasNext();){
            String n=it.next();if(n.equalsIgnoreCase(wanted)){fire(n,k.optString(n));return true;}
        }
        a.toast("Добавь ИК-команду во вкладке «Стик».");return true;
    }
    void lookup(){lookup("");}
    void lookup(String last){
        EditText field=a.field("Марка, модель и действие",last);
        new AlertDialog.Builder(a).setTitle("Поиск кода пульта").setMessage("Один запрос к Gemini с поиском. Доступность и стоимость зависят от проекта Google. Укажи только модель и действие.").setView(field)
            .setNegativeButton("Отмена",null).setPositiveButton("Найти",(d,i)->{
                String q=field.getText().toString().trim();
                if(q.length()<4||q.length()>96||q.contains("AIza")||a.blocked())return;
                a.job("Ищу документацию к пульту",vm->{
                    String answer;
                    try{
                        String rejected=tools.avoid(q);
                        answer=Network.generate(a.key(),Protocol.DEFAULT_MODEL,new JSONArray(),q,null,true,false,
                          (rejected.isEmpty()?"":"Исключи уже испытанный код "+rejected+". " )+"Найди в открытой документации точный ИК-код для указанной модели и действия. Только NEC, Samsung32 или JVC16. Если нет первоисточника, не угадывай, сообщи об отсутствии. Для JVC16 формат JVC AA CC. Иначе первая строка строго NEC AABB CC или SAMSUNG AABB CC, где AA,BB два байта адреса в порядке передачи, CC команда. HEX до передачи битов младшим вперёд. Укажи совместимость и объясни код. Никаких действий.");
                    }catch(Problem ex){a.limit(ex);throw ex;}
                    String first=answer.split("\n")[0].trim();
                    boolean valid=!first.equalsIgnoreCase(tools.avoid(q))&&first.matches("((NEC|SAMSUNG) [a-fA-F0-9]{4}|JVC [a-fA-F0-9]{2}) [a-fA-F0-9]{2}")&&answer.contains("\n\nИсточники\n");
                    return ()->{
                        if(!valid){a.dialog("Код не подтверждён",answer);return;}
                        new AlertDialog.Builder(a).setTitle("Предложение Gemini · проверь источник").setMessage(answer)
                            .setNegativeButton("Отмена",null).setPositiveButton("Проверить код",(x,y)->edit(q,first)).show();
                    };
                });
            }).show();
    }
    void edit(String name,String code){
        LinearLayout l=a.box(false);a.pad(l,18,6);
        EditText n=a.field("Название команды",name),v=a.field("NEC AABB CC",code);
        a.add(l,n,6);a.add(l,v,6);
        new AlertDialog.Builder(a).setTitle("Сохранить без отправки").setMessage("Вводи байты в порядке передачи. NEC и SAMSUNG — AABB CC. JVC — AA CC. Для собранного профиля PULSE — байты подряд в HEX.")
            .setView(l).setNegativeButton("Отмена",null).setPositiveButton("Сохранить",(d,i)->{
                try{
                    String title=n.getText().toString().trim(),value=v.getText().toString().trim().toUpperCase(Locale.ROOT);
                    if(title.length()>96||title.isEmpty()||title.contains("AIza"))throw new Problem("Проверь название.");
                    RadioWire.infrared(value);JSONObject all=keys();
                    for(Iterator<String> it=all.keys();it.hasNext();){String key=it.next();if(key.equalsIgnoreCase(title)&&!key.equals(name))throw new Problem("Такое имя уже есть.");}
                    if(all.has(name))all.remove(name);
                    if(all.length()>=24)throw new Problem("Сохранено уже 24 команды.");
                    all.put(title,value);save(all);
                }catch(Exception e){a.toast(e.getMessage());}
            }).show();
    }
    void fire(String name,String code){
        allow(()->{
            long deadline=SystemClock.elapsedRealtime()+30000;
            a.confirm("Один ИК-сигнал?",name+tools.stats(name,code)+"\n"+code+"\nНаправь стик на устройство. Состояние неизвестно. Команда питания может включить уже выключенный телевизор. Для блокировки передачи удерживай B на стике.",()->{
                if(!a.visible||a.blocked()||!keys().optString(name).equals(code)||SystemClock.elapsedRealtime()>deadline){a.toast("Подтверждение устарело.");return;}
                a.job("Передаю ИК-команду один раз",vm->{
                    StickLink.run(a,RadioWire.infrared(code),1,deadline);
                    return ()->{a.tell("ИК · передано · состояние неизвестно");tools.feedback(name,code);};
                });
            });
        });
    }
}
