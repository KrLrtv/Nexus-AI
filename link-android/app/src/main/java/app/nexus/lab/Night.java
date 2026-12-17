package app.nexus.lab;
import android.app.job.*;
import android.content.*;
import android.os.*;
import java.util.concurrent.*;
public final class Night extends JobService {
 static boolean foreground;
 static int generation;
 static void plan(Context c,boolean on){
   JobScheduler js=c.getSystemService(JobScheduler.class);
   if(!on){js.cancel(739);return;}
   if(js.getPendingJob(739)==null)js.schedule(new JobInfo.Builder(739,new ComponentName(c,Night.class))
    .setRequiresBatteryNotLow(true).setRequiresCharging(true).setPeriodic(30*60*1000L).build());
 }
 Handler h=new Handler(Looper.getMainLooper());
 JobParameters current;boolean bound;Future<?> work;ExecutorService queue=Executors.newSingleThreadExecutor();
 SharedPreferences store;String before;
 final ServiceConnection link=new ServiceConnection(){
   public void onServiceDisconnected(ComponentName c){end();}
   public void onServiceConnected(ComponentName c,IBinder b){
      JobParameters token=current;if(token==null)return;String state=before;
      work=queue.submit(()->{
        try{
          Agent a=new Agent(state);
          if(a.auto&&!a.rig.paused&&Research.more(a)){
            Research.step(a,(src,v)->Sandbox.evaluate(b,src,v));
            a.log("Фоновая задача · 0 запросов Gemini");String updated=a.save();
            h.post(()->{if(token==current&&!foreground&&state.equals(store.getString("world",""))){
                store.edit().putString("world",updated).apply();generation++;
            }});
          }
        }catch(Exception e){h.post(()->{if(token==current&&!foreground&&state.equals(store.getString("world","")))try{
         Agent a=new Agent(state);a.auto=false;a.log("Ошибка фоновой проверки · остановлено");store.edit().putString("world",a.save()).apply();generation++;
        }catch(Exception ignored){}});}
        finally{h.post(()->{if(token==current)end();});}
      });
   }
 };
 void clear(){
   h.removeCallbacksAndMessages(null);if(work!=null)work.cancel(true);
   if(bound){unbindService(link);bound=false;}current=null;
 }
 void end(){JobParameters j=current;clear();if(j!=null)jobFinished(j,false);}
 public boolean onStartJob(JobParameters j){
   if(getSharedPreferences("lab",0).getBoolean("maintenance",false)||foreground||!getSharedPreferences("lab",MODE_PRIVATE).getBoolean("night",false))return false;
   store=getSharedPreferences("lab",MODE_PRIVATE);before=store.getString("world","");
   if(before.isEmpty())return false;
   current=j;
   try{bound=bindService(new Intent(this,Sandbox.class),link,BIND_AUTO_CREATE);}catch(Exception e){bound=false;}
   if(!bound){current=null;return false;}
   h.postDelayed(this::end,25000);return true;
 }
 public boolean onStopJob(JobParameters j){clear();return false;}
 public void onDestroy(){clear();queue.shutdownNow();super.onDestroy();}
}
