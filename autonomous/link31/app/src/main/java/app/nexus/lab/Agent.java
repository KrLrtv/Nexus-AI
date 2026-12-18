package app.nexus.lab;
import org.json.*;
import java.util.*;
import java.text.SimpleDateFormat;

final class Agent{
    String finishedRun,backgroundResult,nightReport;int backgroundSkills;
    Rig rig=new Rig();
    Experience experience=new Experience();
    JSONArray skills=new JSONArray(),notes=new JSONArray(),events=new JSONArray(),messages=new JSONArray();
    int learned;
    JSONArray tasks=new JSONArray();
    boolean auto=true;
    int range=new int[]{127,255,1023}[new Random().nextInt(3)],second;
    boolean inverted=new Random().nextBoolean();
    String pending="";
    JSONArray seen=new JSONArray(),scenes=new JSONArray();
    JSONObject profile;boolean probeFailed;long boardId=new Random().nextLong();
    long nextId=0,experimentSeed=new Random().nextLong();
    Agent(){}
    Agent(String saved)throws Exception{
        if(saved==null||saved.isEmpty())return;
        JSONObject s=new JSONObject(saved);rig=new Rig(s.getString("rig"));
        experience=new Experience(s.optJSONArray("experience"));
        boardId=s.optLong("boardId",boardId);profile=s.optJSONObject("profile");probeFailed=s.optBoolean("probeFailed");
        experimentSeed=s.optLong("experimentSeed",experimentSeed);
        pending=s.optString("pending");
        if(s.has("tasks"))tasks=s.getJSONArray("tasks");
        range=s.optInt("range",range);inverted=s.optBoolean("inverted",inverted);second=s.optInt("second");
        if(s.has("seen"))seen=s.getJSONArray("seen");
        if(s.has("scenes"))scenes=s.getJSONArray("scenes");
        skills=s.getJSONArray("skills");notes=s.getJSONArray("notes");events=s.getJSONArray("events");
        messages=s.getJSONArray("messages");auto=s.getBoolean("auto");learned=s.getInt("learned");nextId=s.getLong("nextId");
    }
    String save()throws Exception{
        experience.trim(System.currentTimeMillis());
        return new JSONObject().put("experience",experience.history).put("rig",rig.save()).put("skills",skills).put("notes",notes).put("events",events)
            .put("pending",pending).put("seen",seen).put("scenes",scenes)
            .put("boardId",boardId).put("profile",profile).put("probeFailed",probeFailed).put("tasks",tasks).put("experimentSeed",experimentSeed)
            .put("range",range).put("inverted",inverted).put("second",second)
            .put("messages",messages).put("auto",auto).put("learned",learned).put("nextId",nextId).toString();
    }
    String now(){return new SimpleDateFormat("dd.MM  HH:mm",Locale.ROOT).format(new Date());}
    void log(String t){events.put(now()+"   "+t);while(events.length()>80)events.remove(0);}
    void remember(String t){if(t.trim().isEmpty())return;notes.put(t.trim());if(notes.length()>80)notes.remove(0);}
    void forget(int k)throws Exception{
        String old=notes.getString(k);notes.remove(k);
        for(int i=messages.length()-1;i>=0;i--){
            JSONArray pair=messages.getJSONArray(i);
            if(pair.getString(0).contains(old)||pair.getString(1).contains(old))messages.remove(i);
        }
        if(rig.display.contains(old)||old.startsWith(rig.display)||rig.display.startsWith("• "))rig.display="Стик готов";
    }
    void answer(String q,String s)throws Exception{
        messages.put(new JSONArray().put(q).put(s));while(messages.length()>30)messages.remove(0);
        rig.display=s.substring(0,Math.min(180,s.length()));
    }
    void install(Forge.Result r,int kind)throws Exception{
        if(kind==-1&&(r.title.equalsIgnoreCase(Research.LEVEL)||r.title.equalsIgnoreCase(Research.LAMP)))throw new Protocol.Problem("Имя зарезервировано стендом");
        if(r.passed<1||rig.paused)throw new Protocol.Problem("Нет допуска");
        if(skills.length()>=40)throw new Protocol.Problem("Каталог заполнен. Удали один из навыков.");
        for(int i=0;i<skills.length();i++)if(skills.getJSONObject(i).getString("title").equalsIgnoreCase(r.title))
            throw new Protocol.Problem("Название уже занято. Выбери другое.");
        JSONObject s=r.json().put("kind",kind).put("hash",new Archive().digest(r.src));
        skills.put(s);if(kind>=0)learned|=1<<kind;
        log("Открыт навык «"+r.title+"» · "+r.via+" · "+r.passed+" контр.");
    }
    void remove(int i)throws Exception{
        int k=skills.getJSONObject(i).getInt("kind");
        if(k>=0){learned&=~(1<<k);auto=false;}
        if(k< -1)auto=false;
        experience.remove(skills.getJSONObject(i));
        skills.remove(i);log("Навык удалён");
    }
    static double run(JSONObject s,double[] v,Lab.Runner vm)throws Exception{return run(s,v,vm,true);}
    static double run(JSONObject s,double[] v,Lab.Runner vm,boolean track)throws Exception{
        if(s.optInt("faults")>=3)throw new Protocol.Problem("Навык в карантине");
        String src=s.getString("src");
        if(!new Archive().digest(src).equals(s.optString("hash"))){
            s.put("faults",3);throw new Protocol.Problem("Нарушена целостность навыка. Карантин.");
        }
        if(s.optInt("kind")==-2||s.optInt("kind")==-3)return vm.run(src,v)[0];
        try{
            double value=Formula.finite(vm.run(src,v)[0]);s.put("faults",0);if(track)Experience.use(s,true);return value;
        }catch(InterruptedException e){throw e;}
        catch(Exception e){
            int n=s.optInt("faults")+1;s.put("faults",n);if(track)Experience.use(s,false);
            throw new Protocol.Problem(n>=3?"Навык в карантине":"Сбой выполнения · "+n+"/3");
        }
    }
    static double[] parse(String raw)throws Exception{
        String[] parts=raw.trim().replace(',','.').split("\\s+");
        if(parts.length!=3)throw new Protocol.Problem("Укажи три числа через пробел");
        double[] a=new double[3];
        for(int i=0;i<3;i++){a[i]=Double.parseDouble(parts[i]);if(!Double.isFinite(a[i])||Math.abs(a[i])>1e6)throw new Protocol.Problem("Число вне диапазона");}
        return a;
    }
    String scene(int id){
        if(id<1||id>202)return "Неизвестная сцена";
        return "ТВ "+(id>101?"вкл.":"выкл.")+" · лампа "+((id-1)%101)+"%";
    }
    String play(int id){
        pending="";
        if(id<1||id>202||!contains(scenes,id))return "Такой сцены нет в навыках.";
        if(rig.paused||!rig.connected||!rig.ble||!rig.known)return "Сцена отменена. Проверь связь и состояние ТВ.";
        return rig.tv(id>101,++nextId,false)+" · "+rig.light((id-1)%101);
    }
    boolean contains(JSONArray a,int id){
        for(int i=0;i<a.length();i++)if(a.optInt(i)==id)return true;
        return false;
    }
    String observe(String op,String reply){
        if(!auto||rig.paused||!rig.connected||!rig.ble||!rig.known){pending="";return reply;}
        if(pending.isEmpty()||pending.equals(op)){pending=op;return reply;}
        pending="";
        int level=rig.lamp?rig.brightness:0;
        int id=(rig.power?101:0)+level+1;
        if(contains(scenes,id))return reply;
        if(!contains(seen,id)){seen.put(id);return reply;}
        if(scenes.length()>=12)return reply;
        for(int k=0;k<4;k++){
            Rig test=new Rig();test.power=(k&1)!=0;test.lamp=k>1;
            test.tv(id>101,1,false);test.light((id-1)%101);
            if(test.power!=rig.power||(test.lamp?test.brightness:0)!=level)return reply;
        }
        scenes.put(id);log("Сцена "+id+" · "+scene(id)+" · 4 проверки пройдены");
        return reply+"\nВыучил сочетание. Теперь можно сказать «Сцена "+id+"».";
    }
    String local(String input,Lab.Runner runner)throws Exception{
        String q=input.trim().toLowerCase(Locale.ROOT).replace('ё','е').replaceAll("[?!.]+$","").trim();
        if(!q.matches("(выключи|включи) (телевизор|телек|тв|лампу)|лампа [0-9]{1,3}%?"))pending="";
        if(q.equals("стоп")){rig.paused=true;auto=false;log("Остановка владельцем");return "Выполнение остановлено. Для запуска скажи «Продолжить».";}
        if(q.equals("продолжить")){rig.paused=false;return "Стенд включён. Авторазвитие включается отдельно.";}
        if(q.startsWith("запомни ")||q.startsWith("запомни:")){remember(input.substring(8));return "Сохранил заметку на телефоне.";}
        if(q.startsWith("что ты помнишь")||q.equals("заметки")){
            if(notes.length()==0)return "Пока нет заметок.";
            StringBuilder sb=new StringBuilder();for(int i=notes.length()-1;i>=Math.max(0,notes.length()-5);i--)sb.append("• ").append(notes.getString(i)).append("\n");
            return sb.toString().trim();
        }
        if(q.equals("чему ты научился за ночь")||q.equals("утренний отчёт")||q.equals("утренний отчет"))return nightReport==null?"Фоновых событий нет.":nightReport;
        if(q.startsWith("что нового")||q.contains("чему ты научился")||q.equals("навыки")||q.equals("что ты умеешь")){
            StringBuilder s=new StringBuilder("Виртуальный стенд · 4 базовых навыка. Новых программ — "+skills.length()+".");
            for(int i=skills.length()-1;i>=Math.max(0,skills.length()-6);i--)s.append("\n• ").append(skills.getJSONObject(i).getString("title"));
            return s.toString();
        }
        if(q.equals("помощь")||q.equals("привет"))return "Попробуй «Выключи телевизор», «Лампа 35%», «Запомни купить бумагу», «Что нового?» или «Сила ускорения 3 4 0». Для свободного диалога есть Gemini.";
        if(q.equals("статус")||q.contains("заряд стика"))return "Виртуальный стик · "+(rig.connected?"в сети":"нет связи")+"\nТВ · "+(!rig.known?"неизвестно":rig.power?"включён":"выключен")+"\nЛампа · "+(rig.lamp?rig.brightness+"%":"выключена");
        if(rig.paused)return "Стенд остановлен. Скажи «Продолжить».";
    String measured=Instruments.command(this,q,runner);if(measured!=null)return measured;
    String embedded=Developer.call(input);if(embedded!=null)return embedded;
        String textAnswer=Workshop.route(this,input.trim());if(textAnswer!=null)return textAnswer;
        if(q.equals("продолжай вчерашний эксперимент")){auto=true;return "Авторазвитие включено. Настройки облачных опытов — в разделе «Эволюция».";}
        if(q.contains("двойное b")||q.contains("двойное б"))return "Двойное B зарезервировано. Для записи можно использовать удержание A.";
        if(q.equals("научись управлять этой лампой")||q.equals("изучи уровень")){
            int kind=q.startsWith("изучи")?-2:-3;
            if(kind==-3&&(!rig.connected||!rig.ble))return "Включи связь на виртуальном стике";
            Research.develop(this,runner,kind,"По запросу");
            return kind==-2?"Теперь скажи «Уровень 1 0 1»":"Команда для второй лампы — «Светильник 35%».";
        }
        if(q.startsWith("уровень "))return Research.invoke(this,-2,parse(q.substring(8)),runner);
        if(q.matches("светильник [0-9]{1,3}%?"))return Research.invoke(this,-3,new double[]{Integer.parseInt(q.split(" ")[1].replace("%","")),0,0},runner);
        if(q.matches("сцена [0-9]{1,3}"))return play(Integer.parseInt(q.substring(6)));
        if(q.matches("(выключи|включи) (телевизор|телек|тв)"))return observe("tv",rig.tv(q.startsWith("включи"),++nextId,false));
        if(q.equals("выключи лампу"))return observe("light",rig.light(0));
        if(q.equals("включи лампу"))return observe("light",rig.light(rig.brightness));
        if(q.matches("лампа [0-9]{1,3}%?")){
            int level=Integer.parseInt(q.substring(6).replace("%",""));
            if(level>100){pending="";return rig.light(level);}
            return observe("light",rig.light(level));
        }
        for(int i=0;i<skills.length()+4;i++){
            JSONObject s=i<4?null:skills.getJSONObject(i-4);
            String name=i<4?Lab.names[i]:s.getString("title");
            String prefix=name.toLowerCase(Locale.ROOT).replace('ё','е');
            if(q.equals(prefix)&&s!=null&&s.optInt("kind")==-7)return Discovery.live(this,s,runner);
            if(q.equals(prefix))return "Добавь три числа через пробел. Например, "+name+" 3 4 0";
            if(q.startsWith(prefix+" ")){
                double[] v=parse(q.substring(prefix.length()+1));
                try{return name+" · "+Forge.num(i<4?runner.run(basic[i],v)[0]:run(s,v,runner));}
                catch(Protocol.Problem failure){if(i<4)throw failure;log(name+" · "+failure.getMessage());return failure.getMessage();}
            }
        }
        return null;
    }
    final String[] basic=new String[4];
}
