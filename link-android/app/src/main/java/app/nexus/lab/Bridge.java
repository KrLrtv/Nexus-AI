package app.nexus.lab;
import android.content.*;
import android.os.*;
import java.util.*;
import java.util.concurrent.*;
public final class Bridge{
 public static synchronized boolean reserve(Context c){
    SharedPreferences s=c.getSharedPreferences("lab",0);
    String day=new java.text.SimpleDateFormat("yyyyMMdd",Locale.ROOT).format(new Date());
    int n=day.equals(s.getString("day",""))?s.getInt("used",0):0;
    if(n>=10||s.getLong("pause",0)>System.currentTimeMillis())return false;
    return s.edit().putString("day",day).putInt("used",n+1).commit();
 }
 public static void pause(Context c){c.getSharedPreferences("lab",0).edit().putLong("pause",System.currentTimeMillis()+3600000).apply();}
 public static String answer(Context context,String raw){
    Context c=context.getApplicationContext();
    try{
       Agent a=new Agent(c.getSharedPreferences("lab",0).getString("world",""));
       return ReaderSkill.answer(a,raw,(src,v)->{
         ArrayBlockingQueue<IBinder> ready=new ArrayBlockingQueue<>(1);
         ServiceConnection link=new ServiceConnection(){
           public void onServiceConnected(ComponentName n,IBinder b){ready.offer(b);}
           public void onServiceDisconnected(ComponentName n){}
         };
         if(!c.bindService(new Intent(c,Sandbox.class),link,Context.BIND_AUTO_CREATE))throw new IllegalStateException();
         try{
            IBinder b=ready.poll(4,TimeUnit.SECONDS);if(b==null)throw new IllegalStateException();
            return Sandbox.evaluate(b,src,v);
         }finally{c.unbindService(link);}
       });
    }catch(Exception e){return "Не удалось выполнить навык. Проверь данные и состояние лаборатории.";}
 }
}
