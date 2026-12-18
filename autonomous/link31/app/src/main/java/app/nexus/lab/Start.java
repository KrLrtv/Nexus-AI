package app.nexus.lab;
import android.app.*;
import android.content.*;
import android.os.*;
import android.widget.*;
import android.view.*;
public final class Start extends Activity{
 boolean REPAIR;
 SharedPreferences s;LinearLayout body;
 int dp(int d){return (int)(d*getResources().getDisplayMetrics().density);}
 void line(String t,int size){TextView v=new TextView(this);v.setText(t);v.setTextSize(size);v.setPadding(0,dp(9),0,dp(9));body.addView(v);}
 void button(String t,Runnable r){Button b=new Button(this);b.setText(t);b.setAllCaps(false);b.setOnClickListener(v->r.run());body.addView(b,-1,-2);}
 void confirm(String text,Runnable r){new AlertDialog.Builder(this).setMessage(text).setNegativeButton("Отмена",null).setPositiveButton("Продолжить",(d,k)->r.run()).show();}
 void enter(boolean safe){
    SharedPreferences.Editor e=s.edit().putBoolean("launching",true).putBoolean("maintenance",false);
    if(safe){
      try{Agent a=new Agent(s.getString("world",""));a.auto=false;a.rig.paused=true;e.putString("world",a.save()).remove("bundle").remove("hash").putBoolean("night",false);}
      catch(Exception ex){toast("Память повреждена. Восстанови снимок.");return;}
    }
    if(!e.commit()){toast("Не удалось сохранить состояние");return;}
    startActivity(new Intent(this,MainActivity.class));finish();
 }
 void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_LONG).show();}
 protected void onCreate(Bundle b){
   super.onCreate(b);
   String version;
   try{version=getPackageManager().getPackageInfo(getPackageName(),0).versionName;}catch(Exception e){version="R";}
   REPAIR=version==null||version.endsWith("R");
   s=getSharedPreferences("lab",0);
   if(!REPAIR&&!s.getBoolean("launching",false)&&!s.getBoolean("maintenance",false)&&!getIntent().getBooleanExtra("safe",false)){enter(false);return;}
   s.edit().putBoolean("maintenance",true).putBoolean("night",false).apply();
   Night.plan(this,false);stopService(new Intent(this,app.nexus.mobile.GatewayService.class));
   ScrollView sv=new ScrollView(this);body=new LinearLayout(this);body.setOrientation(1);body.setPadding(dp(20),dp(45),dp(20),dp(40));sv.addView(body);setContentView(sv);
   line("NEXUS · "+version,16);line("Восстановление",28);
   line("Сервер и фоновое обучение выключены. Запуск на паузе пересоздаст базовые формулы и сохранит навыки.",16);
   button("Открыть на паузе",()->enter(true));
   button("Обычный запуск",()->enter(false));
   line("Снимок остаётся в приложении. В нём есть история чата, навыки и заметки. Ключи и привязка шлюза хранятся отдельно. Перед удалением приложения сохрани файл .nxs в разделе «Память».",15);
   button("Сохранить снимок",()->confirm("Заменить предыдущий снимок текущей памятью?",()->{
      try{String raw=s.getString("world","");if(raw.isEmpty())throw new Exception();new Agent(raw);
        if(!s.edit().putString("checkpoint",raw).putString("checkpointHash",new Archive().digest(raw)).putLong("checkpointTime",System.currentTimeMillis()).commit())throw new Exception();
        recreate();
      }catch(Exception e){toast("Снимок не сохранён");}
   }));
   if(s.contains("checkpoint")){
     line("Снимок от "+java.text.DateFormat.getDateTimeInstance().format(new java.util.Date(s.getLong("checkpointTime",0))),15);
     button("Восстановить снимок",()->confirm("Текущие сообщения, заметки и навыки заменятся данными снимка.",()->{
       try{String raw=s.getString("checkpoint","");if(!new Archive().digest(raw).equals(s.getString("checkpointHash","")))throw new Exception();
         Agent a=new Agent(raw);a.rig.paused=true;a.auto=false;
         Bridge.discard(s,true);if(!s.edit().putString("world",a.save()).remove("bundle").remove("hash").commit())throw new Exception();
         toast("Снимок восстановлен");
       }catch(Exception ex){toast("Снимок не прошёл проверку");}
     }));
     button("Удалить снимок",()->confirm("Удалить локальную копию?",()->{s.edit().remove("checkpoint").remove("checkpointHash").remove("checkpointTime").apply();recreate();}));
   }
   button("Открыть NEXUS Recovery",()->{
      try{Intent i=getPackageManager().getLaunchIntentForPackage("app.nexus.recovery");if(i==null||getPackageManager().checkSignatures(getPackageName(),"app.nexus.recovery")!=0)throw new Exception();startActivity(i);}
      catch(Exception e){toast("Установи NEXUS Recovery с совместимой подписью");}
   });
 }
}
