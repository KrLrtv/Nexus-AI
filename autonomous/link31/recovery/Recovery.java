package app.nexus.recovery;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.os.*;
import android.net.Uri;
import android.provider.Settings;
import android.widget.*;
import java.util.*;
import java.io.*;
import java.security.MessageDigest;
public final class Recovery extends Activity{
 static final int FLAGS=Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;
 LinearLayout body;TextView status;PackageManager pm;boolean busy;
 int dp(int d){return (int)(getResources().getDisplayMetrics().density*d);}
 TextView line(String str,int size,int color){
   TextView t=new TextView(this);t.setText(str);t.setTextSize(size);t.setTextColor(color);t.setPadding(0,dp(9),0,dp(9));body.addView(t,-1,-2);return t;
 }
 void action(String title,Runnable run){
   Button b=new Button(this);b.setText(title);b.setAllCaps(false);b.setMinHeight(dp(56));b.setOnClickListener(v->{if(!busy)run.run();});body.addView(b,-1,-2);
 }
 static long version(PackageInfo i){return Build.VERSION.SDK_INT>=28?i.getLongVersionCode():i.versionCode;}
 static String hex(byte[] data){
    StringBuilder out=new StringBuilder();for(byte b:data)out.append(String.format(Locale.ROOT,"%02x",b&255));return out.toString();
 }
 static String cert(PackageInfo i)throws Exception{
    Signature[] a=Build.VERSION.SDK_INT>=28?i.signingInfo.getApkContentsSigners():i.signatures;
    if(a==null||a.length!=1)return "";
    return hex(MessageDigest.getInstance("SHA-256").digest(a[0].toByteArray()));
 }
 public void onCreate(Bundle b){
    super.onCreate(b);pm=getPackageManager();
    ScrollView sv=new ScrollView(this);body=new LinearLayout(this);body.setOrientation(1);body.setPadding(dp(22),dp(48),dp(22),dp(45));sv.addView(body);setContentView(sv);
    int ink=0xff162724,muted=0xff445c57;
    line("NEXUS   /   RECOVERY",14,0xff166055);line("Обновление Link",29,ink);
    status=line("",17,0xff166055);
    line("Сохрани копию .nxs в разделе «Память», если Link открывается. Не удаляй приложение.",16,muted);
    action("Установить Link 3.1",()->prepare(0,null));
    action("Выбрать другой APK",()->{try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),1);}catch(Exception e){status.setText("Выбор файла недоступен");}});
    line("Если Link не запускается",20,ink);
    line("Восстановление для кода 32 возвращает прежние модули и открывает безопасный запуск. Следующее обновление должно иметь код выше 33.",15,muted);
    action("Восстановить через 3.1R",()->prepare(1,null));
    action("Открыть Link",()->{try{if(!Gate.CERT.equals(cert(pm.getPackageInfo(Gate.APP,FLAGS))))throw new Exception();startActivity(pm.getLaunchIntentForPackage(Gate.APP));}catch(Exception e){status.setText("Совместимый Link не найден");}});
    line("Без сети · только app.nexus.lab\nПрошивка и отдельное приложение 2.0 остаются без изменений.",14,muted);
 }
 protected void onResume(){super.onResume();if(!busy)try{PackageInfo i=pm.getPackageInfo(Gate.APP,FLAGS);status.setText(Gate.CERT.equals(cert(i))?"Установлен Link "+i.versionName+" · код "+version(i):"Установлена версия с другой подписью");}catch(Exception e){status.setText("Сначала установи NEXUS Link");}}
 protected void onActivityResult(int request,int result,Intent i){super.onActivityResult(request,result,i);if(request==1&&result==RESULT_OK&&i!=null&&i.getData()!=null)prepare(2,i.getData());}
 void prepare(int mode,Uri uri){
    busy=true;status.setText("Проверяю пакет…");
    new Thread(()->{
      File file=null;
      try{
        file=File.createTempFile("update-",".apk",getCacheDir());
        final File target=file;
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        try(InputStream in=uri==null?getAssets().open(mode==0?"link.bin":"repair.bin"):getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(file)){
          byte[] buf=new byte[32768];int n,total=0;
          while((n=in.read(buf))!=-1){total+=n;if(n==0||total>33554432)throw new IOException();md.update(buf,0,n);out.write(buf,0,n);}
        }
        String digest=hex(md.digest());
        PackageInfo next=pm.getPackageArchiveInfo(file.getAbsolutePath(),FLAGS),old=pm.getPackageInfo(Gate.APP,FLAGS);
        if(next==null)throw new IOException();
        String error=Gate.check(next.packageName,cert(next),cert(old),version(old),version(next),mode==1);
        if(error!=null){target.delete();runOnUiThread(()->done(error));return;}
        runOnUiThread(()->{
          if(isFinishing()||isDestroyed()){target.delete();return;}
          if(!pm.canRequestPackageInstalls()){
             target.delete();done("После разрешения повтори выбор пакета.");
             new AlertDialog.Builder(this).setTitle("Разрешение Android").setMessage("Разреши установку из NEXUS Recovery и повтори выбор. После обновления разрешение можно отключить.").setNegativeButton("Отмена",null).setPositiveButton("Настройки",(d,k)->{
               try{startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())));}catch(Exception e){done("Настройки недоступны");}
             }).show();return;
          }
          status.setText("Подпись проверена");
          new AlertDialog.Builder(this).setTitle("Установить Link "+next.versionName+"?").setMessage("Код "+version(old)+" → "+version(next)+"\n"+(version(next)==33?"Восстановительный выпуск. Возврат на код 32 невозможен.\n":"")+"\nSHA-256\n"+digest+"\n\nСледующий шаг подтвердит Android.")
            .setOnCancelListener(d->{target.delete();done("Отменено");}).setNegativeButton("Отмена",(d,k)->{target.delete();done("Отменено");}).setPositiveButton("Продолжить",(d,k)->install(target,digest)).show();
        });
      }catch(Exception e){if(file!=null)file.delete();runOnUiThread(()->done("Проверка не пройдена. Нужны установленный Link и целый APK до 32 МБ."));}
    }).start();
 }
 void done(String msg){busy=false;status.setText(msg);}
 void install(File file,String expected){
    status.setText("Передаю файл Android…");
    new Thread(()->{
       PackageInstaller pi=pm.getPackageInstaller();int id=-1;
       try{
         PackageInstaller.SessionParams p=new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
         p.setAppPackageName(Gate.APP);p.setSize(file.length());
         if(Build.VERSION.SDK_INT>=33)p.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED);
         id=pi.createSession(p);
         try(PackageInstaller.Session session=pi.openSession(id)){
           MessageDigest md=MessageDigest.getInstance("SHA-256");
           try(InputStream in=new FileInputStream(file);OutputStream out=session.openWrite("base.apk",0,file.length())){
              byte[] buf=new byte[32768];int n;while((n=in.read(buf))!=-1){md.update(buf,0,n);out.write(buf,0,n);}session.fsync(out);
           }
           if(!expected.equals(hex(md.digest())))throw new IOException();
           Bundle options=null;
           if(Build.VERSION.SDK_INT>=35){
             ActivityOptions ao=ActivityOptions.makeBasic();
             ao.setPendingIntentCreatorBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
             options=ao.toBundle();
           }
           PendingIntent result=PendingIntent.getActivity(this,id,new Intent(this,Result.class),PendingIntent.FLAG_UPDATE_CURRENT|(Build.VERSION.SDK_INT>=33?PendingIntent.FLAG_MUTABLE:0),options);
           session.commit(result.getIntentSender());id=-1;
         }
         runOnUiThread(()->done("Пакет передан установщику Android"));
       }catch(Exception e){if(id>=0)try{pi.abandonSession(id);}catch(Exception ignored){}runOnUiThread(()->done("Не удалось передать файл. Проверь разрешение и свободное место."));}
       finally{file.delete();}
    }).start();
 }
}
