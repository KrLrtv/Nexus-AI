package app.nexus.lab;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.net.*;
import android.os.*;
import java.util.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;
import static app.nexus.lab.Protocol.Problem;

@SuppressWarnings("deprecation")
final class Updates {
    private static final int APK=741,NXO=742;
    final MainActivity a;
    Updates(MainActivity owner){a=owner;}
    static void refresh(SharedPreferences s,boolean background)throws Exception{
        if(background&&(!s.getBoolean("check3",false)||System.currentTimeMillis()-s.getLong("checked3",0)<86400000L))return;
        s.edit().putLong("checked3",System.currentTimeMillis()).apply();
        try{
            JSONObject release=Packages.release(Sources.fetch(Sources.RELEASE));
            if(!background||s.getBoolean("check3",false))
                s.edit().putString("release3",release.toString()).putString("update3","Выпуск "+release.getString("tag")+" · версии проверяются при загрузке").apply();
        }catch(Exception e){
            String reason=e instanceof Problem?e.getMessage():"Не удалось получить выпуск GitHub. Доступен выбор локального файла.";
            s.edit().remove("release3").putString("update3",reason).apply();
            if(!background)throw new Problem(reason);
        }
    }
    void menu(){
        a.caption("Обновления · NEXUS 3.1");
        a.item("Проверить выпуск",a.store.getString("update3","GitHub · KrLrtv/Nexus-AI · без отправки настроек"),()->a.job("Проверяю GitHub",vm->{
            refresh(a.store,false);return ()->a.toast("Список файлов обновлён");
        }));
        boolean on=a.store.getBoolean("check3",false);
        a.item("Проверка на зарядке · "+(on?"включена":"отключена"),"При включённом фоне · до раза в день. Без автоматической установки.",()->{
            a.store.edit().putBoolean("check3",!on).apply();a.render();
        });
        try{
            JSONObject r=new JSONObject(a.store.getString("release3","{}"));String tag=r.optString("tag");
            for(Iterator<String> it=r.keys();it.hasNext();){
                String name=it.next();if(name.equals("tag"))continue;
                String url=Packages.url(tag,name);
                a.item(name,"Скачать и проверить подпись",()->a.job("Загружаю и проверяю",vm->{
                    boolean app=name.endsWith(".apk");return prepare(download(url,app?Packages.MAX_APK:Packages.MAX_NXO),app);
                }));
            }
        }catch(Exception ignored){}
        a.item("Обновить приложение из APK","Проверка имени, подписи и версии. Установку подтверждает Android.",()->pick(APK));
        a.item("Передать встроенную прошивку 310","Только для ранее настроенного NEXUS с поддержкой A/B. Для пустой платы нужен USB.",()->a.job("Проверяю встроенный пакет",vm->
            prepare(Protocol.read(a.getAssets().open("signed.nxo"),Packages.MAX_NXO),false)));
        a.item("Обновить стик из файла .nxo","Подпись, проверка платы и запись в другой слот",()->pick(NXO));
    }
    void pick(int code){
        try{a.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),code);}
        catch(Exception ex){a.toast("Нет системного выбора файлов.");}
    }
    boolean result(int code,int result,Intent data){
        if(code!=APK&&code!=NXO)return false;
        if(result!=Activity.RESULT_OK||data==null||data.getData()==null)return true;
        Uri file=data.getData();if(!"content".equals(file.getScheme()))return true;
        a.job("Проверяю пакет обновления",vm->prepare(Protocol.read(a.getContentResolver().openInputStream(file),
            code==APK?Packages.MAX_APK:Packages.MAX_NXO),code==APK));
        return true;
    }
    static byte[] download(String url,int max)throws Exception{
        URL target=new URL(url);
        for(int i=0;i<3;i++){
            String host=target.getHost();
            if(!"https".equals(target.getProtocol())||target.getUserInfo()!=null||target.getPort()!=-1||
                !(i==0?"github.com".equals(host):"release-assets.githubusercontent.com".equals(host)||"objects.githubusercontent.com".equals(host)))break;
            HttpsURLConnection c=(HttpsURLConnection)target.openConnection();
            try{
                c.setConnectTimeout(8000);c.setReadTimeout(18000);c.setInstanceFollowRedirects(false);c.setUseCaches(false);
                int status=c.getResponseCode();
                if(status==200)return Protocol.read(c.getInputStream(),max);
                if(status!=302&&status!=307)break;
                target=new URL(c.getHeaderField("Location"));
            }finally{c.disconnect();}
        }
        throw new Problem("Ссылка на пакет недоступна.");
    }
    String signer(PackageInfo info)throws Exception{
        if(info==null)throw new Problem("Android не распознал пакет.");
        android.content.pm.Signature[] signatures=Build.VERSION.SDK_INT>=28&&info.signingInfo!=null?info.signingInfo.getApkContentsSigners():info.signatures;
        if(signatures==null||signatures.length!=1)throw new Problem("Нужна одна действительная подпись.");
        return Packages.sha(signatures[0].toByteArray());
    }
    long version(PackageInfo p){return Build.VERSION.SDK_INT>=28?p.getLongVersionCode():p.versionCode;}
    Runnable prepare(byte[] data,boolean app)throws Exception{
        if(!app){
            int number=Packages.firmware(data,Protocol.read(a.getAssets().open("verify.der"),256));
            return ()->a.confirm("Передать сборку "+number+"?","Заряди телефон выше 30% и стик выше 50%. Зажми B при запуске стика на 3 секунды. Подключись к сети NEXUS-OTA по паролю на экране и вернись сюда. После передачи заголовка сверь номер и удержи A для установки. B отменяет.",()->a.job("Сверь "+number+" на стике · A установить, B отменить",vm->{
                ota(data);
                return ()->a.dialog("Передано","Стик принял пакет. Дождись перезапуска и проверь связь. Загрузка новой версии пока не подтверждена.");
            }));
        }
        File candidate=File.createTempFile("update-",".apk",a.getCacheDir());
        try{
            try(FileOutputStream file=new FileOutputStream(candidate)){file.write(data);file.getFD().sync();}
            PackageManager pm=a.getPackageManager();
            int flags=Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;
            PackageInfo from=pm.getPackageInfo(a.getPackageName(),flags),to=pm.getPackageArchiveInfo(candidate.getPath(),flags);
            if(to==null)throw new Problem("Android не распознал APK.");
            Packages.apk(to.packageName,signer(to),signer(from),version(from),version(to));
            if(!candidate.renameTo(ApkProvider.file(a)))throw new Problem("Не удалось подготовить обновление.");
            return ()->a.confirm("Установить сборку "+version(to)+"?","Подпись NEXUS проверена. Сохрани копию памяти перед сменой версии. Установка завершит текущий сеанс.",()->{
                try{
                    a.save();
                    a.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(ApkProvider.URI,ApkProvider.TYPE)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
                }catch(Exception blocked){a.toast("Не удалось открыть установщик Android.");}
            });
        }finally{candidate.delete();}
    }
    void ota(byte[] data)throws Exception{
        int level=a.getSystemService(BatteryManager.class).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        if(level<=30||level>100)throw new Problem("Заряди телефон выше 30%.");
        ConnectivityManager cm=a.getSystemService(ConnectivityManager.class);
        android.net.Network access=null;
        for(android.net.Network n:cm.getAllNetworks()){
            NetworkCapabilities caps=cm.getNetworkCapabilities(n);LinkProperties props=cm.getLinkProperties(n);
            if(caps==null||props==null||!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)||!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN))continue;
            for(RouteInfo route:props.getRoutes())if(route.isDefaultRoute()&&route.getGateway()!=null&&"192.168.4.1".equals(route.getGateway().getHostAddress()))access=n;
        }
        if(access==null)throw new Problem("Подключись к точке NEXUS-OTA и выбери «Оставаться в сети без интернета».");
        try(Socket sock=access.getSocketFactory().createSocket()){
            sock.connect(new InetSocketAddress("192.168.4.1",80),5000);sock.setSoTimeout(35000);
            OutputStream out=sock.getOutputStream();
            out.write(("POST /ota HTTP/1.1\r\nHost: 192.168.4.1\r\nConnection: close\r\nContent-Length: "+data.length+"\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            for(int i=0;i<data.length;i+=2048){
                if(Thread.currentThread().isInterrupted())throw new InterruptedException();
                out.write(data,i,Math.min(2048,data.length-i));
            }
            out.flush();
            if(!Sources.line(sock.getInputStream()).equals("HTTP/1.1 200 OK"))throw new Problem("Стик отклонил пакет. Проверь версию, заряд и подтверждение A.");
        }catch(IOException e){if(e instanceof Problem)throw e;throw new Problem("Нет подтверждения OTA. Проверь дисплей и версию на стике перед повтором.");}
    }
}
