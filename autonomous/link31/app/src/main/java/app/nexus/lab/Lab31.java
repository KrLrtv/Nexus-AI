package app.nexus.lab;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.widget.EditText;
import org.json.*;
import java.util.*;

final class Lab31 {
    final MainActivity a;
    Lab31(MainActivity activity){a=activity;}
    JSONObject votes(){
        try{return new JSONObject(a.store.getString("results31","{}"));}catch(Exception e){return new JSONObject();}
    }
    String stats(String name,String code){
        JSONObject row=Upgrade.history(votes(),name,code);
        if(row.length()==0)return "";
        return "\nСработало "+row.optInt("ok")+" · без реакции "+row.optInt("miss")+" · неизвестно "+row.optInt("unknown")+
            (row.optInt("failed")>=2?"\nСтоит проверить другой код.":"");
    }
    String avoid(String name){
        JSONObject keys=a.controls.keys();String old=keys.optString(name);
        return Upgrade.history(votes(),name,old).optInt("failed")>0?old:"";
    }
    void feedback(String name,String code){
        new AlertDialog.Builder(a).setTitle("Что сделала техника?")
          .setMessage("Стик подтвердил передачу. Результат отметь по реакции устройства.")
          .setCancelable(false).setPositiveButton("Сработало",(d,i)->vote(name,code,1))
          .setNegativeButton("Нет реакции",(d,i)->vote(name,code,2))
          .setNeutralButton("Не знаю",(d,i)->vote(name,code,0)).show();
    }
    void vote(String name,String code,int value){
        try{
            JSONObject all=votes(),row=Upgrade.vote(all,name,code,value,System.currentTimeMillis());
            a.store.edit().putString("results31",all.toString()).apply();a.render();
            if(value==2&&row.optInt("failed")>=2)
                a.confirm("Искать замену?","Дважды без реакции. Сначала проверь направление и расстояние. Новый поиск исключит этот код. Передачи не будет.",()->a.controls.lookup(name));
        }catch(Exception e){a.toast("Не удалось сохранить оценку.");}
    }
    void panel(Controls c){
        a.item("Проверить прошивку","Версия, готовность ИК и счётчик передач через Bluetooth",()->c.allow(()->a.job("Проверяю стик",vm->{
            int[] r=StickLink.status(a);
            return ()->a.dialog("M5StickC Plus2","Сборка "+r[0]+"\nИК "+(r[2]==1?"готов":"заблокирован")+"\nПередач по модулю 256 · "+r[1]+
                "\nПрофиль · "+(r[3]==0?"базовый":String.format(Locale.ROOT,"%06x",r[3]))+"\nСчётчик подтверждает отправку, реакцию техники оцениваешь ты.");
        })));
        a.item("Исследовать ИК-протокол","Поиск документации для профиля 38 кГц · без передачи",this::research);
    }
    void research(){
        EditText text=a.field("Название протокола или модель","");
        new AlertDialog.Builder(a).setTitle("Новый профиль ИК").setView(text)
        .setMessage("Gemini получит запрос с веб-поиском. Проверь доступность и тариф в Google AI Studio. Не вводи личные данные.")
        .setNegativeButton("Отмена",null).setPositiveButton("Изучить",(d,i)->{
            String q=text.getText().toString().trim();
            if(q.length()<2||q.length()>96||q.contains("AIza")||a.blocked())return;
            a.job("Читаю документацию",vm->{
                String answer;
                try{answer=Network.generate(a.key(),Protocol.DEFAULT_MODEL,new JSONArray(),q,null,true,false,
                  "Найди техническое описание ИК-протокола. Поддерживаются только одночастные посылки 38 кГц pulse distance без повторов и пауз между байтами. Для точных подтверждённых данных дай первой строкой JSON массив целых [число бит,стартовый импульс,стартовая пауза,импульс бита,пауза нуля,пауза единицы,порядок внутри байта 0 LSB или 1 MSB]. Время в микросекундах. Ниже дай пояснение и источник. Если данных нет или формат другой, ответь словами, не угадывай.");}
                catch(Protocol.Problem ex){a.limit(ex);throw ex;}
                String first=answer.split("\n")[0].trim();
                if(!answer.contains("\n\nИсточники\n")||!first.matches("\\[[0-9, ]{13,64}\\]"))return ()->a.dialog("Профиль не подтверждён",answer);
                JSONArray values=new JSONArray(first);int[] p=Upgrade.profile(values);
                String tag=Upgrade.tag(p);
                return ()->a.confirm("Проверить профиль "+tag+"?",answer+"\n\nПройден контроль длительностей. Сверь значения с источником. Сохранить для следующей сборки?",()->{
                    a.store.edit().putString("pulse31",values.toString()).putString("source31",answer).apply();a.render();a.toast("Профиль добавлен в план. Нужна сборка.");
                });
            });
        }).show();
    }
    static final String REPO="https://github.com/KrLrtv/Nexus-AI/";
    void web(String url){
        try{a.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(Exception e){a.toast("Браузер недоступен.");}
    }
    void developer(){
        a.caption("Разработка · 3.1");
        if(a.store.contains("pulse31"))a.item("Профиль для сборки",a.store.getString("pulse31",""),()->
            new AlertDialog.Builder(a).setTitle("Источник профиля").setMessage(a.store.getString("source31",""))
            .setPositiveButton("Закрыть",null).setNegativeButton("Убрать из плана",(d,i)->{
                a.store.edit().remove("pulse31").remove("source31").apply();a.render();
            }).show());
        a.item("Подготовить сборку","Проверенные команды и профиль ИК · просмотр до публикации",()->{
            try{
                JSONObject plan=Upgrade.request(a.agent,new JSONArray(a.store.getString("pulse31",Pulse.SPEC)));
                String json=plan.toString(),hash=plan.getString("digest");
                String url=REPO+"new/nexus/autonomous-31?filename=autonomous%2Forders%2F"+hash+".json&value="+Uri.encode(json);
                a.confirm("Открыть публичный проект?","Браузер и GitHub получат только этот план. Его содержимое может сохраниться в истории. Проверь названия команд. Чтобы запустить сборку, сохрани файл в ветке nexus/autonomous-31 на GitHub. Установка отдельно.\n\n"+plan.toString(2),()->web(url));
            }catch(Exception e){a.toast("Нужен новый проверенный текстовый навык или профиль ИК.");}
        });
        a.item("Сборки GitHub","Проверки и пакеты для подписи владельцем",()->web(REPO+"actions/workflows/nexus-31.yml"));
    }
}
