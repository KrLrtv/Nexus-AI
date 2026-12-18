package app.nexus.mobile;

import android.app.*;
import android.content.*;
import android.os.*;
import android.content.pm.ServiceInfo;
import java.net.BindException;

public final class GatewayService extends Service {
    private static final String CHANNEL="stick20";
    private Hub hub;
    public IBinder onBind(Intent intent){return null;}
    @Override public void onCreate(){super.onCreate();hub=Hub.get(this);}
    @Override public int onStartCommand(Intent intent,int flags,int id){
        if(intent!=null&&"stop".equals(intent.getAction())){stopSelf();return START_NOT_STICKY;}
        if(hub.running()){hub.starting=false;return START_NOT_STICKY;}
        try{
            NotificationManager m=getSystemService(NotificationManager.class);
            m.createNotificationChannel(new NotificationChannel(CHANNEL,"Связь со стиком",NotificationManager.IMPORTANCE_LOW));
            PendingIntent main=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            PendingIntent end=PendingIntent.getService(this,1,new Intent(this,GatewayService.class).setAction("stop"),
                PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            Notification n=new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.stat_notify_sync)
                .setContentTitle("NEXUS 3.1").setContentText("Сервер для стика работает по Wi-Fi · 8765")
                .setContentIntent(main).setOngoing(true).addAction(new Notification.Action.Builder(
                    android.R.drawable.ic_media_pause,"Остановить",end).build()).build();
            if(Build.VERSION.SDK_INT>=29)startForeground(20,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
            else startForeground(20,n);
            hub.gateway=new Gateway(hub.device,false);
            if(!hub.device.paired())hub.device.openPair();
            hub.failure="";
        }catch(Exception e){
            hub.failure=e instanceof BindException?"Порт 8765 занят. Останови старый сервер NEXUS в Termux и нажми «Запустить».":Hub.reason(e);
            stopSelf();
        }finally{hub.starting=false;hub.changed();}
        return START_NOT_STICKY;
    }
    @Override public void onDestroy(){
        Gateway gateway=hub.gateway;hub.gateway=null;
        if(gateway!=null){gateway.close();hub.cancel();}
        hub.starting=false;hub.changed();stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();
    }
}
